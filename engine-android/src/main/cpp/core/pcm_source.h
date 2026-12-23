// Áudio que vem de fora (um arquivo do celular): uma thread decodifica e enche a fila; a de áudio converte a taxa e toca.
#pragma once

#include <atomic>
#include <cstdint>
#include <vector>

#include "bus.h"
#include "common.h"
#include "rings.h"

namespace ressoa {

// A conversão usa seno cardinal com janela de Kaiser: cada amostra de saída olha 32 vizinhas de cada lado.
class PcmSource {
 public:
  static constexpr int kMinRate = 8000, kMaxRate = 192000;

  // `rate` é a taxa do arquivo; a fila guarda `seconds` dele.
  explicit PcmSource(int rate, float seconds = 1.0f);

  // Só a thread que decodifica.
  int write(const float* interleaved, int frames);  // devolve quantos quadros couberam
  int room() const;
  void flush(int64_t position);  // joga fora o que está na fila; o próximo write() é o quadro `position` do arquivo
  void finish() { finished_.store(true, std::memory_order_release); }  // não vem mais nada: toca até a última amostra

  // Qualquer thread.
  int rate() const { return rate_; }
  int64_t position() const { return position_.load(std::memory_order_relaxed); }  // quadro do arquivo que está saindo
  int underruns() const { return underruns_.load(std::memory_order_relaxed); }    // vezes em que a fila secou
  bool ended() const;  // tocou tudo depois de finish()
  void setPlaying(bool on) { playing_.store(on, std::memory_order_relaxed); }

  // Só a thread de áudio. Soma em `out`.
  void render(Bus out, int n) noexcept RESSOA_RT;
  bool silent() const { return gate_ == 0.0f; }

 private:
  static constexpr int kPhases = 512;
  static constexpr int kReach = 32;
  struct Flush {
    int64_t at = 0, position = 0;
  };

  float* kernel(int phase) { return &kernel_[static_cast<size_t>(phase) * static_cast<size_t>(taps_)]; }

  const int rate_;
  const int half_, taps_;  // vizinhas de cada lado e no total, em amostras do arquivo
  int64_t size_ = 1;
  std::vector<float> kernel_;
  // O começo da fila é repetido depois do fim: o filtro lê sempre um trecho seguido.
  std::vector<float> l_, r_;

  std::atomic<int64_t> written_{0};  // quadros escritos desde sempre
  std::atomic<int64_t> freed_{0};    // até onde a escrita pode reaproveitar
  Broadcast<Flush, 8> flushes_;
  std::atomic<bool> finished_{false}, playing_{false};
  std::atomic<int64_t> position_{0}, drained_{-1};
  std::atomic<int> underruns_{0};

  // Só a thread de áudio.
  int64_t read_ = 0, base_ = 0, basePosition_ = 0;  // quadro no centro do filtro; começo do trecho e a posição dele no arquivo
  int32_t fraction_ = 0;                            // resto exato da divisão das taxas, de 0 a 47999
  uint64_t seenFlush_ = 0;
  Flush pending_;
  float gate_ = 0.0f;
  bool fresh_ = true, starving_ = true, flushing_ = false;
  std::vector<float> edgeL_, edgeR_;
};

}  // namespace ressoa
