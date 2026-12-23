#include "voice_pool.h"

#include <cmath>

#include "engine.h"

namespace ressoa {

namespace {

constexpr float kLeaveSeconds = 0.005f;
constexpr float kSilence = 1.0e-5f;  // -100 dBFS
constexpr int kQuietFrames = 24000;  // meio segundo de silêncio encerra o que só decai
constexpr float kPeakHold = 0.030f;  // o medidor desce devagar: num grave, um bloco pode cair todo perto do zero
constexpr int kNewborn = 1440;       // 30 ms em que uma nota nova não cede a vez

bool valid(int channel) { return channel >= 0 && channel < kChannels; }

MonoMode monoOf(const Instrument& instrument) {
  return instrument.kind() == Instrument::Kind::Synth ? instrument.patch()->mono : instrument.settings().mono;
}
float glideOf(const Instrument& instrument) {
  return instrument.kind() == Instrument::Kind::Synth ? instrument.patch()->glide : instrument.settings().glide;
}

}  // namespace

VoicePool::VoicePool(uint64_t seed) : slots_(std::make_unique<std::array<Slot, kSlots>>()), rng_(seed) {}

VoicePool::~VoicePool() {
  for (auto& slot : *slots_) drop(slot);
}

template <class Each>
void VoicePool::each(int channel, Each&& what) {
  for (auto& slot : *slots_) {
    if (slot.state != Slot::State::Free && (channel < 0 || slot.channel == channel)) what(slot);
  }
}

void VoicePool::setInstrument(int channel, const Instrument* instrument) {
  if (!valid(channel)) return;
  auto& c = channels_[static_cast<size_t>(channel)];
  if (c.instrument == instrument) return;
  c.instrument = instrument;
  c.pressedCount = 0;
}

void VoicePool::drop(Slot& slot) {
  if (slot.state == Slot::State::Free) return;
  if (slot.sampled) slot.sample.finish();
  slot.state = Slot::State::Free;
  slot.instrument = nullptr;
}

void VoicePool::leave(Slot& slot) {
  if (slot.state == Slot::State::Leaving) return;
  slot.state = Slot::State::Leaving;
  slot.fade = 1.0f;
}

void VoicePool::letGo(Slot& slot) {
  if (slot.state != Slot::State::Held) return;
  slot.state = Slot::State::Released;
  if (slot.oneShot) return;
  if (slot.sampled)
    slot.sample.release();
  else
    slot.synth.release();
}

void VoicePool::glide(Slot& slot, float pitch, float seconds) {
  if (slot.sampled)
    slot.sample.glide(pitch, seconds);
  else
    slot.synth.glide(pitch, seconds);
}

// Um lugar para a nota nova. Com 64 soando, sai a que menos faz falta: a mais fraca, de preferência já solta.
VoicePool::Slot* VoicePool::acquire() {
  int alive = 0;
  Slot* victim = nullptr;
  float least = 0.0f;
  for (auto& slot : *slots_) {
    if (slot.state != Slot::State::Held && slot.state != Slot::State::Released) continue;
    ++alive;
    const bool newborn = clock_ - slot.born < kNewborn;
    const float worth = (slot.peak() + 1.0e-6f) * (slot.state == Slot::State::Held ? 1.0f : 0.3f) * (newborn ? 100.0f : 1.0f);
    // No empate, a mais antiga.
    if (victim == nullptr || worth < least || (worth == least && slot.born < victim->born)) {
      victim = &slot;
      least = worth;
    }
  }
  if (alive >= kVoices) leave(*victim);

  Slot* last = nullptr;
  for (auto& slot : *slots_) {
    if (slot.state == Slot::State::Free) return &slot;
    if (slot.state == Slot::State::Leaving && (last == nullptr || slot.fade * slot.peak() < last->fade * last->peak())) last = &slot;
  }
  // Mais de 32 trocas em 5 ms: quem já quase sumiu cede o lugar.
  if (last != nullptr) drop(*last);
  return last;
}

VoicePool::Slot* VoicePool::newest(int channel, const Instrument* instrument) {
  Slot* found = nullptr;
  each(channel, [&](Slot& slot) {
    if (slot.state == Slot::State::Held && slot.instrument == instrument && (found == nullptr || slot.born >= found->born)) found = &slot;
  });
  return found;
}

void VoicePool::press(Channel& channel, const Pressed& note) {
  auto& list = channel.pressed;
  if (channel.pressedCount == static_cast<int>(list.size())) {
    std::move(list.begin() + 1, list.end(), list.begin());
    --channel.pressedCount;
  }
  list[static_cast<size_t>(channel.pressedCount++)] = note;
}

void VoicePool::adopt(Slot& slot, const NoteStart& note, const Instrument& instrument) {
  slot.state = Slot::State::Held;
  slot.channel = static_cast<int16_t>(note.channel);
  slot.id = note.id;
  slot.instrument = &instrument;
  slot.born = clock_;
  slot.gain = slot.left = slot.right = 1.0f;
  slot.choke = 0;
  slot.oneShot = slot.decays = false;
  slot.bends = true;
  slot.peakL = slot.peakR = 0.0f;
  slot.fade = 1.0f;
  slot.quiet = 0;
  slot.sends = {};
}

void VoicePool::start(const NoteStart& note) {
  if (!valid(note.channel) || !std::isfinite(note.pitch) || !std::isfinite(note.velocity)) return;
  auto& channel = channels_[static_cast<size_t>(note.channel)];
  const Instrument* instrument = channel.instrument;
  const float velocity = std::clamp(note.velocity, 0.0f, 1.0f);
  if (instrument == nullptr || velocity <= 0.0f) return;
  release(note.channel, note.id);  // o mesmo número de novo: a nota antiga ficaria presa para sempre
  NoteStart safe = note;
  safe.pitch = std::clamp(note.pitch, -24.0f, 160.0f);
  if (instrument->kind() == Instrument::Kind::Kit) {
    beginPiece(safe, *instrument, velocity);
    return;
  }

  const MonoMode mono = channel.legato ? MonoMode::Legato : monoOf(*instrument);
  if (mono == MonoMode::Poly) {
    begin(safe, *instrument, velocity);
    return;
  }
  Slot* playing = newest(note.channel, instrument);
  if (playing == nullptr) channel.pressedCount = 0;
  press(channel, {safe.id, safe.pitch, velocity});
  const float seconds = glideOf(*instrument);
  if (playing != nullptr && mono == MonoMode::Legato) {
    glide(*playing, safe.pitch, seconds);
    if (playing->sampled)
      playing->sample.accent(velocity);
    else
      playing->synth.accent(velocity);
    playing->id = safe.id;
    return;
  }
  const float from = playing != nullptr ? (playing->sampled ? playing->sample.pitch() : playing->synth.pitch()) : safe.pitch;
  each(note.channel, [&](Slot& slot) {
    if (slot.instrument == instrument) leave(slot);
  });
  if (!begin(safe, *instrument, velocity) || playing == nullptr) return;
  Slot* fresh = newest(note.channel, instrument);
  if (fresh->sampled)
    fresh->sample.slideFrom(from, seconds);
  else
    fresh->synth.slideFrom(from, seconds);
}

bool VoicePool::begin(const NoteStart& note, const Instrument& instrument, float velocity) {
  Instrument::Held held;
  if (instrument.kind() == Instrument::Kind::Samples) {
    held = instrument.hold(note.pitch, velocity);
    if (held.zone == nullptr) return false;  // nenhuma gravação carregada: a nota fica muda
  }
  Slot* slot = acquire();
  if (slot == nullptr) {
    if (held.zone != nullptr) held.zone->letGo();
    return false;
  }
  adopt(*slot, note, instrument);
  slot->sampled = held.zone != nullptr;
  if (slot->sampled) {
    const SampleSettings& s = instrument.settings();
    slot->sample.start(*held.zone, *held.data, s, note.pitch, velocity);
  } else {
    const Patch& p = *instrument.patch();
    slot->synth.start(p, note.pitch, velocity, note.seconds, (static_cast<uint64_t>(rng_.next()) << 32) | rng_.next());
    slot->oneShot = p.oneShot;
    slot->decays = p.decays;
  }
  return true;
}

bool VoicePool::beginPiece(const NoteStart& note, const Instrument& instrument, float velocity) {
  const int drum = static_cast<int>(std::lround(note.pitch));
  const KitPiece* piece = instrument.piece(drum);
  if (piece == nullptr) return false;
  if (piece->choke != 0) {
    each(note.channel, [&](Slot& slot) {
      if (slot.choke == piece->choke && slot.instrument == &instrument) leave(slot);
    });
  }
  // A fração do número da peça afina o golpe: o bumbo de uma música pode acompanhar o tom dela.
  const float detune = note.pitch - static_cast<float>(drum);
  Instrument::Held held;
  if (piece->patch == nullptr) {
    held = instrument.hold(*piece, velocity, channels_[static_cast<size_t>(note.channel)].strikes[static_cast<size_t>(drum)]++);
    if (held.zone == nullptr) return false;
  }
  Slot* slot = acquire();
  if (slot == nullptr) {
    if (held.zone != nullptr) held.zone->letGo();
    return false;
  }
  adopt(*slot, note, instrument);
  slot->choke = static_cast<int16_t>(piece->choke);
  // A curva de altura da faixa afina o bumbo com a harmonia; caixa e pratos não têm nota para acompanhar.
  slot->bends = drum == 35 || drum == 36;
  slot->gain = piece->gain;
  slot->left = std::min(1.0f, 1.0f - piece->pan);
  slot->right = std::min(1.0f, 1.0f + piece->pan);
  slot->sampled = held.zone != nullptr;
  if (slot->sampled) {
    const SampleSettings& s = instrument.settings();
    slot->sample.start(*held.zone, *held.data, s, held.zone->spec().root + detune, velocity);
    slot->oneShot = slot->decays = true;
  } else {
    const Patch& p = *piece->patch;
    slot->gain *= instrument.settings().gain;
    slot->synth.start(p, piece->note + detune, velocity, note.seconds, (static_cast<uint64_t>(rng_.next()) << 32) | rng_.next());
    // Quem toca bateria solta a tecla na hora: só a peça que sustenta de propósito obedece.
    slot->oneShot = p.oneShot || p.amp.sustain <= 0.0f;
    slot->decays = p.decays;
    slot->sends = {p.sendReverb, p.sendDelay, p.sendChorus};
  }
  return true;
}

void VoicePool::release(int channel, int32_t id) {
  if (!valid(channel)) return;
  auto& c = channels_[static_cast<size_t>(channel)];
  for (int i = 0; i < c.pressedCount; ++i) {
    if (c.pressed[static_cast<size_t>(i)].id != id) continue;
    std::move(c.pressed.begin() + i + 1, c.pressed.begin() + c.pressedCount, c.pressed.begin() + i);
    --c.pressedCount;
    break;
  }
  each(channel, [&](Slot& slot) {
    if (slot.id != id || slot.state != Slot::State::Held) return;
    if (c.pressedCount > 0 && slot.instrument == c.instrument) {
      const Pressed& back = c.pressed[static_cast<size_t>(c.pressedCount - 1)];
      slot.id = back.id;
      glide(slot, back.pitch, glideOf(*c.instrument));
      return;
    }
    letGo(slot);
  });
}

void VoicePool::releaseAll(int channel) {
  if (!valid(channel)) return;
  channels_[static_cast<size_t>(channel)].pressedCount = 0;
  each(channel, [&](Slot& slot) { letGo(slot); });
}

void VoicePool::silence(int channel) {
  if (channel >= kChannels) return;
  for (int i = 0; i < kChannels; ++i) {
    if (channel < 0 || channel == i) channels_[static_cast<size_t>(i)].pressedCount = 0;
  }
  each(channel, [&](Slot& slot) { leave(slot); });
}

void VoicePool::slide(int channel, int32_t id, float pitch, float seconds) {
  if (!valid(channel) || !std::isfinite(pitch)) return;
  auto& c = channels_[static_cast<size_t>(channel)];
  for (int i = 0; i < c.pressedCount; ++i) {
    if (c.pressed[static_cast<size_t>(i)].id == id) c.pressed[static_cast<size_t>(i)].pitch = pitch;
  }
  each(channel, [&](Slot& slot) {
    if (slot.id == id && slot.state == Slot::State::Held && slot.instrument->kind() != Instrument::Kind::Kit) {
      glide(slot, std::clamp(pitch, -24.0f, 160.0f), seconds);
    }
  });
}

void VoicePool::setBend(int channel, float semitones) {
  if (valid(channel) && std::isfinite(semitones))
    channels_[static_cast<size_t>(channel)].bend.set(static_cast<double>(std::clamp(semitones, -48.0f, 48.0f)));
}

void VoicePool::setModulation(int channel, float amount) {
  if (valid(channel) && std::isfinite(amount))
    channels_[static_cast<size_t>(channel)].wheel.set(static_cast<double>(std::clamp(amount, 0.0f, 1.0f)));
}

void VoicePool::setLegato(int channel, bool on) {
  if (!valid(channel)) return;
  auto& c = channels_[static_cast<size_t>(channel)];
  if (c.legato == on) return;
  c.legato = on;
  c.pressedCount = 0;
}

void VoicePool::setBeat(double beatsPerSecond, double beat) {
  if (!std::isfinite(beatsPerSecond) || !std::isfinite(beat)) return;
  beatsPerSecond_ = std::clamp(beatsPerSecond, 0.0, 20.0);
  beat_ = beat;
}

OwnSends VoicePool::sends(int channel) const {
  const Instrument* instrument = valid(channel) ? channels_[static_cast<size_t>(channel)].instrument : nullptr;
  return instrument != nullptr ? instrument->sends() : OwnSends{};
}

bool VoicePool::mix(Slot& slot, BusBlock& out, int frames, PieceSends* pieces) {
  float* l = voice_.l.data();
  float* r = voice_.r.data();
  ChannelMotion motion = motion_[static_cast<size_t>(slot.channel)];
  if (!slot.bends) motion.bendFrom = motion.bendTo = 0.0f;
  bool alive = slot.sampled ? slot.sample.render(l, r, frames, motion) : slot.synth.render(l, r, frames, motion, scratch_);
  // Uma conta que explodiu fica nos filtros para sempre: a última amostra basta para descobrir.
  if (!(std::abs(l[frames - 1]) < 100.0f && std::abs(r[frames - 1]) < 100.0f)) return false;

  if (slot.state == Slot::State::Leaving) {
    constexpr float step = 1.0f / (kLeaveSeconds * kSampleRateF);
    for (int i = 0; i < frames; ++i) {
      slot.fade = std::max(0.0f, slot.fade - step);
      const float g = smoothstep(slot.fade);
      l[i] *= g;
      r[i] *= g;
    }
    alive = alive && slot.fade > 0.0f;
  }
  const float gl = slot.gain * slot.left, gr = slot.gain * slot.right;
  float peakL = 0.0f, peakR = 0.0f;
  for (int i = 0; i < frames; ++i) {
    l[i] *= gl;
    r[i] *= gr;
    peakL = std::max(peakL, std::abs(l[i]));
    peakR = std::max(peakR, std::abs(r[i]));
    out.l[static_cast<size_t>(i)] += l[i];
    out.r[static_cast<size_t>(i)] += r[i];
  }
  if (pieces != nullptr) {
    PieceSends::Group& to = pieces->of(slot.channel);
    const float from = pieces->from[static_cast<size_t>(slot.channel)];
    const float slope = (pieces->to[static_cast<size_t>(slot.channel)] - from) / static_cast<float>(std::max(1, frames - 1));
    const auto send = [&](const Bus& bus, float amount, bool& fed) {
      if (amount <= 0.0f) return;
      fed = true;
      for (int i = 0; i < frames; ++i) {
        const float g = amount * (from + slope * static_cast<float>(i));
        bus.l[i] += l[i] * g;
        bus.r[i] += r[i] * g;
      }
    };
    send(to.reverb, slot.sends.reverb, to.reverbFed);
    send(to.delay, slot.sends.delay, to.delayFed);
    send(to.chorus, slot.sends.chorus, to.chorusFed);
  }
  const float keep = 1.0f - static_cast<float>(frames) / (kPeakHold * kSampleRateF);
  slot.peakL = std::max(peakL, slot.peakL * keep);
  slot.peakR = std::max(peakR, slot.peakR * keep);
  slot.quiet = std::max(peakL, peakR) < kSilence ? slot.quiet + frames : 0;
  const bool finite = slot.decays || slot.oneShot || slot.state != Slot::State::Held;
  if (finite && slot.quiet > kQuietFrames && (slot.sampled || !slot.synth.attacking())) return false;
  return alive;
}

void VoicePool::render(std::array<BusBlock, kChannels>& out, std::array<bool, kChannels>& active, int frames, PieceSends* pieces) {
  if (frames <= 0 || frames > kMaxBlock) return;
  for (size_t c = 0; c < channels_.size(); ++c) {
    auto& channel = channels_[c];
    ChannelMotion& m = motion_[c];
    m.bendFrom = static_cast<float>(channel.bend.value());
    m.wheelFrom = static_cast<float>(channel.wheel.value());
    for (int i = 0; i < frames && !channel.bend.settled(); ++i) channel.bend.next();
    for (int i = 0; i < frames && !channel.wheel.settled(); ++i) channel.wheel.next();
    m.bendTo = static_cast<float>(channel.bend.value());
    m.wheelTo = static_cast<float>(channel.wheel.value());
    m.beat = beat_;
    m.beatsPerSample = beatsPerSecond_ / kSampleRate;
    m.frames = frames;
    m.clock = clock_;
  }
  for (auto& slot : *slots_) {
    if (slot.state == Slot::State::Free) continue;
    active[static_cast<size_t>(slot.channel)] = true;
    if (!mix(slot, out[static_cast<size_t>(slot.channel)], frames, pieces)) drop(slot);
  }
  beat_ += beatsPerSecond_ * frames / kSampleRate;
  clock_ += frames;
}

int VoicePool::sounding() const {
  int n = 0;
  for (const auto& slot : *slots_) n += slot.state != Slot::State::Free;
  return n;
}

bool VoicePool::uses(const Instrument* instrument) const {
  for (const auto& channel : channels_) {
    if (channel.instrument == instrument) return true;
  }
  for (const auto& slot : *slots_) {
    if (slot.state != Slot::State::Free && slot.instrument == instrument) return true;
  }
  return false;
}

void VoicePool::describe(Snapshot& shot) const {
  const int first = std::clamp(shot.count, 0, Snapshot::kMax);
  int count = first;
  for (const auto& slot : *slots_) {
    if (slot.state == Slot::State::Free || slot.state == Slot::State::Leaving || slot.peak() < 1.0e-4f) continue;
    int at = count;
    if (count == Snapshot::kMax) {  // não cabem todas: ficam as mais fortes
      at = -1;
      float weakest = slot.peak();
      for (int i = first; i < count; ++i) {
        if (shot.items[static_cast<size_t>(i)].level >= weakest) continue;
        weakest = shot.items[static_cast<size_t>(i)].level;
        at = i;
      }
      if (at < 0) continue;
    } else {
      ++count;
    }
    const float age = static_cast<float>(clock_ - slot.born) / kSampleRateF;
    const bool pitched = !(slot.sampled && slot.instrument->kind() == Instrument::Kind::Kit);
    Sounding& s = shot.items[static_cast<size_t>(at)];
    s.id = slot.id;
    s.channel = slot.channel;
    s.shape = static_cast<int16_t>(slot.instrument->shape());
    s.hz = pitched ? static_cast<float>(slot.sampled ? slot.sample.hz() : slot.synth.hz()) : 0.0f;  // pratos e palmas não têm nota
    s.level = slot.peak();
    s.pan = (slot.peakR - slot.peakL) / slot.peak();
    s.age = slot.state == Slot::State::Held ? age : -std::max(age, 1.0e-3f);
  }
  shot.count = count;
}

}  // namespace ressoa
