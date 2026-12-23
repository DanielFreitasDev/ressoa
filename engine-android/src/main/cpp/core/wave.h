// Formas de onda. A mesma função que desenha o símbolo na tela gera as tabelas que soam.
#pragma once

#include <array>
#include <cstdint>
#include <memory>
#include <vector>

namespace ressoa {

enum class Wave : int32_t {
  Sine = 0,
  Triangle,
  Square,
  SawUp,
  SawDown,
  Pulse,
  HalfSine,
  Stairs,
  WhiteNoise,
  PinkNoise,
  BrownNoise,
  Custom,
  Count
};

inline bool isNoise(Wave w) { return w == Wave::WhiteNoise || w == Wave::PinkNoise || w == Wave::BrownNoise; }

// Um ciclo da onda ideal: `phase` de 0 a 1, resultado de -1 a 1. `width` só vale para Pulse.
double idealWave(Wave w, double phase, double width = 0.5);

// A cor dos ruídos. A mesma conta serve à área Frequência, aos timbres e ao desenho do símbolo.
class NoiseColor {
 public:
  // Soma de filtros de Paul Kellet: -3 dB por oitava, com erro abaixo de 0,1 dB.
  float pink(float white) {
    b0_ = 0.99886f * b0_ + white * 0.0555179f;
    b1_ = 0.99332f * b1_ + white * 0.0750759f;
    b2_ = 0.96900f * b2_ + white * 0.1538520f;
    b3_ = 0.86650f * b3_ + white * 0.3104856f;
    b4_ = 0.55000f * b4_ + white * 0.5329522f;
    b5_ = -0.7616f * b5_ - white * 0.0168980f;
    const float sum = b0_ + b1_ + b2_ + b3_ + b4_ + b5_ + b6_ + white * 0.5362f;
    b6_ = white * 0.115926f;
    return sum * 0.16f;
  }
  // -6 dB por oitava. O pequeno vazamento impede que o som se afaste do zero.
  float brown(float white) { return brown_ = brown_ * 0.9975f + white * 0.045f; }

 private:
  float b0_ = 0, b1_ = 0, b2_ = 0, b3_ = 0, b4_ = 0, b5_ = 0, b6_ = 0, brown_ = 0;
};

// Tabela de um ciclo em vários níveis de detalhe. Cada nível guarda só os harmônicos que cabem abaixo de 22 kHz
// na sua faixa de altura. Sem isso, os harmônicos que passam da metade da taxa de amostragem voltam dobrados
// como frequências estranhas (aliasing), o chiado metálico das quadradas e serras baratas.
class WaveTable {
 public:
  static constexpr int kMaxLevels = 23;
  static constexpr int kMaxHarmonics = 2048;

  struct Level {
    const float* data = nullptr;  // data[-1] e data[size..size+2] existem, para a interpolação não dar a volta
    int size = 0;
    int harmonics = 0;
  };

  static std::unique_ptr<WaveTable> fromIdeal(Wave w, double width = 0.5);
  // Um ciclo desenhado à mão, com qualquer número de pontos.
  static std::unique_ptr<WaveTable> fromCycle(const float* cycle, int count);
  // Amplitude de cada harmônico (o primeiro é a fundamental) e, se houver, a fase em ciclos.
  static std::unique_ptr<WaveTable> fromHarmonics(const float* amplitudes, const float* phases, int count);

  int levelCount() const { return levelCount_; }
  const Level& level(int i) const { return levels_[static_cast<size_t>(i)]; }

  // Posição contínua na escada de níveis para uma frequência; `level()` recebe a parte inteira.
  // Devolve o nível a usar e, em `mix`, quanto misturar do nível seguinte (de 0 a 1).
  int pick(double hz, float& mix) const;

  // Lê um nível com interpolação cúbica. `phase` de 0 (inclusive) a 1 (exclusive).
  static float read(const Level& l, double phase) {
    const double x = phase * l.size;
    const int i = static_cast<int>(x);
    const float t = static_cast<float>(x - i);
    const float* p = l.data + i;
    const float c0 = p[0];
    const float c1 = 0.5f * (p[1] - p[-1]);
    const float c2 = p[-1] - 2.5f * p[0] + 2.0f * p[1] - 0.5f * p[2];
    const float c3 = 0.5f * (p[2] - p[-1]) + 1.5f * (p[0] - p[1]);
    return ((c3 * t + c2) * t + c1) * t + c0;
  }

 private:
  struct Harmonic {
    double re, im;
  };
  static std::unique_ptr<WaveTable> build(const std::vector<Harmonic>& harmonics, double peak);

  std::vector<float> storage_;
  std::array<Level, kMaxLevels> levels_{};
  int levelCount_ = 0;
};

}  // namespace ressoa
