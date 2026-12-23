#include "medidas.h"

#include <algorithm>
#include <cmath>
#include <complex>

#include "../core/common.h"
#include "../core/fft.h"

namespace medidas {

using ressoa::kPi;
using ressoa::kSampleRate;
using ressoa::kTwoPi;

double db(double v) { return 20.0 * std::log10(std::max(v, 1.0e-15)); }

static std::complex<double> projeta(const std::vector<float>& x, double hz, size_t de, size_t n) {
  std::complex<double> s = 0.0;
  double peso = 0.0;
  for (size_t i = 0; i < n; ++i) {
    const double w = 0.5 - 0.5 * std::cos(kTwoPi * (static_cast<double>(i) + 0.5) / static_cast<double>(n));
    s += w * static_cast<double>(x[de + i]) * std::polar(1.0, -kTwoPi * std::fmod(hz * static_cast<double>(de + i) / kSampleRate, 1.0));
    peso += w;
  }
  return 2.0 * s / peso;
}

double amplitudeEm(const std::vector<float>& x, double hz, size_t de, size_t ate) { return std::abs(projeta(x, hz, de, ate - de)); }

Seno ajusta(const std::vector<float>& x, double palpite, size_t de, size_t ate) {
  Seno out;
  out.hz = palpite;
  const size_t n = ate - de;
  // A fase medida no começo e no fim diz quanto a frequência real se afasta do palpite.
  for (int passada = 0; passada < 6; ++passada) {
    const size_t meio = n / 2;
    const auto a = projeta(x, out.hz, de, meio);
    const auto b = projeta(x, out.hz, de + meio, meio);
    const double giro = std::arg(b * std::conj(a));
    out.hz += giro / kTwoPi * kSampleRate / static_cast<double>(meio);
  }
  // Mínimos quadrados em seno e cosseno, resolvendo o sistema 2x2.
  double cc = 0, ss = 0, cs = 0, xc = 0, xs = 0;
  for (size_t i = de; i < ate; ++i) {
    const double p = kTwoPi * std::fmod(out.hz * static_cast<double>(i) / kSampleRate, 1.0);
    const double c = std::cos(p), s = std::sin(p), v = x[i];
    cc += c * c;
    ss += s * s;
    cs += c * s;
    xc += v * c;
    xs += v * s;
  }
  const double det = cc * ss - cs * cs;
  const double a = (xc * ss - xs * cs) / det, b = (xs * cc - xc * cs) / det;
  double resto = 0.0;
  for (size_t i = de; i < ate; ++i) {
    const double p = kTwoPi * std::fmod(out.hz * static_cast<double>(i) / kSampleRate, 1.0);
    const double e = x[i] - (a * std::cos(p) + b * std::sin(p));
    resto += e * e;
  }
  out.amplitude = std::hypot(a, b);
  out.resto = std::sqrt(resto / static_cast<double>(n)) / (out.amplitude / std::sqrt(2.0));
  return out;
}

std::vector<double> espectro(const std::vector<float>& x, size_t de, size_t n) {
  static const double c[7] = {0.27105140069342, 0.43329793923448, 0.21812299954311, 0.06592544638803,
                              0.01081174209837, 0.00077658482522, 0.00001388721735};
  std::vector<std::complex<double>> y(n);
  double peso = 0.0;
  for (size_t i = 0; i < n; ++i) {
    double w = 0.0;
    for (int k = 0; k < 7; ++k) {
      w += (k % 2 == 0 ? 1.0 : -1.0) * c[k] * std::cos(kTwoPi * k * static_cast<double>(i) / static_cast<double>(n));
    }
    y[i] = static_cast<double>(x[de + i]) * w;
    peso += w;
  }
  ressoa::fft(y, false);
  std::vector<double> m(n / 2);
  for (size_t k = 0; k < n / 2; ++k) m[k] = 2.0 * std::abs(y[k]) / peso;
  return m;
}

double acimaDe(const std::vector<float>& x, double hz) {
  // Filtro FIR passa-alta comprido (rejeição acima de 140 dB), para o próprio 60 Hz não vazar para a medida.
  constexpr int taps = 1023;
  static std::vector<double> h;
  static double feito = 0.0;
  if (feito != hz) {
    h.assign(taps, 0.0);
    const double fc = hz / kSampleRate;
    auto i0 = [](double v) {
      double s = 1, t = 1;
      for (int k = 1; k < 60; ++k) { t *= (v / (2.0 * k)) * (v / (2.0 * k)); s += t; }
      return s;
    };
    for (int i = 0; i < taps; ++i) {
      const double t = i - (taps - 1) / 2.0;
      const double r = 2.0 * t / (taps - 1);
      const double w = i0(15.0 * std::sqrt(std::max(0.0, 1.0 - r * r))) / i0(15.0);
      const double low = t == 0.0 ? 2.0 * fc : std::sin(kTwoPi * fc * t) / (kPi * t);
      h[static_cast<size_t>(i)] = ((t == 0.0 ? 1.0 : 0.0) - low) * w;
    }
    feito = hz;
  }
  double pior = 0.0;
  constexpr size_t bloco = 512;
  for (size_t at = taps; at + bloco < x.size(); at += bloco) {
    double e = 0.0;
    for (size_t i = 0; i < bloco; ++i) {
      double s = 0.0;
      for (size_t k = 0; k < taps; ++k) s += h[k] * static_cast<double>(x[at + i - k]);
      e += s * s;
    }
    pior = std::max(pior, std::sqrt(e / bloco));
  }
  return db(pior * std::sqrt(2.0));
}

double picoVerdadeiro(const std::vector<float>& x) {
  constexpr int meia = 32, fases = 16;
  static std::vector<std::vector<double>> h;
  if (h.empty()) {
    for (int p = 0; p < fases; ++p) {
      std::vector<double> f(2 * meia);
      double soma = 0.0;
      for (int k = 0; k < 2 * meia; ++k) {
        const double t = (k - (meia - 1)) - static_cast<double>(p) / fases;
        const double w = 0.5 + 0.5 * std::cos(kPi * t / meia);
        f[static_cast<size_t>(k)] = (std::abs(t) < 1e-12 ? 1.0 : std::sin(kPi * t) / (kPi * t)) * w;
        soma += f[static_cast<size_t>(k)];
      }
      for (auto& v : f) v /= soma;
      h.push_back(f);
    }
  }
  double pico = 0.0;
  for (size_t i = 0; i + 2 * meia < x.size(); ++i) {
    double perto = 0.0;
    for (size_t k = 0; k < 2 * meia; k += 1) perto = std::max(perto, static_cast<double>(std::abs(x[i + k])));
    if (perto < pico * 0.4) continue;
    for (const auto& f : h) {
      double s = 0.0;
      for (size_t k = 0; k < 2 * meia; ++k) s += f[k] * static_cast<double>(x[i + k]);
      pico = std::max(pico, std::abs(s));
    }
  }
  return pico;
}

}  // namespace medidas
