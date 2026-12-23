#include "fx_equalizer.h"

#include "fx_common.h"

namespace ressoa {

namespace {

struct Biquad {
  double b0, b1, b2, a0, a1, a2;
};

// Pesos da resposta |H|² de um biquad na frequência hz.
struct Phi {
  double p0, p1, p2;
  explicit Phi(double hz) {
    const double s = std::sin(kPi * hz / kSampleRate);
    p1 = s * s;
    p0 = 1.0 - p1;
    p2 = 4.0 * p0 * p1;
  }
};

enum class Shape { LowCut, HighCut, Bell, LowShelf };

// |H|² do circuito analógico, com x = (f / f0)².
double analogPower(Shape shape, double x, double a, double q) {
  const double s = (1.0 - x) * (1.0 - x), d = x / (q * q);
  switch (shape) {
    case Shape::LowCut: return x * x / (s + d);
    case Shape::HighCut: return 1.0 / (s + d);
    case Shape::Bell: return (s + d * a * a) / (s + d / (a * a));
    case Shape::LowShelf: return a * a * ((a - x) * (a - x) + a * d) / ((1.0 - a * x) * (1.0 - a * x) + a * d);
  }
  return 1.0;
}

// Dá um biquad cuja resposta |H|² tem os pesos x0, x1 e x2 em Phi. Devolve falso quando nenhum biquad real a tem.
bool factor(double x0, double x1, double x2, double& c0, double& c1, double& c2) {
  if (!(x0 >= 0.0 && x1 >= 0.0)) return false;
  const double r0 = std::sqrt(x0), r1 = std::sqrt(x1), half = 0.5 * (r0 + r1), inside = half * half + x2;
  if (!(inside >= 0.0) || half <= 0.0) return false;
  c0 = 0.5 * (half + std::sqrt(inside));
  c1 = 0.5 * (r0 - r1);
  c2 = -x2 / (4.0 * c0);
  return true;
}

// Polos do circuito analógico, e zeros que casam a curva em 0 Hz, na metade da taxa e no centro (M. Vicanek, "Matched
// Second Order Digital Filters"). Muito preciso até uns 2 kHz.
Biquad fromAnalogPoles(Shape shape, double hz, double a, double q) {
  double pole = hz, poleQ = q;
  if (shape == Shape::Bell) poleQ = a * q;
  if (shape == Shape::LowShelf) pole = hz / std::sqrt(a);
  const double w = kTwoPi * pole / kSampleRate, r = 0.5 / poleQ;
  const double turn = r <= 1.0 ? std::cos(std::sqrt(1.0 - r * r) * w) : std::cosh(std::sqrt(r * r - 1.0) * w);
  const double a1 = -2.0 * std::exp(-r * w) * turn, a2 = std::exp(-2.0 * r * w);
  const double A0 = (1.0 + a1 + a2) * (1.0 + a1 + a2), A1 = (1.0 - a1 + a2) * (1.0 - a1 + a2), A2 = -4.0 * a2;
  const Phi p(hz);
  const double centre = analogPower(shape, 1.0, a, q) * (A0 * p.p0 + A1 * p.p1 + A2 * p.p2);
  if (shape == Shape::LowCut) {
    const double b = std::sqrt(centre) / (4.0 * p.p1);
    return {b, -2.0 * b, b, 1.0, a1, a2};
  }
  const double nyquist = 0.5 * kSampleRate / hz;
  const double B0 = A0 * analogPower(shape, 0.0, a, q), B1 = A1 * analogPower(shape, nyquist * nyquist, a, q);
  const double B2 = (centre - B0 * p.p0 - B1 * p.p1) / p.p2;
  const double half = 0.5 * (std::sqrt(B0) + std::sqrt(B1));
  const double b0 = 0.5 * (half + std::sqrt(std::max(0.0, half * half + B2)));
  return {b0, 0.5 * (std::sqrt(B0) - std::sqrt(B1)), -B2 / (4.0 * b0), 1.0, a1, a2};
}

// Nos agudos os polos analógicos não servem mais. Aqui polos e zeros saem juntos de um sistema linear que faz a curva
// coincidir em cinco pontos: 0 Hz, metade da taxa e três frequências escolhidas por busca, medindo o erro até 16 kHz.
bool fromFivePoints(Shape shape, double hz, double a, double q, Biquad& out) {
  std::array<double, 3> at{};
  if (shape == Shape::Bell) {
    at = {0.85 * hz, hz, std::min(hz + 1500.0, 22000.0)};
  } else if (shape == Shape::LowShelf) {
    const double first = std::min(0.6 * hz, 8000.0), last = std::max(std::min(1.5 * hz, 16000.0), 1.8 * first);
    at = {first, std::sqrt(first * last), last};
  } else {
    const double first = std::min(0.7 * hz, 10000.0);
    at = {first, std::pow(first, 0.4) * std::pow(15000.0, 0.6), 15000.0};
  }
  const auto wanted = [&](double f) { return analogPower(shape, (f / hz) * (f / hz), a, q); };
  const double dc = wanted(0.0), nyquist = wanted(0.5 * kSampleRate);
  // Incógnitas: B2, A1 e A2, com A0 = 1. Cada linha diz "numerador = curva pedida x denominador" em um ponto.
  double m[3][4];
  for (size_t i = 0; i < 3; ++i) {
    const Phi p(at[i]);
    const double h = wanted(at[i]);
    m[i][0] = p.p2;
    m[i][1] = (nyquist - h) * p.p1;
    m[i][2] = -h * p.p2;
    m[i][3] = (h - dc) * p.p0;
  }
  const auto det = [&](int x, int y, int z) {
    return m[0][x] * (m[1][y] * m[2][z] - m[1][z] * m[2][y]) - m[0][y] * (m[1][x] * m[2][z] - m[1][z] * m[2][x]) +
           m[0][z] * (m[1][x] * m[2][y] - m[1][y] * m[2][x]);
  };
  const double whole = det(0, 1, 2);
  if (std::abs(whole) < 1.0e-14) return false;
  const double B2 = det(3, 1, 2) / whole, A1 = det(0, 3, 2) / whole, A2 = det(0, 1, 3) / whole;
  if (!factor(1.0, A1, A2, out.a0, out.a1, out.a2) || !factor(dc, nyquist * A1, B2, out.b0, out.b1, out.b2)) return false;
  // As duas partes trocam de lugar nos cortes, então ambas precisam ser estáveis.
  const auto stable = [](double c0, double c1, double c2) { return std::abs(c2) < 0.9999 * c0 && std::abs(c1) < 0.9999 * (c0 + c2); };
  return stable(out.a0, out.a1, out.a2) && (shape == Shape::HighCut || stable(out.b0, out.b1, out.b2));
}

Biquad matched(Shape shape, double hz, double a, double q) {
  Biquad out{};
  if (hz > 1000.0 && shape != Shape::LowCut && fromFivePoints(shape, hz, a, q, out)) return out;
  return fromAnalogPoles(shape, hz, a, q);
}

}  // namespace

Equalizer::Equalizer() {
  constexpr std::array<float, kBands> hz{40.0f, 120.0f, 400.0f, 2500.0f, 8000.0f, 16000.0f};
  for (int i = 0; i < kBands; ++i) {
    auto& b = bands_[static_cast<size_t>(i)];
    b.octave = perTick(0.03f, std::log2(static_cast<double>(hz[static_cast<size_t>(i)])));
    b.gain = perTick(0.03f, 0.0);
    b.logQ = perTick(0.03f, std::log2(0.7071));
    b.mix = perTick(0.03f, 0.0);
  }
}

void Equalizer::setBand(EqBand band, float hz, float gainDb, float q) noexcept RESSOA_RT {
  const int index = static_cast<int>(band);
  if (index < 0 || index >= kBands) return;
  auto& b = bands_[static_cast<size_t>(index)];
  b.octave.set(std::log2(static_cast<double>(within(hz, 20.0f, 20000.0f))));
  b.logQ.set(std::log2(static_cast<double>(within(q, 0.3f, 10.0f))));
  b.gainWanted = std::isfinite(gainDb) ? within(gainDb, -24.0f, 24.0f) : 0.0f;
  aim(index);
}

void Equalizer::setEnabled(EqBand band, bool on) noexcept RESSOA_RT {
  const int index = static_cast<int>(band);
  if (index < 0 || index >= kBands) return;
  bands_[static_cast<size_t>(index)].on = on;
  aim(index);
}

void Equalizer::aim(int index) {
  auto& b = bands_[static_cast<size_t>(index)];
  // Sinos e prateleiras somem levando o ganho a zero; os cortes não têm ganho e somem na mistura.
  b.gain.set(b.on && !isCut(index) ? static_cast<double>(b.gainWanted) : 0.0);
  b.mix.set(b.on && isCut(index) ? 1.0 : 0.0);
  if (!b.active) {
    b.octave.jump(b.octave.target());
    b.logQ.jump(b.logQ.target());
    b.active = b.gain.target() != 0.0 || b.mix.target() != 0.0;
    b.now = b.goal =
        design(static_cast<EqBand>(index), std::exp2(b.octave.value()), 0.0, std::exp2(b.logQ.value()), isCut(index) ? 0.0 : 1.0);
  }
}

Equalizer::Coefs Equalizer::design(EqBand type, double hz, double gainDb, double q, double mix) {
  const double a = std::pow(10.0, std::abs(gainDb) / 40.0);
  Biquad z{};
  // Um corte é o inverso exato do reforço igual, e a prateleira aguda é o complemento da grave. Projetar só os
  // reforços mantém os polos longe da metade da taxa, onde o casamento perderia precisão.
  switch (type) {
    case EqBand::LowCut: z = matched(Shape::LowCut, hz, 1.0, q); break;
    case EqBand::HighCut: z = matched(Shape::HighCut, hz, 1.0, q); break;
    case EqBand::Bell1:
    case EqBand::Bell2: z = matched(Shape::Bell, hz, a, q); break;
    case EqBand::LowShelf:
    case EqBand::HighShelf: z = matched(Shape::LowShelf, hz, a, q); break;
  }
  const bool high = type == EqBand::HighShelf;
  double scale = 1.0;
  if (type != EqBand::LowCut && type != EqBand::HighCut && (gainDb < 0.0) != high) {
    std::swap(z.b0, z.a0);
    std::swap(z.b1, z.a1);
    std::swap(z.b2, z.a2);
  }
  if (high) scale = gainDb < 0.0 ? 1.0 / (a * a) : a * a;
  const double inv = 1.0 / z.a0;
  const double a1 = z.a1 * inv, a2 = z.a2 * inv, b0 = z.b0 * inv * scale, b1 = z.b1 * inv * scale, b2 = z.b2 * inv * scale;

  // O mesmo filtro na forma de estado variável, que aceita coeficientes em movimento sem estalar.
  const double sum = 1.0 + a1 + a2, alt = 1.0 - a1 + a2;
  const double g = std::sqrt(sum / alt), k = (1.0 - a2) * 2.0 / (alt * g), d = 4.0 / alt;
  const double low = (b0 + b1 + b2) / sum, top = (b0 - b1 + b2) / alt, mid = (b0 - b2) * d / (2.0 * g);
  Coefs c;
  c.svf.k = static_cast<float>(k);
  c.svf.a1 = static_cast<float>(1.0 / (1.0 + g * (g + k)));
  c.svf.a2 = static_cast<float>(g / (1.0 + g * (g + k)));
  c.svf.a3 = static_cast<float>(g * g / (1.0 + g * (g + k)));
  c.m0 = static_cast<float>(1.0 + mix * (top - 1.0));
  c.m1 = static_cast<float>(mix * (mid - top * k));
  c.m2 = static_cast<float>(mix * (low - top));
  return c;
}

void Equalizer::tick(int index) {
  auto& b = bands_[static_cast<size_t>(index)];
  if (!b.active) return;
  b.now = b.goal;
  b.moving = !(b.octave.settled() && b.gain.settled() && b.logQ.settled() && b.mix.settled());
  if (b.moving) {
    const double hz = std::exp2(b.octave.next()), gain = b.gain.next(), q = std::exp2(b.logQ.next()), mix = b.mix.next();
    b.goal = design(static_cast<EqBand>(index), hz, gain, q, isCut(index) ? mix : 1.0);
  } else if (b.gain.value() == 0.0 && b.mix.value() == 0.0) {
    b.active = false;
    for (auto& s : b.state) s.reset();
  }
}

void Equalizer::process(Bus bus, int n) noexcept RESSOA_RT {
  bool any = false;
  for (const auto& b : bands_) any = any || b.active;
  if (!any) return;
  onGrid(
      phase_, n, [&] { for (int i = 0; i < kBands; ++i) tick(i); },
      [&](int at, int m) {
        for (auto& b : bands_) {
          if (!b.active) continue;
          const float part = b.moving ? 1.0f / static_cast<float>(kFxTick) : 0.0f;
          const Coefs& from = b.now;
          const Coefs& to = b.goal;
          Svf sl = b.state[0], sr = b.state[1];
          for (int i = 0; i < m; ++i) {
            const float t = part * static_cast<float>(phase_ + i + 1);
            SvfCoefs c;
            c.a1 = from.svf.a1 + (to.svf.a1 - from.svf.a1) * t;
            c.a2 = from.svf.a2 + (to.svf.a2 - from.svf.a2) * t;
            c.a3 = from.svf.a3 + (to.svf.a3 - from.svf.a3) * t;
            const float m0 = from.m0 + (to.m0 - from.m0) * t, m1 = from.m1 + (to.m1 - from.m1) * t, m2 = from.m2 + (to.m2 - from.m2) * t;
            float low, band, high;
            const float l = clean(bus.l[at + i]), r = clean(bus.r[at + i]);
            sl.tick(c, l, low, band, high);
            bus.l[at + i] = m0 * l + m1 * band + m2 * low;
            sr.tick(c, r, low, band, high);
            bus.r[at + i] = m0 * r + m1 * band + m2 * low;
          }
          b.state = {sl, sr};
        }
      });
}

void Equalizer::clear() noexcept RESSOA_RT {
  for (int i = 0; i < kBands; ++i) {
    auto& b = bands_[static_cast<size_t>(i)];
    b.octave.jump(b.octave.target());
    b.gain.jump(b.gain.target());
    b.logQ.jump(b.logQ.target());
    b.mix.jump(b.mix.target());
    b.active = b.gain.value() != 0.0 || b.mix.value() != 0.0;
    b.moving = false;
    b.now = b.goal = design(static_cast<EqBand>(i), std::exp2(b.octave.value()), b.gain.value(), std::exp2(b.logQ.value()),
                            isCut(i) ? b.mix.value() : 1.0);
    for (auto& s : b.state) s.reset();
  }
  phase_ = 0;
}

}  // namespace ressoa
