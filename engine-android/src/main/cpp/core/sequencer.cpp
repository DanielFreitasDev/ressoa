#include "sequencer.h"

#include <climits>

#include "limiter.h"

namespace ressoa {

namespace {
constexpr float kControlSeconds = static_cast<float>(kControlFrames) / kSampleRateF;
constexpr float kPauseFade = 0.040f, kResumeFade = 0.030f;
constexpr float kRoomFade = 0.5f;  // a sala e o eco, depois de uma pausa
constexpr int64_t kLongestTail = static_cast<int64_t>(12.0 * kSampleRate);
constexpr float kSlide = 0.030f;
constexpr int64_t kExit = static_cast<int64_t>(kLeaveSeconds * kSampleRate) + kControlFrames;
bool isKick(int pitch) { return pitch == 35 || pitch == 36; }
}  // namespace

void Sequencer::push(int64_t now, EventType type, int channel, int id, float a, float b, float c) {
  events_.push({now + Limiter::kLatency, static_cast<int32_t>(type), channel, id, a, b, c});
}

double Sequencer::tickNow(int64_t now) const {
  if (score_ == nullptr) return 0.0;
  return std::min(score_->tickAt(songAt(now)), static_cast<double>(score_->length));
}

// ---- comandos ----

const Score* Sequencer::load(int64_t now, const Score* score) {
  hush(now);
  const Score* old = score_;
  score_ = score;
  phase_ = Phase::Stopped;
  loopFrom_ = loopTo_ = 0;
  repeat_ = 0;
  dropAsked_ = false;
  toldSection_ = -1;
  countLeft_ = 0;
  for (int t = 0; t < kTracks; ++t) {
    const auto at = static_cast<size_t>(t);
    const bool used = score != nullptr && at < score->tracks.size();
    for (int c = 0; c < kControls; ++c) {
      const auto control = static_cast<Control>(c);
      const auto k = static_cast<size_t>(c);
      apply(t, control, used ? score->tracks[at].fixed[k] : toInternal(control, 0.0f));
    }
    automated_[at] = used ? score->tracks[at].automated : 0;
    setTrackOn(t, true);
    notes_.setLegato(t, used && score->tracks[at].legato);
  }
  if (score != nullptr) {
    for (int p = 0; p < kMasterParams; ++p) mixer_.setMaster(static_cast<MasterParam>(p), score->master[static_cast<size_t>(p)]);
  }
  rest(0.0);
  return old;
}

void Sequencer::play(int64_t now, int countInBars) {
  if (score_ == nullptr || phase_ == Phase::Playing || phase_ == Phase::CountIn) return;
  roomStep_ = kControlSeconds / kResumeFade;
  if (phase_ == Phase::Paused && gateStep_ < 0.0f && countInBars <= 0) {
    // Mudou de ideia antes de o som sumir: as mesmas notas voltam.
    origin_ = static_cast<double>(now);
    phase_ = Phase::Playing;
    gateStep_ = kControlSeconds / kResumeFade;
    return;
  }
  hush(now);
  if (phase_ != Phase::Paused && phase_ != Phase::Stopped) rest(0.0);
  origin_ = startAt(now);
  toldSection_ = -1;
  if (countInBars > 0) {
    const double from = score_->tickAt(s0_);
    const auto& bar = score_->bars[static_cast<size_t>(score_->barAt(from))];
    countBeats_ = std::max(1, kTicksPerBeat * 4 * bar.beats / bar.unit / bar.pulse);
    countLeft_ = std::min(countInBars, 4) * countBeats_;
    countBeat_ = bar.pulse * score_->spanAt(from).perTick;
    countStart_ = s0_;
    s0_ -= countLeft_ * countBeat_;
    phase_ = Phase::CountIn;
  } else {
    phase_ = Phase::Playing;
    // Meia amostra de folga: um evento que arredonda para agora ainda não foi tocado.
    place(now, score_->tickAt(s0_ - 0.5 * speed_));
  }
}

void Sequencer::pause(int64_t now) {
  if (phase_ == Phase::CountIn) {
    s0_ = countStart_;
    countLeft_ = 0;
    phase_ = Phase::Paused;
  } else if (phase_ == Phase::Playing) {
    if (openAt_ <= now) s0_ = songAt(now);  // senão, ela nem chegou a começar
    openAt_ = 0;
    gateStep_ = -kControlSeconds / kPauseFade;
    phase_ = Phase::Paused;
  } else if (phase_ == Phase::Ending) {
    // Só a cauda do fim ainda soava: não há o que retomar, e tocar de novo é do começo.
    gateStep_ = -kControlSeconds / kPauseFade;
    phase_ = Phase::Stopped;
    rest(0.0);
  } else {
    return;
  }
  roomStep_ = -kControlSeconds / kRoomFade;
}

void Sequencer::stop(int64_t now, float fadeSeconds) {
  switch (phase_) {
    case Phase::Playing:
    case Phase::Stopping:
      phase_ = Phase::Stopping;
      openAt_ = 0;
      gateStep_ = -kControlSeconds / std::clamp(fadeSeconds, 0.01f, 60.0f);
      break;
    default:
      hush(now);
      phase_ = Phase::Stopped;
      countLeft_ = 0;
      rest(0.0);
      break;
  }
}

void Sequencer::seek(int64_t now, double tick) {
  if (score_ == nullptr || !std::isfinite(tick)) return;
  tick = std::clamp(tick, 0.0, static_cast<double>(score_->length));
  if (loopTo_ > 0 && tick >= loopTo_) tick = loopFrom_;
  if (clockRuns()) {
    if (phase_ == Phase::CountIn) phase_ = Phase::Playing;
    countLeft_ = 0;
    s0_ = score_->samplesAt(tick);
    origin_ = startAt(now);
    place(now, tick);
    if (repeat_ > 0) repeatFrom_ = score_->barAt(tick);
    return;
  }
  hush(now);
  phase_ = phase_ == Phase::Stopped && tick == 0.0 ? Phase::Stopped : Phase::Paused;
  rest(score_->samplesAt(tick));
}

void Sequencer::setSpeed(int64_t now, double speed) {
  if (!std::isfinite(speed)) return;
  anchor(now);
  speed_ = std::clamp(speed, 0.5, 2.0);
}

void Sequencer::setTranspose(int semitones) {
  semitones = std::clamp(semitones, -12, 12);
  if (semitones == transpose_) return;
  transpose_ = semitones;
  for (int i = 0; i < activeCount_; ++i) {
    const auto& a = active_[static_cast<size_t>(i)];
    if (!drums(a.track)) notes_.slide(a.track, a.id, pitchOf(a.track, a.pitch), kSlide);
  }
}

void Sequencer::setLoop(int64_t now, int32_t from, int32_t to) {
  if (score_ == nullptr) return;
  from = std::max(from, 0);
  to = std::min(to, score_->length);
  if (to - from < kShortestLoop) {
    loopFrom_ = loopTo_ = 0;
    return;
  }
  loopFrom_ = from;
  loopTo_ = to;
  if (tickNow(now) >= to) seek(now, from);
}

void Sequencer::setRepeat(int64_t now, int bars) {
  if (score_ == nullptr) return;
  bars = std::clamp(bars, 0, 64);
  if (repeat_ == 0) repeatFrom_ = score_->barAt(tickNow(now) + 0.01);
  repeat_ = bars;
}

void Sequencer::setTrackOn(int track, bool on) {
  if (track < 0 || track >= kTracks) return;
  on_[static_cast<size_t>(track)] = on;
  mixer_.channel(track).setOn(on);
}

void Sequencer::setControl(int track, Control control, float value) {
  if (track < 0 || track >= kTracks || (automated_[static_cast<size_t>(track)] & (1u << static_cast<int>(control))) != 0) return;
  apply(track, control, toInternal(control, value));
}

void Sequencer::apply(int track, Control control, float value) {
  if (control == Control::Bend) notes_.setBend(track, value);
  else if (control == Control::Modulation) notes_.setModulation(track, value);
  else mixer_.channel(track).set(control, value);
}

// ---- posição ----

void Sequencer::rest(double samples) {
  s0_ = samples;
  stale_ = true;
}

// Prepara tudo para continuar de `tick`: solta o que não atravessa esse ponto e retoma o que atravessa, como se a
// música tivesse chegado aqui tocando. Tambor não se retoma: a batida já passou.
void Sequencer::place(int64_t now, double tick) {
  const Score& s = *score_;
  const auto from = static_cast<int32_t>(std::ceil(tick - 1.0e-6));
  note_ = static_cast<size_t>(
      std::lower_bound(s.notes.begin(), s.notes.end(), from, [](const Score::Note& n, int32_t t) { return n.tick < t; }) - s.notes.begin());

  std::array<const Score::Note*, kMaxActive> chased;
  int count = 0;
  std::array<bool, kMaxActive> keep{};
  for (size_t i = note_; i-- > 0 && s.notes[i].tick + s.longest > from;) {
    const auto& n = s.notes[i];
    if (n.end < from + kChase || drums(n.track)) continue;
    bool sounding = false;
    for (int k = 0; k < activeCount_ && !sounding; ++k) {
      const auto& a = active_[static_cast<size_t>(k)];
      sounding = a.track == n.track && a.pitch == n.pitch && a.start == n.tick && a.end == n.end;
      if (sounding) keep[static_cast<size_t>(k)] = true;
    }
    if (!sounding && count < kMaxActive) chased[static_cast<size_t>(count++)] = &n;
  }
  for (int k = activeCount_; k-- > 0;) {
    if (!keep[static_cast<size_t>(k)]) end(now, k, true);
  }
  while (count > 0) begin(now, *chased[static_cast<size_t>(--count)], from);

  const int bar = s.barAt(from);
  const auto& b = s.bars[static_cast<size_t>(bar)];
  bar_ = static_cast<size_t>(bar);
  pulse_ = std::max(0, (from - b.tick + b.pulse - 1) / b.pulse);
  if (b.tick + pulse_ * b.pulse >= s.barEnd(bar)) {
    ++bar_;
    pulse_ = 0;
  }
  section_ = static_cast<size_t>(s.sectionAt(from - 1) + 1);
  const bool onMark = section_ < s.sections.size() && s.sections[section_].tick == from;
  if (!onMark) tellSection(now, static_cast<int>(section_) - 1);
  stale_ = true;
}

void Sequencer::tellSection(int64_t now, int index) {
  if (index == toldSection_) return;
  toldSection_ = index;
  if (index < 0) return;
  const auto& s = score_->sections[static_cast<size_t>(index)];
  push(now, EventType::Section, 0, index, static_cast<float>(s.kind), static_cast<float>(s.tick), 0.0f);
}

int32_t Sequencer::pulseTick() const {
  if (bar_ >= score_->bars.size()) return INT32_MAX;
  const auto& b = score_->bars[bar_];
  return b.tick + pulse_ * b.pulse;
}

int32_t Sequencer::nextTick() const {
  const Score& s = *score_;
  int32_t t = std::min(s.length, pulseTick());
  if (note_ < s.notes.size()) t = std::min(t, s.notes[note_].tick);
  if (section_ < s.sections.size()) t = std::min(t, s.sections[section_].tick);
  if (loopTo_ > 0) t = std::min(t, loopTo_);
  for (int i = 0; i < activeCount_; ++i) t = std::min(t, active_[static_cast<size_t>(i)].end);
  return t;
}

// ---- notas ----

void Sequencer::begin(int64_t now, const Score::Note& n, int32_t from) {
  if (activeCount_ == kMaxActive) {
    int first = 0;
    for (int i = 1; i < activeCount_; ++i) {
      if (active_[static_cast<size_t>(i)].end < active_[static_cast<size_t>(first)].end) first = i;
    }
    end(now, first, true);
  }
  const int32_t id = nextId_;
  nextId_ = nextId_ % 0xFFFFFF + 1;  // cabe em um float, que é como o aviso chega ao Kotlin
  const auto seconds = static_cast<float>((score_->samplesAt(n.end) - score_->samplesAt(from)) / speed_ / kSampleRate);
  const float pitch = pitchOf(n.track, n.pitch);
  notes_.start({id, n.track, pitch, n.velocity, seconds});
  const bool audible = on_[static_cast<size_t>(n.track)];
  active_[static_cast<size_t>(activeCount_++)] = {id, n.tick, n.end, n.track, n.pitch, n.velocity, audible};
  if (!audible) return;
  push(now, EventType::NoteOn, n.track, id, pitch, n.velocity, seconds);
  if (drums(n.track) && isKick(n.pitch)) {
    mixer_.kick();
    push(now, EventType::Kick, n.track, id, n.velocity, 0.0f, 0.0f);
  }
}

void Sequencer::end(int64_t now, int index, bool tell) {
  auto& a = active_[static_cast<size_t>(index)];
  if (tell) notes_.release(a.track, a.id);
  if (a.announced) push(now, EventType::NoteOff, a.track, a.id, pitchOf(a.track, a.pitch), a.velocity, 0.0f);
  a = active_[static_cast<size_t>(--activeCount_)];
}

void Sequencer::silenceTracks(int64_t now) {
  while (activeCount_ > 0) end(now, activeCount_ - 1, false);
  for (int t = 0; t < kTracks; ++t) notes_.silence(t);
}

// Cala as faixas e abre o volume geral de uma vez, para não comer o ataque da próxima nota. Se ele estava baixando, espera as vozes
// saírem: antes disso, elas voltariam junto por um instante.
void Sequencer::hush(int64_t now) {
  silenceTracks(now);
  gateStep_ = 0.0f;
  if (gate_ >= 1.0f || notes_.sounding() == 0) {
    gate_ = 1.0f;
    openAt_ = 0;
  } else if (openAt_ <= now) {
    openAt_ = now + kExit;
  }
}

// ---- eventos ----

int Sequencer::run(int64_t now, int most) {
  while (phase_ == Phase::CountIn) {
    const int64_t at = frameOf(countStart_ - countLeft_ * countBeat_);
    if (at > now) return static_cast<int>(std::min<int64_t>(most, at - now));
    if (countLeft_ > 0) {
      const int beat = (countBeats_ - countLeft_ % countBeats_) % countBeats_;
      click(beat == 0);
      push(now, EventType::Beat, -1, beat, static_cast<float>(countLeft_), 0.0f, 0.0f);
      --countLeft_;
    } else {
      phase_ = Phase::Playing;
      place(now, score_->tickAt(countStart_ - 0.5 * speed_));
    }
  }
  while (phase_ == Phase::Playing || phase_ == Phase::Stopping) {
    const int32_t tick = nextTick();
    const int64_t at = frameOf(score_->samplesAt(tick));
    if (at > now) return static_cast<int>(std::min<int64_t>(most, at - now));
    dispatch(now, tick);
  }
  return most;
}

// Para onde a música vai em vez de seguir em frente, ou -1.
int32_t Sequencer::detour(int32_t tick) {
  const Score& s = *score_;
  const bool atEnd = tick >= s.length;
  if (atEnd || (pulse_ == 0 && pulseTick() == tick)) {
    if (dropAsked_) {
      dropAsked_ = false;
      const int32_t drop = s.dropFrom(tick);
      if (drop >= 0) {
        repeat_ = 0;
        if (drop < loopFrom_ || drop >= loopTo_) loopFrom_ = loopTo_ = 0;
        if (drop != tick) return drop;
      }
    }
    if (repeat_ > 0 && (atEnd || static_cast<int>(bar_) >= repeatFrom_ + repeat_)) return s.bars[static_cast<size_t>(repeatFrom_)].tick;
  }
  return loopTo_ > 0 && tick >= loopTo_ ? loopFrom_ : -1;
}

void Sequencer::dispatch(int64_t now, int32_t tick) {
  const auto endAll = [&](int32_t at, bool legato) {
    for (int i = activeCount_; i-- > 0;) {
      const auto& a = active_[static_cast<size_t>(i)];
      if (a.end <= at && score_->tracks[static_cast<size_t>(a.track)].legato == legato) end(now, i, true);
    }
  };
  endAll(tick, false);
  const int32_t ended = tick, to = detour(tick);
  if (to >= 0) {
    const double exact = score_->samplesAt(tick);
    origin_ += (exact - s0_) / speed_;
    s0_ = score_->samplesAt(to);
    place(now, to);
    tick = to;
  } else if (tick >= score_->length) {
    finish(now);
    return;
  }

  const Score& s = *score_;
  if (section_ < s.sections.size() && s.sections[section_].tick == tick) tellSection(now, static_cast<int>(section_++));
  if (pulseTick() == tick) {
    const auto& b = s.bars[bar_];
    const auto bpm = static_cast<float>(s.spanAt(tick).bpm * speed_);
    if (pulse_ == 0) push(now, EventType::Bar, 0, static_cast<int>(bar_), static_cast<float>(b.beats), static_cast<float>(b.unit), bpm);
    push(now, EventType::Beat, 0, pulse_, static_cast<float>(bar_), 0.0f, bpm);
    ++pulse_;
    if (pulseTick() >= s.barEnd(static_cast<int>(bar_))) {
      ++bar_;
      pulse_ = 0;
    }
  }
  while (note_ < s.notes.size() && s.notes[note_].tick <= tick) {
    const auto& n = s.notes[note_++];
    begin(now, n, n.tick);
  }
  // Na faixa ligada, a nota velha só é solta depois de a nova chegar: é isso que faz uma deslizar para a outra.
  if (to < 0) endAll(ended, true);
}

void Sequencer::finish(int64_t now) {
  while (activeCount_ > 0) end(now, activeCount_ - 1, true);
  phase_ = Phase::Ending;
  endFrame_ = now;
  s0_ = score_->samplesAt(score_->length);
}

// ---- passo de controle ----

float Sequencer::tick(int64_t now) {
  if (openAt_ > 0 && now >= openAt_) {
    gate_ = 1.0f;
    openAt_ = 0;
  }
  if (gateStep_ != 0.0f) {
    gate_ += gateStep_;
    if (gate_ >= 1.0f) {
      gate_ = 1.0f;
      gateStep_ = 0.0f;
    } else if (gate_ <= 0.0f) {
      gate_ = 0.0f;
      gateStep_ = 0.0f;
      silenceTracks(now);
      if (phase_ != Phase::Paused) {
        phase_ = Phase::Stopped;
        rest(0.0);
      }
    }
  }
  if (roomStep_ != 0.0f) {
    room_ = std::min(room_ + roomStep_, 1.0f);
    if (room_ <= 0.0f) {
      mixer_.emptyRoom();
      room_ = 1.0f;
    }
    if (room_ == 1.0f) roomStep_ = 0.0f;
  }
  mixer_.setRoom(smoothstep(room_));
  const double tick = tickNow(now);
  const double bpm = (score_ != nullptr ? score_->spanAt(tick).bpm : 120.0) * speed_;
  mixer_.setBeat(60.0 / bpm);
  notes_.setBeat(bpm / 60.0, clockRuns() ? tick / kTicksPerBeat : static_cast<double>(now) / kSampleRate * bpm / 60.0);
  if (score_ == nullptr) return smoothstep(gate_);
  if (clockRuns() || stale_) automate(std::max(tick, 0.0));
  stale_ = false;
  if (phase_ == Phase::Ending && (mixer_.musicFaded() || now - endFrame_ > kLongestTail)) {
    phase_ = Phase::Ended;
    push(now, EventType::SongEnd, 0, 0, 0.0f, 0.0f, 0.0f);
  }
  return smoothstep(gate_);
}

void Sequencer::automate(double tick) {
  for (const auto& lane : score_->lanes) {
    const auto& p = lane.points;
    const auto next =
        std::upper_bound(p.begin(), p.end(), tick, [](double t, const ScoreSource::Point& x) { return t < static_cast<double>(x.tick); });
    float v;
    if (next == p.begin()) v = p.front().value;
    else if (next == p.end()) v = p.back().value;
    else {
      const auto& a = *(next - 1);
      v = a.value + (next->value - a.value) * static_cast<float>((tick - a.tick) / (next->tick - a.tick));
    }
    apply(lane.track, lane.target, v);
  }
}

void Sequencer::describe(int64_t now, Snapshot& shot) const {
  shot.phase = static_cast<int32_t>(phase_);
  if (score_ == nullptr) {
    shot.tick = shot.seconds = shot.ticksPerFrame = shot.secondsPerFrame = 0.0;
    shot.bpm = 0.0f;
    shot.section = -1;
    shot.bar = 0;
    return;
  }
  const double samples = songAt(now), tick = tickNow(now);
  const auto& span = score_->spanAt(tick);
  shot.tick = tick;
  shot.seconds = samples / kSampleRate;
  shot.ticksPerFrame = clockRuns() ? speed_ / span.perTick : 0.0;
  shot.secondsPerFrame = clockRuns() ? speed_ / kSampleRate : 0.0;
  shot.bpm = static_cast<float>(span.bpm * speed_);
  shot.section = score_->sectionAt(tick);
  shot.bar = score_->barAt(tick);
}

// ---- contagem ----

void Sequencer::click(bool strong) {
  clickPhase_ = 0.0;
  clickStep_ = (strong ? 1760.0 : 1174.66) / kSampleRate;
  clickLevel_ = 0.4f;
  clickRise_ = 0.0f;
}

void Sequencer::renderClick(Bus out, int n) {
  if (clickLevel_ < 1.0e-6f) return;
  for (int i = 0; i < n; ++i) {
    clickRise_ = std::min(1.0f, clickRise_ + 1.0f / 48.0f);
    const float v = clickLevel_ * smoothstep(clickRise_) * static_cast<float>(std::sin(kTwoPi * clickPhase_));
    clickPhase_ += clickStep_;
    clickPhase_ -= std::floor(clickPhase_);
    clickLevel_ *= 0.9991f;
    out.l[i] += v;
    out.r[i] += v;
  }
}

}  // namespace ressoa
