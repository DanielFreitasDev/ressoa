// Gerador da área Frequência: até 4 ondas do usuário ou uma brincadeira pronta, com até 8 camadas.
#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>

#include "common.h"
#include "bus.h"
#include "filter.h"
#include "wave.h"

namespace ressoa {

// Tabelas das ondas prontas, montadas uma vez e compartilhadas por todos os motores.
class WaveBank {
 public:
  static const WaveBank& shared();
  const WaveTable* table(Wave w) const { return tables_[static_cast<size_t>(w)].get(); }

 private:
  WaveBank();
  std::array<std::unique_ptr<WaveTable>, static_cast<size_t>(Wave::Count)> tables_;
};

// Os números desta lista fazem parte do contrato com o Kotlin (ToneParam.kt). Só acrescente antes de Steps.
enum LayerParam : int {
  kOn = 0, kWave, kFreq, kGain, kPan, kWidth, kPhase,
  kVibRate, kVibDepth, kVibShape, kVib2Rate, kVib2Depth, kVib2Shape,
  kSweepFrom, kSweepTo, kSweepTime, kSweepMode,
  kPitchEnv, kPitchEnvTime, kPitchRandom,
  kTremRate, kTremDepth, kTremShape, kTrem2Rate, kTrem2Depth, kTrem2Shape,
  kRingHz, kRingDepth, kFmRatio, kFmIndex,
  kStepCount, kStepRate, kStepRateEnd, kStepRateTime, kStepJitter, kStepChance,
  kEnvAttack, kEnvHold, kEnvDecay,
  kFilterType, kFilterHz, kFilterQ, kFilterLfoRate, kFilterLfoDepth, kFilterLfoShape, kFilterEnv, kFilterEnvTime,
  kDrive, kSendReverb, kSendDelay,
  kStepDelay,       // segundos até o primeiro passo
  kStepWarp,        // quantas vezes mais rápido fica o último passo da sequência em relação ao primeiro
  kStepGainRandom,  // quanto a força de cada passo pode cair no sorteio, de 0 a 1
  kStepSeed,        // camadas com o mesmo número (acima de 0) sorteiam igual e batem juntas
  kLfoRestart,      // 1: vibrato, tremolo e filtro recomeçam do zero a cada passo
  kTranspose,       // semitons somados à altura, ao anel e ao filtro, sem recomeçar nada
  kMakeup,          // volume depois do filtro, fora da divisão de espaço entre as camadas
  kStepGlide,       // segundos para escorregar da altura de um passo até a do seguinte, se o som não parou
  kStepRest,        // segundos de pausa depois do último passo da sequência
  kLfoSeed,         // acima de 0, escolhe outro trecho do sorteio dos movimentos Steps e Drift; igual em duas camadas, andam juntas
  kStepVelocity = 64,  // 16 valores
  kStepPitch = 80,     // 16 valores, em semitons
  kLayerParamCount = 96
};

enum class SweepMode : int { Off = 0, Once, Loop, PingPong };
enum class LfoShape : int { Sine = 0, Triangle, Square, RampUp, RampDown, Steps, Drift };
// Oscilador lento, de -1 a 1. `hz` só serve para dar bordas de cerca de 3 ms à forma quadrada. `at` é o ponto do sorteio em que os
// movimentos sorteados começam.
float lfo(int shape, double pos, float hz, int64_t at = 0);

using LayerParams = std::array<float, kLayerParamCount>;
LayerParams defaultLayerParams();

struct ToneScene {
  static constexpr int kLayers = 8;
  std::array<LayerParams, kLayers> layers{};
  std::array<const WaveTable*, kLayers> custom{};
};


// Cuidado com a caixa e com o ouvido: abaixo do que a caixa alcança e acima de 12 kHz o volume cai sozinho.
struct Guard {
  float lowHz = 0.0f;  // 0 desliga
  float highHz = 12000.0f;
  bool on = true;
  float gain(double hz) const {
    if (!on) return 1.0f;
    float g = 1.0f;
    if (lowHz > 0.0f && hz < lowHz) {
      const float r = static_cast<float>(hz) / lowHz;
      g = std::max(r * r, 0.063f);  // 12 dB por oitava, até -24 dB
    }
    if (highHz > 0.0f && hz > highHz) {
      const float r = highHz / static_cast<float>(hz);
      g *= r * r * r;
    }
    return g;
  }
};

class ToneLayer {
 public:
  void load(const LayerParams& p, const WaveTable* custom, uint64_t seed);
  void set(int id, float value);
  void setCustom(const WaveTable* table);
  void restart(uint64_t seed);
  // Entra no meio do som. `lead` já soa: varredura, vibrato e tremolo das ondas de um mesmo som andam juntos.
  void enter(const ToneLayer* lead);
  void render(const MixBus& bus, int n, float norm, float normStep, const Guard& guard);
  bool audible() const { return p_[kOn] > 0.5f || gate_.value() > 1.0e-5; }
  bool on() const { return p_[kOn] > 0.5f; }
  double hz() const { return hz_; }
  // O que esta camada está soando agora, com vibrato, varredura e envelope.
  double playedHz() const { return inc_ * kSampleRate; }
  float amplitude() const { return std::max(std::abs(ampL_), std::abs(ampR_)); }
  float side() const { return ampL_ + ampR_ > 1.0e-6f ? (ampR_ - ampL_) / std::max(ampL_, ampR_) : 0.0f; }
  Wave wave() const { return now_.wave; }
  float loudness() const;
  bool uses(const void* table) const {
    return table == custom_ || table == now_.table || (fade_ > 0.0f && table == before_.table);
  }

 private:
  static constexpr int kChunk = 16;
  struct Source {
    Wave wave = Wave::Sine;
    const WaveTable* table = nullptr;
    bool operator==(const Source&) const = default;
  };

  void beginChunk(const Guard& guard);
  void trigger();
  float draw(int which) const;
  float sample(const Source& s, double phase, float width);
  float noise(Wave w);
  Source wanted() const;
  void follow();
  void settle();

  LayerParams p_ = defaultLayerParams();
  const WaveTable* custom_ = nullptr;
  Source now_, before_;
  float fade_ = 0.0f;   // 1 logo depois de trocar de onda, 0 quando só a nova soa
  bool fresh_ = true;   // ainda não soou desde que começou: nada a suavizar
  Rng rng_;

  Smoothed logHz_{0.012f}, gate_{0.050f}, gain_{0.020f}, pan_{0.020f}, width_{0.020f};
  Smoothed vibDepth_{0.020f}, tremDepth_{0.020f}, filterLog_{0.015f}, transpose_{0.012f}, makeup_{0.020f}, spared_{0.020f, 1.0};
  double hz_ = 60.0;
  double phase_ = 0.0, fmPhase_ = 0.0, ringPhase_ = 0.0;
  double inc_ = 0.0, incStep_ = 0.0;
  float ampL_ = 0.0f, ampR_ = 0.0f, stepL_ = 0.0f, stepR_ = 0.0f;
  float widthNow_ = 0.5f;
  int left_ = 0;
  double seconds_ = 0.0;
  double sweepPos_ = 0.0;  // em passadas inteiras: mudar o tempo de uma passada não tira a altura do lugar
  double vibPos_ = 0.0, vib2Pos_ = 0.0, tremPos_ = 0.0, trem2Pos_ = 0.0, filterPos_ = 0.0;
  // níveis da tabela escolhidos para este pedaço
  WaveTable::Level la_, lb_, pa_, pb_;
  float mix_ = 0.0f, mixBefore_ = 0.0f;
  // passos (batidas do coração, estalos do grilo...)
  double untilStep_ = 0.0;
  int step_ = 0;
  int64_t drawn_ = 0;  // passos já sorteados
  uint32_t stepSeed_ = 0;
  float ringInc_ = 0.0f;
  std::array<int64_t, 5> lfoAt_{};  // vibrato, segundo vibrato, tremolo, segundo tremolo e filtro
  float driveMean_ = 0.0f;
  enum class Env { Idle, Attack, Hold, Decay } stage_ = Env::Idle;
  float env_ = 0.0f, velocity_ = 1.0f, velocityTo_ = 1.0f, holdLeft_ = 0.0f, pitchEnv_ = 0.0f, filterEnv_ = 0.0f, stepSemis_ = 0.0f,
        semisTo_ = 0.0f, slide_ = 0.0f;
  NoiseColor color_;
  Svf svf_;
  SvfCoefs coefs_;
};

class ToneGenerator {
 public:
  ToneGenerator();
  // Tudo daqui para baixo roda na thread de áudio.
  void setParam(int layer, int id, float value);
  void setCustom(int layer, const WaveTable* table);
  void loadScene(const ToneScene& scene);
  void play(bool on);
  void setLevel(float gain) { level_.set(gain); }
  void setGuard(const Guard& guard) { guard_ = guard; }
  // Em caixa externa a subida é mais longa: dá tempo de tirar a mão do volume.
  void setRampSeconds(float on) { powerOn_ = std::clamp(on, 0.02f, 5.0f); }
  void render(const MixBus& bus, int n);
  // Falso quando a onda desenhada não soa mais, nem na passagem de uma cena para outra: só então ela pode ser apagada.
  bool uses(const void* table) const;
  bool playing() const { return playing_; }
  bool silent() const { return !playing_ && power_ <= 0.0f; }
  double mainHz() const { return banks_[active_][0].hz(); }
  const ToneLayer& layer(int i) const { return banks_[active_][static_cast<size_t>(i)]; }
  float power() const { return smoothstep(power_) * static_cast<float>(level_.value()) * norm_[static_cast<size_t>(active_)]; }

 private:
  using Bank = std::array<ToneLayer, ToneScene::kLayers>;
  void enter(const ToneScene& scene);
  void renderBank(Bank& bank, const MixBus& bus, int n, float from, float to, float& norm);

  std::array<Bank, 2> banks_;
  std::array<float, 2> norm_{1.0f, 1.0f};
  int active_ = 0;
  float cross_ = 1.0f;  // 1: só o banco ativo soa
  ToneScene next_;      // pedida enquanto a anterior ainda saía
  bool waiting_ = false;
  bool playing_ = false;
  float power_ = 0.0f;  // posição na rampa de liga e desliga
  float powerOn_ = 0.350f;
  Smoothed level_{0.03f, 1.0};
  Guard guard_;
};

}  // namespace ressoa
