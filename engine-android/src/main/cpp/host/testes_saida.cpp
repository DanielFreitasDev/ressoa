// O instante que se ouve: o palco e a agulha da música seguem esta conta, e a saída de som pode informar bobagem.
#include <cstdint>

#include "../core/heard_clock.h"
#include "teste.h"

using namespace ressoa;

namespace {

constexpr int64_t kSegundo = 1000000000LL;
constexpr int64_t kFila = 384;

int64_t amostras(double segundos) { return static_cast<int64_t>(segundos * kSampleRate); }
int64_t nanos(double segundos) { return static_cast<int64_t>(segundos * 1e9); }

// Uma saída que tocou por `ate` segundos e informa, 20 vezes por segundo, que o som está `atraso` segundos atrás do entregue.
void informa(HeardClock& relogio, double de, double ate, double atraso) {
  for (double t = de; t < ate; t += 0.05) relogio.mark(amostras(t - atraso), nanos(t), amostras(t), nanos(t));
}

double atraso(const HeardClock& relogio, double t) {
  return static_cast<double>(amostras(t) - relogio.heard(nanos(t), amostras(t), kFila)) / kSampleRate;
}

}  // namespace

CASO("saída: o instante ouvido segue o atraso informado, do celular à caixinha") {
  for (const double certo : {0.02, 0.18, 0.45}) {
    HeardClock relogio;
    informa(relogio, 1.0, 3.0, certo);
    CONFERE(std::abs(atraso(relogio, 3.02) - certo) < 0.001, "%.3f s de atraso no lugar de %.3f", atraso(relogio, 3.02), certo);
    CONFERE(relogio.refused() == 0, "%d medidas recusadas", relogio.refused());
  }
}

CASO("saída: um atraso impossível é recusado, e vale a última medida boa") {
  HeardClock relogio;
  informa(relogio, 1.0, 2.0, 0.04);
  informa(relogio, 2.0, 60.0, 4.6);
  CONFERE(std::abs(atraso(relogio, 60.0) - 0.04) < 0.001, "%.3f s de atraso", atraso(relogio, 60.0));
  CONFERE(relogio.refused() > 1000, "só %d medidas recusadas", relogio.refused());
}

CASO("saída: sem nenhuma medida boa, o que falta tocar é a fila") {
  HeardClock relogio;
  informa(relogio, 1.0, 5.0, 4.6);
  CONFERE(!relogio.known(), "acreditou em 4,6 s");
  CONFERE(amostras(5.0) - relogio.heard(nanos(5.0), amostras(5.0), kFila) == kFila, "não supôs a fila");
}

CASO("saída: ninguém ouve o que ainda não foi tocado, e a saída nova começa sem medida") {
  HeardClock relogio;
  informa(relogio, 1.0, 2.0, 0.04);
  // A saída engasgou por um segundo: o relógio anda, e o som, não.
  CONFERE(relogio.heard(2 * kSegundo + kSegundo, amostras(2.0), kFila) == amostras(2.0), "passou do que foi entregue");
  relogio.restart();
  CONFERE(!relogio.known() && relogio.refused() == 0, "a saída nova herdou a medida da antiga");
}
