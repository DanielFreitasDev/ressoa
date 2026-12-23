// Todas as notas que soam ao mesmo tempo. Quem pede notas fala só com o contrato NoteRenderer.
#pragma once

#include <array>
#include <cstdint>
#include <memory>

#include "bus.h"
#include "common.h"
#include "instrument.h"
#include "notes.h"
#include "sample_voice.h"
#include "synth_voice.h"

namespace ressoa {

// Entradas dos efeitos, para os timbres e as peças de bateria que pedem envio próprio.
struct EffectSends {
  Bus reverb, delay, chorus;
  const std::array<float, kChannels>* gain = nullptr;  // volume de cada canal na mesa; nulo vale 1
};

class VoicePool final : public NoteRenderer {
 public:
  static constexpr int kVoices = 64;
  // Folga para as notas que estão saindo: quem cede a vez ainda desce por 5 ms, já fora da conta das 64.
  static constexpr int kSlots = kVoices + 32;

  explicit VoicePool(uint64_t seed = 1);
  ~VoicePool() override;  // devolve as gravações presas: os instrumentos precisam viver mais que ele
  VoicePool(const VoicePool&) = delete;
  VoicePool& operator=(const VoicePool&) = delete;

  void setInstrument(int channel, const Instrument* instrument) override;
  void start(const NoteStart& note) override;
  void release(int channel, int32_t id) override;
  void releaseAll(int channel) override;
  void silence(int channel) override;
  void slide(int channel, int32_t id, float pitch, float seconds) override;
  void setBend(int channel, float semitones) override;
  void setModulation(int channel, float amount) override;
  void setLegato(int channel, bool on) override;
  void setBeat(double beatsPerSecond, double beat) override;

  void render(std::array<BusBlock, kChannels>& out, std::array<bool, kChannels>& active, int frames) override {
    render(out, active, frames, nullptr);
  }
  // Como o de cima, e soma os envios próprios dos timbres em `sends`.
  void render(std::array<BusBlock, kChannels>& out, std::array<bool, kChannels>& active, int frames, const EffectSends* sends);

  int sounding() const override;
  bool uses(const Instrument* instrument) const override;
  void describe(Snapshot& shot) const override;

 private:
  struct Slot {
    // Held: tecla presa. Released: solta, com a cauda natural. Leaving: cedeu a vez e some em 5 ms.
    enum class State : uint8_t { Free, Held, Released, Leaving };
    State state = State::Free;
    bool sampled = false;
    bool oneShot = false;  // toca até o fim, mesmo depois de solta
    bool decays = false;   // morre sozinha: silêncio prolongado quer dizer que acabou
    int16_t channel = 0, choke = 0;
    int32_t id = 0;
    const Instrument* instrument = nullptr;
    int64_t born = 0;
    float gain = 1.0f, left = 1.0f, right = 1.0f;  // da peça no conjunto
    float reverb = 0.0f, delay = 0.0f, chorus = 0.0f;
    float peakL = 0.0f, peakR = 0.0f, fade = 1.0f;
    float peak() const { return std::max(peakL, peakR); }
    int quiet = 0;
    SynthVoice synth;
    SampleVoice sample;
  };
  struct Pressed {
    int32_t id = 0;
    float pitch = 0.0f, velocity = 0.0f;
  };
  struct Channel {
    const Instrument* instrument = nullptr;
    Smoothed bend{0.010f}, wheel{0.020f};
    bool legato = false;
    // Teclas presas em modo de uma voz só: ao soltar a última, a anterior volta.
    std::array<Pressed, 8> pressed{};
    int pressedCount = 0;
    std::array<uint16_t, 128> strikes{};  // golpes em cada peça, para alternar as gravações
  };

  Slot* acquire();
  Slot* newest(int channel, const Instrument* instrument);
  bool begin(const NoteStart& note, const Instrument& instrument, float velocity);
  bool beginPiece(const NoteStart& note, const Instrument& instrument, float velocity);
  void adopt(Slot& slot, const NoteStart& note, const Instrument& instrument);
  void leave(Slot& slot);
  void drop(Slot& slot);
  void letGo(Slot& slot);
  void glide(Slot& slot, float pitch, float seconds);
  bool mix(Slot& slot, BusBlock& out, int frames, const EffectSends* sends);
  void press(Channel& channel, const Pressed& note);
  template <class Each>
  void each(int channel, Each&& what);

  std::unique_ptr<std::array<Slot, kSlots>> slots_;
  std::array<Channel, kChannels> channels_;
  std::array<ChannelMotion, kChannels> motion_{};
  SynthVoice::Scratch scratch_;
  BusBlock voice_;
  Rng rng_;
  double beat_ = 0.0, beatsPerSecond_ = 2.0;
  int64_t clock_ = 0;
};

}  // namespace ressoa
