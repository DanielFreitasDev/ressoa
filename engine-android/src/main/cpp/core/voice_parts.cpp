#include "voice_parts.h"

#include <cmath>

#include "filter.h"

namespace ressoa {

namespace {
constexpr float kPiF = static_cast<float>(kPi);
constexpr float kTwoPiF = static_cast<float>(kTwoPi);
constexpr float kTickInverse = 1.0f / kVoiceTick;
}  // namespace

// ---- ruído ----

void NoiseSource::start(uint64_t seed) {
  *this = NoiseSource();
  rng_.reseed(seed);
}

void NoiseSource::render(Wave kind, float perSecond, float* out, int n) {
  if (perSecond > 0.0f) {
    const float step = perSecond / kSampleRateF;
    for (int i = 0; i < n; ++i) {
      until_ -= step;
      if (until_ <= 0.0f) {
        held_ = rng_.bipolar();
        until_ = std::max(until_ + 1.0f, 0.0f);
      }
      out[i] = held_;
    }
  } else {
    for (int i = 0; i < n; ++i) out[i] = rng_.bipolar();
  }
  if (kind == Wave::PinkNoise) {
    for (int i = 0; i < n; ++i) out[i] = color_.pink(out[i]);
  } else if (kind == Wave::BrownNoise) {
    for (int i = 0; i < n; ++i) out[i] = color_.brown(out[i]);
  }
}

// ---- lâminas ----

void ModalBank::reset() {
  re_.fill(0.0f);
  im_.fill(0.0f);
  hz_ = 0.0f;
}

void ModalBank::strike(const Patch& p, float velocity) {
  for (size_t k = 0; k < re_.size(); ++k) {
    // Bater mais forte acorda os parciais agudos; o primeiro não muda com isso.
    const float brighter = p.modalVelocity * std::max(0.0f, std::log2(p.modalRatio[k]));
    re_[k] += p.modalGain[k] * std::pow(std::max(velocity, 0.01f) / 0.8f, brighter);
  }
}

void ModalBank::tune(const Patch& p, float hz, float note) {
  if (hz == hz_) return;
  hz_ = hz;
  const float shorter = std::exp2(-p.modalKey * (note - 60.0f) / 12.0f);
  for (size_t k = 0; k < re_.size(); ++k) {
    const float partial = hz * p.modalRatio[k];
    if (partial > 21000.0f || p.modalGain[k] <= 0.0f) {
      cos_[k] = sin_[k] = re_[k] = im_[k] = 0.0f;
      continue;
    }
    const float w = kTwoPiF * partial / kSampleRateF;
    const float keep = std::exp(-6.9078f / (std::clamp(p.modalDecay[k] * shorter, 0.002f, 120.0f) * kSampleRateF));
    cos_[k] = keep * std::cos(w);
    sin_[k] = keep * std::sin(w);
  }
}

void ModalBank::render(float* out, int n) {
  F4 re0 = load4(&re_[0]), re1 = load4(&re_[4]), im0 = load4(&im_[0]), im1 = load4(&im_[4]);
  const F4 c0 = load4(&cos_[0]), c1 = load4(&cos_[4]), s0 = load4(&sin_[0]), s1 = load4(&sin_[4]);
  for (int i = 0; i < n; ++i) {
    out[i] = sum4(im0 + im1);
    const F4 r0 = re0 * c0 - im0 * s0, r1 = re1 * c1 - im1 * s1;
    im0 = re0 * s0 + im0 * c0;
    im1 = re1 * s1 + im1 * c1;
    re0 = r0;
    re1 = r1;
  }
  store4(&re_[0], re0);
  store4(&re_[4], re1);
  store4(&im_[0], im0);
  store4(&im_[4], im1);
}

// ---- corda ----

namespace {
constexpr float kDarkHz = 5000.0f;  // onde o brilho da corda é medido
float stringPeriod(float hz) { return kSampleRateF / std::clamp(hz, kSampleRateF / 2020.0f, kSampleRateF / 10.0f); }
}  // namespace

void PluckedString::put(float v) {
  loop_[static_cast<size_t>(at_)] = v;
  if (at_ < Sinc::kTaps) loop_[static_cast<size_t>(at_ + kSize)] = v;  // cópia do começo: a leitura nunca dá a volta
  at_ = (at_ + 1) & (kSize - 1);
}

void PluckedString::setLoss() {
  const float target = std::pow(10.0f, -3.0f / (hz_ * decay_));
  const float high = std::min(decay_, 0.02f * std::pow(250.0f, bright_));  // tempo de queda em kDarkHz
  const float extra = 1.0f - std::exp(-6.9078f * (1.0f / high - 1.0f / decay_) / hz_);
  constexpr float top = 0.9999f;  // ganho da volta: em 1 a corda nunca pararia
  const float swing = 1.0f - std::cos(kTwoPiF * hz_ / kSampleRateF);
  // O filtro também rouba um pouco da própria nota. Ele não pode roubar mais do que a queda pedida para ela.
  dark_ =
      std::clamp(extra / (1.0f - std::cos(kTwoPiF * kDarkHz / kSampleRateF)), 0.0f, std::clamp((1.0f - target / top) / swing, 0.0f, 0.5f));
  gain_ = std::min(target / (1.0f - dark_ * swing), top);
}

// A corda começa com a forma que o puxão deixa: um pulso da largura do ponto de toque, com quinas arredondadas pelo
// dedo. Encher uma volta inteira, em vez de injetar um estalo, faz os harmônicos nascerem já no lugar.
void PluckedString::pluck(const Patch& p, float hz, float velocity, uint64_t seed) {
  decay_ = p.stringDecay;
  bright_ = p.stringBright;
  hz_ = kSampleRateF / stringPeriod(hz);
  setLoss();
  const float period = kSampleRateF / hz_;
  delay_ = period - 1.0f;
  delayStep_ = 0.0f;

  const float force = std::pow(std::max(velocity, 0.02f) / 0.8f, 2.0f * p.stringVelocity);
  const float top = std::clamp(600.0f * std::pow(27.0f, bright_) * force, 200.0f, 18000.0f);
  const float edge = std::clamp(hz_ / top, 2.0f / period, 0.5f);
  auto step = [edge](float x) {
    const float t = std::clamp(x / edge + 0.5f, 0.0f, 1.0f);
    return 0.5f - 0.5f * std::cos(kPiF * t);
  };
  Rng rng(seed);
  const float soft = 1.0f - std::exp(-kTwoPiF * top / kSampleRateF);
  float hiss = 0.0f, mean = 0.0f;
  const int length = std::min(static_cast<int>(period) + 1, kSize - 1);
  at_ = 0;
  for (int i = 0; i < length; ++i) {
    float x = static_cast<float>(i) / period - 0.5f + p.stringPick * 0.5f;  // deixa as duas quinas dentro da volta
    hiss += (rng.bipolar() - hiss) * soft;
    x = (step(x) - step(x - p.stringPick)) * (1.0f - p.stringNoise) + hiss * 1.6f * p.stringNoise;
    mean += x / static_cast<float>(length);
    loop_[static_cast<size_t>(i)] = x;
  }
  float energy = 0.0f;
  for (int i = 0; i < length; ++i) {
    float& x = loop_[static_cast<size_t>(i)];
    x -= mean;
    energy += x * x;
  }
  const float scale = 0.7071f * std::sqrt(static_cast<float>(length) / std::max(energy, 1.0e-6f));  // tão forte quanto um seno
  for (int i = 0; i < length; ++i) loop_[static_cast<size_t>(i)] *= scale;
  at_ = length;
  for (int i = 0; i < Sinc::kTaps; ++i) loop_[static_cast<size_t>(i + kSize)] = loop_[static_cast<size_t>(i)];
  // Antes da primeira amostra vêm as últimas da volta passada, como se a corda já estivesse vibrando.
  for (int i = 1; i <= Sinc::kTaps; ++i) loop_[static_cast<size_t>(kSize - i)] = loop_[static_cast<size_t>(std::max(length - 1 - i, 0))];
  const float part = static_cast<float>(length) - period;  // a primeira leitura cai em 1 + part
  y1_ = loop_[0] + (loop_[1] - loop_[0]) * part;
  y2_ = loop_[kSize - 1] + (loop_[0] - loop_[kSize - 1]) * part;
}

void PluckedString::tune(float hz) {
  const float period = stringPeriod(hz);
  const float want = kSampleRateF / period;
  if (want != hz_) {
    hz_ = want;
    setLoss();
  }
  delayStep_ = (period - 1.0f - delay_) * kTickInverse;
}

void PluckedString::render(float* out, int n) {
  const float* table = Sinc::shared().table(1.0f);
  const float dark = dark_ * 0.5f, keep = 1.0f - dark_;
  Sinc::Weights w{};
  int back = 0;
  auto aim = [&] {
    back = static_cast<int>(delay_) + 1;
    w = Sinc::weights(table, static_cast<float>(back) - delay_);
  };
  aim();
  for (int i = 0; i < n; ++i) {
    if (delayStep_ != 0.0f) {
      delay_ += delayStep_;
      aim();
    }
    const int start = (at_ - back - Sinc::kBefore) & (kSize - 1);
    const float y = w.apply(loop_.data() + start + Sinc::kBefore);
    out[i] = y;
    put(gain_ * (keep * y1_ + dark * (y + y2_)));
    y2_ = y1_;
    y1_ = y;
  }
}

// ---- filtros ----

namespace {
// Cada amostra depende da anterior, e isso prende o processador. Calcular os dois lados juntos custa o mesmo que calcular um.
struct OneSide {
  using Value = float;
  float* x;
  float get(int i) const { return x[i]; }
  void put(int i, float v) const { x[i] = v; }
  static float open(F2 v) { return v.x; }
  static F2 close(float v) { return v; }
};
struct BothSides {
  using Value = F2;
  float *l, *r;
  F2 get(int i) const { return {l[i], r[i]}; }
  void put(int i, F2 v) const {
    l[i] = v.x;
    r[i] = v.y;
  }
  static F2 open(F2 v) { return v; }
  static F2 close(F2 v) { return v; }
};
}  // namespace

void RampedFilter::reset() {
  kind_ = VoiceFilter::Off;  // a voz é reaproveitada, e o próximo timbre pode não ter filtro
  memory_ = {};
  logCut_ = resonance_ = -1.0f;
  gStep_ = kStep_ = 0.0f;
}

void RampedFilter::set(const FilterSpec& spec, float logCut, float resonance, bool now) {
  kind_ = spec.kind;
  if (kind_ == VoiceFilter::Off) return;
  logCut = std::clamp(logCut, 4.0f, 14.2877f);  // 16 Hz a 20 kHz
  resonance = std::clamp(resonance, 0.0f, 1.0f);
  if (logCut != logCut_) gTo_ = std::tan(kPiF * std::exp2(logCut) / kSampleRateF);
  if (resonance != resonance_) {
    if (kind_ == VoiceFilter::Ladder)
      kTo_ = 5.0f * resonance;  // acima de 4 (0,8 no parâmetro) ele canta sozinho
    else
      kTo_ = 1.41421356f * std::pow(50.0f, -resonance);  // de Butterworth até um pico de 31 dB
  }
  logCut_ = logCut;
  resonance_ = resonance;
  if (kind_ == VoiceFilter::Ladder && drive_ != spec.drive) {
    drive_ = spec.drive;
    makeup_ = Shaper::makeup(DriveKind::Tanh, gainToDb(drive_));
  }
  if (now) {
    g_ = gTo_;
    k_ = kTo_;
  }
  gStep_ = (gTo_ - g_) * kTickInverse;
  kStep_ = (kTo_ - k_) * kTickInverse;
}

void RampedFilter::process(float* l, float* r, int n) {
  if (kind_ == VoiceFilter::Off) return;
  // A divisão por amostra é o preço de um corte que varre sem degraus, e o vetor faz quatro de cada vez.
  if (kind_ == VoiceFilter::Ladder) {
    for (int i = 0; i < kVoiceTick; ++i) {
      const float g = g_ + gStep_ * static_cast<float>(i + 1), k = k_ + kStep_ * static_cast<float>(i + 1);
      const float inverse = 1.0f / (1.0f + g), step = g * inverse;
      const float loop = k * step * step * step * step;
      const auto at = static_cast<size_t>(i);
      a1_[at] = step;
      a2_[at] = inverse;
      a3_[at] = loop;
      damp_[at] = k;
      b1_[at] = 1.0f / (1.0f + loop);
    }
    if (r != nullptr)
      ladder(BothSides{l, r}, n);
    else
      ladder(OneSide{l}, n);
  } else {
    const bool twice = kind_ == VoiceFilter::LowPass24;
    // Duas passagens com estas ressonâncias formam um Butterworth de 24 dB por oitava; só a segunda ganha pico.
    const float scale = twice ? 1.0f / (1.3066f * 1.41421356f) : 1.0f;
    for (int i = 0; i < kVoiceTick; ++i) {
      const float g = g_ + gStep_ * static_cast<float>(i + 1), k = (k_ + kStep_ * static_cast<float>(i + 1)) * scale;
      const auto at = static_cast<size_t>(i);
      a1_[at] = 1.0f / (1.0f + g * (g + k));
      a2_[at] = g * a1_[at];
      a3_[at] = g * a2_[at];
      damp_[at] = k;
    }
    if (twice) {
      for (int i = 0; i < kVoiceTick; ++i) {
        const float g = g_ + gStep_ * static_cast<float>(i + 1);
        const auto at = static_cast<size_t>(i);
        b1_[at] = 1.0f / (1.0f + g * (g + 1.0f / 0.5412f));
        b2_[at] = g * b1_[at];
        b3_[at] = g * b2_[at];
      }
    }
    if (r != nullptr)
      states(BothSides{l, r}, n);
    else
      states(OneSide{l}, n);
  }
  g_ += gStep_ * static_cast<float>(n);
  k_ += kStep_ * static_cast<float>(n);
}

template <class Sides>
void RampedFilter::states(Sides x, int n) {
  using V = typename Sides::Value;
  std::array<V, 4> m;
  for (size_t j = 0; j < m.size(); ++j) m[j] = Sides::open(memory_[j]);
  // Uma passada devolve o grave e, em `band`, o meio.
  auto pass = [](V in, float a1, float a2, float a3, V& ic1, V& ic2, V& band) {
    const V v3 = in - ic2;
    band = a1 * ic1 + a2 * v3;
    const V low = ic2 + a2 * ic1 + a3 * v3;
    ic1 = 2.0f * band - ic1;
    ic2 = 2.0f * low - ic2;
    return low;
  };
  auto run = [&](auto&& pick) {
    for (int i = 0; i < n; ++i) {
      const auto at = static_cast<size_t>(i);
      const V in = x.get(i);
      V band;
      const V low = pass(in, a1_[at], a2_[at], a3_[at], m[0], m[1], band);
      x.put(i, pick(in, low, band, damp_[at]));
    }
  };
  switch (kind_) {
    case VoiceFilter::LowPass24:
      for (int i = 0; i < n; ++i) {
        const auto at = static_cast<size_t>(i);
        V band;
        const V once = pass(x.get(i), b1_[at], b2_[at], b3_[at], m[2], m[3], band);
        x.put(i, pass(once, a1_[at], a2_[at], a3_[at], m[0], m[1], band));
      }
      break;
    case VoiceFilter::LowPass:
      run([](V, V low, V, float) { return low; });
      break;
    case VoiceFilter::HighPass:
      run([](V in, V low, V band, float k) { return in - k * band - low; });
      break;
    case VoiceFilter::BandPass:
      run([](V, V, V band, float k) { return k * band; });
      break;
    case VoiceFilter::Notch:
      run([](V in, V, V band, float k) { return in - k * band; });
      break;
    default:
      break;
  }
  for (size_t j = 0; j < m.size(); ++j) memory_[j] = Sides::close(m[j]);
}

// Quatro passa-baixas de um polo em fila, com a saída voltando para a entrada através de uma saturação. É ela que
// segura a oscilação e dá o som do baixo ácido. A volta é resolvida na mesma amostra, para o canto sair afinado.
template <class Sides>
void RampedFilter::ladder(Sides x, int n) {
  using V = typename Sides::Value;
  V a = Sides::open(memory_[0]), b = Sides::open(memory_[1]), c = Sides::open(memory_[2]), d = Sides::open(memory_[3]);
  for (int i = 0; i < n; ++i) {
    const auto at = static_cast<size_t>(i);
    const float G = a1_[at], inverse = a2_[at], loop = a3_[at], k = damp_[at];
    // O grave que a ressonância rouba volta em parte pela entrada.
    const V in = x.get(i) * drive_ * (1.0f + 0.5f * k);
    const V held = (((a * G + b) * G + c) * G + d) * inverse;
    const V rest = in - k * held;
    V u = rest * b1_[at];
    V sat = softClip(u);
    u -= (u + loop * sat - rest) / (1.0f + loop * (1.0f - sat * sat));
    sat = softClip(u);
    auto pole = [G](V v, V& s) {
      const V step = (v - s) * G;
      const V y = step + s;
      s = y + step;
      return y;
    };
    x.put(i, pole(pole(pole(pole(sat, a), b), c), d) * makeup_);
  }
  memory_ = {Sides::close(a), Sides::close(b), Sides::close(c), Sides::close(d)};
}

// ---- vogais ----

namespace {
struct Mouth {
  F4 logHz, width, gain;
};
const std::array<Mouth, 5>& mouths() {
  static const std::array<Mouth, 5> all = [] {
    // Formantes de tenor da tabela do manual do Csound: frequência, largura e nível.
    constexpr float hz[5][4] = {
        {350, 600, 2700, 2900}, {400, 800, 2600, 2800}, {650, 1080, 2650, 2900}, {400, 1700, 2600, 3200}, {290, 1870, 2800, 3250}};
    constexpr float width[5][4] = {{40, 60, 100, 120}, {70, 80, 100, 130}, {80, 90, 120, 130}, {70, 80, 100, 120}, {40, 90, 100, 120}};
    constexpr float level[5][4] = {{0, -20, -17, -14}, {0, -10, -12, -12}, {0, -6, -7, -8}, {0, -14, -12, -14}, {0, -15, -18, -20}};
    std::array<Mouth, 5> m{};
    for (size_t v = 0; v < 5; ++v) {
      for (int k = 0; k < 4; ++k) {
        m[v].logHz[k] = std::log2(hz[v][k]);
        m[v].width[k] = width[v][k];
        m[v].gain[k] = 2.2f * dbToGain(level[v][k]);
      }
    }
    return m;
  }();
  return all;
}
}  // namespace

void VowelFilter::reset() {
  ic1_ = {};
  ic2_ = {};
  vowel_ = -1.0f;
  step_ = {};
}

void VowelFilter::set(const Patch& p, float vowel, bool now) {
  vowel = std::clamp(vowel, 0.0f, 4.0f);
  if (vowel == vowel_ && !now) {
    step_ = {};
    return;
  }
  vowel_ = vowel;
  const int i = std::min(static_cast<int>(vowel), 3);
  const F4 t = vowel - static_cast<float>(i);
  const auto& a = mouths()[static_cast<size_t>(i)];
  const auto& b = mouths()[static_cast<size_t>(i + 1)];
  const F4 logHz = a.logHz + (b.logHz - a.logHz) * t, width = a.width + (b.width - a.width) * t;
  Coefs to;
  to.gain = a.gain + (b.gain - a.gain) * t;
  for (int k = 0; k < 4; ++k) {
    const float hz = std::exp2(logHz[k]);
    const float g = std::tan(kPiF * std::min(hz * p.vowelShift, 20000.0f) / kSampleRateF);
    const float damp = std::min(width[k] / (hz * p.vowelSharp), 2.0f);
    to.a1[k] = 1.0f / (1.0f + g * (g + damp));
    to.a2[k] = g * to.a1[k];
    to.a3[k] = g * to.a2[k];
    to.gain[k] *= damp;  // cada formante chega ao seu nível qualquer que seja a largura
  }
  if (now) now_ = to;
  const F4 share = kTickInverse;
  step_ = {(to.a1 - now_.a1) * share, (to.a2 - now_.a2) * share, (to.a3 - now_.a3) * share, (to.gain - now_.gain) * share};
}

void VowelFilter::process(float* l, float* r, int n, float mix) {
  float* sides[2] = {l, r};
  const Coefs start = now_;
  for (size_t s = 0; s < 2; ++s) {
    float* x = sides[s];
    if (x == nullptr) continue;
    Coefs c = start;
    F4 ic1 = ic1_[s], ic2 = ic2_[s];
    for (int i = 0; i < n; ++i) {
      c.a1 += step_.a1;
      c.a2 += step_.a2;
      c.a3 += step_.a3;
      c.gain += step_.gain;
      const F4 v3 = x[i] - ic2;
      const F4 band = c.a1 * ic1 + c.a2 * v3;
      const F4 low = ic2 + c.a2 * ic1 + c.a3 * v3;
      ic1 = 2.0f * band - ic1;
      ic2 = 2.0f * low - ic2;
      x[i] += (sum4(band * c.gain) - x[i]) * mix;
    }
    ic1_[s] = ic1;
    ic2_[s] = ic2;
  }
  const F4 steps = static_cast<float>(n);
  now_ = {start.a1 + step_.a1 * steps, start.a2 + step_.a2 * steps, start.a3 + step_.a3 * steps, start.gain + step_.gain * steps};
}

// ---- distorção ----

void Shaper::reset() {
  side_ = {};
  db_ = -1.0f;
}

float Shaper::makeup(DriveKind kind, float db) {
  constexpr int kSteps = 97;  // um valor por dB, de 0 a 96
  static const auto table = [] {
    std::array<std::array<float, kSteps>, 4> t{};
    for (int kind = 0; kind < 4; ++kind) {
      for (int d = 0; d < kSteps; ++d) {
        const double gain = std::pow(10.0, d / 20.0);
        double energy = 0.0;
        constexpr int points = 512;
        for (int i = 0; i < points; ++i) {
          const double x = gain * std::sin(kPi * (i + 0.5) / points);
          double y = x;
          if (kind == static_cast<int>(DriveKind::Tanh))
            y = std::tanh(x);
          else if (kind == static_cast<int>(DriveKind::Fold))
            y = std::sin(x);
          else if (kind == static_cast<int>(DriveKind::Clip))
            y = std::min(x, 1.0);
          energy += y * y / points;
        }
        t[static_cast<size_t>(kind)][static_cast<size_t>(d)] = static_cast<float>(std::sqrt(0.5 / energy));
      }
    }
    return t;
  }();
  const float at = std::clamp(db, 0.0f, 95.9f);
  const auto i = static_cast<size_t>(at);
  const auto& row = table[static_cast<size_t>(kind)];
  return row[i] + (row[i + 1] - row[i]) * (at - static_cast<float>(i));
}

void Shaper::set(DriveKind kind, float db, bool now) {
  kind_ = kind;
  if (kind == DriveKind::Off) return;
  if (db == db_ && !now) {
    gainStep_ = levelStep_ = 0.0f;
    return;
  }
  db_ = db;
  const float gain = dbToGain(db), level = makeup(kind, db);
  if (now) {
    gain_ = gain;
    level_ = level;
  }
  gainStep_ = (gain - gain_) * kTickInverse;
  levelStep_ = (level - level_) * kTickInverse;
}

void Shaper::HalfBand::run(float& even, float& odd) {
  constexpr std::array<float, kStages> c = {0.0472898531f, 0.172780611f, 0.338517958f, 0.506977679f,
                                            0.655273069f,  0.776489919f, 0.874512613f, 0.958945718f};
  float a = even, b = odd;
  for (size_t k = 0; k < kStages; k += 2) {
    const float ya = (a - z[k + 2]) * c[k] + z[k];
    const float yb = (b - z[k + 3]) * c[k + 1] + z[k + 1];
    z[k] = a;
    z[k + 1] = b;
    a = ya;
    b = yb;
  }
  z[kStages] = a;
  z[kStages + 1] = b;
  even = a;
  odd = b;
}

float Shaper::shape(float x, Side& s) const {
  switch (kind_) {
    case DriveKind::Tanh:
      return softClip(x);
    case DriveKind::Fold:
      return std::sin(x);
    case DriveKind::Clip: {
      // O corte seco tem quinas. Usar a média da curva entre duas amostras, e não o valor na amostra, tira o chiado delas.
      const double now = x, before = s.before;
      s.before = now;
      auto area = [](double v) { return std::abs(v) < 1.0 ? 0.5 * v * v : std::abs(v) - 0.5; };
      if (std::abs(now - before) < 1.0e-5) return static_cast<float>(std::clamp(0.5 * (now + before), -1.0, 1.0));
      return static_cast<float>((area(now) - area(before)) / (now - before));
    }
    default:
      return x;
  }
}

void Shaper::process(float* l, float* r, int n) {
  if (kind_ == DriveKind::Off) return;
  float* sides[2] = {l, r};
  for (size_t k = 0; k < 2; ++k) {
    float* x = sides[k];
    if (x == nullptr) continue;
    Side& s = side_[k];
    for (int i = 0; i < n; ++i) {
      const float gain = gain_ + gainStep_ * static_cast<float>(i + 1), level = level_ + levelStep_ * static_cast<float>(i + 1);
      float a = x[i] * gain, b = a;
      s.up.run(a, b);
      a = shape(a, s);
      b = shape(b, s);
      s.down.run(b, a);
      x[i] = 0.5f * (a + b) * level;
    }
  }
  gain_ += gainStep_ * static_cast<float>(n);
  level_ += levelStep_ * static_cast<float>(n);
}

void prepareVoiceTables() {
  Sinc::shared();
  Shaper::makeup(DriveKind::Tanh, 0.0f);
  mouths();
}

}  // namespace ressoa
