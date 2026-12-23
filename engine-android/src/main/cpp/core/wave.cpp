#include "wave.h"

#include <cmath>
#include <complex>

#include "common.h"
#include "fft.h"

namespace ressoa {

namespace {
constexpr double kTopHz = 22000.0;      // o harmônico mais agudo que uma tabela pode gerar
constexpr double kBlend = 0.25;         // fração do degrau entre níveis usada na passagem de um para outro
constexpr int kAnalysisSize = 1 << 16;  // pontos usados para analisar a onda ideal

double triangle(double p) { return p < 0.25 ? 4.0 * p : (p < 0.75 ? 2.0 - 4.0 * p : 4.0 * p - 4.0); }
}  // namespace

double idealWave(Wave w, double phase, double width) {
  const double p = phase - std::floor(phase);
  switch (w) {
    case Wave::Triangle: return triangle(p);
    case Wave::Square: return p < 0.5 ? 1.0 : -1.0;
    // As serras começam no zero e saltam no meio do ciclo, para o som nascer sem degrau.
    case Wave::SawUp: return p < 0.5 ? 2.0 * p : 2.0 * p - 2.0;
    case Wave::SawDown: return p < 0.5 ? -2.0 * p : 2.0 - 2.0 * p;
    case Wave::Pulse: return p < width ? 1.0 : -1.0;
    case Wave::HalfSine: return p < 0.5 ? std::sin(kTwoPi * p) : 0.0;
    case Wave::Stairs: return std::round(triangle(p) * 2.0) * 0.5;
    default: return std::sin(kTwoPi * p);
  }
}

std::unique_ptr<WaveTable> WaveTable::build(const std::vector<Harmonic>& h, double peak) {
  auto table = std::unique_ptr<WaveTable>(new WaveTable());
  int top = static_cast<int>(h.size());
  while (top > 1 && std::hypot(h[static_cast<size_t>(top - 1)].re, h[static_cast<size_t>(top - 1)].im) < 1.0e-7) --top;

  // Níveis a cada meia oitava: o brilho muda pouco de um para o outro e a passagem não se ouve.
  struct Plan { int harmonics, size; size_t offset; };
  std::vector<Plan> plan;
  size_t total = 0;
  for (int k = 0; k < kMaxLevels; ++k) {
    const int count = std::max(1, static_cast<int>(kMaxHarmonics / std::exp2(k * 0.5)));
    const int used = std::min(count, top);
    int size = 2048;  // 16 pontos por período do harmônico mais agudo, no mínimo
    while (size < used * 16) size *= 2;
    if (!plan.empty() && plan.back().harmonics == used && plan.back().size == size) {
      plan.push_back(plan.back());  // mesmo conteúdo do nível anterior (o seno tem um só): não ocupa memória de novo
    } else {
      plan.push_back({used, size, total + 1});
      total += static_cast<size_t>(size) + 4;
    }
    if (count == 1) break;
  }
  table->storage_.assign(total, 0.0f);

  std::vector<std::complex<double>> bins;
  double scale = 0.0;
  for (size_t k = 0; k < plan.size(); ++k) {
    const auto& pl = plan[k];
    if (k > 0 && pl.offset == plan[k - 1].offset) {
      table->levels_[k] = table->levels_[k - 1];
      continue;
    }
    bins.assign(static_cast<size_t>(pl.size), {0.0, 0.0});
    for (int n = 1; n <= pl.harmonics; ++n) {
      // A transformada inversa divide pelo tamanho, que muda de nível para nível; aqui isso é desfeito.
      const std::complex<double> c(h[static_cast<size_t>(n - 1)].re * pl.size, h[static_cast<size_t>(n - 1)].im * pl.size);
      bins[static_cast<size_t>(n)] = c;
      bins[static_cast<size_t>(pl.size - n)] = std::conj(c);
    }
    fft(bins, true);
    if (k == 0) {
      double m = 0.0;
      for (const auto& b : bins) m = std::max(m, std::abs(b.real()));
      scale = m > 0.0 ? peak / m : 0.0;  // o mesmo ganho em todos os níveis: a fundamental não pode mudar de volume
    }
    float* d = table->storage_.data() + pl.offset;
    for (int i = 0; i < pl.size; ++i) d[i] = static_cast<float>(bins[static_cast<size_t>(i)].real() * scale);
    d[-1] = d[pl.size - 1];
    for (int i = 0; i < 3; ++i) d[pl.size + i] = d[i];
    table->levels_[k] = {d, pl.size, pl.harmonics};
  }
  table->levelCount_ = static_cast<int>(plan.size());
  return table;
}

std::unique_ptr<WaveTable> WaveTable::fromIdeal(Wave w, double width) {
  if (w == Wave::Sine) return build({{0.0, -0.5}}, 1.0);
  std::vector<std::complex<double>> x(kAnalysisSize);
  // Amostrar no meio de cada passo põe os saltos entre duas amostras, sem favorecer nenhum dos lados.
  for (int i = 0; i < kAnalysisSize; ++i) x[static_cast<size_t>(i)] = idealWave(w, (i + 0.5) / kAnalysisSize, width);
  fft(x, false);
  std::vector<Harmonic> h(kMaxHarmonics);
  for (int n = 1; n <= kMaxHarmonics; ++n) {
    // Desfaz o meio passo de atraso da amostragem acima e a leve queda de agudos que ela causa.
    const double half = kPi * n / kAnalysisSize;
    const auto c = x[static_cast<size_t>(n)] * std::polar(1.0 / kAnalysisSize, -half);
    h[static_cast<size_t>(n - 1)] = {c.real(), c.imag()};
  }
  return build(h, 1.0);
}

std::unique_ptr<WaveTable> WaveTable::fromCycle(const float* cycle, int count) {
  if (cycle == nullptr || count < 2) return fromIdeal(Wave::Sine);
  constexpr int n = 4096;
  std::vector<std::complex<double>> x(n);
  for (int i = 0; i < n; ++i) {
    const double pos = static_cast<double>(i) * count / n;
    const int a = static_cast<int>(pos) % count;
    const double t = pos - std::floor(pos);
    x[static_cast<size_t>(i)] = cycle[a] * (1.0 - t) + cycle[(a + 1) % count] * t;
  }
  fft(x, false);
  std::vector<Harmonic> h(n / 4);
  double energy = 0.0;
  for (int k = 1; k <= n / 4; ++k) {
    h[static_cast<size_t>(k - 1)] = {x[static_cast<size_t>(k)].real() / n, x[static_cast<size_t>(k)].imag() / n};
    energy += std::norm(x[static_cast<size_t>(k)]);
  }
  if (energy < 1.0e-6) return fromIdeal(Wave::Sine);  // desenho reto não soa; o seno avisa que está ligado
  return build(h, 1.0);
}

std::unique_ptr<WaveTable> WaveTable::fromHarmonics(const float* amplitudes, const float* phases, int count) {
  const int n = std::clamp(count, 1, kMaxHarmonics);
  std::vector<Harmonic> h(static_cast<size_t>(n));
  double sum = 0.0;
  for (int k = 0; k < n; ++k) {
    const double a = std::max(0.0f, amplitudes[k]);
    const double ph = kTwoPi * (phases != nullptr ? phases[k] : 0.0f);
    h[static_cast<size_t>(k)] = {0.5 * a * std::sin(ph), -0.5 * a * std::cos(ph)};
    sum += a;
  }
  if (sum <= 0.0) return fromIdeal(Wave::Sine);
  return build(h, 1.0);
}

int WaveTable::pick(double hz, float& mix) const {
  const double wanted = kTopHz / std::max(hz, 0.01);
  const double x = 2.0 * std::log2(static_cast<double>(kMaxHarmonics) / wanted);
  mix = 0.0f;
  if (x <= 0.0) return 0;
  const int base = static_cast<int>(x);
  if (base >= levelCount_ - 1) return levelCount_ - 1;
  const double into = (x - base) / kBlend;
  if (into >= 1.0) return base + 1;
  mix = static_cast<float>(into);
  return base;
}

}  // namespace ressoa
