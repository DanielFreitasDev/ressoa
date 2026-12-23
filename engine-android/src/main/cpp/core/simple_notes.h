// Som provisório das notas: um seno com um estalo no ataque. Existe para o motor não ficar mudo enquanto as vozes de
// verdade não chegam. Quem escolhe o gerador é makeNoteRenderer(), em note_factory.cpp.
#pragma once

#include <array>

#include "notes.h"

namespace ressoa {

class SimpleNotes : public NoteRenderer {
 public:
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
  void render(std::array<BusBlock, kChannels>& out, std::array<bool, kChannels>& active, int frames) override;
  int sounding() const override;
  bool uses(const Instrument* instrument) const override;
  void describe(Snapshot& shot) const override;

 private:
  struct Voice {
    int32_t id = 0;
    int channel = -1;  // -1: livre
    bool held = false;
    float pitch = 60.0f, to = 60.0f, glide = 0.0f;
    float velocity = 0.0f, level = 0.0f, fall = 1.0f, snap = 0.0f;
    double phase = 0.0, step = 0.0;
    int age = 0;
  };
  static constexpr int kVoices = 64;

  std::array<Voice, kVoices> voices_{};
  std::array<float, kChannels> bend_{};
  std::array<bool, kChannels> legato_{};
  std::array<const Instrument*, kChannels> instruments_{};
};

}  // namespace ressoa
