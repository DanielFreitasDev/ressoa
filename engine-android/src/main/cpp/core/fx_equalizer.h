// Equalizador de seis bandas fixas. Cada banda imita a curva do circuito analógico até perto do limite do digital, em
// vez de espremer os agudos como a receita comum (transformada bilinear) faz.
#pragma once

#include <array>

#include "bus.h"
#include "common.h"
#include "filter.h"

namespace ressoa {

enum class EqBand : int { LowCut = 0, LowShelf, Bell1, Bell2, HighShelf, HighCut };

class Equalizer {
 public:
  static constexpr int kBands = 6;

  Equalizer();
  // hz de 20 a 20000, ganho de -24 a 24 dB (os cortes ignoram o ganho), q de 0,3 a 10.
  void setBand(EqBand band, float hz, float gainDb, float q) noexcept RESSOA_RT;
  // Todas começam desligadas. Desligada, ou com ganho 0, a banda não toca no som.
  void setEnabled(EqBand band, bool on) noexcept RESSOA_RT;
  void process(Bus bus, int n) noexcept RESSOA_RT;
  void clear() noexcept RESSOA_RT;

 private:
  // y = m0 * entrada + m1 * faixa + m2 * grave de um filtro de estado variável
  struct Coefs {
    SvfCoefs svf;
    float m0 = 1.0f, m1 = 0.0f, m2 = 0.0f;
  };
  struct Band {
    bool on = false;
    float gainWanted = 0.0f;
    Smoothed octave, gain, logQ, mix;
    Coefs now, goal;
    bool moving = false, active = false;
    std::array<Svf, 2> state{};
  };

  static bool isCut(int index) { return index == 0 || index == kBands - 1; }
  static Coefs design(EqBand type, double hz, double gainDb, double q, double mix);
  void aim(int index);
  void tick(int index);

  std::array<Band, kBands> bands_;
  int phase_ = 0;
};

}  // namespace ressoa
