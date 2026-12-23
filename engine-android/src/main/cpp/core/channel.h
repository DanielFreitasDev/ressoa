// Uma faixa da mesa de som: filtros, distorção, abaixamento pelo bumbo, volume, lado e envios.
#pragma once

#include <array>
#include <cstdint>

#include "bus.h"
#include "common.h"
#include "filter.h"
#include "fx_bass.h"
#include "notes.h"
#include "saturator.h"
#include "score.h"

namespace ressoa {

// Os controles são refeitos a cada 64 amostras (1,3 ms), contadas desde que o motor nasceu, e andam em linha reta
// entre um cálculo e outro. Assim o resultado não depende do tamanho do bloco que a saída pede.
inline constexpr int kControlFrames = kMaxBlock;
inline Smoothed perControl(float seconds, double value) { return Smoothed(seconds / static_cast<float>(kControlFrames), value); }

struct Ramp {
  float from = 0.0f, to = 0.0f;
  void jump(float v) { from = to = v; }
  void next(float v) {
    from = to;
    to = v;
  }
  float at(int i) const { return from + (to - from) * (static_cast<float>(i + 1) * (1.0f / static_cast<float>(kControlFrames))); }
  bool still() const { return from == to; }
};

class Channel {
 public:
  Channel();
  void set(Control control, float internal);  // já convertido por toInternal
  void setOn(bool on) { on_.set(on ? 1.0 : 0.0); }
  void setOwnSends(const OwnSends& own) { own_ = own; }

  // No começo de cada passo de controle. `gate` é o volume geral da música: tocar, pausar, parar.
  void tick(float gate);
  // Processa `in` no lugar e soma no som direto e nos envios. `at` é a posição dentro do passo de controle; `duck`,
  // quanto o bumbo abaixa agora (1 = nada). `active` diz se a faixa recebeu som novo.
  void process(Bus in, bool active, const float* duck, const MixBus& out, int at, int n);

  bool asleep() const { return asleep_; }
  bool feedsReverb() const { return !asleep_ && !(toReverb_.still() && toReverb_.to == 0.0f); }
  bool feedsDelay() const { return !asleep_ && !(toDelay_.still() && toDelay_.to == 0.0f); }
  bool feedsChorus() const { return !asleep_ && !(toChorus_.still() && toChorus_.to == 0.0f); }
  float level() const { return asleep_ ? 0.0f : volume_ * gate_; }  // para a fotografia
  // Volume na amostra `i` do passo de controle. Dormindo, é o que ela terá ao acordar.
  float fader(int i) const {
    return asleep_ ? dbToGain(static_cast<float>(gainDb_.target())) * static_cast<float>(on_.target()) * gate_ : fader_.at(i);
  }
  float pan() const { return static_cast<float>(pan_.value()); }

 private:
  struct Filter {  // 24 dB por oitava em duas seções
    Smoothed octave, mix;
    std::array<SvfCoefs, 2> now, goal;
    Ramp wet;
    std::array<std::array<Pair, 2>, 2> state{};
    bool moving = false;
    bool active() const { return wet.from > 0.0f || wet.to > 0.0f; }
  };

  void wake();
  void compute(bool jump);
  void design(Filter& f, bool cutsLows, bool turning, bool jump);
  template <bool kHigh>
  void filter(Filter& f, Pair* x, int at, int n);

  float gate_ = 1.0f, volume_ = 1.0f;
  Smoothed gainDb_, on_, pan_, resonance_, drive_, reverb_, delay_, chorus_, duck_, wide_;
  Filter low_, high_;  // corta-grave e corta-agudo
  OwnSends own_;
  Ramp fader_, left_, right_, push_, makeup_, driven_, toReverb_, toDelay_, toChorus_, depth_, together_, trim_;
  Saturator saturator_;
  MonoBass monoBass_;
  bool asleep_ = true, saturating_ = false;
  int quiet_ = 0;
};

}  // namespace ressoa
