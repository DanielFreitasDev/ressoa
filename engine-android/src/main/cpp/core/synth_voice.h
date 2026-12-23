// Uma nota de síntese: até 4 osciladores com FM entre eles, corda, lâminas, filtros, vogais e distorção.
#pragma once

#include <array>
#include <cstdint>

#include "common.h"
#include "envelope.h"
#include "patch.h"
#include "voice_parts.h"

namespace ressoa {

// O que o canal impõe às vozes durante um bloco. Curvatura e modulação andam em reta do começo ao fim dele.
struct ChannelMotion {
  float bendFrom = 0.0f, bendTo = 0.0f;    // semitons
  float wheelFrom = 0.0f, wheelTo = 0.0f;  // 0 a 1
  double beat = 0.0, beatsPerSample = 0.0;
  int frames = kMaxBlock;
  int64_t clock = 0;  // amostras desde que o motor nasceu

  float at(float from, float to, int i) const {
    return from + (to - from) * std::min(1.0f, static_cast<float>(i) / static_cast<float>(frames));
  }
};

class SynthVoice {
 public:
  using Lane = std::array<float, kVoiceTick>;
  // Rascunho de um pedaço. Uma só cópia serve a todas as vozes e fica quente na memória rápida do processador.
  struct Scratch {
    alignas(16) std::array<std::array<Lane, 2>, 3> bus;  // antes do filtro 0, antes do filtro 1 e direto para a saída
    alignas(16) std::array<std::array<Lane, 2>, Patch::kOscs> osc;
    alignas(16) std::array<Lane, Patch::kOscs> signal;  // o que cada oscilador entrega à FM
    alignas(16) Lane extra;
    std::array<bool, 3> used;
  };

  void start(const Patch& patch, float pitch, float velocity, float seconds, uint64_t seed);
  // Leva a altura até outra nota sem novo ataque.
  void glide(float pitch, float seconds) { pitch_.to(pitch, seconds); }
  void slideFrom(float pitch, float seconds) { pitch_.from(pitch, seconds); }  // começa em outra altura e vai até a própria
  void accent(float velocity);                                                 // força da nota ligada
  void release();

  // Escreve `n` amostras (não soma). Falso quando a voz terminou.
  bool render(float* l, float* r, int n, const ChannelMotion& motion, Scratch& scratch);

  const Patch* patch() const { return patch_; }
  float pitch() const { return pitch_.now(); }
  double hz() const { return hz_; }  // o que soa agora, com vibrato, queda e arpejo
  bool attacking() const { return amp_.attacking(); }

 private:
  struct Osc {
    std::array<uint32_t, OscSpec::kCopies> phase{}, step{}, stepTo{}, stepDelta{};
    float width = 0.5f, widthStep = 0.0f;
    Envelope env;
    float amp = 0.0f, ampStep = 0.0f, force = 1.0f;
    float last = 0.0f, older = 0.0f;                               // saídas anteriores, para a FM que volta
    std::array<WaveTable::Level, OscSpec::kCopies> low{}, high{};  // níveis da tabela de cada cópia
    std::array<float, OscSpec::kCopies> mix{};
  };

  void control(const ChannelMotion& motion, int at, float dt);
  void aim(size_t i, float hz, float brightest, int64_t clock, bool now);
  void piece(float* l, float* r, int n, Scratch& s);
  void oscillator(size_t i, int from, int n, Scratch& s);
  void feedback(size_t i, int from, int n, const float* bend, Scratch& s);
  void add(SourceRoute route, float level, const float* l, const float* r, int n, Scratch& s);

  const Patch* patch_ = nullptr;
  Rng rng_;
  std::array<Osc, Patch::kOscs> osc_;
  std::array<std::array<float, Patch::kOscs>, Patch::kOscs> index_{}, indexStep_{};  // FM, em voltas de fase
  std::array<std::array<NoiseSource, 2>, Patch::kOscs> noise_;
  ModalBank modal_;
  PluckedString string_;
  std::array<RampedFilter, 2> filter_;
  VowelFilter vowel_;
  Shaper shaper_;

  Envelope amp_, env_;
  float ampL_ = 0.0f, ampR_ = 0.0f, ampStepL_ = 0.0f, ampStepR_ = 0.0f;
  float force_ = 1.0f, forceTo_ = 1.0f, velocity_ = 0.8f;
  bool accented_ = false;
  Glide pitch_;
  float hz_ = 0.0f;
  float time_ = 0.0f, seconds_ = 1.0f;
  float drop_ = 0.0f, drop2_ = 0.0f;
  std::array<double, 2> lfoPos_{};
  std::array<float, 2> lfoSlow_{}, lfoSlower_{};
  int burst_ = 0;
  float burstTime_ = 0.0f, burstLevel_ = 1.0f;
  bool fresh_ = false, released_ = false, ending_ = false;
  int left_ = 0;
};

}  // namespace ressoa
