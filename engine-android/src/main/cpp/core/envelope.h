// Envelope de ataque, sustentação no topo, queda, sustentação e soltura, com curvas.
#pragma once

#include <cmath>

#include "common.h"

namespace ressoa {

// Leva x de 0 a 1 para 0 a 1. Positiva anda depressa no começo, como um capacitor carregando; negativa, no fim.
class Curve {
 public:
  Curve() = default;
  explicit Curve(float amount) : k_(7.0f * amount), norm_(std::abs(k_) < 0.01f ? 0.0f : 1.0f / (1.0f - std::exp(-k_))) {}
  float at(float x) const { return norm_ == 0.0f ? x : (1.0f - std::exp(-k_ * x)) * norm_; }

 private:
  float k_ = 0.0f, norm_ = 0.0f;
};

struct EnvShape {
  float attack = 0.0f, hold = 0.0f, decay = 0.0f, sustain = 1.0f, release = 0.0f;  // segundos, menos sustain
  Curve attackCurve, curve;
  bool ignoresRelease = false;
};

class Envelope {
 public:
  // Recomeça a partir do valor em que está: repetir o ataque não cria degrau.
  void start(float from = 0.0f) {
    stage_ = Stage::Attack;
    time_ = 0.0f;
    from_ = value_ = from;
  }
  void release(const EnvShape& e) {
    if (e.ignoresRelease || stage_ == Stage::Release || stage_ == Stage::Done) return;
    stage_ = Stage::Release;
    time_ = 0.0f;
    from_ = value_;
  }

  // Anda `dt` segundos e devolve o valor nesse instante. `decayScale` encurta a queda (acento).
  float advance(const EnvShape& e, float dt, float decayScale = 1.0f) {
    time_ += dt;
    if (stage_ == Stage::Attack) {
      if (time_ < e.attack) {
        const float x = e.attackCurve.at(time_ / e.attack);
        return value_ = from_ + (1.0f - from_) * x * x * (3.0f - 2.0f * x);  // pontas sem quina: o ataque não estala
      }
      time_ -= e.attack;
      stage_ = Stage::Hold;
    }
    if (stage_ == Stage::Hold) {
      if (time_ < e.hold) return value_ = 1.0f;
      time_ -= e.hold;
      stage_ = Stage::Decay;
    }
    if (stage_ == Stage::Decay) {
      const float decay = e.decay * decayScale;
      if (time_ < decay) return value_ = 1.0f - (1.0f - e.sustain) * e.curve.at(time_ / decay);
      stage_ = Stage::Sustain;
    }
    if (stage_ == Stage::Sustain) return value_ = e.sustain;
    if (stage_ == Stage::Release && time_ < e.release) return value_ = from_ * (1.0f - e.curve.at(time_ / e.release));
    stage_ = Stage::Done;
    return value_ = 0.0f;
  }

  float value() const { return value_; }
  bool attacking() const { return stage_ == Stage::Attack; }
  bool released() const { return stage_ == Stage::Release || stage_ == Stage::Done; }
  // Nada mais vai soar, nem com a tecla presa.
  bool finished() const { return stage_ == Stage::Done || (stage_ == Stage::Sustain && value_ <= 1.0e-5f); }

 private:
  enum class Stage { Attack, Hold, Decay, Sustain, Release, Done };
  Stage stage_ = Stage::Done;
  float time_ = 0.0f, from_ = 0.0f, value_ = 0.0f;
};

}  // namespace ressoa
