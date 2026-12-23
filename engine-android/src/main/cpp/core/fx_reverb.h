// Reverb de sala: difusão, primeiras reflexões e uma rede de 16 atrasos que se realimentam.
//
// A entrada passa por três etapas de difusão em 16 canais, que transformam um estalo em milhares de ecos em menos de
// 50 ms. Eles entram em 16 atrasos longos cujas saídas se misturam por uma matriz de Hadamard: ela espalha cada eco por
// todos os outros sem criar nem perder energia, então só os filtros de absorção decidem quanto a cauda dura. Cada linha
// ainda passa por um filtro passa-tudo, que borra o eco dela: sem ele, o comprimento da linha soaria como uma nota.
#pragma once

#include <array>
#include <vector>

#include "common.h"
#include "filter.h"
#include "fx_common.h"

namespace ressoa {

class Reverb {
 public:
  static constexpr int kLines = 16;
  static constexpr float kMaxPreDelay = 0.25f;

  Reverb();
  void setSize(float size) noexcept RESSOA_RT;         // 0 a 1: RT60 de 0,4 a 6 s em 1 kHz, em escala geométrica
  void setDamp(float damp) noexcept RESSOA_RT;         // 0 a 1: quanto os agudos morrem antes
  void setPreDelay(float seconds) noexcept RESSOA_RT;  // 0 a 0,25 s
  // Soma o som molhado na saída.
  void process(const float* inL, const float* inR, float* outL, float* outR, int n) noexcept RESSOA_RT;
  // Apaga a cauda e assume os parâmetros na hora. São 1 MB zerado: use entre músicas, e não a cada nota.
  void clear() noexcept RESSOA_RT;
  bool tail() const { return quiet_ < kHold; }  // ainda soa
  // Vai chegar som: começa a contar agora, e não na primeira amostra diferente de zero, que depende do corte do bloco.
  void wake() { quiet_ = 0; }

  static float rt60(float size) { return 0.4f * std::pow(15.0f, within(size, 0.0f, 1.0f)); }

 private:
  static constexpr int kSteps = 3;
  static constexpr uint32_t kLineSize = 8192, kDiffuserSize = 2048, kSmearSize = 512, kEarlySize = 512, kPreSize = 16384;
  static constexpr int kHold = 28800;  // mais que a soma de todos os atrasos em série
  using Frame = std::array<float, kLines>;

  static void hadamard(Frame& x);
  float blurEarly(size_t side, float x);
  void tick();
  void retune();
  void readLines(int m);
  void run(const float* inL, const float* inR, float* outL, float* outR, int m);

  std::vector<float> lines_;                       // uma linha depois da outra
  std::array<std::vector<Frame>, kSteps> diffuser_;
  std::array<std::array<int, kLines>, kSteps> diffuserDelay_{};
  std::array<Frame, kSteps> diffuserSign_{};
  std::vector<Frame> smear_;
  std::array<std::array<std::array<float, kEarlySize>, 3>, 2> early_{};
  std::vector<float> preL_, preR_;
  uint32_t at_ = 0;

  Smoothed size_, damp_;
  TapFade pre_;
  float scale_ = 1.0f, scaleTo_ = 1.0f, scaleMix_ = 1.0f;  // tamanho da sala: troca por mistura, como em TapFade
  Frame swing_{}, swingTo_{}, lfoSin_{}, lfoCos_{}, turnSin_{}, turnCos_{};

  // Absorção de cada volta: ganho no médio, e quanto o grave e o agudo diferem dele.
  Frame mid_{}, low_{}, high_{}, lowState_{}, highState_{};
  float lowCoef_ = 0.0f, highCoef_ = 0.0f, level_ = 0.0f, levelTo_ = 0.0f, levelStep_ = 0.0f;
  bool retuned_ = false;
  std::array<Svf, 2> rumble_{};
  SvfCoefs rumbleCoefs_;
  std::array<float, 2> dampState_{};
  float dampCoef_ = 1.0f;
  std::array<Frame, kFxTick> out_{};

  int phase_ = 0;
  int quiet_ = kHold;
};

}  // namespace ressoa
