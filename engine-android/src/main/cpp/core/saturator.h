// Distorção suave em estéreo, calculada no dobro da taxa: os harmônicos novos que não cabem na faixa audível são
// filtrados em vez de voltarem como notas falsas.
#pragma once

#include <array>
#include <cstddef>

#include "common.h"

namespace ressoa {

// Esquerda e direita na mesma instrução do processador.
using Pair = float __attribute__((vector_size(8)));

class Saturator {
 public:
  // Entra em cena como se já viesse tocando `x`: partir do zero faria os filtros cantarem no limite da faixa.
  void start(Pair x, float push, float level) {
    const Pair y = curve(x * push) * level;
    for (auto& path : up_) path.fill({x, x});
    for (auto& path : down_) path.fill({y, y});
  }

  // `push` empurra o som contra a curva; `level` devolve o volume. Os dois já vêm suavizados.
  Pair tick(Pair x, float push, float level) {
    const auto& c = coefs();
    const Pair a = curve(chain<0>(up_[0], c, x) * push) * level;
    const Pair b = curve(chain<1>(up_[1], c, x) * push) * level;
    // A segunda metade do filtro: a média dos dois caminhos apaga o que está acima da metade da faixa.
    const Pair even = chain<1>(down_[1], c, a), odd = chain<0>(down_[0], c, b);
    return (even + odd) * 0.5f;
  }

 private:
  static constexpr int kStages = 4;  // por caminho
  struct State {
    Pair x{}, y{};
  };
  using Path = std::array<State, kStages>;
  using Coefs = std::array<float, 2 * kStages>;

  static const Coefs& coefs();  // montados na primeira vez, por quem constrói o motor

  // Dois caminhos de filtros passa-tudo formam um filtro de meia banda com pouquíssimas contas.
  template <int kPath>
  static Pair chain(Path& path, const Coefs& c, Pair v) {
    for (size_t i = 0; i < kStages; ++i) {
      auto& s = path[i];
      const Pair y = (v - s.y) * c[i * 2 + kPath] + s.x;
      s.x = v;
      s.y = y;
      v = y;
    }
    return v;
  }

  // A mesma curva de softClip, para os dois lados de uma vez.
  static Pair curve(Pair x) {
    constexpr Pair kTop{3.0f, 3.0f};
    x = __builtin_elementwise_max(-kTop, __builtin_elementwise_min(kTop, x));
    const Pair xx = x * x;
    return x * (27.0f + xx) / (27.0f + 9.0f * xx);
  }

  std::array<Path, 2> up_{}, down_{};
  friend class Channel;
};

}  // namespace ressoa
