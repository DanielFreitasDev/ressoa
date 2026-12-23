// Saída de áudio do celular: liga o motor ao Oboe e diz qual amostra está sendo ouvida agora.
#pragma once

#include <oboe/Oboe.h>

#include <array>
#include <atomic>
#include <memory>
#include <mutex>

#include "../core/engine.h"

namespace ressoa {

class Output : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
 public:
  explicit Output(Engine* engine) : engine_(engine) {}
  ~Output() override { stop(); }

  // `live`: menor atraso possível, para tocar com o dedo. Senão, buffer folgado, que gasta menos bateria.
  bool start(bool live);
  void stop();
  bool running() const { return running_.load(); }

  // Amostra do motor que chega ao ouvido em `nanos` (relógio CLOCK_MONOTONIC).
  int64_t audibleFrame(int64_t nanos) const;
  double latencyMillis() const;
  int xruns() const;
  int sampleRate() const { return rate_.load(); }
  int burst() const { return burst_.load(); }
  bool lowLatency() const { return low_.load(); }

  oboe::DataCallbackResult onAudioReady(oboe::AudioStream* stream, void* data, int32_t frames) override;
  void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override;

 private:
  bool open(bool live);
  void close();
  void report(int xruns);

  Engine* engine_;
  std::shared_ptr<oboe::AudioStream> stream_;
  std::unique_ptr<oboe::LatencyTuner> tuner_;
  mutable std::mutex lock_;
  std::atomic<bool> running_{false}, low_{false};
  bool live_ = true;
  std::atomic<int> rate_{0}, burst_{0};
  // Par (amostra do motor, instante) publicado pela thread de áudio sem trava.
  std::atomic<uint32_t> markSeq_{0};
  std::atomic<int64_t> markFrame_{0}, markNanos_{0};
  int64_t streamStart_ = 0;  // amostra do motor em que esta saída começou
  int untilMark_ = 0;
  // Blocos contados pela parte do tempo que o cálculo gastou, de 5% em 5%. Só a thread de áudio escreve, e só se lê depois de fechar.
  std::array<int64_t, 21> spent_{};
};

}  // namespace ressoa
