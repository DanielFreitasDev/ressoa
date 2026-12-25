// Constantes e utilidades usadas por todo o motor.
#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>

#if defined(__aarch64__)
#include <arm_acle.h>
#elif defined(__x86_64__)
#include <immintrin.h>
#endif

// Marca o que roda na thread de áudio. O RealtimeSanitizer acusa, nos testes do computador, qualquer
// alocação, trava ou chamada ao sistema feita a partir daqui.
#if defined(__clang__) && defined(__has_cpp_attribute)
#if __has_cpp_attribute(clang::nonblocking)
#define RESSOA_RT [[clang::nonblocking]]
#endif
#endif
#ifndef RESSOA_RT
#define RESSOA_RT
#endif

namespace ressoa {

inline constexpr double kSampleRate = 48000.0;
inline constexpr float kSampleRateF = 48000.0f;
inline constexpr double kPi = 3.14159265358979323846;
inline constexpr double kTwoPi = 2.0 * kPi;

// O motor calcula em pedaços de no máximo 64 amostras (1,3 ms) e corta o pedaço onde houver um evento,
// então toda nota começa na amostra exata.
inline constexpr int kMaxBlock = 64;

// Quantas amostras faltam de `now` até a que termina nestes 32 bits; negativo se ela já passou. Vale para até 12 horas de distância.
inline int64_t framesUntil(int32_t low, int64_t now) {
  return static_cast<int32_t>(static_cast<uint32_t>(low) - static_cast<uint32_t>(now));
}

inline float dbToGain(float db) { return std::pow(10.0f, db * 0.05f); }
inline float gainToDb(float g) { return 20.0f * std::log10(std::max(g, 1.0e-9f)); }
inline double midiToHz(double note) { return 440.0 * std::exp2((note - 69.0) / 12.0); }
inline double hzToMidi(double hz) { return 69.0 + 12.0 * std::log2(hz / 440.0); }

// Coeficiente de um filtro de um polo que percorre 63% do caminho em `seconds`.
inline float onePoleCoef(float seconds) { return 1.0f - std::exp(-1.0f / (std::max(seconds, 1.0e-5f) * kSampleRateF)); }

// Curva em S com derivada zero nas pontas: liga e desliga som sem estalo.
inline float smoothstep(float x) {
  x = std::clamp(x, 0.0f, 1.0f);
  return x * x * x * (x * (x * 6.0f - 15.0f) + 10.0f);
}

// Números minúsculos (denormais) deixam a conta de ponto flutuante dezenas de vezes mais lenta. Na cauda de um
// reverb isso estouraria o tempo do bloco, então eles viram zero enquanto o motor calcula.
class FlushDenormals {
 public:
  FlushDenormals() {
#if defined(__aarch64__)
    saved_ = __arm_rsr64("fpcr");
    __arm_wsr64("fpcr", saved_ | (1ull << 24));
#elif defined(__x86_64__)
    saved_ = _mm_getcsr();
    _mm_setcsr(static_cast<unsigned>(saved_) | 0x8040u);
#endif
  }
  ~FlushDenormals() {
#if defined(__aarch64__)
    __arm_wsr64("fpcr", saved_);
#elif defined(__x86_64__)
    _mm_setcsr(static_cast<unsigned>(saved_));
#endif
  }
  FlushDenormals(const FlushDenormals&) = delete;
  FlushDenormals& operator=(const FlushDenormals&) = delete;

 private:
  uint64_t saved_ = 0;
};

// Gerador de números aleatórios rápido e repetível: a mesma semente dá sempre a mesma música.
class Rng {
 public:
  explicit Rng(uint64_t seed = 0x9E3779B97F4A7C15ull) { reseed(seed); }
  void reseed(uint64_t seed) {
    // splitmix64: espalha sementes parecidas (1, 2, 3...) por todo o espaço
    seed += 0x9E3779B97F4A7C15ull;
    seed = (seed ^ (seed >> 30)) * 0xBF58476D1CE4E5B9ull;
    seed = (seed ^ (seed >> 27)) * 0x94D049BB133111EBull;
    s_ = (seed ^ (seed >> 31)) | 1ull;
  }
  uint32_t next() {
    s_ ^= s_ << 13;
    s_ ^= s_ >> 7;
    s_ ^= s_ << 17;
    return static_cast<uint32_t>(s_ >> 32);
  }
  float bipolar() { return static_cast<float>(static_cast<int32_t>(next())) * (1.0f / 2147483648.0f); }
  float unipolar() { return static_cast<float>(next() >> 8) * (1.0f / 16777216.0f); }

 private:
  uint64_t s_ = 1;
};

// Valor que nunca salta: segue o alvo por dois filtros em série, com derivada contínua, e pousa exato nele.
class Smoothed {
 public:
  explicit Smoothed(float seconds = 0.012f, double value = 0.0) : k_(onePoleCoef(seconds * 0.5f)), a_(value), b_(value), target_(value) {}
  void setTime(float seconds) { k_ = onePoleCoef(seconds * 0.5f); }
  void set(double target) { target_ = target; }
  void jump(double value) { a_ = b_ = target_ = value; }
  double target() const { return target_; }
  double value() const { return b_; }
  bool settled() const { return b_ == target_ && a_ == target_; }
  double next() {
    if (settled()) return b_;
    a_ += (target_ - a_) * k_;
    b_ += (a_ - b_) * k_;
    // O alvo tem que ser atingido de verdade: 60 Hz precisa virar 60 Hz, e não 59,9999.
    if (std::abs(target_ - b_) < 1.0e-9 * (1.0 + std::abs(target_)) && std::abs(target_ - a_) < 1.0e-9 * (1.0 + std::abs(target_))) {
      a_ = b_ = target_;
    }
    return b_;
  }

 private:
  double k_;
  double a_, b_, target_;
};

}  // namespace ressoa
