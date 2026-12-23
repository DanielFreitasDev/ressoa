// Limitador com antecipação. Mede o pico verdadeiro (o que aparece entre as amostras quando o som vira tensão
// elétrica) e abaixa o volume antes de o pico chegar, então nunca corta a onda.
#pragma once

#include <array>
#include <cstdint>

#include "common.h"

namespace ressoa {

class Limiter {
 public:
  static constexpr int kAhead = 96;      // 2 ms de antecipação
  static constexpr int kTaps = 12;       // por fase do filtro que enxerga entre as amostras
  static constexpr int kPhases = 4;
  static constexpr int kLatency = kAhead + kTaps / 2;
  static constexpr float kCeiling = 0.861f;  // -1,3 dB: sobra para o medidor do outro usar um filtro diferente do nosso

  Limiter();
  void setCeiling(float gain) { ceiling_ = gain; }
  void reset();
  // Processa no lugar. Devolve o menor ganho aplicado no bloco (1 quando não precisou agir). Um segundo par pode ir junto: recebe o
  // mesmo atraso e o mesmo ganho, sem ser medido.
  float process(float* left, float* right, int n, float* alongLeft = nullptr, float* alongRight = nullptr);

 private:
  static constexpr int kDelay = 256;
  static constexpr int kHold = kAhead + 4;         // o ganho mínimo fica preso até o pico (e o vizinho dele) sair
  static constexpr int kBox = kAhead / 2;          // duas médias móveis em série: a curva do ganho não tem quina
  static constexpr double kFixed = 1073741824.0;   // 2^30: soma em inteiros, sem erro que se acumula

  float truePeak(const float* ring) const;

  std::array<std::array<float, kTaps>, kPhases - 1> fir_{};
  std::array<float, kDelay> dl_{}, dr_{}, al_{}, ar_{};
  // mínimo em janela deslizante: fila monotônica
  std::array<float, kDelay> qv_{};
  std::array<uint32_t, kDelay> qi_{};
  uint32_t qHead_ = 0, qTail_ = 0;
  std::array<int64_t, kBox> box1_{}, box2_{};
  int64_t sum1_ = 0, sum2_ = 0;
  uint32_t at_ = 0;
  int boxAt_ = 0;
  float env_ = 1.0f;
  float ceiling_ = kCeiling;
  float release_ = 0.0f;
};

}  // namespace ressoa
