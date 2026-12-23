#include "patch.h"

#include <cmath>

#include "tone.h"
#include "voice_parts.h"

namespace ressoa {

namespace {

using namespace param;
using Specs = std::array<ParamSpec, kPatchParamCount>;

Specs buildSpecs() {
  Specs s{};
  auto set = [&s](int id, float low, float high, float base) { s[static_cast<size_t>(id)] = {low, high, base}; };
  auto envelope = [&](int first, float attack, float decay, float sustain, float release) {
    set(first, 0.0f, 60.0f, attack);
    set(first + 1, 0.0f, 60.0f, 0.0f);
    set(first + 2, 0.0f, 60.0f, decay);
    set(first + 3, 0.0f, 1.0f, sustain);
    set(first + 4, 0.0f, 60.0f, release);
    set(first + 5, -1.0f, 1.0f, 0.0f);
    set(first + 6, -1.0f, 1.0f, 0.7f);
  };
  for (int i = 0; i < Patch::kOscs; ++i) {
    const int at = kOsc + i * kOscStride;
    set(at + kOscWave, 0.0f, static_cast<float>(kMetalWave), 0.0f);
    set(at + kOscLevel, 0.0f, 2.0f, i == 0 ? 1.0f : 0.0f);
    set(at + kOscSemis, -60.0f, 60.0f, 0.0f);
    set(at + kOscCents, -1200.0f, 1200.0f, 0.0f);
    set(at + kOscHz, 0.0f, 20000.0f, 0.0f);
    set(at + kOscWidth, 0.02f, 0.98f, 0.5f);
    set(at + kOscUnison, 1.0f, static_cast<float>(OscSpec::kCopies), 1.0f);
    set(at + kOscDetune, 0.0f, 200.0f, 12.0f);
    set(at + kOscSpread, 0.0f, 1.0f, 0.0f);
    set(at + kOscPhaseMode, 0.0f, 2.0f, 2.0f);
    set(at + kOscPhase, 0.0f, 1.0f, 0.0f);
    set(at + kOscAttack, 0.0f, 60.0f, 0.0f);
    set(at + kOscDecay, 0.0f, 60.0f, 0.0f);
    set(at + kOscSustain, 0.0f, 1.0f, 1.0f);
    set(at + kOscRelease, 0.0f, 60.0f, 0.0f);
    set(at + kOscCurve, -1.0f, 1.0f, 0.7f);
    set(at + kOscVelocity, 0.0f, 1.0f, 0.0f);
    set(at + kOscRoute, 0.0f, 3.0f, 0.0f);
    set(at + kOscPan, -1.0f, 1.0f, 0.0f);
  }
  for (int i = 0; i < 16; ++i) set(kFm + i, 0.0f, 32.0f, 0.0f);
  set(kFmKey, -1.0f, 2.0f, 0.0f);

  set(kModalLevel, 0.0f, 2.0f, 0.0f);
  set(kModalRoute, 0.0f, 3.0f, 0.0f);
  set(kModalHz, 0.0f, 20000.0f, 0.0f);
  set(kModalVelocity, 0.0f, 2.0f, 0.5f);
  set(kModalKey, 0.0f, 2.0f, 0.5f);
  for (int i = 0; i < Patch::kPartials; ++i) {
    set(kModalRatio + i, 0.05f, 64.0f, static_cast<float>(i + 1));
    set(kModalGain + i, 0.0f, 1.0f, i == 0 ? 1.0f : 0.0f);
    set(kModalDecay + i, 0.005f, 60.0f, 1.0f);
  }
  set(kStringLevel, 0.0f, 2.0f, 0.0f);
  set(kStringRoute, 0.0f, 3.0f, 0.0f);
  set(kStringDecay, 0.05f, 20.0f, 3.0f);
  set(kStringBright, 0.0f, 1.0f, 0.5f);
  set(kStringPick, 0.02f, 0.5f, 0.2f);
  set(kStringNoise, 0.0f, 1.0f, 0.1f);
  set(kStringVelocity, 0.0f, 1.0f, 0.5f);

  set(kFilterParallel, 0.0f, 1.0f, 0.0f);
  for (int i = 0; i < 2; ++i) {
    const int at = kFilter + i * kFilterStride;
    set(at + kFilterKind, 0.0f, 6.0f, 0.0f);
    set(at + kFilterCut, 16.0f, 20000.0f, 2000.0f);
    set(at + kFilterRes, 0.0f, 1.0f, 0.0f);
    set(at + kFilterKey, 0.0f, 2.0f, 0.0f);
    set(at + kFilterDrive, 0.0f, 36.0f, 0.0f);
  }
  set(kVowelMix, 0.0f, 1.0f, 0.0f);
  set(kVowel, 0.0f, 4.0f, 2.0f);
  set(kVowelShift, -24.0f, 24.0f, 0.0f);
  set(kVowelSharp, 0.25f, 4.0f, 1.0f);
  set(kDriveKind, 0.0f, 3.0f, 0.0f);
  set(kDriveDb, 0.0f, 48.0f, 0.0f);
  set(kDriveAt, 0.0f, 2.0f, 2.0f);

  envelope(kAmpAttack, 0.005f, 0.2f, 1.0f, 0.08f);
  envelope(param::kEnvAttack, 0.0f, 0.3f, 0.0f, 0.3f);
  for (int i = 0; i < 2; ++i) {
    const int at = kLfo + i * kLfoStride;
    set(at + kLfoShape, 0.0f, 6.0f, 0.0f);
    set(at + kLfoHz, 0.0f, 200.0f, 5.0f);
    set(at + kLfoBeats, 0.0f, 64.0f, 0.0f);
    set(at + kLfoPhase, 0.0f, 1.0f, 0.0f);
    set(at + kLfoDelay, 0.0f, 20.0f, 0.0f);
    set(at + kLfoRise, 0.0f, 20.0f, 0.0f);
  }
  set(kBurstCount, 1.0f, 8.0f, 1.0f);
  set(kBurstGap, 0.002f, 0.5f, 0.01f);
  set(kBurstDecay, 0.001f, 0.5f, 0.005f);
  set(kDropSemis, -96.0f, 96.0f, 0.0f);
  set(kDropTime, 0.0005f, 10.0f, 0.03f);
  set(kDrop2Semis, -96.0f, 96.0f, 0.0f);
  set(kDrop2Time, 0.0005f, 10.0f, 0.005f);
  set(kProgressSeconds, 0.05f, 120.0f, 2.0f);
  set(kProgressCurve, -1.0f, 1.0f, 0.0f);
  set(kArpCount, 0.0f, 4.0f, 0.0f);
  set(kArpHz, 0.1f, 200.0f, 50.0f);
  set(kArp1, -48.0f, 48.0f, 4.0f);
  set(kArp2, -48.0f, 48.0f, 7.0f);
  set(kArp3, -48.0f, 48.0f, 12.0f);

  set(param::kGain, -60.0f, 24.0f, 0.0f);
  set(param::kPan, -1.0f, 1.0f, 0.0f);
  set(kVelocity, 0.0f, 1.0f, 1.0f);
  set(kMono, 0.0f, 2.0f, 0.0f);
  set(kGlide, 0.0f, 10.0f, 0.06f);
  set(kOneShot, 0.0f, 1.0f, 0.0f);
  set(kAccentAt, 0.0f, 2.0f, 2.0f);
  set(kAccentDb, 0.0f, 12.0f, 3.0f);
  set(kAccentDecay, 0.05f, 1.0f, 0.5f);
  set(kAccentCut, 0.0f, 4.0f, 0.7f);
  set(kAccentRes, 0.0f, 0.5f, 0.1f);
  set(param::kSendReverb, 0.0f, 1.0f, 0.0f);
  set(param::kSendDelay, 0.0f, 1.0f, 0.0f);
  set(kSendChorus, 0.0f, 1.0f, 0.0f);

  constexpr float reach[kDests] = {96.0f, 10.0f, 10.0f, 1.0f, 1.0f, 0.96f, 1.0f, 4.0f, 6.0f, 6.0f, 1.0f, 1.0f, 48.0f};
  for (int from = 0; from < kSources; ++from) {
    for (int to = 0; to < kDests; ++to) set(kMatrix + from * kDestStride + to, -reach[to], reach[to], 0.0f);
  }
  return s;
}

EnvShape envelopeAt(const PatchValues& v, int first) {
  auto at = [&](int k) { return v[static_cast<size_t>(first + k)]; };
  return {at(0), at(1), at(2), at(3), at(4), Curve(at(5)), Curve(at(6)), false};
}

// Desafina as cópias em passos desiguais, como a supersaw da JP-8000: passos iguais bateriam todos no mesmo ritmo.
void spreadCopies(OscSpec& o, float cents, float spread, float pan) {
  constexpr std::array<float, 6> metal = {1.0f, 1.4827f, 1.8003f, 2.5460f, 2.6303f, 3.8967f};  // 205,3 Hz e as outras da 808
  const int n = o.copies;
  const float level = 1.0f / std::sqrt(static_cast<float>(n));
  float mean = 0.0f;
  std::array<float, OscSpec::kCopies> offset{};
  for (int i = 0; i < n; ++i) {
    const float t = n > 1 ? 2.0f * static_cast<float>(i) / static_cast<float>(n - 1) - 1.0f : 0.0f;
    offset[static_cast<size_t>(i)] = std::copysign(std::pow(std::abs(t), 1.5f), t) * (t < 0.0f ? 1.0f : 0.976f);
    mean += offset[static_cast<size_t>(i)] / static_cast<float>(n);
  }
  o.highest = 1.0f;
  for (int i = 0; i < n; ++i) {
    const auto k = static_cast<size_t>(i);
    o.tune[k] = o.metal ? metal[k] : std::exp2((offset[k] - mean) * cents / 1200.0f);
    o.highest = std::max(o.highest, o.tune[k]);
    // Vizinhas vão para lados opostos: cada ouvido recebe cópias acima e abaixo do tom.
    const int fromEdge = std::min(i, n - 1 - i);
    float side = n > 1 ? 1.0f - 2.0f * static_cast<float>(fromEdge) / static_cast<float>(n - 1) : 0.0f;
    if ((fromEdge % 2 == 0) != (i < n - 1 - i)) side = -side;
    if (2 * i == n - 1) side = 0.0f;
    const float x = std::clamp(side * spread + pan, -1.0f, 1.0f);
    // Potência constante, com ganho 1 no centro.
    const float angle = (x + 1.0f) * static_cast<float>(kPi) * 0.25f;
    o.left[k] = level * std::cos(angle) * 1.41421356f;
    o.right[k] = level * std::sin(angle) * 1.41421356f;
  }
}

}  // namespace

const std::array<ParamSpec, param::kPatchParamCount>& patchSpecs() {
  static const Specs specs = buildSpecs();
  return specs;
}

PatchValues defaultPatchValues() {
  PatchValues v{};
  for (size_t i = 0; i < v.size(); ++i) v[i] = patchSpecs()[i].base;
  return v;
}

float forceGain(float velocity, float sensitivity) {
  if (sensitivity <= 0.0f) return 1.0f;
  return std::pow(std::max(velocity, 0.0f) / 0.8f, 1.8f * sensitivity);
}

std::unique_ptr<Patch> Patch::make(const float* values, int count, Tables given) {
  prepareVoiceTables();
  PatchValues v = defaultPatchValues();
  for (int i = 0; i < std::min(count, static_cast<int>(kPatchParamCount)); ++i) {
    const auto& spec = patchSpecs()[static_cast<size_t>(i)];
    if (std::isfinite(values[i])) v[static_cast<size_t>(i)] = std::clamp(values[i], spec.low, spec.high);
  }
  auto num = [&v](int id) { return v[static_cast<size_t>(id)]; };
  auto whole = [&v](int id) { return static_cast<int>(std::lround(v[static_cast<size_t>(id)])); };

  auto p = std::unique_ptr<Patch>(new Patch());
  p->tables = std::move(given);

  for (size_t to = 0; to < kOscs; ++to) {
    const int wave = whole(kOsc + static_cast<int>(to) * kOscStride + kOscWave);
    if (wave < kMetalWave && isNoise(static_cast<Wave>(wave))) continue;  // ruído não tem fase para modular
    for (size_t from = 0; from < kOscs; ++from) p->fm[from][to] = num(kFm + static_cast<int>(from * kOscs + to));
  }
  // Um oscilador trabalha se é ouvido ou se modula alguém que trabalha.
  std::array<bool, kOscs> on{};
  for (size_t i = 0; i < kOscs; ++i) on[i] = num(kOsc + static_cast<int>(i) * kOscStride + kOscLevel) > 0.0f;
  for (int pass = 0; pass < kOscs; ++pass) {
    for (size_t from = 0; from < kOscs; ++from) {
      for (size_t to = 0; to < kOscs; ++to) on[from] = on[from] || (p->fm[from][to] > 0.0f && on[to]);
    }
  }
  for (size_t from = 0; from < kOscs; ++from) {
    for (size_t to = 0; to < kOscs; ++to) {
      if (!on[from] || !on[to]) p->fm[from][to] = 0.0f;
      if (p->fm[from][to] <= 0.0f) continue;
      p->modulates[from] = p->modulated[to] = true;
      if (from < to) p->sampleBySample = true;
    }
  }
  p->fmKey = num(kFmKey);

  bool forever = false;
  for (size_t i = 0; i < kOscs; ++i) {
    OscSpec& o = p->osc[i];
    const int at = kOsc + static_cast<int>(i) * kOscStride;
    const int wave = whole(at + kOscWave);
    o.on = on[i];
    o.metal = wave == kMetalWave;
    o.wave = o.metal ? Wave::Square : static_cast<Wave>(wave);
    const auto& bank = WaveBank::shared();
    if (o.wave == Wave::Custom)
      o.table = p->tables[i] != nullptr ? p->tables[i].get() : bank.table(Wave::Sine);
    else if (o.wave == Wave::Pulse)
      o.table = bank.table(Wave::SawUp);
    else if (!isNoise(o.wave))
      o.table = bank.table(o.wave);
    o.level = num(at + kOscLevel);
    o.ratio = std::exp2((static_cast<double>(num(at + kOscSemis)) + static_cast<double>(num(at + kOscCents)) / 100.0) / 12.0);
    o.hz = num(at + kOscHz);
    o.width = num(at + kOscWidth);
    o.copies = o.metal ? 6 : (o.table == nullptr ? 1 : whole(at + kOscUnison));
    const float spread = num(at + kOscSpread), pan = num(at + kOscPan);
    spreadCopies(o, num(at + kOscDetune), spread, pan);
    if (o.table == nullptr) {  // no ruído, a abertura mistura no lado direito um segundo gerador, independente
      const float angle = spread * static_cast<float>(kPi) * 0.5f;
      o.right[1] = o.right[0] * std::sin(angle);
      o.right[0] *= std::cos(angle);
    }
    o.stereo = pan != 0.0f || (spread > 0.0f && (o.copies > 1 || o.table == nullptr));
    o.phaseMode = static_cast<PhaseMode>(whole(at + kOscPhaseMode));
    o.phase = num(at + kOscPhase);
    o.env = {num(at + kOscAttack),  0.0f,        num(at + kOscDecay),        num(at + kOscSustain),
             num(at + kOscRelease), Curve(0.0f), Curve(num(at + kOscCurve)), num(at + kOscRelease) <= 0.0f};
    o.steady = o.env.attack <= 0.0f && o.env.sustain >= 1.0f && o.env.ignoresRelease;
    o.velocity = num(at + kOscVelocity);
    o.route = static_cast<SourceRoute>(whole(at + kOscRoute));
    if (o.on && o.level > 0.0f) {
      p->stereo = p->stereo || o.stereo;
      forever = forever || o.env.sustain > 1.0e-4f;
    }
  }

  p->modalLevel = num(kModalLevel);
  p->modalRoute = static_cast<SourceRoute>(whole(kModalRoute));
  p->modalHz = num(kModalHz);
  p->modalVelocity = num(kModalVelocity);
  p->modalKey = num(kModalKey);
  for (int i = 0; i < kPartials; ++i) {
    const auto k = static_cast<size_t>(i);
    p->modalRatio[k] = num(kModalRatio + i);
    p->modalGain[k] = num(kModalGain + i);
    p->modalDecay[k] = num(kModalDecay + i);
  }
  p->stringLevel = num(kStringLevel);
  p->stringRoute = static_cast<SourceRoute>(whole(kStringRoute));
  p->stringDecay = num(kStringDecay);
  p->stringBright = num(kStringBright);
  p->stringPick = num(kStringPick);
  p->stringNoise = num(kStringNoise);
  p->stringVelocity = num(kStringVelocity);

  p->parallel = whole(kFilterParallel) == 1;
  for (int i = 0; i < 2; ++i) {
    const int at = kFilter + i * kFilterStride;
    p->filter[static_cast<size_t>(i)] = {static_cast<VoiceFilter>(whole(at + kFilterKind)), std::log2(num(at + kFilterCut)),
                                         num(at + kFilterRes), num(at + kFilterKey), dbToGain(num(at + kFilterDrive))};
  }
  p->vowelMix = num(kVowelMix);
  p->vowel = num(kVowel);
  p->vowelShift = std::exp2(num(kVowelShift) / 12.0f);
  p->vowelSharp = num(kVowelSharp);
  p->drive = static_cast<DriveKind>(whole(kDriveKind));
  p->driveDb = num(kDriveDb);
  p->driveAt = static_cast<DriveAt>(whole(kDriveAt));

  p->amp = envelopeAt(v, kAmpAttack);
  p->env = envelopeAt(v, param::kEnvAttack);

  for (int from = 0; from < kSources; ++from) {
    for (int to = 0; to < kDests; ++to) {
      const float amount = num(kMatrix + from * kDestStride + to);
      if (amount == 0.0f) continue;
      const bool aboutLfo = to == kToRate0 || to == kToRate1 || to == kToDepth0 || to == kToDepth1;
      const bool fromLfo = from == kFromLfo0 || from == kFromLfo1;
      if (aboutLfo && fromLfo) continue;  // um LFO não comanda o outro
      (aboutLfo ? p->early : p->late).push_back({static_cast<uint8_t>(from), static_cast<uint8_t>(to), amount});
      if (fromLfo) p->lfo[static_cast<size_t>(from - kFromLfo0)].on = true;
    }
  }
  for (int i = 0; i < 2; ++i) {
    const int at = kLfo + i * kLfoStride;
    LfoSpec& l = p->lfo[static_cast<size_t>(i)];
    l.shape = whole(at + kLfoShape);
    l.hz = num(at + kLfoHz);
    l.beats = num(at + kLfoBeats);
    l.phase = num(at + kLfoPhase);
    l.delay = num(at + kLfoDelay);
    l.rise = num(at + kLfoRise);
    l.random = l.shape == static_cast<int>(LfoShape::Steps) || l.shape == static_cast<int>(LfoShape::Drift);
  }

  p->burstCount = whole(kBurstCount);
  p->burstGap = num(kBurstGap);
  p->burstDecay = num(kBurstDecay);
  p->dropSemis = num(kDropSemis);
  p->dropFade = std::exp(-kVoiceTickSeconds / num(kDropTime));
  p->drop2Semis = num(kDrop2Semis);
  p->drop2Fade = std::exp(-kVoiceTickSeconds / num(kDrop2Time));
  p->progressSeconds = num(kProgressSeconds);
  p->progressCurve = Curve(num(kProgressCurve));
  p->arpCount = whole(kArpCount) >= 2 ? whole(kArpCount) : 0;
  p->arpHz = num(kArpHz);
  p->arp = {0.0f, num(kArp1), num(kArp2), num(kArp3)};

  p->gain = dbToGain(num(param::kGain)) * kUnitLevel;
  p->pan = num(param::kPan);
  p->velocity = num(kVelocity);
  p->mono = static_cast<MonoMode>(whole(kMono));
  p->glide = num(kGlide);
  p->oneShot = whole(kOneShot) == 1;
  p->decays = !forever;
  p->accentAt = num(kAccentAt);
  p->accentGain = dbToGain(num(kAccentDb));
  p->accentDecay = num(kAccentDecay);
  p->accentCut = num(kAccentCut);
  p->accentRes = num(kAccentRes);
  p->sendReverb = num(param::kSendReverb);
  p->sendDelay = num(param::kSendDelay);
  p->sendChorus = num(kSendChorus);
  return p;
}

}  // namespace ressoa
