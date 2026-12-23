#include "simple_notes.h"

#include "events.h"

namespace ressoa {

namespace {
bool valid(int channel) { return channel >= 0 && channel < kChannels; }
const float kReleaseFall = std::exp(-1.0f / (0.060f * kSampleRateF));
const float kSilenceFall = std::exp(-1.0f / (0.004f * kSampleRateF));
const float kSnapFall = std::exp(-1.0f / (0.003f * kSampleRateF));
}  // namespace

void SimpleNotes::setInstrument(int channel, const Instrument* instrument) {
  if (valid(channel)) instruments_[static_cast<size_t>(channel)] = instrument;
}

void SimpleNotes::start(const NoteStart& note) {
  if (!valid(note.channel)) return;
  Voice* pick = &voices_[0];
  for (auto& v : voices_) {
    if (legato_[static_cast<size_t>(note.channel)] && v.channel == note.channel && v.held) {
      v.id = note.id;
      v.to = note.pitch;
      v.glide = (v.to - v.pitch) / (0.060f * kSampleRateF);
      return;
    }
    if (pick->channel >= 0 && (v.channel < 0 || v.level < pick->level)) pick = &v;
  }
  *pick = {note.id, note.channel, true, note.pitch, note.pitch, 0.0f, note.velocity, 1.0f, 1.0f, 1.0f, 0.0, 0.0, 0};
}

void SimpleNotes::release(int channel, int32_t id) {
  for (auto& v : voices_) {
    if (v.channel != channel || v.id != id || !v.held) continue;
    v.held = false;
    v.fall = kReleaseFall;
  }
}

void SimpleNotes::releaseAll(int channel) {
  for (auto& v : voices_) {
    if (v.channel == channel && v.held) release(channel, v.id);
  }
}

void SimpleNotes::silence(int channel) {
  for (auto& v : voices_) {
    if (v.channel < 0 || (channel >= 0 && v.channel != channel)) continue;
    v.held = false;
    v.fall = kSilenceFall;
  }
}

void SimpleNotes::slide(int channel, int32_t id, float pitch, float seconds) {
  for (auto& v : voices_) {
    if (v.channel != channel || v.id != id) continue;
    v.to = pitch;
    v.glide = (pitch - v.pitch) / std::max(1.0f, seconds * kSampleRateF);
  }
}

void SimpleNotes::setBend(int channel, float semitones) {
  if (valid(channel)) bend_[static_cast<size_t>(channel)] = semitones;
}
void SimpleNotes::setModulation(int, float) {}
void SimpleNotes::setLegato(int channel, bool on) {
  if (valid(channel)) legato_[static_cast<size_t>(channel)] = on;
}
void SimpleNotes::setBeat(double, double) {}

void SimpleNotes::render(std::array<BusBlock, kChannels>& out, std::array<bool, kChannels>& active, int frames) {
  for (auto& v : voices_) {
    if (v.channel < 0) continue;
    const auto at = static_cast<size_t>(v.channel);
    active[at] = true;
    auto& bus = out[at];
    for (int i = 0; i < frames; ++i) {
      if (v.pitch != v.to) {
        v.pitch += v.glide;
        if ((v.glide >= 0.0f) == (v.pitch >= v.to)) v.pitch = v.to;
      }
      const float rise = smoothstep(static_cast<float>(v.age) * (1.0f / 96.0f));
      const auto wave = static_cast<float>(std::sin(kTwoPi * v.phase));
      const float y = 0.25f * v.velocity * v.level * (wave * rise + 0.5f * v.snap);
      bus.l[static_cast<size_t>(i)] += y;
      bus.r[static_cast<size_t>(i)] += y;
      if (v.age % 16 == 0) v.step = midiToHz(static_cast<double>(v.pitch + bend_[at])) / kSampleRate;
      v.phase += v.step;
      v.phase -= std::floor(v.phase);
      v.level *= v.fall;
      v.snap *= kSnapFall;
      ++v.age;
    }
    if (v.level < 1.0e-5f) v.channel = -1;
  }
}

int SimpleNotes::sounding() const {
  int n = 0;
  for (const auto& v : voices_) n += v.channel >= 0;
  return n;
}

bool SimpleNotes::uses(const Instrument* instrument) const {
  return std::find(instruments_.begin(), instruments_.end(), instrument) != instruments_.end();
}

void SimpleNotes::describe(Snapshot& shot) const {
  for (const auto& v : voices_) {
    if (v.channel < 0 || shot.count >= Snapshot::kMax) continue;
    const float age = static_cast<float>(v.age) / kSampleRateF;
    const auto hz = static_cast<float>(midiToHz(static_cast<double>(v.pitch + bend_[static_cast<size_t>(v.channel)])));
    shot.items[static_cast<size_t>(shot.count++)] = {
        v.id, static_cast<int16_t>(v.channel), 0, hz, v.velocity * v.level, 0.0f, v.held ? age : -age};
  }
}

}  // namespace ressoa
