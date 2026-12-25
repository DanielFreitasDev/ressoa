#include "engine.h"

#include <optional>

#include "voice_pool.h"

namespace ressoa {

namespace {
void dropTable(void* p) { delete static_cast<WaveTable*>(p); }
void dropScene(void* p) { delete static_cast<ToneScene*>(p); }
void dropScore(void* p) { delete static_cast<const Score*>(p); }
void dropFile(void* p) { delete static_cast<std::shared_ptr<PcmSource>*>(p); }
bool isLive(int channel) { return channel >= kTracks && channel < kChannels; }

// Com a saída fechada ninguém esvazia a fila, e um controle arrastado por um minuto a encheria: o "tocar" não caberia mais.
constexpr size_t kCrowded = 4096;

// O que um ajuste muda. Dois pedidos iguais aqui valem pelo último. Nulo para o que não é ajuste: ali cada pedido conta.
struct Target {
  Cmd type;
  int32_t a = -1, b = -1;
  bool operator==(const Target&) const = default;
};
std::optional<Target> targetOf(const Command& c) {
  switch (c.type) {
    case Cmd::ToneParam:
    case Cmd::ChannelControl: return Target{c.type, c.a, c.b};
    case Cmd::MasterControl:
    case Cmd::OutputControl: return Target{c.type, -1, c.b};
    case Cmd::TrackOn:
    case Cmd::LiveBend:
    case Cmd::LiveModulation: return Target{c.type, c.a};
    case Cmd::ToneLevel:
    case Cmd::Guard:
    case Cmd::ToneRamp:
    case Cmd::Kids:
    case Cmd::Eco:
    case Cmd::SongSeek:
    case Cmd::SongSpeed:
    case Cmd::SongTranspose:
    case Cmd::SongLoop:
    case Cmd::SongRepeat: return Target{c.type};
    default: return std::nullopt;
  }
}
}  // namespace

Engine::Engine() : Engine(std::make_unique<VoicePool>()) {}

Engine::Engine(std::unique_ptr<NoteRenderer> notes) : notes_(std::move(notes)), song_(*notes_, mixer_, events_) {
  WaveBank::shared();  // monta as tabelas agora, e não na primeira nota
  kidsA_.set(7600.0f, 0.5412f);  // Butterworth de 4ª ordem
  kidsB_.set(7600.0f, 1.3066f);
}

Engine::~Engine() {
  Command c;
  while (commands_.pop(c)) {
    apply(c);
    collect();
  }
  for (int i = 0; i < retiredCount_; ++i) retired_[static_cast<size_t>(i)].drop(retired_[static_cast<size_t>(i)].ptr);
  for (const auto* t : drawn_) delete t;
  delete song_.score();
  delete file_;
  // Os instrumentos só podem ir embora depois das vozes que ainda apontam para eles.
  notes_.reset();
  for (int i = 0; i < leavingCount_; ++i) leaving_[static_cast<size_t>(i)].drop(leaving_[static_cast<size_t>(i)].ptr);
  collect();
}

bool Engine::post(const Command& c) {
  collect();
  std::lock_guard<std::mutex> lock(producer_);
  if (const auto target = targetOf(c); target && commands_.size() >= kCrowded) {
    Command last = c;
    std::erase_if(settings_, [&](const Command& old) {
      const bool same = targetOf(old) == target;
      if (same) last.merged += old.merged + 1;
      return same;
    });
    settings_.push_back(last);
    return true;
  }
  while (!settings_.empty()) {
    if (!commands_.push(settings_.front())) return false;
    settings_.erase(settings_.begin());
  }
  return commands_.push(c);
}

bool Engine::loadSong(std::unique_ptr<const Score> score) {
  Command c;
  c.type = Cmd::SongLoad;
  c.ptr = const_cast<Score*>(score.get());
  if (!post(c)) return false;
  (void)score.release();
  return true;
}

bool Engine::setInstrument(int channel, const Instrument* instrument) {
  Command c;
  c.type = Cmd::InstrumentSet;
  c.a = channel;
  c.ptr = const_cast<Instrument*>(instrument);
  return post(c);
}

bool Engine::retireInstrument(const Instrument* instrument, void (*drop)(void*)) {
  Command c;
  c.type = Cmd::InstrumentRetire;
  c.ptr = const_cast<Instrument*>(instrument);
  c.drop = drop;
  return instrument == nullptr || post(c);
}

bool Engine::attachFile(std::shared_ptr<PcmSource> source) {
  Command c;
  c.type = Cmd::FileAttach;
  auto holder = source != nullptr ? std::make_unique<std::shared_ptr<PcmSource>>(std::move(source)) : nullptr;
  c.ptr = holder.get();
  if (!post(c)) return false;
  (void)holder.release();
  return true;
}

void Engine::collect() {
  std::lock_guard<std::mutex> lock(collector_);
  Garbage g;
  while (garbage_.pop(g)) g.drop(g.ptr);
}

void Engine::retire(void* ptr, Deleter drop) {
  if (ptr == nullptr) return;
  const Garbage g{ptr, drop};
  // Uma troca de onda ainda mistura a antiga por alguns milissegundos: ela só vai embora quando mais ninguém a usa.
  if (!tone_.uses(ptr) && garbage_.push(g)) return;
  // Sem lugar nas duas listas, fica na memória: vazar é ruim, mas apagar o que ainda soa derrubaria o app.
  if (retiredCount_ < static_cast<int>(retired_.size())) retired_[static_cast<size_t>(retiredCount_++)] = g;
}

void Engine::sweep() {
  for (int i = 0; i < retiredCount_;) {
    auto& g = retired_[static_cast<size_t>(i)];
    if (!tone_.uses(g.ptr) && garbage_.push(g)) g = retired_[static_cast<size_t>(--retiredCount_)];
    else ++i;
  }
  for (int i = 0; i < leavingCount_;) {
    auto& g = leaving_[static_cast<size_t>(i)];
    if (!notes_->uses(static_cast<const Instrument*>(g.ptr)) && garbage_.push(g)) g = leaving_[static_cast<size_t>(--leavingCount_)];
    else ++i;
  }
}

void Engine::apply(const Command& c) {
  if (c.type >= Cmd::SongLoad && c.type <= Cmd::SongDrop) shot_.songCommands += 1 + c.merged;
  switch (c.type) {
    case Cmd::ToneParam: tone_.setParam(c.a, c.b, static_cast<float>(c.x)); break;
    case Cmd::ToneWave: {
      auto* table = static_cast<WaveTable*>(c.ptr);
      if (c.a < 0 || c.a >= ToneScene::kLayers) {
        retire(table, dropTable);
        break;
      }
      auto& slot = drawn_[static_cast<size_t>(c.a)];
      tone_.setCustom(c.a, table);
      retire(const_cast<WaveTable*>(slot), dropTable);
      slot = table;
      break;
    }
    case Cmd::ToneScene: {
      auto* scene = static_cast<ToneScene*>(c.ptr);
      tone_.loadScene(*scene);
      for (size_t i = 0; i < drawn_.size(); ++i) {
        if (drawn_[i] != scene->custom[i]) retire(const_cast<WaveTable*>(drawn_[i]), dropTable);
        drawn_[i] = scene->custom[i];
      }
      retire(scene, dropScene);
      break;
    }
    case Cmd::TonePlay:
      if ((c.a != 0) != tone_.playing()) {
        events_.push({now_ + Limiter::kLatency, static_cast<int32_t>(c.a != 0 ? EventType::ToneOn : EventType::ToneOff), 0, 0,
                      static_cast<float>(tone_.mainHz()), 0.0f, 0.0f});
      }
      tone_.play(c.a != 0);
      break;
    case Cmd::ToneLevel: tone_.setLevel(static_cast<float>(c.x)); break;
    case Cmd::Guard: tone_.setGuard({static_cast<float>(c.x), static_cast<float>(c.y), c.a != 0}); break;
    case Cmd::ToneRamp: tone_.setRampSeconds(static_cast<float>(c.x)); break;
    case Cmd::Kids:
      kidsMix_.set(c.a != 0 ? 1.0 : 0.0);
      if (c.x > 0.0) kidsLevel_.set(std::min(c.x, 1.0));
      if (quiet_ > 0) {
        kidsMix_.jump(kidsMix_.target());
        kidsLevel_.jump(kidsLevel_.target());
        kidsFilter_ = {};
        limiter_.setCeiling(Limiter::kCeiling * static_cast<float>(1.0 + (kidsLevel_.value() - 1.0) * kidsMix_.value()));
      }
      break;
    case Cmd::Eco: eco_ = c.a != 0; break;

    case Cmd::SongLoad: retire(const_cast<Score*>(song_.load(now_, static_cast<const Score*>(c.ptr))), dropScore); break;
    case Cmd::SongPlay: song_.play(now_, c.a); break;
    case Cmd::SongPause: song_.pause(now_); break;
    case Cmd::SongStop: song_.stop(now_, static_cast<float>(c.x)); break;
    case Cmd::SongSeek: song_.seek(now_, c.x); break;
    case Cmd::SongSpeed: song_.setSpeed(now_, c.x); break;
    case Cmd::SongTranspose: song_.setTranspose(c.a); break;
    case Cmd::SongLoop: song_.setLoop(now_, c.a, c.b); break;
    case Cmd::SongRepeat: song_.setRepeat(now_, c.a); break;
    case Cmd::SongDrop: song_.askDrop(); break;
    case Cmd::TrackOn: song_.setTrackOn(c.a, c.b != 0); break;
    case Cmd::ChannelControl:
      if (c.b < 0 || c.b >= kControls) break;
      if (isLive(c.a)) mixer_.channel(c.a).set(static_cast<Control>(c.b), toInternal(static_cast<Control>(c.b), static_cast<float>(c.x)));
      else song_.setControl(c.a, static_cast<Control>(c.b), static_cast<float>(c.x));
      break;
    case Cmd::MasterControl: mixer_.setMaster(static_cast<MasterParam>(c.b), static_cast<float>(c.x)); break;
    case Cmd::OutputControl:
      mixer_.setOutput(static_cast<OutputParam>(c.b), static_cast<float>(c.x));
      // Em silêncio não há o que suavizar: a primeira nota já sai com o acerto inteiro.
      if (quiet_ > 0) mixer_.settleOutput();
      break;

    case Cmd::LiveStart:
    case Cmd::LiveRelease:
    case Cmd::LiveSlide:
    case Cmd::LiveBend:
    case Cmd::LiveModulation:
    case Cmd::LiveReleaseAll:
      if (isLive(c.a) && !book(c)) applyLive(c);
      break;

    case Cmd::InstrumentSet:
      if (c.a < 0 || c.a >= kChannels) break;
      notes_->setInstrument(c.a, static_cast<const Instrument*>(c.ptr));
      mixer_.channel(c.a).setOwnSends(notes_->sends(c.a));
      break;
    case Cmd::InstrumentRetire:
      // Sem lugar na lista, ele fica na memória: vazar é ruim, mas apagar o que ainda soa derrubaria o app.
      if (leavingCount_ < static_cast<int>(leaving_.size())) leaving_[static_cast<size_t>(leavingCount_++)] = {c.ptr, c.drop};
      break;
    case Cmd::FileAttach:
      retire(file_, dropFile);
      file_ = static_cast<std::shared_ptr<PcmSource>*>(c.ptr);
      break;
  }
}

bool Engine::book(const Command& c) {
  const int64_t wait = c.c == 0 ? 0 : framesUntil(c.c, now_ + Limiter::kLatency);
  // Sem lugar, um pouco antes é melhor que nunca.
  if (wait <= 0 || bookedCount_ == static_cast<int>(booked_.size())) return false;
  booked_[static_cast<size_t>(bookedCount_++)] = {now_ + wait, c};
  return true;
}

// Quem solta antes da hora desiste da nota.
void Engine::unbook(const Command& c) {
  const auto last = std::remove_if(booked_.begin(), booked_.begin() + bookedCount_, [&](const Booked& b) {
    return b.command.a == c.a && (c.type == Cmd::LiveReleaseAll || b.command.b == c.b);
  });
  bookedCount_ = static_cast<int>(last - booked_.begin());
}

// Atende quem chegou na hora e devolve quantas amostras dá para calcular até o próximo.
int Engine::serveBooked(int n) {
  for (int i = 0; i < bookedCount_;) {
    const auto at = booked_.begin() + i;
    if (at->at > now_) {
      n = static_cast<int>(std::min<int64_t>(n, at->at - now_));
      ++i;
      continue;
    }
    const Command due = at->command;
    std::copy(at + 1, booked_.begin() + bookedCount_, at);
    --bookedCount_;
    applyLive(due);
    i = 0;  // soltar uma nota pode ter tirado outras da fila
  }
  return n;
}

void Engine::applyLive(const Command& c) {
  const auto x = static_cast<float>(c.x), y = static_cast<float>(c.y);
  const auto ended = [&](Held& h) {
    events_.push({now_ + Limiter::kLatency, static_cast<int32_t>(EventType::NoteOff), h.channel, h.id, h.pitch, h.velocity, 0.0f});
    h.channel = -1;
  };
  switch (c.type) {
    case Cmd::LiveStart: {
      if (!std::isfinite(x) || !(y > 0.0f)) break;
      const float velocity = std::min(y, 1.0f);
      for (auto& h : held_) {
        if (h.channel >= 0) continue;
        h = {c.b, c.a, x, velocity};
        break;
      }
      notes_->start({c.b, c.a, x, velocity, -1.0f});
      events_.push({now_ + Limiter::kLatency, static_cast<int32_t>(EventType::NoteOn), c.a, c.b, x, velocity, -1.0f});
      break;
    }
    case Cmd::LiveRelease:
      unbook(c);
      notes_->release(c.a, c.b);
      for (auto& h : held_) {
        if (h.channel == c.a && h.id == c.b) ended(h);
      }
      break;
    case Cmd::LiveReleaseAll:
      unbook(c);
      notes_->releaseAll(c.a);
      for (auto& h : held_) {
        if (h.channel == c.a) ended(h);
      }
      break;
    case Cmd::LiveSlide:
      if (std::isfinite(x)) notes_->slide(c.a, c.b, x, std::clamp(y, 0.0f, 10.0f));
      break;
    case Cmd::LiveBend: notes_->setBend(c.a, toInternal(Control::Bend, x)); break;
    case Cmd::LiveModulation: notes_->setModulation(c.a, toInternal(Control::Modulation, x)); break;
    default: break;
  }
}

void Engine::photograph() {
  shot_.frame = now_ + Limiter::kLatency;
  shot_.count = 0;
  shot_.fileFrame = file_ != nullptr ? (*file_)->position() : 0;
  song_.describe(now_, shot_);
  if (!eco_) {
    const float power = tone_.silent() ? 0.0f : tone_.power();
    for (int i = 0; power > 0.0f && i < ToneScene::kLayers; ++i) {
      const auto& l = tone_.layer(i);
      const float level = l.amplitude() * power;
      if (!l.audible() || level < 1.0e-4f) continue;
      shot_.items[static_cast<size_t>(shot_.count++)] = {
          i, -1, static_cast<int16_t>(l.wave()), static_cast<float>(l.playedHz()), level, l.side(), 0.0f};
    }
    const int first = shot_.count;
    notes_->describe(shot_);
    // A voz não sabe o volume nem o lado da faixa: quem sabe é a mesa. Faixa desligada não aparece.
    int kept = first;
    for (int i = first; i < std::min(shot_.count, Snapshot::kMax); ++i) {
      Sounding it = shot_.items[static_cast<size_t>(i)];
      if (it.channel < 0 || it.channel >= kChannels) continue;
      const Channel& channel = mixer_.channel(it.channel);
      it.level *= channel.level();
      it.pan = std::clamp(it.pan + channel.pan(), -1.0f, 1.0f);
      if (it.level > 1.0e-4f) shot_.items[static_cast<size_t>(kept++)] = it;
    }
    shot_.count = kept;
  }
  snapshots_.push(shot_);
}

bool Engine::snapshotAt(int64_t frame, Snapshot& out) const {
  const uint64_t head = snapshots_.head();
  if (head == 0) return false;
  const uint64_t oldest = head > 1000 ? head - 1000 : 0;
  // As fotografias têm intervalo fixo, então dá para ir quase direto à certa.
  uint64_t at = head - 1;
  if (!snapshots_.peek(at, out)) return false;
  if (out.frame > frame) {
    const auto back = static_cast<uint64_t>((out.frame - frame + kSnapshotFrames - 1) / kSnapshotFrames);
    at = at > oldest + back ? at - back : oldest;
    if (!snapshots_.peek(at, out)) return false;
  }
  return true;
}

void Engine::block(int n) {
  out_.clear();
  toneDry_.clear();
  tone_.render(mixer_.begin(toneDry_.bus()), n);

  if (file_ != nullptr) (*file_)->render(out_.bus(), n);
  song_.renderClick(out_.bus(), n);
  // A mesa trabalha no próprio bloco da faixa: enquanto ela não dormir, ele precisa voltar a zero.
  for (size_t i = 0; i < voices_.size(); ++i) {
    if (!heard_[i] && mixer_.channel(static_cast<int>(i)).asleep()) continue;
    voices_[i].clear();
    heard_[i] = false;
  }
  const int at = static_cast<int>(now_ % kControlFrames);
  PieceSends pieces = mixer_.pieces(at, n);
  notes_->render(voices_, heard_, n, &pieces);
  mixer_.hear(pieces);
  mixer_.process(voices_, heard_, out_.bus(), at, n);

  // O visual e a vibração leem a música como ela é: em uma caixa pequena, o grave que falta ao ouvido ainda move a imagem e a mão.
  const bool apart = !eco_ && mixer_.reinforces();
  if (apart) {
    std::copy_n(out_.l.data(), n, plain_.l.data());
    std::copy_n(out_.r.data(), n, plain_.r.data());
  }
  mixer_.reinforce(out_.bus(), n);

  auto& left = out_.l;
  auto& right = out_.r;
  for (int i = 0; i < n; ++i) {
    const auto at = static_cast<size_t>(i);
    left[at] += toneDry_.l[at];
    right[at] += toneDry_.r[at];
    if (apart) {
      plain_.l[at] += toneDry_.l[at];
      plain_.r[at] += toneDry_.r[at];
    }
  }

  if (kidsMix_.target() > 0.0 || !kidsMix_.settled()) {
    float mix = 0.0f, level = 1.0f;
    for (int i = 0; i < n; ++i) {
      mix = static_cast<float>(kidsMix_.next());
      level = static_cast<float>(kidsLevel_.next());
      const auto at = static_cast<size_t>(i);
      const float l = kidsFilter_[1].tick(kidsB_, FilterType::LowPass, kidsFilter_[0].tick(kidsA_, FilterType::LowPass, left[at]));
      const float r = kidsFilter_[3].tick(kidsB_, FilterType::LowPass, kidsFilter_[2].tick(kidsA_, FilterType::LowPass, right[at]));
      left[at] += (l * level - left[at]) * mix;
      right[at] += (r * level - right[at]) * mix;
    }
    // O teto vale para o som que sai, e não para cada nota: dez dedos juntos também param nele.
    limiter_.setCeiling(Limiter::kCeiling * (1.0f + (level - 1.0f) * mix));
  }

  float* plainLeft = apart ? plain_.l.data() : nullptr;
  float* plainRight = apart ? plain_.r.data() : nullptr;
  const float g = limiter_.process(left.data(), right.data(), n, plainLeft, plainRight);
  limiterGain_.store(g, std::memory_order_relaxed);
  if (eco_) history_.skip(n);
  else history_.write(apart ? plainLeft : left.data(), apart ? plainRight : right.data(), n);
}

void Engine::render(float* out, int frames) noexcept RESSOA_RT {
  const FlushDenormals guard;
  Command c;
  while (commands_.pop(c)) apply(c);
  if (retiredCount_ > 0 || leavingCount_ > 0) sweep();

  int done = 0;
  while (done < frames) {
    // Os controles andam em uma grade fixa de amostras, e o bloco é cortado nela e em cada evento.
    const int step = static_cast<int>(now_ % kControlFrames);
    if (step == 0) mixer_.tick(song_.tick(now_));
    const int n = std::max(1, song_.run(now_, serveBooked(std::min(kControlFrames - step, frames - done))));
    if (now_ % kSnapshotFrames == 0) photograph();
    block(n);
    for (int i = 0; i < n; ++i) {
      out[(done + i) * 2] = out_.l[static_cast<size_t>(i)];
      out[(done + i) * 2 + 1] = out_.r[static_cast<size_t>(i)];
    }
    done += n;
    now_ += n;
  }
  const bool still = tone_.silent() && song_.idle() && bookedCount_ == 0 && notes_->sounding() == 0 && mixer_.asleep() &&
                     (file_ == nullptr || (*file_)->silent());
  quiet_ = still ? std::min(quiet_ + frames, 1 << 24) : 0;
  idle_.store(quiet_ > 48000, std::memory_order_relaxed);
  toneHz_.store(tone_.silent() ? 0.0 : tone_.mainHz(), std::memory_order_relaxed);
  frames_.store(now_, std::memory_order_release);
}

}  // namespace ressoa
