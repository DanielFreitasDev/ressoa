#include "fx_reverb.h"

#include <complex>

namespace ressoa {

namespace {

// Comprimento de cada linha na maior sala, em ms. Espalhados em escala geométrica com um desvio irregular: sem razão
// simples entre eles, os ecos não se alinham e a cauda não ganha uma nota própria.
constexpr std::array<float, Reverb::kLines> kLineMs{37.31f, 40.09f, 42.77f, 45.93f, 49.21f, 52.97f, 56.83f, 60.49f,
                                                    65.31f, 69.77f, 75.11f, 80.23f, 86.17f, 92.27f, 98.69f, 105.59f};
constexpr float kSmallRoom = 0.55f;  // as linhas da menor sala, em relação às da maior

// Atraso do passa-tudo de cada linha, em amostras.
constexpr std::array<uint32_t, Reverb::kLines> kSmear{311, 173, 397, 229, 349, 149, 263, 421, 197, 367, 281, 137, 433, 241, 331, 181};
constexpr float kSmearGain = 0.45f;

constexpr std::array<float, 3> kDiffuserMs{8.0f, 17.0f, 31.0f};

struct Early {
  float ms, gain;
};
// Primeiras reflexões, diferentes em cada lado. É por elas que se percebe o tamanho e a largura da sala.
constexpr std::array<Early, 7> kEarlyL{
    {{4.3f, 0.80f}, {9.7f, -0.66f}, {14.9f, 0.58f}, {21.1f, 0.46f}, {26.3f, -0.34f}, {31.7f, 0.25f}, {37.1f, -0.18f}}};
constexpr std::array<Early, 7> kEarlyR{
    {{5.9f, 0.78f}, {8.3f, 0.64f}, {16.7f, -0.55f}, {19.3f, 0.47f}, {25.1f, 0.35f}, {33.1f, -0.24f}, {38.3f, 0.17f}}};
// Parede de verdade não devolve um estalo limpo. Três passa-tudo por lado borram cada reflexão por uns 10 ms.
constexpr std::array<std::array<uint32_t, 3>, 2> kEarlyBlur{{{41, 113, 271}, {47, 127, 257}}};
constexpr float kEarlyBlurGain = 0.62f;
constexpr float kEarlyGain = 0.24f, kDiffuseGain = 0.55f;

constexpr float kLowHz = 220.0f;
// Quanto cada linha anda para lá e para cá, em amostras. Abaixo de 14 a cauda longa começa a soar metálica; em 18 uma nota
// longa se espalha uns 4 centésimos de semitom, que não se percebe.
constexpr float kSwing = 18.0f;

// Sinais com que as 16 linhas se somam em cada saída. São sequências "bent": a matriz de Hadamard as espalha por igual em
// todas as linhas. Com sinais comuns, que são linhas da própria matriz, a saída voltaria inteira por uma linha só, e o
// comprimento dela soaria como uma nota metálica. As duas são ortogonais entre si, então os lados não se parecem.
constexpr std::array<float, 16> kSideL{1, 1, 1, -1, 1, 1, 1, -1, 1, 1, 1, -1, -1, -1, -1, 1};
constexpr std::array<float, 16> kSideR{1, -1, 1, 1, -1, 1, -1, -1, 1, -1, 1, 1, 1, -1, 1, 1};

inline float dot(const std::array<float, 16>& a, const std::array<float, 16>& b) {
  std::array<float, 4> sum{};
  for (size_t i = 0; i < 16; i += 4) {
    for (size_t j = 0; j < 4; ++j) sum[j] += a[i + j] * b[i + j];
  }
  return sum[0] + sum[1] + sum[2] + sum[3];
}

int samplesOf(float ms) { return static_cast<int>(ms * 0.001f * kSampleRateF + 0.5f); }
float poleOf(float hz) { return 1.0f - std::exp(-static_cast<float>(kTwoPi) * hz / kSampleRateF); }

// Resposta em 1 kHz de um filtro de um polo com coeficiente k.
std::complex<float> poleAt1k(float k) {
  constexpr float w = static_cast<float>(kTwoPi) * 1000.0f / kSampleRateF;
  return k / (1.0f - (1.0f - k) * std::polar(1.0f, -w));
}

}  // namespace

Reverb::Reverb()
    : lines_(static_cast<size_t>(kLines) * kLineSize),
      smear_(kSmearSize),
      preL_(kPreSize),
      preR_(kPreSize),
      size_(perTick(0.15f, 0.5)),
      damp_(perTick(0.1f, 0.4)),
      pre_(0.08f, 0) {
  Rng rng(41);
  for (size_t s = 0; s < kSteps; ++s) {
    diffuser_[s].resize(kDiffuserSize);
    // Um atraso sorteado dentro de cada fatia de tempo: cobre o intervalo todo sem buraco e sem regularidade.
    const float slice = kDiffuserMs[s] / kLines;
    std::array<int, kLines> order{};
    for (int i = 0; i < kLines; ++i) order[static_cast<size_t>(i)] = i;
    for (uint32_t i = kLines - 1; i > 0; --i) std::swap(order[i], order[rng.next() % (i + 1)]);
    for (size_t i = 0; i < kLines; ++i) {
      diffuserDelay_[s][i] = samplesOf((static_cast<float>(order[i]) + rng.unipolar()) * slice) + 1;
      diffuserSign_[s][i] = (rng.next() & 1u) != 0u ? 0.25f : -0.25f;  // 1/4 normaliza a Hadamard de 16
    }
  }
  rumbleCoefs_.set(90.0f, 0.7071f);
  for (size_t i = 0; i < kLines; ++i) {
    const double hz = 0.13 + 0.047 * static_cast<double>((i * 7) % kLines) + 0.011 * static_cast<double>(i);
    const double turn = kTwoPi * hz * kFxTick / kSampleRate, start = kTwoPi * static_cast<double>(rng.unipolar());
    turnSin_[i] = static_cast<float>(std::sin(turn));
    turnCos_[i] = static_cast<float>(std::cos(turn));
    lfoSin_[i] = static_cast<float>(std::sin(start));
    lfoCos_[i] = static_cast<float>(std::cos(start));
  }
  clear();
}

void Reverb::setSize(float size) noexcept RESSOA_RT { size_.set(static_cast<double>(within(size, 0.0f, 1.0f))); }
void Reverb::setDamp(float damp) noexcept RESSOA_RT { damp_.set(static_cast<double>(within(damp, 0.0f, 1.0f))); }
void Reverb::setPreDelay(float seconds) noexcept RESSOA_RT {
  pre_.set(static_cast<int>(within(seconds, 0.0f, kMaxPreDelay) * kSampleRateF + 0.5f));
}

inline void Reverb::hadamard(Frame& x) {
  for (int stage = 0; stage < 4; ++stage) {
    Frame y;
    // Cada etapa junta o vetor em pares (k, k + 8). Trocar a ordem das saídas dá a mesma matriz com as linhas
    // embaralhadas, e deixa o compilador usar instruções vetoriais em todas as etapas.
    for (size_t k = 0; k < 8; ++k) {
      y[2 * k] = x[k] + x[k + 8];
      y[2 * k + 1] = x[k] - x[k + 8];
    }
    x = y;
  }
}

inline float Reverb::blurEarly(size_t side, float x) {
  for (size_t k = 0; k < 3; ++k) {
    auto& ring = early_[side][k];
    const float late = ring[(at_ - kEarlyBlur[side][k]) & (kEarlySize - 1)];
    const float v = x - kEarlyBlurGain * late;
    ring[at_ & (kEarlySize - 1)] = v;
    x = late + kEarlyBlurGain * v;
  }
  return x;
}

void Reverb::retune() {
  const auto size = static_cast<float>(size_.value()), damp = static_cast<float>(damp_.value());
  const float rt = rt60(size);
  // Sala grande com grave longo embola: o grave dura cada vez menos em relação ao médio. Os agudos sempre morrem
  // antes, como no ar.
  const float rtLow = rt * (1.0f - 0.40f * size);
  const float rtHigh = rt * (0.85f - 0.70f * damp);
  lowCoef_ = poleOf(kLowHz);
  highCoef_ = poleOf(9000.0f - 4000.0f * damp);
  dampCoef_ = poleOf(18000.0f - 11000.0f * damp);
  const std::complex<float> low = poleAt1k(lowCoef_), high = 1.0f - poleAt1k(highCoef_);
  const float scale = scale_ + (scaleTo_ - scale_) * smoothstep(scaleMix_);
  float energy = 0.0f;
  for (size_t i = 0; i < kLines; ++i) {
    // Tempo de uma volta, contando o passa-tudo, que na média das frequências atrasa o comprimento dele.
    const float lap = kLineMs[i] * 0.001f * scale + static_cast<float>(kSmear[i]) / kSampleRateF;
    const float turns = -3.0f * lap;  // expoente de 10 que faz a cauda cair 60 dB em 1 s
    const float gm = std::pow(10.0f, turns / rt), gl = std::pow(10.0f, turns / rtLow), gh = std::pow(10.0f, turns / rtHigh);
    // Os filtros de grave e agudo ainda alcançam 1 kHz. O ajuste devolve ali o ganho exato, que é onde o RT60 é medido.
    const float fix = gm / std::abs(gm + (gl - gm) * low + (gh - gm) * high);
    mid_[i] = gm * fix;
    low_[i] = (gl - gm) * fix;
    high_[i] = (gh - gm) * fix;
    energy += gm * gm / kLines;
  }
  // Uma cauda longa acumula mais energia. Compensar tudo faria a sala grande parecer distante; compensa a maior parte.
  levelTo_ = 0.42f * std::pow(1.0f - energy, 0.36f);
}

void Reverb::tick() {
  bool changed = !size_.settled() || !damp_.settled();
  size_.next();
  damp_.next();
  if (scaleMix_ >= 1.0f) {
    scale_ = scaleTo_;
    const float want = kSmallRoom + (1.0f - kSmallRoom) * static_cast<float>(size_.target());
    if (want != scale_) {
      scaleTo_ = want;
      scaleMix_ = 0.0f;
    }
  }
  if (scaleMix_ < 1.0f) changed = true;
  if (changed || retuned_) retune();
  retuned_ = false;
  levelStep_ = (levelTo_ - level_) / static_cast<float>(kFxTick);

  swing_ = swingTo_;
  const float depth = kSwing * scaleTo_;
  for (size_t i = 0; i < kLines; ++i) {
    const float s = lfoSin_[i] * turnCos_[i] + lfoCos_[i] * turnSin_[i];
    const float c = lfoCos_[i] * turnCos_[i] - lfoSin_[i] * turnSin_[i];
    const float fix = 1.5f - 0.5f * (s * s + c * c);  // o arredondamento faria o raio crescer ou encolher
    lfoSin_[i] = s * fix;
    lfoCos_[i] = c * fix;
    swingTo_[i] = depth * lfoSin_[i];
  }
}

void Reverb::readLines(int m) {
  constexpr uint32_t mask = kLineSize - 1;
  constexpr float fadeStep = 1.0f / (0.12f * kSampleRateF);
  const bool fading = scaleMix_ < 1.0f;
  std::array<float, kFxTick> fade;
  if (fading) {
    for (int t = 0; t < m; ++t) fade[static_cast<size_t>(t)] = smoothstep(scaleMix_ + fadeStep * static_cast<float>(t + 1));
  }
  for (size_t i = 0; i < kLines; ++i) {
    const float* ring = &lines_[i * kLineSize];
    const float slope = (swingTo_[i] - swing_[i]) / static_cast<float>(kFxTick);
    const auto tap = [&](float scale, auto&& put) {
      const float begin = kLineMs[i] * 48.0f * scale + swing_[i];
      // O balanço é tão lento que a parte inteira do atraso serve para o passo todo.
      const auto whole = static_cast<uint32_t>(begin + slope * 0.5f * static_cast<float>(kFxTick));
      const float back = begin - static_cast<float>(whole) + slope * static_cast<float>(phase_ + 1);
      std::array<float, kFxTick + 3> x;
      const uint32_t first = at_ - whole - 2;
      for (int t = 0; t < m + 3; ++t) x[static_cast<size_t>(t)] = ring[(first + static_cast<uint32_t>(t)) & mask];
      // Lagrange de 3º grau entre as quatro amostras vizinhas.
      for (int t = 0; t < m; ++t) {
        const auto k = static_cast<size_t>(t);
        const float p = 1.0f - (back + slope * static_cast<float>(t));
        const float a = p + 1.0f, b = p - 1.0f, c = p - 2.0f;
        put(k, -p * b * c * (1.0f / 6.0f) * x[k] + a * b * c * 0.5f * x[k + 1] - a * p * c * 0.5f * x[k + 2] +
                   a * p * b * (1.0f / 6.0f) * x[k + 3]);
      }
    };
    tap(scaleTo_, [&](size_t t, float v) { out_[t][i] = v; });
    if (fading) tap(scale_, [&](size_t t, float v) { out_[t][i] = v + (out_[t][i] - v) * fade[t]; });
  }
  if (fading) {
    scaleMix_ += fadeStep * static_cast<float>(m);
    retuned_ = scaleMix_ >= 1.0f;
  }
}

void Reverb::run(const float* inL, const float* inR, float* outL, float* outR, int m) {
  readLines(m);
  for (int t = 0; t < m; ++t) {
    const std::array<float, 2> in{clean(inL[t]), clean(inR[t])};
    std::array<float, 2> x;
    for (size_t s = 0; s < 2; ++s) {
      const float y = rumble_[s].tick(rumbleCoefs_, FilterType::HighPass, in[s]);
      x[s] = dampState_[s] += (y - dampState_[s]) * dampCoef_;
    }
    constexpr uint32_t preMask = kPreSize - 1;
    preL_[at_ & preMask] = x[0];
    preR_[at_ & preMask] = x[1];
    const float mix = pre_.next();
    const uint32_t to = at_ - static_cast<uint32_t>(pre_.to()), from = at_ - static_cast<uint32_t>(pre_.from());
    const auto tapped = [&](const std::vector<float>& ring, uint32_t back) {
      const float v = ring[(to - back) & preMask];
      if (mix >= 1.0f) return v;
      const float old = ring[(from - back) & preMask];
      return old + (v - old) * mix;
    };
    const float l = tapped(preL_, 0), r = tapped(preR_, 0);
    float earlyL = 0.0f, earlyR = 0.0f;
    for (size_t k = 0; k < kEarlyL.size(); ++k) {
      earlyL += kEarlyL[k].gain * tapped(preL_, static_cast<uint32_t>(kEarlyL[k].ms * 48.0f));
      earlyR += kEarlyR[k].gain * tapped(preR_, static_cast<uint32_t>(kEarlyR[k].ms * 48.0f));
    }

    Frame d;
    constexpr float spread = 0.35355f;  // 1/raiz(8): a energia de cada lado se divide em oito canais
    for (size_t i = 0; i < kLines; i += 2) {
      d[i] = l * spread;
      d[i + 1] = r * spread;
    }
    for (size_t s = 0; s < kSteps; ++s) {
      auto& ring = diffuser_[s];
      ring[at_ & (kDiffuserSize - 1)] = d;
      for (size_t i = 0; i < kLines; ++i) d[i] = ring[(at_ - static_cast<uint32_t>(diffuserDelay_[s][i])) & (kDiffuserSize - 1)][i];
      for (size_t i = 0; i < kLines; ++i) d[i] *= diffuserSign_[s][i];
      hadamard(d);
    }

    Frame& y = out_[static_cast<size_t>(t)];
    for (size_t i = 0; i < kLines; ++i) {
      lowState_[i] += (y[i] - lowState_[i]) * lowCoef_;
      highState_[i] += (y[i] - highState_[i]) * highCoef_;
      y[i] = mid_[i] * y[i] + low_[i] * lowState_[i] + high_[i] * (y[i] - highState_[i]);
    }
    level_ += levelStep_;
    outL[t] += level_ * (dot(kSideL, y) + kDiffuseGain * dot(kSideL, d)) + kEarlyGain * blurEarly(0, earlyL);
    outR[t] += level_ * (dot(kSideR, y) + kDiffuseGain * dot(kSideR, d)) + kEarlyGain * blurEarly(1, earlyR);

    Frame& smear = smear_[at_ & (kSmearSize - 1)];
    for (size_t i = 0; i < kLines; ++i) {
      const float late = smear_[(at_ - kSmear[i]) & (kSmearSize - 1)][i];
      const float v = y[i] - kSmearGain * late;
      smear[i] = v;
      y[i] = (late + kSmearGain * v) * 0.25f;
    }
    hadamard(y);
    for (size_t i = 0; i < kLines; ++i) lines_[i * kLineSize + (at_ & (kLineSize - 1))] = d[i] + y[i];
    ++at_;
  }
}

void Reverb::process(const float* inL, const float* inR, float* outL, float* outR, int n) noexcept RESSOA_RT {
  const bool noInput = silent(inL, inR, n);
  if (noInput && !tail()) return;
  float loudest = noInput ? 0.0f : 1.0f;
  onGrid(
      phase_, n, [&] { tick(); },
      [&](int at, int m) {
        run(inL + at, inR + at, outL + at, outR + at, m);
        for (int t = 0; t < m; ++t)
          loudest = std::max(loudest, std::abs(out_[static_cast<size_t>(t)][0]) + std::abs(out_[static_cast<size_t>(t)][5]));
      });
  quiet_ = loudest > 3.0e-6f ? 0 : std::min(quiet_ + n, kHold);
}

void Reverb::clear() noexcept RESSOA_RT {
  std::fill(lines_.begin(), lines_.end(), 0.0f);
  for (auto& ring : diffuser_) std::fill(ring.begin(), ring.end(), Frame{});
  std::fill(smear_.begin(), smear_.end(), Frame{});
  early_ = {};
  std::fill(preL_.begin(), preL_.end(), 0.0f);
  std::fill(preR_.begin(), preR_.end(), 0.0f);
  size_.jump(size_.target());
  damp_.jump(damp_.target());
  pre_.jump();
  scale_ = scaleTo_ = kSmallRoom + (1.0f - kSmallRoom) * static_cast<float>(size_.target());
  scaleMix_ = 1.0f;
  retuned_ = false;
  retune();
  level_ = levelTo_;
  lowState_ = highState_ = Frame{};
  for (auto& f : rumble_) f.reset();
  dampState_ = {};
  phase_ = 0;
  quiet_ = kHold;
}

}  // namespace ressoa
