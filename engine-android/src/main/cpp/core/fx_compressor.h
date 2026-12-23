// Compressor estéreo ligado: os dois lados recebem o mesmo ganho, senão a imagem andaria a cada batida.
#pragma once

#include <atomic>

#include "bus.h"
#include "common.h"

namespace ressoa {

class Compressor {
 public:
  Compressor();
  void setThreshold(float db) noexcept RESSOA_RT;
  void setRatio(float ratio) noexcept RESSOA_RT;  // 1 desliga; de 1 a 100
  void setKnee(float db) noexcept RESSOA_RT;      // largura do joelho, de 0 a 24 dB
  // Tempo para percorrer 63% do caminho, em dB.
  void setAttack(float ms) noexcept RESSOA_RT;
  void setRelease(float ms) noexcept RESSOA_RT;
  void setMakeup(float db) noexcept RESSOA_RT;
  // Devolve metade da redução que um som em 0 dBFS sofreria. Soma com setMakeup.
  void setAutoMakeup(bool on) noexcept RESSOA_RT;
  // Com keyL e keyR, quem comanda a redução é esse outro som (sidechain). Sem eles, o próprio bus.
  void process(Bus bus, int n, const float* keyL = nullptr, const float* keyR = nullptr) noexcept RESSOA_RT;
  void clear() noexcept RESSOA_RT;

  // De qualquer thread: a maior redução do último bloco, em dB (0 ou mais).
  float reductionDb() const { return meter_.load(std::memory_order_relaxed); }

 private:
  void aim();

  Smoothed threshold_, slope_, knee_, makeup_;
  float manualMakeup_ = 0.0f;
  bool autoMakeup_ = false;
  float attack_, release_;
  float reduction_ = 0.0f;
  std::atomic<float> meter_{0.0f};
};

}  // namespace ressoa
