// Medidor de volume percebido (ITU-R BS.1770-4 e EBU R128) e de pico verdadeiro. Roda fora da thread de áudio.
#pragma once

#include <array>
#include <cstdint>
#include <vector>

#include "common.h"

namespace ressoa {

class LoudnessMeter {
 public:
  static constexpr float kSilence = -70.0f;  // o que a norma trata como silêncio

  LoudnessMeter();
  void reset();
  void add(const float* left, const float* right, int n);

  float momentary() const { return recent(4); }   // últimos 0,4 s, em LUFS
  float shortTerm() const { return recent(30); }  // últimos 3 s
  float integrated() const;                       // o arquivo inteiro, sem contar as pausas
  float truePeakDb() const;                       // dBTP

 private:
  static constexpr int kHop = 4800;  // 100 ms: os blocos de 0,4 s da norma se sobrepõem em três quartos
  static constexpr int kPeakTaps = 48;
  static constexpr int kPeakPhases = 4;

  struct Biquad {
    double b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0;
  };
  struct State {
    double z1 = 0.0, z2 = 0.0;
  };

  float recent(size_t hops) const;
  void peak(size_t side, float x);

  std::array<Biquad, 2> weight_;
  std::array<std::array<State, 2>, 2> state_{};
  double energy_ = 0.0;
  int filled_ = 0;
  std::vector<double> hops_;  // energia média de cada 100 ms

  std::array<std::array<float, kPeakTaps>, kPeakPhases> fir_{};
  std::array<std::array<float, 2 * kPeakTaps>, 2> ring_{};
  int ringAt_ = 0;
  float peak_ = 0.0f;
};

}  // namespace ressoa
