// Toca a partitura: diz às vozes, à mesa e às telas o que acontece em cada amostra.
#pragma once

#include <array>
#include <cstdint>

#include "bus.h"
#include "common.h"
#include "events.h"
#include "mixer.h"
#include "notes.h"
#include "score.h"

namespace ressoa {

// Os números fazem parte do contrato com o Kotlin (SongPhase).
enum class Phase : int32_t { Stopped = 0, CountIn, Playing, Paused, Stopping, Ending, Ended };

// O tempo é contado em amostras da música em velocidade normal, com precisão dupla, sempre a partir de uma âncora: a
// posição não acumula erro nem depende de como o bloco foi cortado, nem depois de mil voltas em um laço.
class Sequencer {
 public:
  Sequencer(NoteRenderer& notes, Mixer& mixer, Events& events) : notes_(notes), mixer_(mixer), events_(events) {}

  // Comandos. `now` é a próxima amostra que o motor vai calcular.
  const Score* load(int64_t now, const Score* score);  // devolve a anterior, que já pode ser aposentada
  void play(int64_t now, int countInBars);
  void pause(int64_t now);
  void stop(int64_t now, float fadeSeconds);
  void seek(int64_t now, double tick);
  void setSpeed(int64_t now, double speed);
  void setTranspose(int semitones);
  void setLoop(int64_t now, int32_t from, int32_t to);  // `to` fora de ordem desliga
  void setRepeat(int64_t now, int bars);                // 0 sai no fim da volta
  void askDrop() { dropAsked_ = clockRuns(); }
  void setTrackOn(int track, bool on);
  void setControl(int track, Control control, float value);  // o valor fixo; faixa de automação continua mandando

  // No começo de cada passo de controle: automação, andamento, volume geral. Devolve esse volume.
  float tick(int64_t now);
  // Dispara tudo que cai em `now` e devolve quantas amostras faltam para o próximo evento, no máximo `most`.
  int run(int64_t now, int most);
  void renderClick(Bus out, int n);

  void describe(int64_t now, Snapshot& shot) const;
  Phase phase() const { return phase_; }
  bool idle() const { return !clockRuns() && phase_ != Phase::Ending && gateStep_ == 0.0f; }
  const Score* score() const { return score_; }

 private:
  struct Active {
    int32_t id, start, end;
    int16_t track, pitch;
    float velocity;
    bool announced;
  };
  static constexpr int kMaxActive = 256;
  static constexpr int32_t kChase = 120;     // resto mínimo, em tiques, para retomar uma nota pelo meio
  static constexpr int32_t kShortestLoop = 60;

  bool clockRuns() const { return phase_ == Phase::CountIn || phase_ == Phase::Playing || phase_ == Phase::Stopping; }
  double songAt(int64_t now) const { return clockRuns() ? s0_ + (static_cast<double>(now) - origin_) * speed_ : s0_; }
  int64_t frameOf(double samples) const { return std::llround(origin_ + (samples - s0_) / speed_); }
  double tickNow(int64_t now) const;
  void anchor(int64_t now) {
    s0_ = songAt(now);
    origin_ = static_cast<double>(now);
  }
  bool drums(int track) const { return score_->tracks[static_cast<size_t>(track)].drums; }
  float pitchOf(int track, int pitch) const { return static_cast<float>(pitch + (drums(track) ? 0 : transpose_)); }

  void place(int64_t now, double tick);
  void rest(double samples);  // move a posição sem tocar
  void begin(int64_t now, const Score::Note& note, int32_t from);
  void end(int64_t now, int index, bool tell);
  void silenceTracks(int64_t now);
  void hush(int64_t now);
  double startAt(int64_t now) const { return static_cast<double>(std::max(now, openAt_)); }
  int32_t nextTick() const;
  int32_t pulseTick() const;
  void dispatch(int64_t now, int32_t tick);
  int32_t detour(int32_t tick);
  void finish(int64_t now);
  void automate(double tick);
  void apply(int track, Control control, float internal);  // bend e modulação vão para as vozes; o resto, para a mesa
  void push(int64_t now, EventType type, int channel, int id, float a, float b, float c);
  void tellSection(int64_t now, int index);
  void click(bool strong);

  NoteRenderer& notes_;
  Mixer& mixer_;
  Events& events_;
  const Score* score_ = nullptr;
  Phase phase_ = Phase::Stopped;

  double origin_ = 0.0, s0_ = 0.0;  // na amostra origin_ do motor, a música está em s0_
  double speed_ = 1.0;
  int transpose_ = 0;
  int32_t loopFrom_ = 0, loopTo_ = 0;
  int repeat_ = 0, repeatFrom_ = 0;
  bool dropAsked_ = false;
  std::array<bool, kTracks> on_{};
  std::array<uint32_t, kTracks> automated_{};

  // O próximo de cada tipo.
  size_t note_ = 0, bar_ = 0, section_ = 0;
  int32_t pulse_ = 0;
  int toldSection_ = -1;
  std::array<Active, kMaxActive> active_{};
  int activeCount_ = 0;
  int32_t nextId_ = 1;

  int countLeft_ = 0, countBeats_ = 1;
  double countStart_ = 0.0, countBeat_ = 0.0;
  int64_t endFrame_ = 0;
  float gate_ = 1.0f, gateStep_ = 0.0f;
  float room_ = 1.0f, roomStep_ = 0.0f;  // quanto se ouve da sala e do eco: em uma pausa, eles somem junto com a música
  int64_t openAt_ = 0;  // quando o volume geral volta, depois de as vozes de antes saírem; 0 com ele aberto
  bool stale_ = true;  // parada, a automação só é refeita quando a posição muda

  double clickPhase_ = 0.0, clickStep_ = 0.0;
  float clickLevel_ = 0.0f, clickRise_ = 0.0f;
};

}  // namespace ressoa
