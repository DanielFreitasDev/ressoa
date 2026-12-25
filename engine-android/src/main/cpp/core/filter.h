// Filtros. O principal é o de estado variável na forma TPT: continua estável quando o corte se move depressa.
#pragma once

#include <cmath>

#include "common.h"

namespace ressoa {

enum class FilterType : int { Off = 0, LowPass, HighPass, BandPass, Notch, LowPass24 };

struct SvfCoefs {
  float a1 = 1.0f, a2 = 0.0f, a3 = 0.0f, k = 1.0f;
  void set(float hz, float q) {
    const float g = std::tan(static_cast<float>(kPi) * std::clamp(hz, 10.0f, 22000.0f) / kSampleRateF);
    k = 1.0f / std::max(q, 0.3f);
    a1 = 1.0f / (1.0f + g * (g + k));
    a2 = g * a1;
    a3 = g * a2;
  }
};

class Svf {
 public:
  void reset() { ic1_ = ic2_ = 0.0f; }
  // Uma passada devolve as três saídas; quem chama escolhe.
  inline void tick(const SvfCoefs& c, float v0, float& low, float& band, float& high) {
    const float v3 = v0 - ic2_;
    const float v1 = c.a1 * ic1_ + c.a2 * v3;
    const float v2 = ic2_ + c.a2 * ic1_ + c.a3 * v3;
    ic1_ = 2.0f * v1 - ic1_;
    ic2_ = 2.0f * v2 - ic2_;
    low = v2;
    band = v1;
    high = v0 - c.k * v1 - v2;
  }
  inline float tick(const SvfCoefs& c, FilterType type, float x) {
    float l, b, h;
    tick(c, x, l, b, h);
    switch (type) {
      case FilterType::LowPass:
      case FilterType::LowPass24: return l;
      case FilterType::HighPass: return h;
      case FilterType::BandPass: return c.k * b;  // ganho 1 no centro, seja qual for a ressonância
      case FilterType::Notch: return l + h;
      default: return x;
    }
  }

 private:
  float ic1_ = 0.0f, ic2_ = 0.0f;
};

class OnePole {
 public:
  void setLowPass(float hz) { k_ = 1.0f - std::exp(-static_cast<float>(kTwoPi) * hz / kSampleRateF); }
  float low(float x) { return z_ += (x - z_) * k_; }
  float high(float x) { return x - low(x); }
  void reset() { z_ = 0.0f; }

 private:
  float k_ = 1.0f, z_ = 0.0f;
};

// Saturação suave: arredonda os picos em vez de cortar, e por isso soa quente em vez de rasgada.
template <class V>  // um número ou um vetor deles
inline V softClip(V x) {
  x = x < -3.0f ? V(-3.0f) : x;  // assim uma conta que explodiu (NaN) segue adiante, e o banco de vozes a vê
  x = x > 3.0f ? V(3.0f) : x;
  return x * (27.0f + x * x) / (27.0f + 9.0f * x * x);
}

}  // namespace ressoa
