// O que os efeitos têm em comum: cálculo em passos fixos, limpeza da entrada e troca de atraso sem estalo.
#pragma once

#include <algorithm>
#include <cmath>

#include "bus.h"
#include "common.h"

namespace ressoa {

// Os coeficientes são refeitos a cada 32 amostras (0,7 ms), contadas dentro do efeito. O resultado fica igual seja
// qual for o tamanho do bloco que o motor pedir.
inline constexpr int kFxTick = 32;

// Um parâmetro que anda uma vez por passo, e não por amostra.
inline Smoothed perTick(float seconds, double value) { return Smoothed(seconds / static_cast<float>(kFxTick), value); }

// NaN, infinito e valores absurdos viram silêncio antes de entrar na memória de um filtro, de onde não sairiam mais.
inline float clean(float x) { return std::abs(x) < 1000.0f ? x : 0.0f; }

// Como std::clamp, mas NaN vira o limite de baixo em vez de passar adiante.
inline float within(float v, float lo, float hi) { return v >= lo ? (v <= hi ? v : hi) : lo; }

inline bool silent(const float* l, const float* r, int n) {
  float peak = 0.0f;
  for (int i = 0; i < n; ++i) peak = std::max(peak, std::abs(clean(l[i])) + std::abs(clean(r[i])));
  return peak < 1.0e-6f;
}

// Chama run(início, quantidade) em pedaços que terminam na grade de kFxTick, com tick() no começo de cada passo.
template <class Tick, class Run>
inline void onGrid(int& phase, int n, Tick&& tick, Run&& run) {
  for (int at = 0; at < n;) {
    if (phase == 0) tick();
    const int m = std::min(n - at, kFxTick - phase);
    run(at, m);
    at += m;
    phase = (phase + m) % kFxTick;
  }
}

// Troca o tempo de um atraso misturando a leitura antiga com a nova. Deslizar a leitura mudaria o tom do que já
// está gravado, como uma fita acelerando.
class TapFade {
 public:
  TapFade(float seconds, int samples) : step_(1.0f / (seconds * kSampleRateF)), from_(samples), to_(samples), want_(samples) {}
  void set(int samples) { want_ = samples; }
  void jump() {
    from_ = to_ = want_;
    mix_ = 1.0f;
  }
  // Avança uma amostra. A leitura certa é from() + (to() - from()) * mix().
  float next() {
    if (mix_ >= 1.0f) {
      if (want_ == to_) return 1.0f;
      from_ = to_;
      to_ = want_;
      mix_ = 0.0f;
    }
    mix_ = std::min(1.0f, mix_ + step_);
    return smoothstep(mix_);
  }
  int from() const { return from_; }
  int to() const { return to_; }

 private:
  float step_, mix_ = 1.0f;
  int from_, to_, want_;
};

}  // namespace ressoa
