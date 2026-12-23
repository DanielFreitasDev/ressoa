#include "channel.h"

#include "fx_common.h"

namespace ressoa {

namespace {

constexpr float kFlatQ = 0.5412f, kPeakQ = 1.3066f;  // Butterworth de 4ª ordem
constexpr float kSqrt2 = 1.41421356f;
constexpr int kTail = 2400;  // 50 ms de silêncio depois da última amostra audível

inline Pair stereo(float l, float r) { return Pair{l, r}; }

// O filtro de estado variável, com os dois lados na mesma instrução.
template <bool kHigh>
inline Pair step(const SvfCoefs& c, std::array<Pair, 2>& s, Pair x) {
  const Pair v3 = x - s[1];
  const Pair band = c.a1 * s[0] + c.a2 * v3;
  const Pair low = s[1] + c.a2 * s[0] + c.a3 * v3;
  s[0] = 2.0f * band - s[0];
  s[1] = 2.0f * low - s[1];
  if constexpr (kHigh) return x - c.k * band - low;
  else return low;
}

inline SvfCoefs between(const SvfCoefs& a, const SvfCoefs& b, float t) {
  SvfCoefs c;
  c.a1 = a.a1 + (b.a1 - a.a1) * t;
  c.a2 = a.a2 + (b.a2 - a.a2) * t;
  c.a3 = a.a3 + (b.a3 - a.a3) * t;
  c.k = a.k + (b.k - a.k) * t;
  return c;
}

}  // namespace

Channel::Channel()
    : gainDb_(perControl(0.020f, 0.0)),
      on_(perControl(0.030f, 1.0)),
      pan_(perControl(0.020f, 0.0)),
      resonance_(perControl(0.020f, 0.0)),
      drive_(perControl(0.030f, 0.0)),
      reverb_(perControl(0.030f, 0.0)),
      delay_(perControl(0.030f, 0.0)),
      chorus_(perControl(0.030f, 0.0)),
      duck_(perControl(0.030f, 0.0)),
      wide_(perControl(0.030f, 1.0)) {
  low_.octave = perControl(0.015f, static_cast<double>(kHighPassOff));
  high_.octave = perControl(0.015f, static_cast<double>(kLowPassOff));
  low_.mix = high_.mix = perControl(0.020f, 0.0);
  Saturator::coefs();
}

void Channel::set(Control control, float v) {
  const auto to = static_cast<double>(v);
  switch (control) {
    case Control::GainDb: gainDb_.set(to); break;
    case Control::LowPassHz:
    case Control::HighPassHz: {
      const bool cutsLows = control == Control::HighPassHz;
      Filter& f = cutsLows ? low_ : high_;
      // Corte além do que se ouve é filtro desligado: o som passa intocado e a conta some.
      const bool on = cutsLows ? v > 4.0f : v < 14.28f;
      f.octave.set(to);
      f.mix.set(on ? 1.0 : 0.0);
      break;
    }
    case Control::Resonance: resonance_.set(to); break;
    case Control::Reverb: reverb_.set(to); break;
    case Control::Delay: delay_.set(to); break;
    case Control::Chorus: chorus_.set(to); break;
    case Control::Drive: drive_.set(to); break;
    case Control::Pan: pan_.set(to); break;
    case Control::Duck: duck_.set(to); break;
    case Control::Mono:
      wide_.set(v == 2.0f ? 0.0 : 1.0);
      monoBass_.setEnabled(v == 1.0f);
      break;
    default: break;  // altura e modulação são das vozes
  }
}

void Channel::design(Filter& f, bool cutsLows, bool turning, bool jump) {
  if (f.mix.value() == 0.0 && f.mix.target() != 0.0) f.octave.jump(f.octave.target());
  const auto wet = static_cast<float>(jump ? f.mix.value() : f.mix.next());
  if (jump) f.wet.jump(wet);
  else f.wet.next(wet);
  const bool move = turning || !f.octave.settled();
  // Mais um passo depois de chegar, para `now` alcançar `goal`.
  if (!move && !f.moving && !jump) return;
  f.now = f.goal;
  f.moving = move && !jump;
  if (!move && !jump) return;
  if (!jump) f.octave.next();
  const float hz = std::exp2(static_cast<float>(f.octave.value()));
  f.goal[0].set(hz, kFlatQ);
  f.goal[1].set(hz, cutsLows ? kPeakQ : kPeakQ * std::exp2(2.6f * static_cast<float>(resonance_.value())));
  if (jump) f.now = f.goal;
}

void Channel::compute(bool jump) {
  const auto step = [&](Smoothed& s) { return static_cast<float>(jump ? s.value() : s.next()); };
  const auto put = [&](Ramp& r, float v) { jump ? r.jump(v) : r.next(v); };

  if (jump || !gainDb_.settled() || !on_.settled()) volume_ = dbToGain(step(gainDb_)) * step(on_);
  const float gain = volume_ * gate_;
  put(fader_, gain);
  // Equilíbrio de potência constante, com 0 dB no centro.
  const float side = step(pan_), angle = (side + 1.0f) * static_cast<float>(kPi) * 0.25f;
  put(left_, side == 0.0f ? gain : gain * kSqrt2 * std::cos(angle));
  put(right_, side == 0.0f ? gain : gain * kSqrt2 * std::sin(angle));

  const bool turning = !resonance_.settled();
  const float resonance = step(resonance_);
  design(low_, true, false, jump);
  design(high_, false, turning, jump);
  // A ressonância soma um pico; abaixar um pouco o resto mantém o volume parecido.
  put(trim_, 1.0f - 0.3f * resonance * high_.wet.to);

  const float drive = step(drive_);
  const float push = std::max(2.0f * drive + 12.0f * drive * drive, 1.0e-3f);
  // Volta ao volume que um som de -9 dBFS tinha antes de distorcer.
  constexpr float kReference = 0.35f;
  // Guardado já multiplicado pelo empurrão: sozinho, ele vai de 1000 a 1 enquanto a distorção entra, e a reta entre
  // dois passos passaria longe da curva.
  put(push_, push);
  put(makeup_, push * kReference / softClip(kReference * push));
  put(driven_, std::min(1.0f, drive * 50.0f));

  put(toReverb_, step(reverb_) + own_.reverb);
  put(toDelay_, step(delay_) + own_.delay);
  put(toChorus_, step(chorus_) + own_.chorus);
  put(depth_, step(duck_));
  put(together_, 0.5f * (1.0f - step(wide_)));
}

void Channel::tick(float gate) {
  gate_ = gate;
  if (!asleep_) compute(false);
}

void Channel::wake() {
  asleep_ = false;
  quiet_ = 0;
  for (auto* s : {&gainDb_, &on_, &pan_, &resonance_, &drive_, &reverb_, &delay_, &chorus_, &duck_, &wide_, &low_.octave, &low_.mix,
                  &high_.octave, &high_.mix}) {
    s->jump(s->target());
  }
  low_.state = high_.state = {};
  saturating_ = false;
  monoBass_.clear();
  compute(true);
}

template <bool kHigh>
void Channel::filter(Filter& f, Pair* x, int at, int n) {
  auto a = f.state[0], b = f.state[1];
  if (!f.moving && f.wet.still() && f.wet.to == 1.0f) {
    for (int i = 0; i < n; ++i) x[i] = step<kHigh>(f.goal[1], b, step<kHigh>(f.goal[0], a, x[i]));
  } else {
    for (int i = 0; i < n; ++i) {
      const float t = static_cast<float>(at + i + 1) * (1.0f / static_cast<float>(kControlFrames));
      const Pair y = step<kHigh>(between(f.now[1], f.goal[1], t), b, step<kHigh>(between(f.now[0], f.goal[0], t), a, x[i]));
      x[i] += (y - x[i]) * f.wet.at(i + at);
    }
  }
  f.state = {a, b};
}

void Channel::process(Bus in, bool active, const float* duck, const MixBus& out, int at, int n) {
  if (asleep_) {
    if (!active) return;
    wake();
  }
  std::array<Pair, kMaxBlock> x;
  for (int i = 0; i < n; ++i) x[static_cast<size_t>(i)] = stereo(clean(in.l[i]), clean(in.r[i]));

  if (low_.active()) filter<true>(low_, x.data(), at, n);
  else low_.state = {};
  const bool driven = driven_.from > 0.0f || driven_.to > 0.0f;
  if (driven) {
    if (!saturating_) saturator_.start(x[0], push_.at(at), makeup_.at(at) / push_.at(at));
    for (int i = 0; i < n; ++i) {
      Pair& v = x[static_cast<size_t>(i)];
      const float push = push_.at(at + i);
      v += (saturator_.tick(v, push, makeup_.at(at + i) / push) - v) * driven_.at(at + i);
    }
  }
  saturating_ = driven;
  if (high_.active()) {
    filter<false>(high_, x.data(), at, n);
    if (!trim_.still() || trim_.to != 1.0f) {
      for (int i = 0; i < n; ++i) x[static_cast<size_t>(i)] *= trim_.at(at + i);
    }
  } else {
    high_.state = {};
  }

  Pair loudest{};
  for (int i = 0; i < n; ++i) {
    const Pair v = x[static_cast<size_t>(i)];
    loudest = __builtin_elementwise_max(loudest, __builtin_elementwise_abs(v));
    in.l[i] = v[0];
    in.r[i] = v[1];
  }
  if (together_.from > 0.0f || together_.to > 0.0f) {
    for (int i = 0; i < n; ++i) {
      const float middle = (in.r[i] - in.l[i]) * together_.at(at + i);
      in.l[i] += middle;
      in.r[i] -= middle;
    }
  }
  monoBass_.process(in, n);

  const bool ducked = depth_.from > 0.0f || depth_.to > 0.0f;
  for (int i = 0; i < n; ++i) {
    const float g = ducked ? 1.0f - depth_.at(at + i) * (1.0f - duck[i]) : 1.0f;
    in.l[i] *= left_.at(at + i) * g;
    in.r[i] *= right_.at(at + i) * g;
    out.dry.l[i] += in.l[i];
    out.dry.r[i] += in.r[i];
  }
  const auto send = [&](const Ramp& amount, const Bus& to) {
    if (amount.from == 0.0f && amount.to == 0.0f) return;
    for (int i = 0; i < n; ++i) {
      const float g = amount.at(at + i);
      to.l[i] += in.l[i] * g;
      to.r[i] += in.r[i] * g;
    }
  };
  send(toReverb_, out.reverb);
  send(toDelay_, out.delay);
  send(toChorus_, out.chorus);

  quiet_ = active || std::max(loudest[0], loudest[1]) > 1.0e-6f ? 0 : quiet_ + n;
  if (quiet_ > kTail) asleep_ = true;
}

}  // namespace ressoa
