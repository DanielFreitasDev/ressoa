// Um timbre de síntese: a lista de parâmetros que chega do Kotlin e a versão já conferida e mastigada que a voz usa.
#pragma once

#include <array>
#include <cstdint>
#include <memory>
#include <vector>

#include "envelope.h"
#include "wave.h"

namespace ressoa {

// Os números destas listas fazem parte do contrato com o Kotlin (Patch.kt). Faixas e valores padrão: patch.cpp.
// Ficam num espaço próprio porque tone.h usa alguns dos mesmos nomes.
namespace param {

// Dentro do bloco de cada oscilador.
enum OscParam : int {
  kOscWave = 0,     // número de Wave, ou kMetalWave
  kOscLevel,        // 0 a 2: o que se ouve; um modulador de FM pode ficar em 0
  kOscSemis,        // semitons, com frações (razão de FM = 2^(semitons/12))
  kOscCents,        // cents
  kOscHz,           // Hz fixos, sem seguir a nota; 0 segue. Em ruído: quantos sorteios por segundo
  kOscWidth,        // 0,02 a 0,98: largura do pulso
  kOscUnison,       // 1 a 9 cópias
  kOscDetune,       // cents entre o centro e a cópia mais afastada
  kOscSpread,       // 0 a 1: abertura das cópias no estéreo; em ruído, independência entre os lados
  kOscPhaseMode,    // PhaseMode
  kOscPhase,        // 0 a 1: fase inicial no modo fixo
  kOscAttack,       // s
  kOscDecay,        // s
  kOscSustain,      // 0 a 1
  kOscRelease,      // s; 0 não cai ao soltar
  kOscCurve,        // -1 a 1
  kOscVelocity,     // 0 a 1: quanto a força muda o nível e a FM deste oscilador
  kOscRoute,        // SourceRoute
  kOscPan,          // -1 a 1
  kOscStride = 32
};

enum FilterParam : int {
  kFilterKind = 0,  // VoiceFilter
  kFilterCut,       // Hz
  kFilterRes,       // 0 a 1; na escada, acima de 0,8 o filtro canta sozinho
  kFilterKey,       // 0 a 1: quanto o corte acompanha a altura (1 = junto com a nota)
  kFilterDrive,     // dB que entram na saturação da escada
  kFilterStride = 8
};

enum LfoParam : int {
  kLfoShape = 0,  // LfoShape
  kLfoHz,         // Hz
  kLfoBeats,      // batidas por volta, preso ao andamento; 0 usa Hz
  kLfoPhase,      // 0 a 1
  kLfoDelay,      // s até começar
  kLfoRise,       // s para chegar à profundidade cheia
  kLfoStride = 8
};

// Quem comanda e o que é comandado na matriz de modulação.
enum ModSource : int { kFromEnv = 0, kFromLfo0, kFromLfo1, kFromWheel, kFromForce, kFromProgress, kSources };
enum ModDest : int {
  kToPitch = 0,  // semitons
  kToCut0,       // oitavas
  kToCut1,       // oitavas
  kToGain,       // -1 a 1: 1 fecha o volume quando a origem está em zero, -1 fecha quando ela está cheia
  kToPan,        // lados, -1 a 1
  kToWidth,      // largura do pulso, somada
  kToFm,         // -1 a 1, como o volume, sobre todos os índices de FM
  kToVowel,      // vogais
  kToRate0,      // oitavas da velocidade do LFO 0
  kToRate1,
  kToDepth0,     // -1 a 1, como o volume, sobre a profundidade do LFO 0
  kToDepth1,
  kToDrive,      // dB
  kDests,
  kDestStride = 16
};

enum PatchParam : int {
  kOsc = 0,  // 4 blocos de kOscStride
  kFm = 128,  // 4x4, linha = quem modula, coluna = quem é modulado: desvio de fase de pico, em radianos
  kFmKey = 144,  // oitavas de índice perdidas por oitava acima da nota 60
  kModalLevel = 148, kModalRoute, kModalHz, kModalVelocity, kModalKey,
  kModalRatio = 156,  // 8 valores: múltiplos da nota
  kModalGain = 164,   // 8 valores
  kModalDecay = 172,  // 8 valores: s até cair 60 dB
  kStringLevel = 180, kStringRoute, kStringDecay, kStringBright, kStringPick, kStringNoise, kStringVelocity,
  kFilterParallel = 188,
  kFilter = 192,  // 2 blocos de kFilterStride
  kVowelMix = 208, kVowel, kVowelShift, kVowelSharp,
  kDriveKind = 212, kDriveDb, kDriveAt,
  kAmpAttack = 216, kAmpHold, kAmpDecay, kAmpSustain, kAmpRelease, kAmpAttackCurve, kAmpCurve,
  kEnvAttack = 224, kEnvHold, kEnvDecay, kEnvSustain, kEnvRelease, kEnvAttackCurve, kEnvCurve,
  kLfo = 232,  // 2 blocos de kLfoStride
  kBurstCount = 248, kBurstGap, kBurstDecay,
  kDropSemis = 252, kDropTime, kDrop2Semis, kDrop2Time,
  kProgressSeconds = 256, kProgressCurve,
  kArpCount = 258, kArpHz, kArp1, kArp2, kArp3,
  kGain = 264, kPan, kVelocity, kMono, kGlide, kOneShot,
  kAccentAt = 270, kAccentDb, kAccentDecay, kAccentCut, kAccentRes,
  kSendReverb = 276, kSendDelay, kSendChorus,
  kMatrix = 288,  // kSources linhas de kDestStride
  kPatchParamCount = 384
};

}  // namespace param

// Seis quadradas em razões que não são múltiplos inteiros, como nos chimbais e no cowbell da 808.
inline constexpr int kMetalWave = static_cast<int>(Wave::Count);

enum class PhaseMode : int { Free = 0, Fixed, Random };
// Em série, o filtro 0 entra no 1. Em paralelo, cada um recebe o seu e os dois se somam.
enum class SourceRoute : int { Filters = 0, Filter0, Filter1, Direct };
enum class VoiceFilter : int { Off = 0, LowPass, HighPass, BandPass, Notch, LowPass24, Ladder };
enum class DriveKind : int { Off = 0, Tanh, Fold, Clip };
enum class DriveAt : int { Before = 0, Middle, After };
enum class MonoMode : int { Poly = 0, Retrigger, Legato };

struct ParamSpec {
  float low = 0.0f, high = 0.0f, base = 0.0f;  // faixa e valor padrão; high == low marca número sem uso
};
const std::array<ParamSpec, param::kPatchParamCount>& patchSpecs();
using PatchValues = std::array<float, param::kPatchParamCount>;
PatchValues defaultPatchValues();

struct OscSpec {
  static constexpr int kCopies = 9;
  bool on = false, stereo = false;
  Wave wave = Wave::Sine;
  const WaveTable* table = nullptr;  // nulo para ruídos
  float level = 0.0f, hz = 0.0f, width = 0.5f, phase = 0.0f, velocity = 0.0f;
  double ratio = 1.0;  // em relação à nota
  int copies = 1;
  float highest = 1.0f;  // maior razão entre as cópias
  bool metal = false;
  std::array<float, kCopies> tune{}, left{}, right{};
  PhaseMode phaseMode = PhaseMode::Random;
  EnvShape env;
  bool steady = true;  // o envelope próprio não faz nada
  SourceRoute route = SourceRoute::Filters;
};

struct FilterSpec {
  VoiceFilter kind = VoiceFilter::Off;
  float logCut = 10.0f, resonance = 0.0f, key = 0.0f, drive = 1.0f;
};

struct LfoSpec {
  int shape = 0;
  float hz = 1.0f, beats = 0.0f, phase = 0.0f, delay = 0.0f, rise = 0.0f;
  bool on = false, random = false;
};

struct Link {
  uint8_t source = 0, dest = 0;
  float amount = 0.0f;
};

// Imutável depois de criado: a thread de áudio só lê.
struct Patch {
  static constexpr int kOscs = 4;
  static constexpr int kPartials = 8;
  // Uma tabela própria por oscilador; vazio usa o seno.
  using Tables = std::array<std::unique_ptr<WaveTable>, kOscs>;

  // Aceita qualquer valor: o que for inválido volta ao padrão e o que sair da faixa é trazido para dentro dela.
  static std::unique_ptr<Patch> make(const float* values, int count, Tables tables = {});

  Tables tables;
  std::array<OscSpec, kOscs> osc;
  bool stereo = false;

  std::array<std::array<float, kOscs>, kOscs> fm{};  // [quem modula][quem é modulado], em radianos
  std::array<bool, kOscs> modulates{}, modulated{};
  bool sampleBySample = false;  // algum oscilador modula outro de número maior: não dá para calcular um de cada vez
  float fmKey = 0.0f;

  float modalLevel = 0.0f, modalHz = 0.0f, modalVelocity = 0.0f, modalKey = 0.0f;
  SourceRoute modalRoute = SourceRoute::Filters;
  std::array<float, kPartials> modalRatio{}, modalGain{}, modalDecay{};

  float stringLevel = 0.0f, stringDecay = 1.0f, stringBright = 0.5f, stringPick = 0.2f, stringNoise = 0.0f, stringVelocity = 0.0f;
  SourceRoute stringRoute = SourceRoute::Filters;

  bool parallel = false;
  std::array<FilterSpec, 2> filter;
  float vowelMix = 0.0f, vowel = 0.0f, vowelShift = 1.0f, vowelSharp = 1.0f;
  DriveKind drive = DriveKind::Off;
  float driveDb = 0.0f;
  DriveAt driveAt = DriveAt::After;

  EnvShape amp, env;
  std::array<LfoSpec, 2> lfo;
  int burstCount = 1;
  float burstGap = 0.0f, burstDecay = 0.0f;
  float dropSemis = 0.0f, drop2Semis = 0.0f, dropFade = 0.0f, drop2Fade = 0.0f;  // quanto sobra a cada passo de controle
  float progressSeconds = 1.0f;
  Curve progressCurve;
  int arpCount = 0;
  float arpHz = 0.0f;
  std::array<float, 4> arp{};

  float gain = 0.0f, pan = 0.0f, velocity = 1.0f, glide = 0.0f;
  MonoMode mono = MonoMode::Poly;
  bool oneShot = false;
  bool decays = false;  // tudo o que soa morre sozinho, mesmo com a tecla presa
  float accentAt = 2.0f, accentGain = 1.0f, accentDecay = 1.0f, accentCut = 0.0f, accentRes = 0.0f;
  float sendReverb = 0.0f, sendDelay = 0.0f, sendChorus = 0.0f;

  std::vector<Link> early, late;  // as que mexem nos LFOs vêm antes deles

 private:
  Patch() = default;
};

// A voz recalcula envelopes, filtros e movimentos a cada 16 amostras (0,33 ms) e liga os pontos com retas.
inline constexpr int kVoiceTick = 16;
inline constexpr float kVoiceTickSeconds = kVoiceTick / kSampleRateF;

// Volume pela força: 0,8 é a referência, e dobrar a força soma quase 11 dB. `sensitivity` de 0 a 1.
float forceGain(float velocity, float sensitivity);

// Um seno nesta amplitude, igual nos dois lados, mede -18 LUFS: o nível de uma nota média com força 0,8.
inline constexpr float kUnitLevel = 0.1364f;

}  // namespace ressoa
