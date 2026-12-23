#include "fx_chorus.h"

namespace ressoa {

namespace {
constexpr std::array<float, Chorus::kVoices> kBaseMs{9.7f, 13.1f, 17.9f, 10.9f, 14.6f, 19.3f};
// Velocidades um pouco diferentes: as vozes nunca voltam a se alinhar, e o balanço não soa como um ciclo.
constexpr std::array<double, Chorus::kVoices> kRateRatio{1.0, 0.87, 1.13, 0.94, 1.07, 0.81};
constexpr double kMaxBend = 0.0146;  // 25 centésimos de semitom
constexpr double kMaxSwing = 0.004 * kSampleRate;

double besselI0(double x) {
  double sum = 1.0, term = 1.0;
  for (int k = 1; k < 40; ++k) {
    term *= (x / (2.0 * k)) * (x / (2.0 * k));
    sum += term;
  }
  return sum;
}

// A mesma desafinação máxima em qualquer velocidade: rápido e fundo ao mesmo tempo soaria bêbado.
float swingFor(double hz) { return static_cast<float>(std::min(kMaxSwing, kMaxBend * kSampleRate / (kTwoPi * std::max(hz, 0.01)))); }
}  // namespace

Chorus::Chorus() : sinc_(static_cast<size_t>((kPhases + 1) * kTaps)), rate_(perTick(0.1f, 0.6)), depth_(0.08f, 0.5) {
  for (auto& r : ring_) r.assign(2 * kSize, 0.0f);
  constexpr double beta = 8.5;
  for (int p = 0; p <= kPhases; ++p) {
    float* h = &sinc_[static_cast<size_t>(p * kTaps)];
    double sum = 0.0;
    std::array<double, kTaps> v{};
    for (int k = 0; k < kTaps; ++k) {
      const double x = (k - (kTaps / 2 - 1)) - static_cast<double>(p) / kPhases;
      const double r = x / (kTaps / 2.0);
      const double w = std::abs(r) < 1.0 ? besselI0(beta * std::sqrt(1.0 - r * r)) / besselI0(beta) : 0.0;
      v[static_cast<size_t>(k)] = (std::abs(x) < 1.0e-12 ? 1.0 : std::sin(kPi * x) / (kPi * x)) * w;
      sum += v[static_cast<size_t>(k)];
    }
    for (int k = 0; k < kTaps; ++k) h[k] = static_cast<float>(v[static_cast<size_t>(k)] / sum);
  }
  for (auto& f : lowCut_) f.setLowPass(120.0f);
  clear();
}

void Chorus::setRate(float hz) noexcept RESSOA_RT { rate_.set(static_cast<double>(within(hz, 0.05f, 5.0f))); }
void Chorus::setDepth(float amount) noexcept RESSOA_RT { depth_.set(static_cast<double>(within(amount, 0.0f, 1.0f))); }

void Chorus::tick() {
  const double hz = rate_.next();
  swingStep_ = (swingFor(hz) - swing_) / static_cast<float>(kFxTick);
  for (size_t v = 0; v < kVoices; ++v) {
    const double turn = kTwoPi * hz * kRateRatio[v] / kSampleRate;
    turnSin_[v] = static_cast<float>(std::sin(turn));
    turnCos_[v] = static_cast<float>(std::cos(turn));
    // O arredondamento faria o raio crescer ou encolher aos poucos.
    const float fix = 1.5f - 0.5f * (sin_[v] * sin_[v] + cos_[v] * cos_[v]);
    sin_[v] *= fix;
    cos_[v] *= fix;
  }
}

inline float Chorus::read(const float* ring, float delay) const {
  const auto whole = static_cast<uint32_t>(delay);
  const float back = delay - static_cast<float>(whole);  // o quanto falta para trás da amostra inteira
  const float at = (1.0f - back) * kPhases;
  const int p = std::min(static_cast<int>(at), kPhases - 1);
  const float t = at - static_cast<float>(p);
  const float* x = ring + ((at_ - whole - 1 - (kTaps / 2 - 1)) & (kSize - 1));
  const float* a = &sinc_[static_cast<size_t>(p * kTaps)];
  const float* b = a + kTaps;
  std::array<float, 4> sum{};
  for (size_t k = 0; k < kTaps; k += 4) {
    for (size_t j = 0; j < 4; ++j) sum[j] += (a[k + j] + (b[k + j] - a[k + j]) * t) * x[k + j];
  }
  return sum[0] + sum[1] + sum[2] + sum[3];
}

void Chorus::process(const float* inL, const float* inR, float* outL, float* outR, int n) noexcept RESSOA_RT {
  if (!silent(inL, inR, n)) quiet_ = 0;
  else if (!tail()) return;
  else quiet_ = std::min(quiet_ + n, kHold);
  constexpr float gain = 0.57735f;  // três vozes sem relação de fase somam raiz de três
  onGrid(
      phase_, n, [&] { tick(); },
      [&](int start, int m) {
        for (int i = start; i < start + m; ++i) {
          swing_ += swingStep_;
          // O grave fica só no som direto: balançando, ele some e volta.
          const std::array<float, 2> x{lowCut_[0].high(clean(inL[i])), lowCut_[1].high(clean(inR[i]))};
          for (size_t s = 0; s < 2; ++s) ring_[s][at_ & (kSize - 1)] = ring_[s][(at_ & (kSize - 1)) + kSize] = x[s];
          const float depth = static_cast<float>(depth_.next()) * swing_;
          std::array<float, kVoices> delay;
          for (size_t v = 0; v < kVoices; ++v) {
            const float s = sin_[v] * turnCos_[v] + cos_[v] * turnSin_[v];
            cos_[v] = cos_[v] * turnCos_[v] - sin_[v] * turnSin_[v];
            sin_[v] = s;
            delay[v] = kBaseMs[v] * 48.0f + depth * s;
          }
          outL[i] += gain * (read(ring_[0].data(), delay[0]) + read(ring_[0].data(), delay[1]) + read(ring_[0].data(), delay[2]));
          outR[i] += gain * (read(ring_[1].data(), delay[3]) + read(ring_[1].data(), delay[4]) + read(ring_[1].data(), delay[5]));
          ++at_;
        }
      });
}

void Chorus::clear() noexcept RESSOA_RT {
  for (auto& r : ring_) std::fill(r.begin(), r.end(), 0.0f);
  for (auto& f : lowCut_) f.reset();
  for (size_t v = 0; v < kVoices; ++v) {
    const double angle = kTwoPi * (static_cast<double>(v % 3) / 3.0 + (v < 3 ? 0.0 : 1.0 / 6.0));
    sin_[v] = static_cast<float>(std::sin(angle));
    cos_[v] = static_cast<float>(std::cos(angle));
  }
  rate_.jump(rate_.target());
  depth_.jump(depth_.target());
  swing_ = swingFor(rate_.value());
  phase_ = 0;
  quiet_ = kHold;
}

}  // namespace ressoa
