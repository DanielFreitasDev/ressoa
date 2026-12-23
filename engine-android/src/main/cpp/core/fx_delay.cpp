#include "fx_delay.h"

namespace ressoa {

namespace {
constexpr float kButterworth = 0.70711f;  // sem pico: nenhum filtro da volta ganha mais que 1, e o eco nunca cresce
// Joelho da saturação: -6 dBFS perde 0,2 dB por volta, e um eco estourado dobra em vez de crescer.
inline float saturate(float x) { return 1.7f * softClip(x * (1.0f / 1.7f)); }
}  // namespace

Delay::Delay()
    : l_(kSize, 0.0f),
      r_(kSize, 0.0f),
      tap_(0.12f, 18000),
      feedback_(0.03f, 0.4),
      cross_(0.05f, 1.0),
      lowCut_(perTick(0.05f, std::log2(150.0))),
      highCut_(perTick(0.05f, std::log2(6000.0))) {
  lowCutCoefs_.set(150.0f, kButterworth);
  highCutCoefs_.set(6000.0f, kButterworth);
}

void Delay::setTime(float seconds) noexcept RESSOA_RT {
  tap_.set(static_cast<int>(within(seconds, 0.001f, kMaxSeconds) * kSampleRateF + 0.5f));
}
void Delay::setFeedback(float amount) noexcept RESSOA_RT { feedback_.set(static_cast<double>(within(amount, 0.0f, 0.98f))); }
void Delay::setPingPong(float amount) noexcept RESSOA_RT { cross_.set(static_cast<double>(within(amount, 0.0f, 1.0f))); }
void Delay::setTone(float lowCutHz, float highCutHz) noexcept RESSOA_RT {
  lowCut_.set(std::log2(static_cast<double>(within(lowCutHz, 20.0f, 2000.0f))));
  highCut_.set(std::log2(static_cast<double>(within(highCutHz, 500.0f, 20000.0f))));
}

void Delay::tick() {
  if (!lowCut_.settled()) lowCutCoefs_.set(static_cast<float>(std::exp2(lowCut_.next())), kButterworth);
  if (!highCut_.settled()) highCutCoefs_.set(static_cast<float>(std::exp2(highCut_.next())), kButterworth);
}

void Delay::process(const float* inL, const float* inR, float* outL, float* outR, int n) noexcept RESSOA_RT {
  const bool noInput = silent(inL, inR, n);
  if (noInput && !tail()) return;
  constexpr uint32_t mask = kSize - 1;
  float loudest = noInput ? 0.0f : 1.0f;
  onGrid(
      phase_, n, [&] { tick(); },
      [&](int start, int m) {
        for (int i = start; i < start + m; ++i) {
          const float l = clean(inL[i]), r = clean(inR[i]);
          const float mix = tap_.next();
          const auto from = static_cast<uint32_t>(tap_.from()), to = static_cast<uint32_t>(tap_.to());
          float wetL = l_[(at_ - to) & mask], wetR = r_[(at_ - to) & mask];
          if (mix < 1.0f) {
            const float oldL = l_[(at_ - from) & mask], oldR = r_[(at_ - from) & mask];
            wetL = oldL + (wetL - oldL) * mix;
            wetR = oldR + (wetR - oldR) * mix;
          }
          wetL = highCutState_[0].tick(highCutCoefs_, FilterType::LowPass, lowCutState_[0].tick(lowCutCoefs_, FilterType::HighPass, wetL));
          wetR = highCutState_[1].tick(highCutCoefs_, FilterType::LowPass, lowCutState_[1].tick(lowCutCoefs_, FilterType::HighPass, wetR));
          outL[i] += wetL;
          outR[i] += wetR;
          loudest = std::max(loudest, std::abs(wetL) + std::abs(wetR));

          const auto fb = static_cast<float>(feedback_.next()), x = static_cast<float>(cross_.next());
          const float backL = saturate(wetL * fb), backR = saturate(wetR * fb);
          // No pingue-pongue a entrada vai toda para a esquerda e cada volta troca de lado.
          l_[at_ & mask] = l + x * (0.7071f * (l + r) - l) + backL + x * (backR - backL);
          r_[at_ & mask] = r * (1.0f - x) + backR + x * (backL - backR);
          ++at_;
        }
      });
  quiet_ = loudest > 3.0e-6f ? 0 : std::min(quiet_ + n, kHold);
}

void Delay::clear() noexcept RESSOA_RT {
  std::fill(l_.begin(), l_.end(), 0.0f);
  std::fill(r_.begin(), r_.end(), 0.0f);
  tap_.jump();
  feedback_.jump(feedback_.target());
  cross_.jump(cross_.target());
  lowCut_.jump(lowCut_.target());
  highCut_.jump(highCut_.target());
  lowCutCoefs_.set(static_cast<float>(std::exp2(lowCut_.value())), kButterworth);
  highCutCoefs_.set(static_cast<float>(std::exp2(highCut_.value())), kButterworth);
  for (auto* s : {&lowCutState_, &highCutState_}) {
    for (auto& f : *s) f.reset();
  }
  phase_ = 0;
  quiet_ = kHold;
}

}  // namespace ressoa
