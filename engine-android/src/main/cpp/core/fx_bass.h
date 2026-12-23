// Graves para caixinha de som: harmônicos no lugar do que ela não alcança, e grave igual nos dois lados.
#pragma once

#include <array>

#include "bus.h"
#include "common.h"
#include "filter.h"

namespace ressoa {

// A caixa pequena não toca 40 Hz, mas quem ouve 80, 120, 160 e 200 Hz juntos percebe a altura de 40 Hz. Este efeito tira o
// grave inútil, que só gastaria a força do alto-falante, e põe esses harmônicos no lugar.
class BassEnhancer {
 public:
  BassEnhancer();
  void setLimitHz(float hz) noexcept RESSOA_RT;    // abaixo daqui a caixa não toca (30 a 200 Hz); 0 não corta nada
  void setAmount(float amount) noexcept RESSOA_RT;  // de 0 a 1
  void process(Bus bus, int n) noexcept RESSOA_RT;
  void clear() noexcept RESSOA_RT;
  bool active() const { return !off(amount_) || !off(cutMix_); }

 private:
  static bool off(const Smoothed& s) { return s.settled() && s.value() == 0.0; }
  static constexpr int kStages = 4;
  struct AllPass {
    double c = 0.0, z = 0.0;
    double tick(double x) {
      const double y = c * x + z;
      z = x - c * y;
      return y;
    }
  };

  void tick();
  void tune();
  float harmonics(float x);
  void resetSource();

  Smoothed amount_, limit_, cutMix_;
  SvfCoefs sourceA_, sourceB_, cutA_, cutB_, rumble_, block_;
  Svf sourceRumble_, source1_, source2_, blockState_;
  std::array<std::array<AllPass, kStages>, 2> quadrature_{};
  std::array<std::array<Svf, 2>, 2> cut_{};
  float envelope_ = 0.0f, attack_, release_;
  int phase_ = 0;
};

// Abaixo de 120 Hz os dois lados viram um só: a caixa mono não cancela o grave, e o estéreo dela rende mais.
class MonoBass {
 public:
  MonoBass();
  void setEnabled(bool on) noexcept RESSOA_RT;  // começa desligado
  void process(Bus bus, int n) noexcept RESSOA_RT;
  void clear() noexcept RESSOA_RT;

 private:
  void resetFilters();

  Smoothed mix_;
  SvfCoefs a_, b_;
  std::array<Svf, 2> mid_{};
  std::array<Svf, 4> side_{};
};

}  // namespace ressoa
