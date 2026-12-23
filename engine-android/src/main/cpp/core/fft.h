// Transformada de Fourier para montar tabelas de onda e medir espectros. Não roda na thread de áudio.
#pragma once

#include <complex>
#include <vector>

namespace ressoa {

// No lugar, tamanho potência de 2. A inversa já divide por N.
void fft(std::vector<std::complex<double>>& data, bool inverse);

}  // namespace ressoa
