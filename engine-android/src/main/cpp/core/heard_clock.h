// Diz qual amostra do motor chega ao ouvido em cada instante, a partir do que a saída de som informa de tempos em tempos.
#pragma once

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <cstdlib>

#include "common.h"

namespace ressoa {

class HeardClock {
 public:
  // O maior atraso em que dá para acreditar. Uma caixinha Bluetooth fica abaixo de meio segundo, e a fila da saída, de um décimo.
  static constexpr int64_t kLongest = static_cast<int64_t>(kSampleRate);

  // Esquece tudo. Só com a saída parada.
  void restart() {
    seq_ = 0;
    refused_ = 0;
  }

  // A saída informa que a amostra `frame` soou em `at`. `written` já foi entregue a ela até `now`. Só a thread de áudio chama.
  // Há aparelho que informa segundos de atraso: a medida é recusada, e vale a última boa, que anda sozinha com o relógio.
  void mark(int64_t frame, int64_t at, int64_t written, int64_t now) {
    if (std::abs(written - frame - frames(now - at)) > kLongest) {
      refused_.fetch_add(1, std::memory_order_relaxed);
      return;
    }
    const uint32_t s = seq_.load(std::memory_order_relaxed);
    seq_.store(s + 1, std::memory_order_relaxed);
    std::atomic_thread_fence(std::memory_order_release);
    frame_.store(frame, std::memory_order_relaxed);
    at_.store(at, std::memory_order_relaxed);
    seq_.store(s + 2, std::memory_order_release);
  }

  bool known() const { return seq_.load() != 0; }
  int refused() const { return refused_.load(); }

  // A amostra ouvida em `nanos`, nunca além de `written`. Sem medida boa, supõe que `queued` amostras ainda estão na fila.
  int64_t heard(int64_t nanos, int64_t written, int64_t queued) const {
    for (int attempt = 0; attempt < 4; ++attempt) {
      const uint32_t before = seq_.load(std::memory_order_acquire);
      const int64_t frame = frame_.load(std::memory_order_relaxed);
      const int64_t at = at_.load(std::memory_order_relaxed);
      std::atomic_thread_fence(std::memory_order_acquire);
      if ((before & 1u) != 0 || seq_.load(std::memory_order_relaxed) != before) continue;
      if (before == 0) break;
      return std::min(frame + frames(nanos - at), written);
    }
    return written - queued;
  }

 private:
  static int64_t frames(int64_t nanos) { return nanos * static_cast<int64_t>(kSampleRate) / 1000000000LL; }

  std::atomic<uint32_t> seq_{0};
  std::atomic<int64_t> frame_{0}, at_{0};
  std::atomic<int> refused_{0};
};

}  // namespace ressoa
