#include "fx_bass.h"

#include "fx_common.h"

namespace ressoa {

namespace {
// Butterworth de 4ª ordem em duas seções.
constexpr float kQ1 = 0.5412f, kQ2 = 1.3066f;

constexpr double kDefaultSource = 90.0;  // de onde tirar os harmônicos quando não há corte
constexpr std::array<float, 4> kWeight{0.90f, 0.70f, 0.45f, 0.28f};  // 2º ao 5º harmônico

// Dois caminhos de filtros passa-tudo cuja diferença de fase é 90° (erro de 0,03°) de 14 a 260 Hz. Frequências achadas
// por otimização minimax.
constexpr std::array<std::array<double, 4>, 2> kPoles{
    {{3.8175244, 25.14968223, 80.20357498, 289.04487627}, {12.59291288, 45.38834654, 144.74297244, 952.35443239}}};

// Corte de Linkwitz-Riley de 8ª ordem. Em 200 Hz ele já tirou 40 dB da diferença entre os lados em 110 Hz.
constexpr float kMonoCross = 200.0f;
}  // namespace

BassEnhancer::BassEnhancer()
    : amount_(0.04f, 0.0),
      limit_(perTick(0.05f, std::log2(kDefaultSource))),
      cutMix_(0.05f, 0.0),
      attack_(onePoleCoef(0.003f)),
      release_(onePoleCoef(0.150f)) {
  for (size_t p = 0; p < 2; ++p) {
    for (size_t i = 0; i < kStages; ++i) {
      const double t = std::tan(kPi * kPoles[p][i] / kSampleRate);
      quadrature_[p][i].c = (t - 1.0) / (t + 1.0);
    }
  }
  rumble_.set(16.0f, 0.7071f);
  block_.set(35.0f, 0.7071f);
  tune();
}

void BassEnhancer::setLimitHz(float hz) noexcept RESSOA_RT {
  const bool cut = hz > 0.0f;
  cutMix_.set(cut ? 1.0 : 0.0);
  // Ao desligar o corte, a frequência só volta ao padrão depois que ele sumir (em tick), senão ela passearia no caminho.
  if (cut) limit_.set(std::log2(static_cast<double>(within(hz, 30.0f, 200.0f))));
}

void BassEnhancer::setAmount(float amount) noexcept RESSOA_RT { amount_.set(static_cast<double>(within(amount, 0.0f, 1.0f))); }

void BassEnhancer::tune() {
  const auto hz = static_cast<float>(std::exp2(limit_.value()));
  sourceA_.set(hz, kQ1);
  sourceB_.set(hz, kQ2);
  cutA_ = sourceA_;
  cutB_ = sourceB_;
}

void BassEnhancer::tick() {
  if (cutMix_.settled() && cutMix_.value() == 0.0) limit_.set(std::log2(kDefaultSource));
  if (limit_.settled()) return;
  limit_.next();
  tune();
}

inline float BassEnhancer::harmonics(float x) {
  float low, band, high;
  sourceRumble_.tick(rumble_, x, low, band, high);
  const float bass = source2_.tick(sourceB_, FilterType::LowPass, source1_.tick(sourceA_, FilterType::LowPass, high));
  double a = static_cast<double>(bass), b = a;
  for (auto& s : quadrature_[0]) a = s.tick(a);
  for (auto& s : quadrature_[1]) b = s.tick(b);
  // a e b formam um ponto que gira na velocidade da nota. Elevar esse ponto ao quadrado, ao cubo... multiplica a
  // velocidade por 2, 3...: nascem só os harmônicos pedidos. Em um acorde aparecem somas de frequências, nunca
  // diferenças, que são o ronco desafinado da distorção comum. Também não nasce componente contínua.
  auto re = static_cast<float>(a), im = static_cast<float>(b);
  const float size = std::sqrt(re * re + im * im);
  envelope_ += (size - envelope_) * (size > envelope_ ? attack_ : release_);
  // Dividir pelo volume e devolvê-lo depois mantém o mesmo timbre no som baixo e no alto.
  const float scale = std::max(size, envelope_) + 1.0e-9f;
  re /= scale;
  im /= scale;
  float pr = re, pi = im, sum = 0.0f;
  for (const float w : kWeight) {
    const float next = pr * re - pi * im;
    pi = pr * im + pi * re;
    pr = next;
    sum += w * pr;
  }
  blockState_.tick(block_, sum * scale, low, band, high);
  return high;
}

void BassEnhancer::process(Bus bus, int n) noexcept RESSOA_RT {
  const auto off = [](const Smoothed& s) { return s.settled() && s.value() == 0.0; };
  if (off(amount_) && off(cutMix_)) return;
  onGrid(
      phase_, n, [&] { tick(); },
      [&](int start, int m) {
        const bool making = !off(amount_), cutting = !off(cutMix_);
        for (int i = start; i < start + m; ++i) {
          float l = clean(bus.l[i]), r = clean(bus.r[i]);
          if (making) {
            const float h = harmonics(0.5f * (l + r)) * static_cast<float>(amount_.next());
            l += h;
            r += h;
          }
          if (cutting) {
            const auto mix = static_cast<float>(cutMix_.next());
            l += (cut_[0][1].tick(cutB_, FilterType::HighPass, cut_[0][0].tick(cutA_, FilterType::HighPass, l)) - l) * mix;
            r += (cut_[1][1].tick(cutB_, FilterType::HighPass, cut_[1][0].tick(cutA_, FilterType::HighPass, r)) - r) * mix;
          }
          bus.l[i] = l;
          bus.r[i] = r;
        }
        if (off(amount_)) resetSource();
        if (off(cutMix_)) cut_ = {};
      });
}

void BassEnhancer::resetSource() {
  for (auto* s : {&sourceRumble_, &source1_, &source2_, &blockState_}) s->reset();
  for (auto& path : quadrature_) {
    for (auto& s : path) s.z = 0.0;
  }
  envelope_ = 0.0f;
}

void BassEnhancer::clear() noexcept RESSOA_RT {
  amount_.jump(amount_.target());
  cutMix_.jump(cutMix_.target());
  limit_.jump(cutMix_.value() == 0.0 ? std::log2(kDefaultSource) : limit_.target());
  tune();
  resetSource();
  cut_ = {};
  phase_ = 0;
}

MonoBass::MonoBass() : mix_(0.05f, 0.0) {
  a_.set(kMonoCross, kQ1);
  b_.set(kMonoCross, kQ2);
}

void MonoBass::setEnabled(bool on) noexcept RESSOA_RT { mix_.set(on ? 1.0 : 0.0); }

void MonoBass::process(Bus bus, int n) noexcept RESSOA_RT {
  if (mix_.settled() && mix_.value() == 0.0) return;
  for (int i = 0; i < n; ++i) {
    const float l = clean(bus.l[i]), r = clean(bus.r[i]);
    const float mid = 0.5f * (l + r), side = 0.5f * (l - r);
    // A soma das duas metades de um Linkwitz-Riley é um passa-tudo. Calcular esse passa-tudo direto no centro dá o
    // mesmo som que separar e somar, com metade das contas, e os dois lados chegam com a mesma fase.
    float low, band, high;
    mid_[0].tick(a_, mid, low, band, high);
    const float half = low - a_.k * band + high;
    mid_[1].tick(b_, half, low, band, high);
    const float m = low - b_.k * band + high;
    float s = side_[0].tick(a_, FilterType::HighPass, side);
    s = side_[1].tick(b_, FilterType::HighPass, s);
    s = side_[2].tick(a_, FilterType::HighPass, s);
    s = side_[3].tick(b_, FilterType::HighPass, s);
    const auto mix = static_cast<float>(mix_.next());
    bus.l[i] = l + (m + s - l) * mix;
    bus.r[i] = r + (m - s - r) * mix;
  }
  if (mix_.settled() && mix_.value() == 0.0) resetFilters();
}

void MonoBass::resetFilters() {
  for (auto& f : mid_) f.reset();
  for (auto& f : side_) f.reset();
}

void MonoBass::clear() noexcept RESSOA_RT {
  mix_.jump(mix_.target());
  resetFilters();
}

}  // namespace ressoa
