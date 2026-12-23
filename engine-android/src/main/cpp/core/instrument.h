// O som de um canal: um timbre de síntese, as gravações de um instrumento ou um conjunto de bateria.
#pragma once

#include <array>
#include <cstdint>
#include <memory>
#include <vector>

#include "notes.h"
#include "patch.h"
#include "sample_voice.h"
#include "samples.h"

namespace ressoa {

// Uma peça da bateria: síntese, ou gravações em camadas de força.
struct KitPiece {
  struct Layer {
    int velLow = 1, velHigh = 127;
    int first = 0, count = 0;  // gravações que se alternam, em Instrument::zones
  };
  int choke = 0;  // peças com o mesmo número, diferente de zero, calam umas às outras
  float gain = 1.0f, pan = 0.0f;
  float note = 60.0f;            // a nota que o timbre de síntese toca
  std::unique_ptr<Patch> patch;  // nulo: gravações
  std::vector<Layer> layers;
};

// Montado pela thread de controle e imutável depois de entregue ao motor. Só as gravações entram e saem com ele em
// uso, pelas travas próprias de cada SampleZone.
class Instrument {
 public:
  enum class Kind : int { Synth = 0, Samples, Kit };

  static std::unique_ptr<Instrument> synth(std::unique_ptr<Patch> patch, int shape);
  static std::unique_ptr<Instrument> sampled(const SampleSettings& settings, const std::vector<ZoneSpec>& zones, int shape);
  // Peças numeradas como no General MIDI. As gravações chegam depois, por addZone.
  static std::unique_ptr<Instrument> kit(const SampleSettings& settings, int shape);

  // Montagem de um conjunto.
  bool setPiece(int drum, KitPiece piece);
  int addZone(const ZoneSpec& zone);

  Kind kind() const { return kind_; }
  int shape() const { return shape_; }  // número que o Kotlin deu, devolvido na fotografia
  const Patch* patch() const { return patch_.get(); }
  const SampleSettings& settings() const { return settings_; }
  OwnSends sends() const {
    if (patch_ != nullptr) return {patch_->sendReverb, patch_->sendDelay, patch_->sendChorus};
    return {settings_.sendReverb, settings_.sendDelay, settings_.sendChorus};
  }
  const KitPiece* piece(int drum) const { return drum >= 0 && drum < 128 ? pieces_[static_cast<size_t>(drum)].get() : nullptr; }
  int zoneCount() const { return static_cast<int>(zones_.size()); }
  SampleZone* zone(int i) const { return i >= 0 && i < zoneCount() ? zones_[static_cast<size_t>(i)].get() : nullptr; }

  // Thread de áudio. A melhor gravação já carregada para a nota e a força, segura para quem pediu; nulo se não há nenhuma.
  struct Held {
    const SampleZone* zone = nullptr;
    const SampleData* data = nullptr;
  };
  Held hold(float pitch, float velocity) const;
  Held hold(const KitPiece& piece, float velocity, uint32_t strike) const;

 private:
  Instrument(Kind kind, int shape) : kind_(kind), shape_(shape) {}

  const Kind kind_;
  const int shape_;
  std::unique_ptr<Patch> patch_;
  SampleSettings settings_;
  std::vector<std::unique_ptr<SampleZone>> zones_;
  std::array<std::unique_ptr<KitPiece>, 128> pieces_;
};

// Para a fila de descarte do motor (Engine::retire), que apaga ponteiros sem saber o tipo.
void dropInstrument(void* instrument);

}  // namespace ressoa
