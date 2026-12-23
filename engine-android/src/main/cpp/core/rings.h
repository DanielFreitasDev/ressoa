// Conversa entre a thread de áudio e o resto do app, sem trava em nenhum dos lados da thread de áudio.
#pragma once

#include <array>
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <memory>

#include "common.h"

namespace ressoa {

// Fila de um produtor e um consumidor. Quem tem mais de um produtor protege só o lado do produtor.
template <typename T, size_t N>
class SpscQueue {
  static_assert((N & (N - 1)) == 0, "tamanho precisa ser potência de 2");

 public:
  bool push(const T& v) {
    const size_t w = write_.load(std::memory_order_relaxed);
    if (w - read_.load(std::memory_order_acquire) >= N) return false;
    data_[w & (N - 1)] = v;
    write_.store(w + 1, std::memory_order_release);
    return true;
  }
  bool pop(T& v) {
    const size_t r = read_.load(std::memory_order_relaxed);
    if (r == write_.load(std::memory_order_acquire)) return false;
    v = data_[r & (N - 1)];
    read_.store(r + 1, std::memory_order_release);
    return true;
  }
  size_t size() const { return write_.load(std::memory_order_acquire) - read_.load(std::memory_order_acquire); }

 private:
  std::array<T, N> data_{};
  alignas(64) std::atomic<size_t> write_{0};
  alignas(64) std::atomic<size_t> read_{0};
};

// Os últimos segundos da música, para o visual desenhar o que está sendo ouvido agora, e não o que acabou de ser
// calculado. Vêm sem o acerto para caixas pequenas, que tira o grave de verdade. Um escreve, vários leem. Se alguém
// ler exatamente o trecho que está sendo escrito, pega amostras misturadas por um quadro: inofensivo para um desenho,
// e o preço de nunca fazer o áudio esperar.
class History {
 public:
  static constexpr int kFrames = 1 << 18;  // 5,4 s

  History() : left_(new std::atomic<float>[kFrames]()), right_(new std::atomic<float>[kFrames]()) {}

  void write(const float* l, const float* r, int n) {
    int64_t at = written_.load(std::memory_order_relaxed);
    for (int i = 0; i < n; ++i) {
      const auto k = static_cast<size_t>((at + i) & (kFrames - 1));
      left_[k].store(l[i], std::memory_order_relaxed);
      right_[k].store(r[i], std::memory_order_relaxed);
    }
    written_.store(at + n, std::memory_order_release);
  }

  // Avança o tempo sem gravar: com a tela apagada ninguém vai ler.
  void skip(int n) { written_.store(written_.load(std::memory_order_relaxed) + n, std::memory_order_release); }

  int64_t written() const { return written_.load(std::memory_order_acquire); }

  // Copia `count` amostras que terminam em `end` (sem incluir). O que ainda não existe ou já foi embora vem como zero.
  void read(int64_t end, float* l, float* r, int count) const {
    const int64_t top = written();
    const int64_t oldest = top - kFrames + kMaxBlock;
    for (int i = 0; i < count; ++i) {
      const int64_t at = end - count + i;
      const bool ok = at >= 0 && at < top && at >= oldest;
      const auto k = static_cast<size_t>(at & (kFrames - 1));
      if (l != nullptr) l[i] = ok ? left_[k].load(std::memory_order_relaxed) : 0.0f;
      if (r != nullptr) r[i] = ok ? right_[k].load(std::memory_order_relaxed) : 0.0f;
    }
  }

 private:
  std::unique_ptr<std::atomic<float>[]> left_, right_;
  std::atomic<int64_t> written_{0};
};

// Anúncios do motor (nota começou, nota acabou, bumbo, troca de seção), com a amostra exata em que acontecem.
// Um escreve e cada leitor guarda o próprio cursor. Leitor atrasado demais pula para o mais antigo que ainda existe.
template <typename T, size_t N>
class Broadcast {
  static_assert((N & (N - 1)) == 0, "tamanho precisa ser potência de 2");
  static_assert(sizeof(T) % sizeof(uint64_t) == 0, "o evento é copiado em palavras de 64 bits");
  static constexpr size_t kWords = sizeof(T) / sizeof(uint64_t);

 public:
  void push(const T& v) {
    const uint64_t at = head_.load(std::memory_order_relaxed);
    Slot& s = slots_[at & (N - 1)];
    uint64_t words[kWords];
    __builtin_memcpy(words, &v, sizeof(T));
    s.seq.store(at * 2 + 1, std::memory_order_relaxed);  // ímpar: em escrita
    std::atomic_thread_fence(std::memory_order_release);
    for (size_t i = 0; i < kWords; ++i) s.data[i].store(words[i], std::memory_order_relaxed);
    s.seq.store(at * 2 + 2, std::memory_order_release);
    head_.store(at + 1, std::memory_order_release);
  }

  uint64_t head() const { return head_.load(std::memory_order_acquire); }

  // Lê o item número `at`. Falso se ainda não existe, se já foi embora ou se foi sobrescrito durante a leitura.
  bool peek(uint64_t at, T& out) const {
    const Slot& s = slots_[at & (N - 1)];
    const uint64_t want = at * 2 + 2;
    uint64_t words[kWords];
    const uint64_t before = s.seq.load(std::memory_order_acquire);
    for (size_t i = 0; i < kWords; ++i) words[i] = s.data[i].load(std::memory_order_relaxed);
    std::atomic_thread_fence(std::memory_order_acquire);
    if (before != want || s.seq.load(std::memory_order_relaxed) != want) return false;
    __builtin_memcpy(&out, words, sizeof(T));
    return true;
  }

  int read(uint64_t& cursor, T* out, int max) const {
    const uint64_t end = head();
    if (cursor > end) cursor = end;
    if (end - cursor > N) cursor = end - N;
    int n = 0;
    while (cursor < end && n < max) {
      if (peek(cursor++, out[n])) ++n;
    }
    return n;
  }

 private:
  struct Slot {
    std::atomic<uint64_t> seq{0};
    std::array<std::atomic<uint64_t>, kWords> data{};
  };
  std::array<Slot, N> slots_{};
  std::atomic<uint64_t> head_{0};
};

}  // namespace ressoa
