#include "limiter.h"

namespace ressoa {

namespace {
double besselI0(double x) {
  double sum = 1.0, term = 1.0;
  for (int k = 1; k < 30; ++k) {
    term *= (x / (2.0 * k)) * (x / (2.0 * k));
    sum += term;
  }
  return sum;
}
}  // namespace

Limiter::Limiter() {
  // Seno cardinal com janela de Kaiser: reconstrói o sinal a 1/4, 1/2 e 3/4 do caminho entre duas amostras.
  for (int p = 1; p < kPhases; ++p) {
    double sum = 0.0;
    std::array<double, kTaps> h{};
    for (int k = 0; k < kTaps; ++k) {
      const double x = (k - (kTaps / 2 - 1)) - static_cast<double>(p) / kPhases;
      const double r = x / (kTaps / 2.0);
      const double w = std::abs(r) < 1.0 ? besselI0(6.0 * std::sqrt(1.0 - r * r)) / besselI0(6.0) : 0.0;
      h[static_cast<size_t>(k)] = (std::abs(x) < 1e-12 ? 1.0 : std::sin(kPi * x) / (kPi * x)) * w;
      sum += h[static_cast<size_t>(k)];
    }
    for (int k = 0; k < kTaps; ++k) {
      fir_[static_cast<size_t>(p - 1)][static_cast<size_t>(k)] = static_cast<float>(h[static_cast<size_t>(k)] / sum);
    }
  }
  release_ = onePoleCoef(0.120f);
}

void Limiter::reset() {
  dl_.fill(0.0f);
  dr_.fill(0.0f);
  al_.fill(0.0f);
  ar_.fill(0.0f);
  box1_.fill(0);
  box2_.fill(0);
  sum1_ = sum2_ = 0;
  qHead_ = qTail_ = 0;
  at_ = 0;
  boxAt_ = 0;
  env_ = 1.0f;
}

inline float Limiter::truePeak(const float* ring) const {
  // A amostra central é a de kTaps/2 posições atrás da mais nova.
  constexpr uint32_t mask = kDelay - 1;
  float peak = std::abs(ring[(at_ - kTaps / 2) & mask]);
  // Longe do teto não há o que medir entre as amostras: o pico escondido passa no máximo uns 6 dB do visível.
  float near = 0.0f;
  for (uint32_t k = 0; k < kTaps; ++k) near = std::max(near, std::abs(ring[(at_ - k) & mask]));
  if (near * 2.2f < ceiling_) return near;
  for (const auto& h : fir_) {
    float s = 0.0f;
    for (uint32_t k = 0; k < kTaps; ++k) s += h[k] * ring[(at_ - (kTaps - 1) + k) & mask];
    peak = std::max(peak, std::abs(s));
  }
  return peak;
}

float Limiter::process(float* left, float* right, int n, float* alongLeft, float* alongRight) {
  constexpr uint32_t mask = kDelay - 1;
  float lowest = 1.0f;
  for (int i = 0; i < n; ++i) {
    // Um valor inválido aqui viraria um estouro no alto-falante. Vira silêncio.
    const float l = std::isfinite(left[i]) ? left[i] : 0.0f;
    const float r = std::isfinite(right[i]) ? right[i] : 0.0f;
    dl_[at_ & mask] = l;
    dr_[at_ & mask] = r;
    // Sem o segundo par, o atraso dele guarda o primeiro: quando ele entrar, não começa com sobras.
    al_[at_ & mask] = alongLeft != nullptr ? alongLeft[i] : l;
    ar_[at_ & mask] = alongRight != nullptr ? alongRight[i] : r;

    const float peak = std::max(truePeak(dl_.data()), truePeak(dr_.data()));
    const float want = peak > ceiling_ ? ceiling_ / peak : 1.0f;

    while (qTail_ != qHead_ && qv_[(qTail_ - 1) & mask] >= want) --qTail_;
    qv_[qTail_ & mask] = want;
    qi_[qTail_ & mask] = at_;
    ++qTail_;
    while (at_ - qi_[qHead_ & mask] >= static_cast<uint32_t>(kHold)) ++qHead_;
    const float held = qv_[qHead_ & mask];

    if (held < env_) env_ = held;
    else {
      env_ += (held - env_) * release_;
      if (held - env_ < 1.0e-6f) env_ = held;
    }
    // Soma o quanto falta para 1, em inteiros: sem redução, o ganho é exatamente 1 e o som sai intocado.
    const auto cut = static_cast<int64_t>(std::ceil((1.0 - static_cast<double>(env_)) * kFixed));
    auto& b1 = box1_[static_cast<size_t>(boxAt_)];
    sum1_ += cut - b1;
    b1 = cut;
    const int64_t mean1 = sum1_ / kBox;
    auto& b2 = box2_[static_cast<size_t>(boxAt_)];
    sum2_ += mean1 - b2;
    b2 = mean1;
    if (++boxAt_ == kBox) boxAt_ = 0;
    const float gain = static_cast<float>(1.0 - static_cast<double>(sum2_ / kBox) / kFixed);

    lowest = std::min(lowest, gain);
    left[i] = std::clamp(dl_[(at_ - kLatency) & mask] * gain, -1.0f, 1.0f);
    right[i] = std::clamp(dr_[(at_ - kLatency) & mask] * gain, -1.0f, 1.0f);
    if (alongLeft != nullptr) alongLeft[i] = std::clamp(al_[(at_ - kLatency) & mask] * gain, -1.0f, 1.0f);
    if (alongRight != nullptr) alongRight[i] = std::clamp(ar_[(at_ - kLatency) & mask] * gain, -1.0f, 1.0f);
    ++at_;
  }
  return lowest;
}

}  // namespace ressoa
