// Gravações de instrumentos reais: lidas de FLAC na thread de quem pede, guardadas em 24 bits e emprestadas ao áudio.
#pragma once

#include <array>
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <memory>
#include <vector>

namespace ressoa {

// Uma gravação aberta, com três bytes por número: três quartos da memória do ponto flutuante, sem perder nada do arquivo.
class SampleData {
 public:
  // Nulo se os bytes não são um FLAC inteiro de 1 ou 2 canais.
  static std::unique_ptr<SampleData> fromFlac(const void* bytes, size_t size);
  // Para testes e sons calculados: canais intercalados, de -1 a 1.
  static std::unique_ptr<SampleData> fromFloat(const float* interleaved, int frames, int channels);

  int frames() const { return frames_; }
  int channels() const { return channels_; }
  double rate() const { return rate_; }
  size_t bytes() const { return static_cast<size_t>(frames_) * static_cast<size_t>(channels_) * 3; }

  // Abre `count` quadros a partir de `from`. Em gravação mono só escreve em `l`. O trecho precisa existir.
  void unpack(int from, int count, float* l, float* r) const;

 private:
  SampleData(int frames, int channels, double rate);
  void pack(const int32_t* interleaved, int from, int count);  // 32 bits alinhados à esquerda

  int frames_, channels_;
  double rate_;
  std::unique_ptr<uint8_t[]> data_;
};

struct ZoneSpec {
  float root = 60.0f, cents = 0.0f;  // a gravação soa `cents` acima da nota `root`
  int low = 0, high = 127;           // notas
  int velLow = 1, velHigh = 127;     // forças
  float gain = 1.0f;                 // leva a gravação a -18 LUFS
  int loopStart = 0, loopEnd = 0;    // toca até loopEnd - 1 e volta a loopStart; iguais: sem loop
};

// O lugar de uma gravação dentro do instrumento. A gravação entra e sai a qualquer momento; quem está tocando segura
// a sua até o fim, e a memória só volta quando ninguém mais segura.
class SampleZone {
 public:
  explicit SampleZone(const ZoneSpec& spec) : spec_(spec) {}
  ~SampleZone();
  SampleZone(const SampleZone&) = delete;
  SampleZone& operator=(const SampleZone&) = delete;
  const ZoneSpec& spec() const { return spec_; }

  // Thread de áudio. `hold` devolve nulo se a gravação não está aqui; o que não for nulo pede um `letGo`.
  const SampleData* hold() const;
  void letGo() const { holders_.fetch_sub(1); }
  bool loaded() const { return data_.load(std::memory_order_acquire) != nullptr; }

  // Thread de controle, uma de cada vez.
  // Falso, e nada muda, se a gravação é mais curta que o loop anunciado.
  bool put(std::unique_ptr<SampleData> data);
  void take();
  // Apaga o que saiu e ninguém mais segura. Devolve a memória ainda ocupada, em bytes.
  size_t sweep();

 private:
  const ZoneSpec spec_;
  mutable std::atomic<int> holders_{0};
  std::atomic<const SampleData*> data_{nullptr};
  std::vector<std::unique_ptr<const SampleData>> leaving_;
};

}  // namespace ressoa
