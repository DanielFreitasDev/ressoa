#include "fx_ducker.h"

#include "fx_common.h"

namespace ressoa {

namespace {
int samples(float ms, float lo, float hi) { return static_cast<int>(within(ms, lo, hi) * 0.001f * kSampleRateF + 0.5f); }
}  // namespace

Ducker::Ducker()
    : depth_(0.03f, 0.0),
      attack_(samples(4.0f, 1.0f, 50.0f)),
      hold_(samples(30.0f, 0.0f, 500.0f)),
      release_(samples(220.0f, 10.0f, 2000.0f)) {}

void Ducker::setDepth(float amount) noexcept RESSOA_RT { depth_.set(static_cast<double>(within(amount, 0.0f, 1.0f))); }
void Ducker::setAttack(float ms) noexcept RESSOA_RT { attack_ = samples(ms, 1.0f, 50.0f); }
void Ducker::setHold(float ms) noexcept RESSOA_RT { hold_ = samples(ms, 0.0f, 500.0f); }
void Ducker::setRelease(float ms) noexcept RESSOA_RT { release_ = samples(ms, 10.0f, 2000.0f); }

void Ducker::trigger(int offset) noexcept RESSOA_RT {
  if (pendingCount_ == static_cast<int>(pending_.size())) return;
  pending_[static_cast<size_t>(pendingCount_++)] = std::max(offset, 0);
}

inline float Ducker::advance() {
  for (int i = 0; i < pendingCount_;) {
    auto& p = pending_[static_cast<size_t>(i)];
    if (p-- > 0) {
      ++i;
      continue;
    }
    p = pending_[static_cast<size_t>(--pendingCount_)];
    // Um disparo no meio da volta desce a partir de onde está, sem pular.
    from_ = level_;
    at_ = 0;
    attackEnd_ = attack_;
    holdEnd_ = attackEnd_ + hold_;
    end_ = holdEnd_ + release_;
    running_ = true;
  }
  if (!running_) return 0.0f;
  ++at_;
  if (at_ < attackEnd_) level_ = from_ + (1.0f - from_) * smoothstep(static_cast<float>(at_) / static_cast<float>(attackEnd_));
  else if (at_ <= holdEnd_) level_ = 1.0f;
  else if (at_ < end_) {
    const float x = static_cast<float>(at_ - holdEnd_) / static_cast<float>(end_ - holdEnd_);
    level_ = 1.0f - x * x * (3.0f - 2.0f * x);
  } else {
    level_ = 0.0f;
    running_ = false;
  }
  return level_;
}

void Ducker::process(Bus bus, int n) noexcept RESSOA_RT {
  if (!running_ && pendingCount_ == 0) {
    if (!depth_.settled()) depth_.jump(depth_.target());  // ninguém ouve a profundidade mudar com o som solto
    return;
  }
  for (int i = 0; i < n; ++i) {
    const float gain = 1.0f - static_cast<float>(depth_.next()) * advance();
    bus.l[i] *= gain;
    bus.r[i] *= gain;
  }
}

void Ducker::clear() noexcept RESSOA_RT {
  depth_.jump(depth_.target());
  pendingCount_ = 0;
  running_ = false;
  level_ = 0.0f;
}

}  // namespace ressoa
