#include "saturator.h"

namespace ressoa {

// Filtro elíptico de meia banda em passa-tudos (receita de Valenzuela e Constantinides): passa até 0,46 da taxa
// original e tira 100 dB da imagem com oito coeficientes.
const Saturator::Coefs& Saturator::coefs() {
  static const Coefs table = [] {
    constexpr int count = 2 * kStages, order = count * 2 + 1;
    constexpr double transition = 0.04;
    double k = std::tan((1.0 - transition * 2.0) * kPi / 4.0);
    k *= k;
    const double root = std::pow(1.0 - k * k, 0.25);
    const double e = 0.5 * (1.0 - root) / (1.0 + root), e4 = e * e * e * e;
    const double q = e * (1.0 + e4 * (2.0 + e4 * (15.0 + 150.0 * e4)));
    Coefs c{};
    for (int i = 0; i < count; ++i) {
      double num = 0.0, den = 0.5;
      for (int j = 0; j < 12; ++j) {
        const double sign = j % 2 == 0 ? 1.0 : -1.0;
        num += sign * std::pow(q, j * (j + 1)) * std::sin((2 * j + 1) * (i + 1) * kPi / order);
        if (j > 0) den += sign * std::pow(q, j * j) * std::cos(2 * j * (i + 1) * kPi / order);
      }
      const double w = num * std::pow(q, 0.25) / den, ww = w * w;
      const double x = std::sqrt((1.0 - ww * k) * (1.0 - ww / k)) / (1.0 + ww);
      c[static_cast<size_t>(i)] = static_cast<float>((1.0 - x) / (1.0 + x));
    }
    return c;
  }();
  return table;
}

}  // namespace ressoa
