#include "sinc.h"

#include <cmath>

#include "common.h"

namespace ressoa {

namespace {
double bessel0(double x) {
  double sum = 1.0, term = 1.0;
  for (int k = 1; k < 50; ++k) {
    term *= (x / (2.0 * k)) * (x / (2.0 * k));
    sum += term;
  }
  return sum;
}
}  // namespace

const Sinc& Sinc::shared() {
  static const Sinc sinc;
  return sinc;
}

Sinc::Sinc() {
  constexpr double beta = 8.6;
  for (int n = 0; n < kTables; ++n) {
    const double cut = std::exp2(-n / 4.0);  // 1 = metade da taxa
    auto& t = tables_[static_cast<size_t>(n)];
    t.resize(static_cast<size_t>((kPhases + 1) * kTaps));
    for (int p = 0; p <= kPhases; ++p) {
      double sum = 0.0;
      std::array<double, kTaps> h{};
      for (int k = 0; k < kTaps; ++k) {
        const double x = k - kBefore - static_cast<double>(p) / kPhases;
        const double r = x / (kTaps / 2);
        const double window = std::abs(r) >= 1.0 ? 0.0 : bessel0(beta * std::sqrt(1.0 - r * r)) / bessel0(beta);
        h[static_cast<size_t>(k)] = (std::abs(x) < 1.0e-12 ? 1.0 : std::sin(kPi * cut * x) / (kPi * cut * x)) * window;
        sum += h[static_cast<size_t>(k)];
      }
      for (int k = 0; k < kTaps; ++k) t[static_cast<size_t>(p * kTaps + k)] = static_cast<float>(h[static_cast<size_t>(k)] / sum);
    }
  }
}

const float* Sinc::table(float speed) const {
  const int n = speed <= 1.0f ? 0 : static_cast<int>(std::ceil(4.0f * std::log2(speed) - 0.01f));
  return tables_[static_cast<size_t>(std::clamp(n, 0, kTables - 1))].data();
}

}  // namespace ressoa
