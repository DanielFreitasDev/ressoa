// O motor. Uma thread de áudio chama render(); todas as outras só enviam comandos e leem o histórico.
#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

#include "common.h"
#include "events.h"
#include "limiter.h"
#include "mixer.h"
#include "notes.h"
#include "pcm_source.h"
#include "rings.h"
#include "score.h"
#include "sequencer.h"
#include "tone.h"

namespace ressoa {

enum class Cmd : int32_t {
  ToneParam = 1,  // a = camada, b = parâmetro, x = valor
  ToneWave,       // a = camada, ptr = WaveTable desenhada (o motor passa a ser o dono)
  ToneScene,      // ptr = ToneScene (o motor passa a ser o dono)
  TonePlay,       // a = 1 liga, 0 desliga
  ToneLevel,      // x = ganho
  Guard,          // a = ligada, x = limite grave da caixa em Hz, y = limite agudo em Hz
  ToneRamp,       // x = segundos
  Kids,           // a = 1 corta acima de 8 kHz e aplica o teto infantil em x
  Eco,            // a = 1 com a tela apagada: não guarda histórico para o visual

  SongLoad,       // ptr = Score, ou nulo para tirar a música (o motor passa a ser o dono)
  SongPlay,       // a = compassos de contagem antes de começar
  SongPause,
  SongStop,       // x = segundos até sumir
  SongSeek,       // x = tique
  SongSpeed,      // x = 0,5 a 2
  SongTranspose,  // a = semitons
  SongLoop,       // a = de, b = até, em tiques; b <= a desliga
  SongRepeat,     // a = compassos a repetir ao vivo; 0 sai no fim da volta
  SongDrop,       // na virada do compasso, vai para o próximo drop
  TrackOn,        // a = faixa, b = 1 ligada
  ChannelControl, // a = canal, b = Control, x = valor
  MasterControl,  // b = MasterParam, x = valor
  OutputControl,  // b = OutputParam, x = valor

  LiveStart,      // a = canal ao vivo, b = id, x = altura, y = força, c = hora marcada
  LiveRelease,    // a = canal, b = id, c = hora marcada
  LiveSlide,      // a = canal, b = id, x = altura, y = segundos
  LiveBend,       // a = canal, x = semitons
  LiveModulation, // a = canal, x = 0 a 1
  LiveReleaseAll, // a = canal

  InstrumentSet,     // a = canal, ptr = Instrument (o motor não passa a ser o dono)
  InstrumentRetire,  // ptr = Instrument, drop = como apagar: vai para o lixo quando ninguém mais usar
  FileAttach,        // ptr = std::shared_ptr<PcmSource>*, ou nulo para soltar
};

// Hora marcada: os 32 bits de baixo da amostra em que o pedido vale, na conta de Event::frame. Zero, ou uma que já passou, é agora.
struct Command {
  Cmd type = Cmd::ToneParam;
  int32_t a = 0, b = 0, c = 0;
  double x = 0.0, y = 0.0;
  void* ptr = nullptr;
  void (*drop)(void*) = nullptr;
  int32_t merged = 0;  // pedidos iguais que este substituiu antes de chegarem ao motor
};

class Engine {
 public:
  using Snapshots = Broadcast<Snapshot, 1024>;  // 8 s

  Engine();  // com as vozes de verdade
  explicit Engine(std::unique_ptr<NoteRenderer> notes);
  ~Engine();
  Engine(const Engine&) = delete;
  Engine& operator=(const Engine&) = delete;

  // Thread de áudio. `out` recebe esquerda e direita intercaladas.
  void render(float* out, int frames) noexcept RESSOA_RT;

  // Qualquer outra thread. Falso com a fila cheia. Ajustes nunca são recusados: se ninguém esvazia a fila, o mais novo de cada
  // controle espera lugar e segue na frente do próximo pedido.
  bool post(const Command& c);
  void collect();  // apaga o que a thread de áudio já largou

  // Donos de memória que passam pela fila. Falso quando ela está cheia, e então nada muda de dono.
  bool loadSong(std::unique_ptr<const Score> score);
  // O mesmo instrumento pode estar em vários canais. Quem o criou continua dono até aposentá-lo; daí em diante ele é
  // apagado com `drop` assim que nenhum canal nem nota o usar.
  bool setInstrument(int channel, const Instrument* instrument);
  bool retireInstrument(const Instrument* instrument, void (*drop)(void*));
  bool attachFile(std::shared_ptr<PcmSource> source);

  int64_t frames() const { return frames_.load(std::memory_order_acquire); }
  const History& history() const { return history_; }
  const Events& events() const { return events_; }
  // A fotografia mais recente que não passa de `frame`.
  bool snapshotAt(int64_t frame, Snapshot& out) const;
  float limiterGain() const { return limiterGain_.load(std::memory_order_relaxed); }
  double toneHz() const { return toneHz_.load(std::memory_order_relaxed); }
  bool idle() const { return idle_.load(std::memory_order_relaxed); }

 private:
  using Deleter = void (*)(void*);
  struct Garbage {
    void* ptr = nullptr;
    Deleter drop = nullptr;
  };

  void apply(const Command& c);
  void applyLive(const Command& c);
  bool book(const Command& c);
  void unbook(const Command& c);
  int serveBooked(int n);
  void block(int n);
  void photograph();
  void retire(void* ptr, Deleter drop);
  void sweep();

  SpscQueue<Command, 8192> commands_;
  SpscQueue<Garbage, 1024> garbage_;
  std::mutex producer_, collector_;
  std::vector<Command> settings_;  // ajustes à espera de lugar na fila

  // Só a thread de áudio toca daqui para baixo.
  std::array<Garbage, 256> retired_{};
  int retiredCount_ = 0;
  ToneGenerator tone_;
  std::array<const WaveTable*, ToneScene::kLayers> drawn_{};
  Limiter limiter_;
  bool eco_ = false;
  Smoothed kidsMix_{0.02f, 0.0}, kidsLevel_{0.02f, 0.5};
  std::array<Svf, 4> kidsFilter_{};
  SvfCoefs kidsA_, kidsB_;
  int64_t now_ = 0;
  int quiet_ = 1;  // há quantas amostras nada soa, e o motor nasce calado
  Snapshot shot_;
  BusBlock out_, toneDry_, plain_;

  Events events_;
  std::unique_ptr<NoteRenderer> notes_;
  Mixer mixer_;
  Sequencer song_;
  Voices voices_;
  Heard heard_{};
  struct Held {  // notas ao vivo presas, para avisar quando acabam
    int32_t id = 0, channel = -1;
    float pitch = 0.0f, velocity = 0.0f;
  };
  std::array<Held, 64> held_{};
  // Os pedidos chegam em soluços, conforme a tela desenha e a saída pede som. Esperando aqui, cada um vale na amostra certa.
  struct Booked {
    int64_t at = 0;
    Command command;
  };
  std::array<Booked, 256> booked_{};
  int bookedCount_ = 0;
  std::shared_ptr<PcmSource>* file_ = nullptr;
  std::array<Garbage, 128> leaving_{};  // instrumentos aposentados que ainda soam
  int leavingCount_ = 0;

  History history_;
  Snapshots snapshots_;
  std::atomic<int64_t> frames_{0};
  std::atomic<float> limiterGain_{1.0f};
  std::atomic<double> toneHz_{0.0};
  std::atomic<bool> idle_{true};
};

}  // namespace ressoa
