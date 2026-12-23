#include "fx_compressor.h"

#include "fx_common.h"

namespace ressoa {

namespace {
constexpr float kSmooth = 0.03f;
// Quanto reduzir, em dB, para um som `over` dB acima do limiar. O joelho é uma parábola que encosta nas duas retas.
inline float curve(float over, float slope, float knee) {
  if (2.0f * over <= -knee) return 0.0f;
  if (2.0f * over >= knee) return slope * over;
  const float x = over + 0.5f * knee;
  return slope * x * x / (2.0f * knee);
}
}  // namespace

Compressor::Compressor()
    : threshold_(kSmooth, -18.0),
      slope_(kSmooth, 0.0),
      knee_(kSmooth, 6.0),
      makeup_(kSmooth, 0.0),
      attack_(onePoleCoef(0.010f)),
      release_(onePoleCoef(0.120f)) {}

void Compressor::setThreshold(float db) noexcept RESSOA_RT {
  threshold_.set(static_cast<double>(within(db, -80.0f, 0.0f)));
  aim();
}
void Compressor::setRatio(float ratio) noexcept RESSOA_RT {
  slope_.set(1.0 - 1.0 / static_cast<double>(within(ratio, 1.0f, 100.0f)));
  aim();
}
void Compressor::setKnee(float db) noexcept RESSOA_RT {
  knee_.set(static_cast<double>(within(db, 0.0f, 24.0f)));
  aim();
}
void Compressor::setAttack(float ms) noexcept RESSOA_RT { attack_ = onePoleCoef(within(ms, 0.1f, 500.0f) * 0.001f); }
void Compressor::setRelease(float ms) noexcept RESSOA_RT { release_ = onePoleCoef(within(ms, 5.0f, 5000.0f) * 0.001f); }
void Compressor::setMakeup(float db) noexcept RESSOA_RT {
  manualMakeup_ = std::isfinite(db) ? within(db, -24.0f, 24.0f) : 0.0f;
  aim();
}
void Compressor::setAutoMakeup(bool on) noexcept RESSOA_RT {
  autoMakeup_ = on;
  aim();
}

void Compressor::aim() {
  const float atFull =
      curve(-static_cast<float>(threshold_.target()), static_cast<float>(slope_.target()), static_cast<float>(knee_.target()));
  makeup_.set(static_cast<double>(manualMakeup_ + (autoMakeup_ ? 0.5f * atFull : 0.0f)));
}

void Compressor::process(Bus bus, int n, const float* keyL, const float* keyR) noexcept RESSOA_RT {
  if (keyL == nullptr || keyR == nullptr) {
    keyL = bus.l;
    keyR = bus.r;
  }
  float most = 0.0f;
  for (int i = 0; i < n; ++i) {
    const auto threshold = static_cast<float>(threshold_.next()), slope = static_cast<float>(slope_.next());
    const auto knee = static_cast<float>(knee_.next()), makeup = static_cast<float>(makeup_.next());
    const float key = std::max(std::abs(clean(keyL[i])), std::abs(clean(keyR[i])));
    const float wanted = slope > 0.0f && key > 1.0e-4f ? curve(gainToDb(key) - threshold, slope, knee) : 0.0f;
    reduction_ += (wanted - reduction_) * (wanted > reduction_ ? attack_ : release_);
    if (reduction_ < 1.0e-5f) reduction_ = 0.0f;
    most = std::max(most, reduction_);
    if (reduction_ == 0.0f && makeup == 0.0f) continue;  // nada a fazer: o som passa intocado
    const float gain = dbToGain(makeup - reduction_);
    bus.l[i] = clean(bus.l[i]) * gain;
    bus.r[i] = clean(bus.r[i]) * gain;
  }
  meter_.store(most, std::memory_order_relaxed);
}

void Compressor::clear() noexcept RESSOA_RT {
  for (auto* s : {&threshold_, &slope_, &knee_, &makeup_}) s->jump(s->target());
  reduction_ = 0.0f;
  meter_.store(0.0f, std::memory_order_relaxed);
}

}  // namespace ressoa
