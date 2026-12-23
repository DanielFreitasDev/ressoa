#include "pcm_source.h"

namespace ressoa {

namespace {

constexpr int kOut = static_cast<int>(kSampleRate);
constexpr float kGateStep = 1.0f / (0.010f * kSampleRateF);

double besselI0(double x) {
  double sum = 1.0, term = 1.0;
  for (int k = 1; k < 50; ++k) {
    term *= (x / (2.0 * k)) * (x / (2.0 * k));
    sum += term;
  }
  return sum;
}

inline float dot(const float* x, const float* a, const float* b, float mix, int n) {
  constexpr int kLanes = 8;
  std::array<float, kLanes> sum{};
  for (int i = 0; i < n; i += kLanes) {
    for (int k = 0; k < kLanes; ++k) sum[static_cast<size_t>(k)] += x[i + k] * (a[i + k] + (b[i + k] - a[i + k]) * mix);
  }
  float all = 0.0f;
  for (const float v : sum) all += v;
  return all;
}

}  // namespace

PcmSource::PcmSource(int rate, float seconds)
    : rate_(std::clamp(rate, kMinRate, kMaxRate)),
      // Ao baixar a taxa, o filtro fica mais comprido na mesma proporção: ele tem que cortar na metade da taxa nova.
      half_((kReach * std::max(rate_, kOut) / kOut + 3) / 4 * 4),
      taps_(half_ * 2) {
  while (size_ < static_cast<int64_t>(std::max(seconds, 0.2f) * static_cast<float>(rate_)) + taps_) size_ *= 2;
  l_.assign(static_cast<size_t>(size_ + taps_), 0.0f);
  r_ = l_;
  edgeL_.assign(static_cast<size_t>(taps_), 0.0f);
  edgeR_ = edgeL_;

  constexpr double kBeta = 10.0;  // 100 dB de rejeição
  const double cut = std::min(1.0, static_cast<double>(kOut) / rate_);
  kernel_.resize(static_cast<size_t>(kPhases + 1) * static_cast<size_t>(taps_));
  for (int p = 0; p <= kPhases; ++p) {
    double sum = 0.0;
    std::vector<double> h(static_cast<size_t>(taps_));
    for (int k = 0; k < taps_; ++k) {
      const double x = (k - half_ + 1) - static_cast<double>(p) / kPhases, t = x / half_;
      const double window = std::abs(t) < 1.0 ? besselI0(kBeta * std::sqrt(1.0 - t * t)) / besselI0(kBeta) : 0.0;
      const double wave = std::abs(x) < 1.0e-12 ? 1.0 : std::sin(kPi * cut * x) / (kPi * cut * x);
      h[static_cast<size_t>(k)] = wave * window;
      sum += wave * window;
    }
    for (int k = 0; k < taps_; ++k) kernel(p)[k] = static_cast<float>(h[static_cast<size_t>(k)] / sum);
  }
}

int PcmSource::room() const {
  return static_cast<int>(size_ - (written_.load(std::memory_order_relaxed) - freed_.load(std::memory_order_acquire)));
}

int PcmSource::write(const float* interleaved, int frames) {
  const int n = std::min(frames, room());
  const int64_t from = written_.load(std::memory_order_relaxed);
  for (int i = 0; i < n; ++i) {
    const auto at = static_cast<size_t>((from + i) & (size_ - 1));
    l_[at] = interleaved[i * 2];
    r_[at] = interleaved[i * 2 + 1];
    if (at >= static_cast<size_t>(taps_)) continue;
    l_[at + static_cast<size_t>(size_)] = interleaved[i * 2];
    r_[at + static_cast<size_t>(size_)] = interleaved[i * 2 + 1];
  }
  written_.store(from + std::max(n, 0), std::memory_order_release);
  return std::max(n, 0);
}

void PcmSource::flush(int64_t position) {
  finished_.store(false, std::memory_order_release);
  flushes_.push({written_.load(std::memory_order_relaxed), position});
}

bool PcmSource::ended() const {
  return finished_.load(std::memory_order_acquire) && drained_.load(std::memory_order_acquire) == written_.load(std::memory_order_acquire);
}

void PcmSource::render(Bus out, int n) noexcept RESSOA_RT {
  if (const uint64_t mark = flushes_.head(); mark != seenFlush_ && flushes_.peek(mark - 1, pending_)) {
    seenFlush_ = mark;
    flushing_ = true;
  }
  if (flushing_ && gate_ == 0.0f) {
    read_ = base_ = pending_.at;
    basePosition_ = pending_.position;
    fraction_ = 0;
    flushing_ = false;
    starving_ = true;
    fresh_ = false;
    freed_.store(read_, std::memory_order_release);
    position_.store(basePosition_, std::memory_order_relaxed);
  }
  // Nesta ordem: quem vê o fim anunciado vê também tudo que foi escrito antes dele.
  const bool finished = finished_.load(std::memory_order_acquire);
  const int64_t written = written_.load(std::memory_order_acquire);
  const int64_t ready = written - read_ - half_;
  if (finished) {
    starving_ = false;
    if (read_ >= written + half_) {
      gate_ = 0.0f;
      drained_.store(written, std::memory_order_release);
      return;
    }
  } else if (starving_) {
    starving_ = ready < std::min<int64_t>(size_ / 2, rate_ / 10);
  } else if (ready < rate_ / 80 + n * rate_ / kOut + 2) {
    // O que resta dá para sumir com suavidade antes de a fila secar.
    starving_ = true;
    if (gate_ > 0.0f && playing_.load(std::memory_order_relaxed)) underruns_.fetch_add(1, std::memory_order_relaxed);
  }

  const bool want = playing_.load(std::memory_order_relaxed) && !starving_ && !flushing_;
  if (!want && gate_ == 0.0f) return;
  if (want && fresh_) gate_ = 1.0f;  // o começo do arquivo sai inteiro
  fresh_ = false;
  for (int i = 0; i < n; ++i) {
    gate_ = std::clamp(gate_ + (want ? kGateStep : -kGateStep), 0.0f, 1.0f);
    if (gate_ == 0.0f) break;
    const int64_t first = read_ - half_ + 1;
    const float* l = &l_[static_cast<size_t>(first & (size_ - 1))];
    const float* r = &r_[static_cast<size_t>(first & (size_ - 1))];
    if (first < base_ || first + taps_ > written) {
      // Nas pontas do trecho, o que está fora dele é silêncio, e não o que sobrou na fila.
      for (int k = 0; k < taps_; ++k) {
        const bool inside = first + k >= base_ && first + k < written;
        edgeL_[static_cast<size_t>(k)] = inside ? l[k] : 0.0f;
        edgeR_[static_cast<size_t>(k)] = inside ? r[k] : 0.0f;
      }
      l = edgeL_.data();
      r = edgeR_.data();
    }
    const float phase = static_cast<float>(fraction_) * (static_cast<float>(kPhases) / static_cast<float>(kOut));
    const int p = std::min(static_cast<int>(phase), kPhases - 1);
    const float mix = phase - static_cast<float>(p), g = smoothstep(gate_);
    const float *a = kernel(p), *b = kernel(p + 1);
    out.l[i] += dot(l, a, b, mix, taps_) * g;
    out.r[i] += dot(r, a, b, mix, taps_) * g;
    fraction_ += rate_;
    while (fraction_ >= kOut) {
      fraction_ -= kOut;
      ++read_;
    }
  }
  freed_.store(std::max(base_, read_ - half_), std::memory_order_release);
  position_.store(basePosition_ + std::min(read_, written) - base_, std::memory_order_relaxed);
}

}  // namespace ressoa
