// Abaixa o som a cada bumbo e o deixa voltar em curva: o "respiro" da música eletrônica. Responde a um disparo, e não
// ao volume, então a volta é idêntica em toda batida.
#pragma once

#include <array>

#include "bus.h"
#include "common.h"

namespace ressoa {

class Ducker {
 public:
  Ducker();
  void setDepth(float amount) noexcept RESSOA_RT;  // 0 não abaixa; 1 cala por completo
  // Valem a partir do próximo disparo.
  void setAttack(float ms) noexcept RESSOA_RT;     // de 1 a 50
  void setHold(float ms) noexcept RESSOA_RT;       // de 0 a 500
  void setRelease(float ms) noexcept RESSOA_RT;    // de 10 a 2000
  // O disparo acontece `offset` amostras depois do começo do próximo process().
  void trigger(int offset) noexcept RESSOA_RT;
  void process(Bus bus, int n) noexcept RESSOA_RT;
  void clear() noexcept RESSOA_RT;

 private:
  float advance();

  Smoothed depth_;
  int attack_, hold_, release_;
  std::array<int, 8> pending_{};
  int pendingCount_ = 0;
  bool running_ = false;
  int at_ = 0, attackEnd_ = 0, holdEnd_ = 0, end_ = 0;
  float from_ = 0.0f, level_ = 0.0f;  // 0: som normal; 1: todo abaixado
};

}  // namespace ressoa
