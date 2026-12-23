// O filtro do DJ em um só botão: para a esquerda sobram os graves, para a direita sobram os agudos.
#pragma once

#include <array>

#include "bus.h"
#include "common.h"
#include "filter.h"

namespace ressoa {

class DjFilter {
 public:
  DjFilter();
  void setPosition(float position) noexcept RESSOA_RT;  // de -1 (só graves) a +1 (só agudos); 0 não toca no som
  void process(Bus bus, int n) noexcept RESSOA_RT;
  void clear() noexcept RESSOA_RT;

 private:
  void aim(float position);

  Smoothed position_;
  float now_ = 0.0f, mix_ = 0.0f;
  SvfCoefs flat_, peak_;
  std::array<std::array<Svf, 2>, 2> state_{};
};

}  // namespace ressoa
