// O motor. Uma thread de áudio chama render(); todas as outras só enviam comandos e leem o histórico.
#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>

#include "common.h"
#include "limiter.h"
#include "rings.h"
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
};

struct Command {
  Cmd type = Cmd::ToneParam;
  int32_t a = 0, b = 0, c = 0;
  double x = 0.0, y = 0.0;
  void* ptr = nullptr;
};

enum class EventType : int32_t { ToneOn = 1, ToneOff, NoteOn, NoteOff, Kick, Section, Bar };

struct Event {
  int64_t frame = 0;  // amostra em que o som sai do motor
  int32_t type = 0;
  int32_t channel = 0;
  int32_t id = 0;
  float a = 0.0f, b = 0.0f, c = 0.0f;
};

class Engine {
 public:
  Engine();
  ~Engine();
  Engine(const Engine&) = delete;
  Engine& operator=(const Engine&) = delete;

  // Thread de áudio. `out` recebe esquerda e direita intercaladas.
  void render(float* out, int frames) noexcept RESSOA_RT;

  // Qualquer outra thread.
  bool post(const Command& c);
  void collect();  // apaga o que a thread de áudio já largou

  int64_t frames() const { return frames_.load(std::memory_order_acquire); }
  const History& history() const { return history_; }
  const Broadcast<Event, 4096>& events() const { return events_; }
  float limiterGain() const { return limiterGain_.load(std::memory_order_relaxed); }
  double toneHz() const { return toneHz_.load(std::memory_order_relaxed); }
  bool idle() const { return idle_.load(std::memory_order_relaxed); }

 private:
  using Deleter = void (*)(void*);
  struct Garbage {
    void* ptr = nullptr;
    Deleter drop = nullptr;
    int64_t after = 0;
  };

  void apply(const Command& c);
  void block(int n);
  void retire(void* ptr, Deleter drop);
  void sweep();

  SpscQueue<Command, 8192> commands_;
  SpscQueue<Garbage, 1024> garbage_;
  std::mutex producer_, collector_;

  // Só a thread de áudio toca daqui para baixo.
  std::array<Garbage, 256> retired_{};
  int retiredCount_ = 0;
  ToneGenerator tone_;
  std::array<const WaveTable*, ToneScene::kLayers> drawn_{};
  Limiter limiter_;
  bool eco_ = false;
  bool kids_ = false;
  float kidsCap_ = 0.5f, kidsMix_ = 0.0f;
  std::array<Svf, 4> kidsFilter_{};
  SvfCoefs kidsA_, kidsB_;
  int64_t now_ = 0;
  int quiet_ = 0;
  alignas(64) std::array<float, kMaxBlock> l_{}, r_{}, reverb_{}, delay_{};

  History history_;
  Broadcast<Event, 4096> events_;
  std::atomic<int64_t> frames_{0};
  std::atomic<float> limiterGain_{1.0f};
  std::atomic<double> toneHz_{0.0};
  std::atomic<bool> idle_{true};
};

}  // namespace ressoa
