// Uma nota tocada a partir de uma gravação.
#pragma once

#include <array>
#include <cstdint>

#include "envelope.h"
#include "samples.h"
#include "synth_voice.h"

namespace ressoa {

namespace param {
// Ajustes de um instrumento de amostras. Contrato com o Kotlin (Instruments.kt).
enum SampleParam : int {
  kSampleGain = 0,       // dB
  kSampleAttack,         // s; suaviza o ataque gravado
  kSampleRelease,        // s
  kSampleVelocity,       // 0 a 1: quanto a força muda o volume
  kSampleBright,         // oitavas que o filtro fecha entre a força cheia da camada e a força zero
  kSampleVibratoHz,
  kSampleVibratoDepth,   // semitons
  kSampleVibratoDelay,   // s
  kSampleVibratoRise,    // s
  kSampleWheelGain,      // 0 a 1: quanto a modulação do canal comanda o volume
  kSampleWheelVibrato,   // 0 a 1: quanto ela comanda o vibrato
  kSamplePan,            // -1 a 1
  kSampleMono,           // MonoMode
  kSampleGlide,          // s
  kSampleSendReverb,     // 0 a 1
  kSampleSendDelay,
  kSampleSendChorus,
  kSampleParamCount
};
}  // namespace param

const std::array<ParamSpec, param::kSampleParamCount>& sampleSpecs();

struct SampleSettings {
  float gain = 1.0f, velocity = 1.0f, bright = 0.0f, pan = 0.0f, glide = 0.0f;
  EnvShape amp;
  float vibratoHz = 5.0f, vibratoDepth = 0.0f, vibratoDelay = 0.0f, vibratoRise = 0.0f;
  float wheelGain = 0.0f, wheelVibrato = 0.0f;
  MonoMode mono = MonoMode::Poly;
  float sendReverb = 0.0f, sendDelay = 0.0f, sendChorus = 0.0f;

  static SampleSettings make(const float* values, int count);
};

class SampleVoice {
 public:
  // Recebe a gravação já segura por `zone.hold()` e a devolve em `finish`.
  void start(const SampleZone& zone, const SampleData& data, const SampleSettings& settings, float pitch, float velocity);
  void finish();
  void glide(float pitch, float seconds) { pitch_.to(pitch, seconds); }
  void slideFrom(float pitch, float seconds) { pitch_.from(pitch, seconds); }
  void accent(float velocity) { forceTo_ = forceGain(velocity, settings_->velocity); }
  void release() { amp_.release(settings_->amp); }
  bool render(float* l, float* r, int n, const ChannelMotion& motion);

  float pitch() const { return pitch_.now(); }
  double hz() const { return hz_; }

 private:
  void control(const ChannelMotion& motion, int at, float dt);
  void piece(float* l, float* r, int n);
  void fetch(int from, int count, float* l, float* r) const;

  const SampleZone* zone_ = nullptr;
  const SampleData* data_ = nullptr;
  const SampleSettings* settings_ = nullptr;
  double at_ = 0.0;         // posição na gravação, em quadros
  bool looped_ = false;     // já voltou ao começo do loop ao menos uma vez
  float speed_ = 1.0f, speedStep_ = 0.0f;
  Glide pitch_;
  float hz_ = 0.0f;
  float force_ = 1.0f, forceTo_ = 1.0f;
  float time_ = 0.0f;
  float ampL_ = 0.0f, ampR_ = 0.0f, ampStepL_ = 0.0f, ampStepR_ = 0.0f;
  Envelope amp_;
  RampedFilter filter_;
  bool filtered_ = false, fresh_ = false, ending_ = false;
  int left_ = 0;
};

}  // namespace ressoa
