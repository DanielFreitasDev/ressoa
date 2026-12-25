#include "mixer.h"

#include "fx_common.h"

namespace ressoa {

namespace {
constexpr float kBassHz = 120.0f, kTrebleHz = 5000.0f, kShelfQ = 0.7071f;
constexpr float kShakeQ = 1.4f;  // pouco menos de uma oitava em volta do ponto da caixinha
constexpr float kInaudible = 1.0e-4f;  // -80 dBFS
}  // namespace

Mixer::Rack::Rack() {
  reverb.setSize(0.5f);
  reverb.setDamp(0.5f);
  reverb.setPreDelay(0.012f);
  delay.setPingPong(1.0f);
}

void Mixer::Rack::clear() {
  toReverb.clear();
  toDelay.clear();
  toChorus.clear();
}

void Mixer::Rack::hear(const Channel& channel) {
  if (channel.feedsReverb()) reverb.wake();
  if (channel.feedsDelay()) delay.wake();
  if (channel.feedsChorus()) chorus.wake();
}

void Mixer::Rack::hear(const PieceSends::Group& pieces) {
  if (pieces.reverbFed) reverb.wake();
  if (pieces.delayFed) delay.wake();
  if (pieces.chorusFed) chorus.wake();
}

void Mixer::Rack::process(Bus out, int n) {
  reverb.process(toReverb.l.data(), toReverb.r.data(), out.l, out.r, n);
  delay.process(toDelay.l.data(), toDelay.r.data(), out.l, out.r, n);
  chorus.process(toChorus.l.data(), toChorus.r.data(), out.l, out.r, n);
}

void Mixer::Rack::empty() {
  if (reverb.tail()) reverb.clear();
  if (delay.tail()) delay.clear();
  if (chorus.tail()) chorus.clear();
}

Mixer::Mixer() : musicDb_(perControl(0.03f, 0.0)), songDb_(perControl(0.03f, 0.0)) {
  musicGain_.jump(1.0f);
  room_.jump(1.0f);
  duck_.setDepth(1.0f);
  duck_.clear();
  glue_.setAttack(12.0f);
  glue_.setRelease(160.0f);
  glue_.setKnee(10.0f);
  tone_.setEnabled(EqBand::LowShelf, true);
  tone_.setEnabled(EqBand::HighShelf, true);
  tone_.setEnabled(EqBand::Bell1, true);
  retime();
}

void Mixer::setMaster(MasterParam param, float value) {
  if (!std::isfinite(value)) return;
  switch (param) {
    case MasterParam::ReverbSize: music_.reverb.setSize(value); break;
    case MasterParam::ReverbDamp: music_.reverb.setDamp(value); break;
    case MasterParam::DelayBeats:
      delayBeats_ = static_cast<double>(within(value, 0.01f, 16.0f));
      retime();
      break;
    case MasterParam::DelayFeedback: music_.delay.setFeedback(value); break;
    case MasterParam::Glue: {
      const float glue = within(value, 0.0f, 1.0f);
      glue_.setThreshold(-12.0f - 12.0f * glue);
      glue_.setRatio(1.0f + 2.0f * glue);
      glue_.setAutoMakeup(glue > 0.0f);
      break;
    }
    case MasterParam::MonoBass: monoBass_.setEnabled(value >= 0.5f); break;
    case MasterParam::GainDb:
      songDb_.set(static_cast<double>(within(value, -24.0f, 24.0f)));
      settleGain();
      break;
    case MasterParam::Count: break;
  }
}

// Com a música em silêncio não há o que suavizar, e a rampa comeria o ataque da primeira nota.
void Mixer::settleGain() {
  if (!musicFaded()) return;
  musicDb_.jump(musicDb_.target());
  songDb_.jump(songDb_.target());
  musicGain_.jump(dbToGain(static_cast<float>(musicDb_.value() + songDb_.value())));
}

void Mixer::setOutput(OutputParam param, float value) {
  if (!std::isfinite(value)) return;
  switch (param) {
    case OutputParam::BassDb: tone_.setBand(EqBand::LowShelf, kBassHz, value, kShelfQ); break;
    case OutputParam::TrebleDb: tone_.setBand(EqBand::HighShelf, kTrebleHz, value, kShelfQ); break;
    case OutputParam::DjFilter: dj_.setPosition(value); break;
    case OutputParam::SpeakerLowHz: harmonics_.setLimitHz(value); break;
    case OutputParam::BassHarmonics: harmonics_.setAmount(value); break;
    case OutputParam::MusicGainDb:
      musicDb_.set(static_cast<double>(within(value, -60.0f, 24.0f)));
      settleGain();
      break;
    case OutputParam::ShakeHz:
      shakeHz_ = value;
      tone_.setBand(EqBand::Bell1, shakeHz_, shakeDb_, kShakeQ);
      break;
    case OutputParam::ShakeDb:
      shakeDb_ = value;
      tone_.setBand(EqBand::Bell1, shakeHz_, shakeDb_, kShakeQ);
      break;
    case OutputParam::Count: break;
  }
}

void Mixer::settleOutput() {
  tone_.clear();
  dj_.clear();
  harmonics_.clear();
}

void Mixer::emptyRoom() { music_.empty(); }

void Mixer::setBeat(double seconds) {
  if (seconds == beat_) return;
  beat_ = seconds;
  retime();
}

void Mixer::retime() {
  delaySeconds_ = static_cast<float>(std::min(delayBeats_ * beat_, static_cast<double>(Delay::kMaxSeconds)));
  music_.delay.setTime(delaySeconds_);
  live_.delay.setTime(static_cast<float>(std::min(0.75 * beat_, static_cast<double>(Delay::kMaxSeconds))));
  // O som volta antes do próximo bumbo, mesmo nas músicas rápidas.
  duck_.setRelease(static_cast<float>(std::clamp(beat_ * 500.0, 80.0, 220.0)));
}

void Mixer::tick(float gate) {
  for (size_t i = 0; i < channels_.size(); ++i) channels_[i].tick(i < static_cast<size_t>(kTracks) ? gate : 1.0f);
  const bool steady = musicDb_.settled() && songDb_.settled();
  musicGain_.next(steady ? musicGain_.to : dbToGain(static_cast<float>(musicDb_.next() + songDb_.next())));
}

MixBus Mixer::begin(Bus dry) {
  music_.clear();
  live_.clear();
  return live_.bus(dry);
}

PieceSends Mixer::pieces(int at, int n) {
  PieceSends out;
  out.music = music_.pieces();
  out.live = live_.pieces();
  for (size_t i = 0; i < channels_.size(); ++i) {
    out.from[i] = channels_[i].fader(at);
    out.to[i] = channels_[i].fader(at + n - 1);
  }
  return out;
}

void Mixer::hear(const PieceSends& pieces) {
  music_.hear(pieces.music);
  live_.hear(pieces.live);
}

void Mixer::process(Voices& voices, const Heard& heard, Bus out, int at, int n) {
  // O abaixamento é um só, calculado sobre um som constante: cada faixa usa a parte que pediu.
  duckEnvelope_.l.fill(1.0f);
  duck_.process(duckEnvelope_.bus(), n);
  const float* duck = duckEnvelope_.l.data();

  musicOut_.clear();
  bool awake = music_.tail();
  const MixBus musicBus = music_.bus(musicOut_.bus());
  for (size_t i = 0; i < static_cast<size_t>(kTracks); ++i) {
    channels_[i].process(voices[i].bus(), heard[i], duck, musicBus, at, n);
    music_.hear(channels_[i]);
    awake = awake || !channels_[i].asleep();
  }
  float peak = 0.0f;
  if (awake) {
    const Bus m = musicOut_.bus();
    if (!awake_) {
      // A cola que parou em um trecho forte voltaria ainda apertada por ele, e a primeira nota sairia fraca.
      monoBass_.clear();
      glue_.clear();
    }
    if (room_.still() && room_.to == 1.0f) {
      music_.process(m, n);
    } else {
      roomOut_.clear();
      const Bus room = roomOut_.bus();
      music_.process(room, n);
      for (int i = 0; i < n; ++i) {
        const float g = room_.at(at + i);
        m.l[i] += room.l[i] * g;
        m.r[i] += room.r[i] * g;
      }
    }
    monoBass_.process(m, n);
    glue_.process(m, n);
    for (int i = 0; i < n; ++i) {
      const float g = musicGain_.at(at + i);
      peak = std::max(peak, std::max(std::abs(m.l[i]), std::abs(m.r[i])));
      out.l[i] += m.l[i] * g;
      out.r[i] += m.r[i] * g;
    }
  }
  awake_ = awake;
  faded_ = peak > kInaudible ? 0 : std::min(faded_ + n, 1 << 24);

  const MixBus liveBus = live_.bus(out);
  for (size_t i = static_cast<size_t>(kTracks); i < channels_.size(); ++i) {
    channels_[i].process(voices[i].bus(), heard[i], duck, liveBus, at, n);
    live_.hear(channels_[i]);
  }
  live_.process(out, n);

  tone_.process(out, n);
  dj_.process(out, n);
}

bool Mixer::asleep() const {
  for (const auto& c : channels_) {
    if (!c.asleep()) return false;
  }
  return !music_.tail() && !live_.tail();
}

bool Mixer::musicFaded() const {
  const float gap = 0.1f + (music_.delay.tail() ? delaySeconds_ : 0.0f);
  return static_cast<float>(faded_) > gap * kSampleRateF;
}

}  // namespace ressoa
