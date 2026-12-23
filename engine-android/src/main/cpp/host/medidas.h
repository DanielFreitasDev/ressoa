// Medições de áudio usadas pelos testes.
#pragma once

#include <vector>

namespace medidas {

struct Seno {
  double hz = 0.0, amplitude = 0.0;
  double resto = 0.0;  // RMS do que sobra depois de tirar o seno, dividido pelo RMS do seno
};

// Ajusta um seno perto de `palpite` por mínimos quadrados, refinando a frequência pela fase.
Seno ajusta(const std::vector<float>& x, double palpite, size_t de, size_t ate);

// Amplitude de uma única frequência, com janela: os harmônicos vizinhos não vazam para a medida.
double amplitudeEm(const std::vector<float>& x, double hz, size_t de, size_t ate);

// Espectro de amplitude (janela de Blackman-Harris de 7 termos), tamanho potência de 2. O índice k vale k*sr/n Hz.
std::vector<double> espectro(const std::vector<float>& x, size_t de, size_t n);

// Energia acima de `hz`, em dBFS, medida em janelas de 512 amostras; devolve a pior janela.
double acimaDe(const std::vector<float>& x, double hz);

// Pico verdadeiro com 16 pontos entre cada par de amostras.
double picoVerdadeiro(const std::vector<float>& x);

double db(double v);

}  // namespace medidas
