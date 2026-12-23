#include "sample_voice.h"

#include <cmath>

namespace ressoa {

namespace {
constexpr float kTickInverse = 1.0f / kVoiceTick;
constexpr float kOpenHz = 18000.0f;  // acima disto o filtro da força não faz diferença e fica desligado
constexpr float kTail = 256.0f;      // quadros finais em que uma gravação sem loop desce a zero, sem quina nas pontas
constexpr float kBright = 2.0f;         // oitavas que o filtro fecha do toque cheio ao mais leve, se o instrumento não pede outra coisa
constexpr float kAloneBright = 1.75f;
constexpr float kSoftHarmonics = 3.0f;  // o que sobra de uma gravação única no toque mais leve possível
constexpr float kSoftFloorHz = 500.0f;
}  // namespace

const std::array<ParamSpec, param::kSampleParamCount>& sampleSpecs() {
  static const std::array<ParamSpec, param::kSampleParamCount> specs = {{
      {-60.0f, 24.0f, 0.0f},
      {0.0f, 20.0f, 0.0f},
      {0.005f, 60.0f, 0.2f},
      {0.0f, 1.0f, 1.0f},
      {0.0f, 8.0f, kBright},
      {0.0f, 20.0f, 5.2f},
      {0.0f, 2.0f, 0.0f},
      {0.0f, 10.0f, 0.35f},
      {0.0f, 10.0f, 0.5f},
      {0.0f, 1.0f, 0.0f},
      {0.0f, 1.0f, 0.0f},
      {-1.0f, 1.0f, 0.0f},
      {0.0f, 2.0f, 0.0f},
      {0.0f, 10.0f, 0.06f},
      {0.0f, 1.0f, 0.0f},
      {0.0f, 1.0f, 0.0f},
      {0.0f, 1.0f, 0.0f},
  }};
  return specs;
}

SampleSettings SampleSettings::make(const float* values, int count) {
  using namespace param;
  std::array<float, kSampleParamCount> v{};
  for (size_t i = 0; i < v.size(); ++i) {
    const auto& spec = sampleSpecs()[i];
    v[i] = static_cast<int>(i) < count && std::isfinite(values[i]) ? std::clamp(values[i], spec.low, spec.high) : spec.base;
  }
  SampleSettings s;
  s.gain = dbToGain(v[kSampleGain]);
  s.velocity = v[kSampleVelocity];
  s.bright = v[kSampleBright];
  s.pan = v[kSamplePan];
  s.amp = {v[kSampleAttack], 0.0f, 0.0f, 1.0f, v[kSampleRelease], Curve(0.0f), Curve(0.7f), false};
  s.vibratoHz = v[kSampleVibratoHz];
  s.vibratoDepth = v[kSampleVibratoDepth];
  s.vibratoDelay = v[kSampleVibratoDelay];
  s.vibratoRise = v[kSampleVibratoRise];
  s.wheelGain = v[kSampleWheelGain];
  s.wheelVibrato = v[kSampleWheelVibrato];
  s.mono = static_cast<MonoMode>(std::lround(v[kSampleMono]));
  s.glide = v[kSampleGlide];
  s.sendReverb = v[kSampleSendReverb];
  s.sendDelay = v[kSampleSendDelay];
  s.sendChorus = v[kSampleSendChorus];
  prepareVoiceTables();
  return s;
}

void SampleVoice::start(const SampleZone& zone, const SampleData& data, const SampleSettings& settings, float pitch, float velocity) {
  zone_ = &zone;
  data_ = &data;
  settings_ = &settings;
  at_ = 0.0;
  looped_ = ending_ = false;
  pitch_.jump(pitch);
  accent(velocity);
  force_ = forceTo_;
  time_ = 0.0f;
  ampL_ = ampR_ = ampStepL_ = ampStepR_ = 0.0f;
  amp_.start();
  // Tocar mais fraco escurece dentro da camada: a troca de uma camada para a outra deixa de ser um degrau. Onde uma gravação só serve
  // a todas as forças, é o brilho que diz se o toque foi leve, e ele pesa mais. Uma nota grave de flauta quase não tem som acima de
  // 4 kHz: nela o corte precisa descer até perto dos primeiros harmônicos para o ouvido notar.
  const ZoneSpec& spec = zone.spec();
  float octaves = settings.bright;
  if (spec.velLow <= 1 && spec.velHigh >= 127) {
    const float softest = std::max(kSoftHarmonics * static_cast<float>(midiToHz(pitch)), kSoftFloorHz);
    octaves *= std::max(kAloneBright, std::log2(kOpenHz / softest) / kBright);
  }
  const float full = std::min(static_cast<float>(spec.velHigh) / 127.0f, 0.8f);
  const float cut = kOpenHz * std::exp2(-octaves * std::max(0.0f, 1.0f - velocity / full));
  filtered_ = cut < kOpenHz * 0.99f;
  if (filtered_) {
    FilterSpec filter;
    filter.kind = VoiceFilter::LowPass;
    filter_.reset();
    filter_.set(filter, std::log2(cut), 0.0f, true);
  }
  fresh_ = true;
  left_ = 0;
}

void SampleVoice::finish() {
  if (zone_ != nullptr) zone_->letGo();
  zone_ = nullptr;
  data_ = nullptr;
}

void SampleVoice::control(const ChannelMotion& motion, int at, float dt) {
  const SampleSettings& s = *settings_;
  const bool now = dt == 0.0f;
  time_ += dt;
  const float wheel = motion.at(motion.wheelFrom, motion.wheelTo, at);
  float moved = pitch_.advance(dt) + motion.at(motion.bendFrom, motion.bendTo, at);
  const float since = time_ - s.vibratoDelay;
  if (s.vibratoDepth > 0.0f && since > 0.0f) {
    const float risen = s.vibratoRise > 0.0f ? smoothstep(since / s.vibratoRise) : 1.0f;
    const float asked = 1.0f - s.wheelVibrato * (1.0f - wheel);
    moved += s.vibratoDepth * risen * asked * std::sin(static_cast<float>(kTwoPi) * std::fmod(since * s.vibratoHz, 1.0f));
  }
  hz_ = static_cast<float>(midiToHz(static_cast<double>(moved)));
  const ZoneSpec& zone = zone_->spec();
  const double semis = static_cast<double>(moved) - static_cast<double>(zone.root) - static_cast<double>(zone.cents) / 100.0;
  const float speed = std::clamp(static_cast<float>(std::exp2(semis / 12.0) * data_->rate() / kSampleRate), 0.01f, Sinc::kMaxSpeed);
  if (now) speed_ = speed;
  speedStep_ = (speed - speed_) * kTickInverse;

  force_ += (forceTo_ - force_) * (now ? 1.0f : 0.1f);
  // Um microfone só sai nos dois lados e somaria 3 dB aos -18 LUFS em que o arquivo foi medido.
  const float sides = data_->channels() == 1 ? 0.70710678f : 1.0f;
  float level = amp_.advance(s.amp, dt) * force_ * sides * zone.gain * s.gain * (1.0f - s.wheelGain * (1.0f - wheel));
  const bool loops = zone.loopEnd > zone.loopStart;
  if (!loops) {
    // Onde a leitura vai estar quando este passo acabar. Uma gravação que termina fora do zero não estala.
    const double left = data_->frames() - (at_ + static_cast<double>(speed_ * kVoiceTick));
    level *= smoothstep(static_cast<float>(left) / kTail);
    ending_ = left <= 0.0;
  }
  if (now) {
    // A gravação já traz o ataque: se ela começa do zero, o volume cheio desde o início não faz degrau.
    ampL_ = s.amp.attack <= 0.0f ? level * std::min(1.0f, 1.0f - s.pan) : 0.0f;
    ampR_ = s.amp.attack <= 0.0f ? level * std::min(1.0f, 1.0f + s.pan) : 0.0f;
  }
  ampStepL_ = (level * std::min(1.0f, 1.0f - s.pan) - ampL_) * kTickInverse;
  ampStepR_ = (level * std::min(1.0f, 1.0f + s.pan) - ampR_) * kTickInverse;
  ending_ = !now && (ending_ || amp_.finished());
}

// Copia um trecho da gravação como o ouvido o encontra: dando voltas no loop e com silêncio antes e depois.
void SampleVoice::fetch(int from, int count, float* l, float* r) const {
  const ZoneSpec& zone = zone_->spec();
  const bool loops = zone.loopEnd > zone.loopStart;
  const int length = zone.loopEnd - zone.loopStart;
  const int end = loops ? zone.loopEnd : data_->frames();
  int done = 0;
  while (done < count) {
    int at = from + done;
    if (loops && at >= end)
      at = zone.loopStart + (at - zone.loopStart) % length;
    else if (looped_ && at < zone.loopStart)
      at += length;
    int run = count - done;
    if (at < 0 || at >= end) {
      if (at < 0) run = std::min(run, -at);
      std::fill_n(l + done, run, 0.0f);
      std::fill_n(r + done, run, 0.0f);
    } else {
      run = std::min(run, end - at);
      data_->unpack(at, run, l + done, r + done);
    }
    done += run;
  }
}

void SampleVoice::piece(float* l, float* r, int n) {
  constexpr int kRoom = static_cast<int>(Sinc::kMaxSpeed) * kVoiceTick + 2 * Sinc::kTaps;
  alignas(16) std::array<float, kRoom> a, b;
  const bool stereo = data_->channels() == 2;
  const int first = static_cast<int>(at_) - Sinc::kBefore;
  const float reach = speed_ * static_cast<float>(n) + std::max(0.0f, speedStep_) * static_cast<float>(n * n);
  fetch(first, std::min(static_cast<int>(reach) + Sinc::kTaps + 2, kRoom), a.data(), b.data());

  float* right = stereo ? r : nullptr;
  auto part = static_cast<float>(at_ - std::floor(at_));
  if (speed_ == 1.0f && speedStep_ == 0.0f && part == 0.0f) {
    std::copy_n(a.data() + Sinc::kBefore, n, l);
    if (stereo) std::copy_n(b.data() + Sinc::kBefore, n, r);
    at_ += n;
  } else {
    const float* table = Sinc::shared().table(speed_);
    const double base = at_ - static_cast<double>(static_cast<int>(at_));
    double at = base;
    for (int k = 0; k < n; ++k) {
      const int whole = static_cast<int>(at);
      const auto w = Sinc::weights(table, static_cast<float>(at - whole));
      l[k] = w.apply(a.data() + Sinc::kBefore + whole);
      if (stereo) r[k] = w.apply(b.data() + Sinc::kBefore + whole);
      speed_ += speedStep_;
      at += static_cast<double>(speed_);
    }
    at_ += at - base;
  }
  if (filtered_) filter_.process(l, right, n);
  const float* source = stereo ? r : l;
  for (int k = 0; k < n; ++k) {
    const float step = static_cast<float>(k + 1);
    const float x = l[k], y = source[k];
    l[k] = x * (ampL_ + ampStepL_ * step);
    r[k] = y * (ampR_ + ampStepR_ * step);
  }
  ampL_ += ampStepL_ * static_cast<float>(n);
  ampR_ += ampStepR_ * static_cast<float>(n);

  const ZoneSpec& zone = zone_->spec();
  if (zone.loopEnd > zone.loopStart && at_ >= zone.loopEnd) {
    at_ = zone.loopStart + std::fmod(at_ - zone.loopStart, static_cast<double>(zone.loopEnd - zone.loopStart));
    looped_ = true;
  }
}

bool SampleVoice::render(float* l, float* r, int n, const ChannelMotion& motion) {
  int i = 0;
  while (i < n) {
    if (left_ == 0) {
      if (ending_) {
        std::fill(l + i, l + n, 0.0f);
        std::fill(r + i, r + n, 0.0f);
        return false;
      }
      if (fresh_) {
        control(motion, i, 0.0f);
        fresh_ = false;
      }
      control(motion, i + kVoiceTick, kVoiceTickSeconds);
      left_ = kVoiceTick;
    }
    const int m = std::min(n - i, left_);
    piece(l + i, r + i, m);
    i += m;
    left_ -= m;
  }
  return !(ending_ && left_ == 0);
}

}  // namespace ressoa
