// Os caminhos do som dentro do motor: o som direto e os envios para os efeitos.
#pragma once

#include <array>

#include "common.h"

namespace ressoa {

struct Bus {
  float* l;
  float* r;
};

// Um bloco estéreo de até kMaxBlock amostras.
struct BusBlock {
  alignas(64) std::array<float, kMaxBlock> l{};
  alignas(64) std::array<float, kMaxBlock> r{};
  void clear() {
    l.fill(0.0f);
    r.fill(0.0f);
  }
  Bus bus() { return {l.data(), r.data()}; }
};

// Onde cada gerador soma o que produz.
struct MixBus {
  Bus dry, reverb, delay, chorus;
};

}  // namespace ressoa
