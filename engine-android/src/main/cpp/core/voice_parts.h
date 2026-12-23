// As peças que a voz de síntese liga em sequência: ruído, corda, lâminas, filtros, vogais e distorção.
// Todas trabalham em pedaços de até kVoiceTick amostras e seguem retas entre um passo de controle e o seguinte.
#pragma once

#include <array>
#include <cstdint>

#include "common.h"
#include "patch.h"
#include "simd.h"
#include "sinc.h"

namespace ressoa {

// Altura que anda em linha reta, em semitons, até a nota pedida.
class Glide {
 public:
  void jump(float pitch) {
    now_ = to_ = pitch;
    perSecond_ = 0.0f;
  }
  void to(float pitch, float seconds) {
    if (!(seconds > 0.0f)) return jump(pitch);
    to_ = pitch;
    perSecond_ = (to_ - now_) / seconds;
  }
  void from(float pitch, float seconds) {
    now_ = pitch;
    to(to_, seconds);
  }
  float advance(float dt) {
    if (perSecond_ == 0.0f) return now_;
    now_ += perSecond_ * dt;
    if ((to_ - now_) * perSecond_ <= 0.0f) jump(to_);
    return now_;
  }
  float now() const { return now_; }
  float target() const { return to_; }

 private:
  float now_ = 60.0f, to_ = 60.0f, perSecond_ = 0.0f;
};

class NoiseSource {
 public:
  void start(uint64_t seed);
  // `perSecond` acima de zero segura cada sorteio por um tempo: o ruído grosso dos videogames.
  void render(Wave kind, float perSecond, float* out, int n);

 private:
  Rng rng_;
  float b0_ = 0, b1_ = 0, b2_ = 0, b3_ = 0, b4_ = 0, b5_ = 0, b6_ = 0, brown_ = 0;  // memórias dos filtros de cor
  float held_ = 0.0f, until_ = 0.0f;
};

// Parciais que nascem juntos e morrem cada um no seu tempo: sino, lâmina, tambor de aço.
class ModalBank {
 public:
  void reset();
  void strike(const Patch& p, float velocity);  // soma energia ao que ainda vibra
  void tune(const Patch& p, float hz, float note);
  void render(float* out, int n);

 private:
  alignas(16) std::array<float, Patch::kPartials> re_{}, im_{}, cos_{}, sin_{};
  float hz_ = 0.0f;
};

// Corda de Karplus e Strong: uma volta de atraso com o período da nota, que perde um pouco de agudo a cada passagem.
class PluckedString {
 public:
  void pluck(const Patch& p, float hz, float velocity, uint64_t seed);
  void tune(float hz);
  void render(float* out, int n);

 private:
  static constexpr int kSize = 2048;  // cabe a nota mais grave que o ouvido percebe como nota (24 Hz)
  void put(float v);
  void setLoss();

  std::array<float, kSize + Sinc::kTaps> loop_{};
  int at_ = 0;
  float hz_ = 0.0f, delay_ = 0.0f, delayStep_ = 0.0f;
  float decay_ = 1.0f, bright_ = 0.5f, gain_ = 0.0f, dark_ = 0.0f;
  float y1_ = 0.0f, y2_ = 0.0f;
};

class RampedFilter {
 public:
  void reset();
  // Destino do próximo passo; `now` pula direto para ele.
  void set(const FilterSpec& spec, float logCut, float resonance, bool now);
  void process(float* l, float* r, int n);  // r nulo: um canal só

 private:
  struct Memory {
    float a = 0, b = 0, c = 0, d = 0;
  };
  void states(float* x, Memory& m, int n) const;
  void ladder(float* x, Memory& m, int n) const;

  VoiceFilter kind_ = VoiceFilter::Off;
  float logCut_ = -1.0f, resonance_ = -1.0f, gTo_ = 0.0f, kTo_ = 1.0f;
  float g_ = 0.0f, gStep_ = 0.0f, k_ = 1.0f, kStep_ = 0.0f, drive_ = 1.0f, makeup_ = 1.0f;
  std::array<Memory, 2> memory_;
  // coeficientes de cada amostra do pedaço, iguais para os dois lados
  alignas(16) std::array<float, kVoiceTick> a1_{}, a2_{}, a3_{}, damp_{}, b1_{}, b2_{}, b3_{};
};

// Quatro ressonâncias da boca, na ordem em que ela se abre e se fecha: U, O, A, E, I.
class VowelFilter {
 public:
  void reset();
  void set(const Patch& p, float vowel, bool now);
  void process(float* l, float* r, int n, float mix);

 private:
  struct Coefs {
    F4 a1 = 0.0f, a2 = 0.0f, a3 = 0.0f, gain = 0.0f;
  };
  float vowel_ = -1.0f;
  Coefs now_, step_;
  std::array<F4, 2> ic1_{}, ic2_{};
};

// Distorção calculada no dobro da taxa: os harmônicos que ela cria não voltam como chiado.
class Shaper {
 public:
  void reset();
  void set(DriveKind kind, float db, bool now);
  void process(float* l, float* r, int n);
  // Ganho que devolve a um seno de amplitude 1 o volume que ele tinha antes de distorcer.
  static float makeup(DriveKind kind, float db);

 private:
  // Filtro de meia banda em dois caminhos de passa-tudo: 91 dB de rejeição, reto até 21 kHz.
  struct HalfBand {
    static constexpr int kStages = 8;
    std::array<float, kStages + 2> z{};
    void run(float& even, float& odd);
  };
  struct Side {
    HalfBand up, down;
    double before = 0.0;
  };
  float shape(float x, Side& s) const;

  DriveKind kind_ = DriveKind::Off;
  float gain_ = 1.0f, gainStep_ = 0.0f, level_ = 1.0f, levelStep_ = 0.0f, db_ = -1.0f;
  std::array<Side, 2> side_;
};

// Monta as tabelas compartilhadas. Quem cria um timbre chama antes, para a thread de áudio só ler.
void prepareVoiceTables();

}  // namespace ressoa
