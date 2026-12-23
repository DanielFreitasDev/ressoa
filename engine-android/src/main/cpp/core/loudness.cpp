#include "loudness.h"

namespace ressoa {

namespace {
float toLufs(double energy) {
  return energy > 1.0e-10 ? static_cast<float>(-0.691 + 10.0 * std::log10(energy)) : LoudnessMeter::kSilence - 30.0f;
}
double toEnergy(double lufs) { return std::pow(10.0, (lufs + 0.691) / 10.0); }
}  // namespace

LoudnessMeter::LoudnessMeter() {
  // Os coeficientes que a norma dá para 48 kHz: a cabeça realça os agudos, e o ouvido quase ignora o muito grave.
  weight_[0] = {1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585};
  weight_[1] = {1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621};
  for (int p = 0; p < kPeakPhases; ++p) {
    double sum = 0.0;
    std::array<double, kPeakTaps> h{};
    for (int k = 0; k < kPeakTaps; ++k) {
      const double x = (k - (kPeakTaps / 2 - 1)) - static_cast<double>(p) / kPeakPhases;
      const double w = 0.5 + 0.5 * std::cos(kPi * std::clamp(x / (kPeakTaps / 2), -1.0, 1.0));
      h[static_cast<size_t>(k)] = (std::abs(x) < 1.0e-12 ? 1.0 : std::sin(kPi * x) / (kPi * x)) * w;
      sum += h[static_cast<size_t>(k)];
    }
    for (int k = 0; k < kPeakTaps; ++k) {
      fir_[static_cast<size_t>(p)][static_cast<size_t>(k)] = static_cast<float>(h[static_cast<size_t>(k)] / sum);
    }
  }
  reset();
}

void LoudnessMeter::reset() {
  state_ = {};
  energy_ = 0.0;
  filled_ = 0;
  hops_.clear();
  for (auto& r : ring_) r.fill(0.0f);
  ringAt_ = 0;
  peak_ = 0.0f;
}

void LoudnessMeter::peak(size_t side, float x) {
  // Gravado em dobro, para o filtro ler um trecho seguido.
  auto& ring = ring_[side];
  ring[static_cast<size_t>(ringAt_)] = ring[static_cast<size_t>(ringAt_ + kPeakTaps)] = x;
  const float* from = &ring[static_cast<size_t>(ringAt_ + 1)];
  for (const auto& h : fir_) {
    float y = 0.0f;
    for (int k = 0; k < kPeakTaps; ++k) y += from[k] * h[static_cast<size_t>(k)];
    peak_ = std::max(peak_, std::abs(y));
  }
}

void LoudnessMeter::add(const float* left, const float* right, int n) {
  const std::array<const float*, 2> in{left, right};
  for (int i = 0; i < n; ++i) {
    for (size_t side = 0; side < 2; ++side) {
      double v = static_cast<double>(in[side][i]);
      for (size_t f = 0; f < 2; ++f) {
        const auto& c = weight_[f];
        auto& s = state_[side][f];
        const double y = c.b0 * v + s.z1;
        s.z1 = c.b1 * v - c.a1 * y + s.z2;
        s.z2 = c.b2 * v - c.a2 * y;
        v = y;
      }
      energy_ += v * v;
      peak(side, in[side][i]);
    }
    ringAt_ = (ringAt_ + 1) % kPeakTaps;
    if (++filled_ == kHop) {
      hops_.push_back(energy_ / kHop);
      energy_ = 0.0;
      filled_ = 0;
    }
  }
}

float LoudnessMeter::recent(size_t hops) const {
  if (hops_.empty()) return toLufs(0.0);
  double sum = 0.0;
  for (size_t i = hops_.size() > hops ? hops_.size() - hops : 0; i < hops_.size(); ++i) sum += hops_[i];
  return toLufs(sum / static_cast<double>(hops));
}

float LoudnessMeter::integrated() const {
  const auto block = [&](size_t i) { return (hops_[i] + hops_[i + 1] + hops_[i + 2] + hops_[i + 3]) * 0.25; };
  const auto mean = [&](double gate) {
    double sum = 0.0;
    size_t count = 0;
    for (size_t i = 0; i + 3 < hops_.size(); ++i) {
      const double e = block(i);
      if (e <= gate) continue;
      sum += e;
      ++count;
    }
    return count > 0 ? sum / static_cast<double>(count) : 0.0;
  };
  // Primeiro sai o silêncio; depois, o que está 10 LU abaixo da média do que sobrou.
  const double silence = toEnergy(static_cast<double>(kSilence));
  return toLufs(mean(std::max(silence, mean(silence) * 0.1)));
}

float LoudnessMeter::truePeakDb() const { return gainToDb(peak_); }

}  // namespace ressoa
