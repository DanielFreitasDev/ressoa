// Leitura de um som entre duas amostras. Usada para mudar a altura das gravações e para afinar a corda dedilhada.
#pragma once

#include <algorithm>
#include <array>
#include <vector>

#include "simd.h"

namespace ressoa {

// Sinc com janela de Kaiser de 16 pontos. Quando o som é acelerado, os agudos que passariam da metade da taxa são
// cortados antes de virarem frequências falsas: há uma tabela para cada quarto de oitava de aceleração.
class Sinc {
 public:
  static constexpr int kTaps = 16;
  static constexpr int kBefore = kTaps / 2 - 1;  // pontos à esquerda da posição inteira
  static constexpr int kPhases = 256;
  static constexpr float kMaxSpeed = 8.0f;

  static const Sinc& shared();

  // Pesos para uma posição com parte fracionária `t`, com o som andando a `speed` amostras por amostra.
  struct Weights {
    F4 w[kTaps / 4];
    float apply(const float* x) const {  // x aponta para a posição inteira
      F4 s = w[0] * load4(x - kBefore);
      for (int k = 1; k < kTaps / 4; ++k) s += w[k] * load4(x - kBefore + 4 * k);
      return sum4(s);
    }
  };
  const float* table(float speed) const;
  static Weights weights(const float* table, float t) {
    const float at = t * kPhases;
    const int i = std::min(static_cast<int>(at), kPhases - 1);
    const F4 mix = at - static_cast<float>(i);
    const float* a = table + i * kTaps;
    Weights out;
    for (int k = 0; k < kTaps / 4; ++k) {
      const F4 from = load4(a + 4 * k);
      out.w[k] = from + (load4(a + kTaps + 4 * k) - from) * mix;
    }
    return out;
  }

 private:
  Sinc();
  static constexpr int kTables = 13;  // de 1x a 8x
  std::array<std::vector<float>, kTables> tables_;
};

}  // namespace ressoa
