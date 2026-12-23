// Eco estéreo com pingue-pongue. Cada repetição passa de novo pelos filtros e por uma saturação suave.
#pragma once

#include <array>
#include <vector>

#include "common.h"
#include "filter.h"
#include "fx_common.h"

namespace ressoa {

class Delay {
 public:
  static constexpr float kMaxSeconds = 2.5f;

  Delay();
  void setTime(float seconds) noexcept RESSOA_RT;       // de 1 ms a 2,5 s
  void setFeedback(float amount) noexcept RESSOA_RT;    // de 0 a 0,98
  void setTone(float lowCutHz, float highCutHz) noexcept RESSOA_RT;
  void setPingPong(float amount) noexcept RESSOA_RT;    // 0: cada lado repete em si mesmo; 1: alterna os lados
  // Soma os ecos na saída.
  void process(const float* inL, const float* inR, float* outL, float* outR, int n) noexcept RESSOA_RT;
  void clear() noexcept RESSOA_RT;  // apaga os ecos e assume os parâmetros na hora
  bool tail() const { return quiet_ < kHold; }
  // Vai chegar som: começa a contar agora, e não na primeira amostra diferente de zero, que depende do corte do bloco.
  void wake() { quiet_ = 0; }

 private:
  static constexpr uint32_t kSize = 1u << 17;
  static constexpr int kHold = static_cast<int>(kMaxSeconds * kSampleRateF) + 4800;

  void tick();

  std::vector<float> l_, r_;
  uint32_t at_ = 0;
  TapFade tap_;
  Smoothed feedback_, cross_, lowCut_, highCut_;
  SvfCoefs lowCutCoefs_, highCutCoefs_;
  std::array<Svf, 2> lowCutState_{}, highCutState_{};
  int phase_ = 0;
  int quiet_ = kHold;
};

}  // namespace ressoa
