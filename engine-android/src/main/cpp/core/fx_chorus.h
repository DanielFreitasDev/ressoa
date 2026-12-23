// Chorus de três vozes por lado. Cada voz é uma cópia com o atraso balançando devagar, em fases diferentes.
#pragma once

#include <array>
#include <vector>

#include "common.h"
#include "filter.h"
#include "fx_common.h"

namespace ressoa {

class Chorus {
 public:
  static constexpr int kVoices = 6;  // três à esquerda e três à direita

  Chorus();
  void setRate(float hz) noexcept RESSOA_RT;       // de 0,05 a 5 Hz
  void setDepth(float amount) noexcept RESSOA_RT;  // de 0 a 1; no máximo, desafina 25 centésimos de semitom
  // Soma as vozes na saída. O som direto não passa por aqui.
  void process(const float* inL, const float* inR, float* outL, float* outR, int n) noexcept RESSOA_RT;
  void clear() noexcept RESSOA_RT;
  bool tail() const { return quiet_ < kHold; }
  // Vai chegar som: começa a contar agora, e não na primeira amostra diferente de zero, que depende do corte do bloco.
  void wake() { quiet_ = 0; }

 private:
  static constexpr int kTaps = 24;
  static constexpr int kPhases = 256;
  static constexpr uint32_t kSize = 2048;
  static constexpr int kHold = kSize;

  void tick();
  float read(const float* ring, float delay) const;

  // Seno cardinal com janela para cada fração de amostra: a interpolação comum (reta ou cúbica) apagaria os agudos,
  // e em quantidades diferentes conforme o atraso anda, o que se ouve como um chiado que vai e vem.
  std::vector<float> sinc_;
  std::array<std::vector<float>, 2> ring_;  // gravado em dobro, para ler 24 amostras seguidas sem dar a volta
  uint32_t at_ = 0;
  std::array<float, kVoices> sin_{}, cos_{}, turnSin_{}, turnCos_{};
  std::array<OnePole, 2> lowCut_{};
  Smoothed rate_, depth_;
  float swing_ = 0.0f, swingStep_ = 0.0f;  // balanço máximo do atraso, em amostras
  int phase_ = 0;
  int quiet_ = kHold;
};

}  // namespace ressoa
