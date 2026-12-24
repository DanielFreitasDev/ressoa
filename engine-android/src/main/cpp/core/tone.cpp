#include "tone.h"

#include <thread>
#include <vector>

namespace ressoa {

namespace {

constexpr float kFadeSeconds = 0.025f;   // passagem de uma onda para outra
constexpr float kCrossSeconds = 0.150f;  // passagem de uma cena para outra
constexpr float kHurrySeconds = 0.050f;  // a mesma, quando outra cena já espera a vez
constexpr float kPowerOff = 0.060f;

uint32_t hash(uint32_t x) {
  x ^= x >> 16;
  x *= 0x7feb352du;
  x ^= x >> 15;
  x *= 0x846ca68bu;
  return x ^ (x >> 16);
}
float randomAt(int64_t cycle) {
  return static_cast<float>(static_cast<int32_t>(hash(static_cast<uint32_t>(cycle) * 2654435761u + 17u))) * (1.0f / 2147483648.0f);
}

}  // namespace

float lfo(int shape, double pos, float hz, int64_t at) {
  const int64_t cycle = static_cast<int64_t>(std::floor(pos));
  const float p = static_cast<float>(pos - static_cast<double>(cycle));
  switch (static_cast<LfoShape>(shape)) {
    case LfoShape::Triangle: return static_cast<float>(idealWave(Wave::Triangle, p));
    case LfoShape::Square: {
      const float steep = std::max(1.0f, 1.0f / (static_cast<float>(kTwoPi) * std::max(hz, 0.01f) * 0.003f));
      return 2.0f * smoothstep(0.5f + 0.5f * std::sin(static_cast<float>(kTwoPi) * p) * steep) - 1.0f;
    }
    case LfoShape::RampUp: return 2.0f * p - 1.0f;
    case LfoShape::RampDown: return 1.0f - 2.0f * p;
    case LfoShape::Steps: return randomAt(at + cycle);
    case LfoShape::Drift: {
      const float t = smoothstep(p);
      return randomAt(at + cycle) * (1.0f - t) + randomAt(at + cycle + 1) * t;
    }
    default: return std::sin(static_cast<float>(kTwoPi) * p);
  }
}

namespace {

// Iguala a sensação de volume entre as ondas: a quadrada do mesmo tamanho soa bem mais forte que o seno.
float trim(Wave w) {
  switch (w) {
    case Wave::Square:
    case Wave::Pulse: return 0.80f;
    case Wave::SawUp:
    case Wave::SawDown: return 0.90f;
    case Wave::WhiteNoise: return 0.35f;
    case Wave::PinkNoise: return 0.80f;
    case Wave::BrownNoise: return 0.95f;
    default: return 1.0f;
  }
}

}  // namespace

const WaveBank& WaveBank::shared() {
  static const WaveBank bank;
  return bank;
}

WaveBank::WaveBank() {
  // A abertura do app espera por isto. Uma tabela não depende da outra: juntas, elas levam o tempo da mais demorada.
  std::vector<std::thread> builders;
  for (int i = 0; i < static_cast<int>(Wave::Count); ++i) {
    const Wave w = static_cast<Wave>(i);
    if (isNoise(w) || w == Wave::Custom || w == Wave::Pulse) continue;  // o pulso é a diferença de duas serras
    builders.emplace_back([this, i, w] { tables_[static_cast<size_t>(i)] = WaveTable::fromIdeal(w); });
  }
  for (auto& b : builders) b.join();
}

LayerParams defaultLayerParams() {
  LayerParams p{};
  p[kFreq] = 60.0f;
  p[kGain] = 1.0f;
  p[kWidth] = 0.25f;
  p[kSweepFrom] = 30.0f;
  p[kSweepTo] = 200.0f;
  p[kSweepTime] = 10.0f;
  p[kPitchEnvTime] = 0.05f;
  p[kStepRate] = 2.0f;
  p[kStepChance] = 1.0f;
  p[kEnvAttack] = 0.003f;
  p[kEnvDecay] = 0.2f;
  p[kFilterHz] = 1000.0f;
  p[kFilterQ] = 0.7f;
  p[kFilterEnvTime] = 0.1f;
  p[kStepWarp] = 1.0f;
  p[kMakeup] = 1.0f;
  for (int i = 0; i < 16; ++i) p[static_cast<size_t>(kStepVelocity + i)] = 1.0f;
  return p;
}

// ---- camada ----

// A onda que os ajustes pedem agora.
ToneLayer::Source ToneLayer::wanted() const {
  const auto& bank = WaveBank::shared();
  const Wave w = static_cast<Wave>(std::clamp(static_cast<int>(p_[kWave]), 0, static_cast<int>(Wave::Count) - 1));
  if (w == Wave::Custom) return {w, custom_ != nullptr ? custom_ : bank.table(Wave::Sine)};
  if (w == Wave::Pulse) return {w, bank.table(Wave::SawUp)};
  return {w, isNoise(w) ? nullptr : bank.table(w)};
}

// Passa para a onda pedida por último. Uma passagem em andamento termina antes: cortá-la no meio daria um salto no som.
void ToneLayer::follow() {
  if (fade_ > 0.0f) return;
  const Source next = wanted();
  if (next == now_) return;
  before_ = now_;
  now_ = next;
  fade_ = 1.0f;
}

// Calada, a camada chega de uma vez ao que foi pedido.
void ToneLayer::settle() {
  now_ = before_ = wanted();
  fade_ = 0.0f;
  fresh_ = true;
  ampL_ = ampR_ = stepL_ = stepR_ = 0.0f;
  for (Smoothed* s : {&logHz_, &gain_, &pan_, &width_, &vibDepth_, &tremDepth_, &filterLog_, &transpose_, &makeup_}) s->jump(s->target());
}

void ToneLayer::enter(const ToneLayer* lead) {
  settle();
  left_ = 0;
  if (lead == nullptr) return;
  seconds_ = lead->seconds_;
  sweepPos_ = lead->sweepPos_;
  vibPos_ = lead->vibPos_;
  vib2Pos_ = lead->vib2Pos_;
  tremPos_ = lead->tremPos_;
  trem2Pos_ = lead->trem2Pos_;
  filterPos_ = lead->filterPos_;
  left_ = lead->left_;
}

void ToneLayer::load(const LayerParams& p, const WaveTable* custom, uint64_t seed) {
  p_ = p;
  custom_ = custom;
  logHz_.jump(std::log2(std::clamp(static_cast<double>(p_[kFreq]), 0.01, 24000.0)));
  gain_.jump(p_[kGain]);
  pan_.jump(p_[kPan]);
  width_.jump(p_[kWidth]);
  vibDepth_.jump(p_[kVibDepth]);
  tremDepth_.jump(p_[kTremDepth]);
  filterLog_.jump(std::log2(std::max(p_[kFilterHz], 10.0f)));
  transpose_.jump(p_[kTranspose]);
  makeup_.jump(p_[kMakeup]);
  gate_.jump(p_[kOn] > 0.5f ? 1.0 : 0.0);
  restart(seed);
}

void ToneLayer::restart(uint64_t seed) {
  settle();
  gate_.jump(gate_.target());
  rng_.reseed(seed);
  phase_ = p_[kPhase] - std::floor(p_[kPhase]);
  fmPhase_ = ringPhase_ = 0.0;
  seconds_ = sweepPos_ = 0.0;
  vibPos_ = vib2Pos_ = tremPos_ = trem2Pos_ = filterPos_ = 0.0;
  untilStep_ = std::max(p_[kStepDelay], 0.0f);
  step_ = 0;
  drawn_ = 0;
  stepSeed_ = p_[kStepSeed] > 0.0f ? hash(static_cast<uint32_t>(p_[kStepSeed]) + 1000u) : hash(static_cast<uint32_t>(seed));
  for (size_t i = 0; i < lfoAt_.size(); ++i) {
    lfoAt_[i] = p_[kLfoSeed] > 0.0f ? hash(static_cast<uint32_t>(p_[kLfoSeed]) * 8u + static_cast<uint32_t>(i)) : 0;
  }
  stage_ = Env::Idle;
  slide_ = driveMean_ = 0.0f;
  env_ = pitchEnv_ = filterEnv_ = stepSemis_ = semisTo_ = 0.0f;
  velocity_ = velocityTo_ = 1.0f;
  left_ = 0;
  svf_.reset();
}

// Quem desenha com o som ligado troca de onda a cada movimento do dedo: follow() pega sempre a última.
void ToneLayer::setCustom(const WaveTable* table) { custom_ = table; }

void ToneLayer::set(int id, float v) {
  if (id < 0 || id >= kLayerParamCount || !std::isfinite(v)) return;
  p_[static_cast<size_t>(id)] = v;
  switch (id) {
    case kFreq: logHz_.set(std::log2(std::clamp(static_cast<double>(v), 0.01, 24000.0))); break;
    case kGain: gain_.set(v); break;
    case kPan: pan_.set(std::clamp(v, -1.0f, 1.0f)); break;
    case kWidth: width_.set(std::clamp(v, 0.02f, 0.98f)); break;
    case kVibDepth: vibDepth_.set(v); break;
    case kTremDepth: tremDepth_.set(std::clamp(v, 0.0f, 1.0f)); break;
    case kFilterHz: filterLog_.set(std::log2(std::max(v, 10.0f))); break;
    case kTranspose: transpose_.set(std::clamp(v, -60.0f, 60.0f)); break;
    case kMakeup: makeup_.set(std::max(v, 0.0f)); break;
    case kOn: gate_.set(v > 0.5f ? 1.0 : 0.0); break;
    case kSweepMode: sweepPos_ = 0.0; break;  // escolher o modo, mesmo que seja o de antes, começa a varredura
    default: break;
  }
}

float ToneLayer::loudness() const { return on() ? static_cast<float>(gain_.target()) : 0.0f; }

// Sorteio que depende só da semente e do número do passo: camadas com a mesma semente nunca se desencontram,
// mesmo que uma pule passos ou gere ruído. `which` separa os sorteios de um mesmo passo.
float ToneLayer::draw(int which) const { return randomAt(static_cast<int64_t>(stepSeed_) + drawn_ * 4 + which); }

void ToneLayer::trigger() {
  const auto at = static_cast<size_t>(step_ % 16);
  const float v = p_[static_cast<size_t>(kStepVelocity) + at];
  if (v <= 0.0f || 0.5f + 0.5f * draw(0) >= p_[kStepChance]) return;
  velocityTo_ = v * (1.0f - p_[kStepGainRandom] * (0.5f + 0.5f * draw(1)));
  holdLeft_ = p_[kEnvHold];
  pitchEnv_ = 1.0f;
  filterEnv_ = 1.0f;
  semisTo_ = p_[static_cast<size_t>(kStepPitch) + at] + p_[kPitchRandom] * draw(2);
  if (p_[kStepGlide] <= 0.0f || stage_ == Env::Idle) stepSemis_ = semisTo_;
  slide_ = (semisTo_ - stepSemis_) / std::max(p_[kStepGlide], 0.001f);  // reta: passos seguidos desenham uma curva sem degraus
  if (stage_ == Env::Idle) velocity_ = velocityTo_;  // com a cauda do passo anterior ainda soando, a força muda aos poucos
  stage_ = Env::Attack;
  if (p_[kLfoRestart] > 0.5f) vibPos_ = vib2Pos_ = tremPos_ = trem2Pos_ = filterPos_ = 0.0;
}

void ToneLayer::beginChunk(const Guard& guard) {
  constexpr float dt = kChunk / kSampleRateF;
  auto glide = [](Smoothed& s) {
    if (!s.settled()) for (int i = 0; i < kChunk; ++i) s.next();
    return s.value();
  };
  follow();

  // passos
  const int steps = static_cast<int>(p_[kStepCount]);
  if (steps > 0) {
    untilStep_ -= dt;
    if (untilStep_ <= 0.0) {
      trigger();
      float rate = p_[kStepRate];
      if (p_[kStepWarp] != 1.0f && steps > 1) {  // bola que quica: acelera dentro de cada volta da sequência
        rate *= std::pow(std::max(p_[kStepWarp], 0.01f), static_cast<float>(step_) / static_cast<float>(steps - 1));
      }
      step_ = (step_ + 1) % steps;
      if (p_[kStepRateTime] > 0.0f) {  // trem que acelera, bola que quica
        const float t = std::min(1.0f, static_cast<float>(seconds_) / p_[kStepRateTime]);
        rate *= std::pow(std::max(p_[kStepRateEnd], 0.01f) / std::max(rate, 0.01f), t);
      }
      const double period = 1.0 / std::max(rate, 0.01f);
      untilStep_ += period * (1.0 + p_[kStepJitter] * draw(3));
      ++drawn_;
      if (step_ == 0) untilStep_ += p_[kStepRest];
      untilStep_ = std::max(untilStep_, 0.0);
    }
    switch (stage_) {
      case Env::Attack:
        env_ += dt / std::max(p_[kEnvAttack], dt);
        if (env_ >= 1.0f) { env_ = 1.0f; stage_ = Env::Hold; }
        break;
      case Env::Hold:
        holdLeft_ -= dt;
        if (holdLeft_ <= 0.0f) stage_ = Env::Decay;
        break;
      case Env::Decay:
        env_ *= std::exp(-6.9f * dt / std::max(p_[kEnvDecay], dt));
        if (env_ < 1.0e-5f) { env_ = 0.0f; stage_ = Env::Idle; }
        break;
      case Env::Idle: break;
    }
    velocity_ += (velocityTo_ - velocity_) * std::min(1.0f, dt * 3.0f / std::max(p_[kEnvAttack], 0.003f));
    if (stepSemis_ != semisTo_) {
      stepSemis_ += slide_ * dt;
      if ((semisTo_ - stepSemis_) * slide_ <= 0.0f) stepSemis_ = semisTo_;
    }
    pitchEnv_ *= std::exp(-dt / std::max(p_[kPitchEnvTime], 0.001f));
    filterEnv_ *= std::exp(-dt / std::max(p_[kFilterEnvTime], 0.001f));
  }

  // altura
  double logHz = glide(logHz_);
  const auto mode = static_cast<SweepMode>(static_cast<int>(p_[kSweepMode]));
  if (mode != SweepMode::Off) {
    double t = sweepPos_;
    if (mode == SweepMode::Once) t = std::min(t, 1.0);
    else if (mode == SweepMode::Loop) t -= std::floor(t);
    else t = 0.5 + 0.5 * idealWave(Wave::Triangle, t * 0.5 - 0.25);
    const double a = std::log2(std::max(p_[kSweepFrom], 0.1f)), b = std::log2(std::max(p_[kSweepTo], 0.1f));
    logHz = a + (b - a) * t;
  }
  const double octaves = glide(transpose_) / 12.0;
  hz_ = std::exp2(logHz + octaves);
  ringInc_ = p_[kRingHz] / kSampleRateF;
  if (octaves != 0.0) ringInc_ *= static_cast<float>(std::exp2(octaves));
  float semis = static_cast<float>(glide(vibDepth_));
  if (semis != 0.0f) semis *= lfo(static_cast<int>(p_[kVibShape]), vibPos_, p_[kVibRate], lfoAt_[0]);
  if (p_[kVib2Depth] != 0.0f) semis += p_[kVib2Depth] * lfo(static_cast<int>(p_[kVib2Shape]), vib2Pos_, p_[kVib2Rate], lfoAt_[1]);
  if (steps > 0) semis += stepSemis_ + p_[kPitchEnv] * pitchEnv_;
  const double played = std::clamp(semis == 0.0f ? hz_ : hz_ * std::exp2(semis / 12.0), 0.01, 23000.0);
  const double nextInc = played / kSampleRate;
  if (fresh_) inc_ = nextInc;
  incStep_ = (nextInc - inc_) / kChunk;

  const double brightest = std::max(played, inc_ * kSampleRate) * (1.0 + p_[kFmIndex] * p_[kFmRatio]);
  auto pick = [&](const Source& s, WaveTable::Level& a, WaveTable::Level& b, float& mix) {
    if (s.table == nullptr) return;
    const int i = s.table->pick(brightest, mix);
    a = s.table->level(i);
    b = s.table->level(std::min(i + 1, s.table->levelCount() - 1));
  };
  pick(now_, la_, lb_, mix_);
  if (fade_ > 0.0f) pick(before_, pa_, pb_, mixBefore_);

  // volume e lado
  const double spared = guard.gain(played);
  if (fresh_) spared_.jump(spared);
  else spared_.set(spared);
  fresh_ = false;
  float amp = static_cast<float>(glide(gate_) * glide(gain_) * glide(makeup_) * glide(spared_));
  if (steps > 0) amp *= env_ * velocity_;
  const float depth = static_cast<float>(glide(tremDepth_));
  if (depth > 0.0f) amp *= 1.0f - depth * (0.5f - 0.5f * lfo(static_cast<int>(p_[kTremShape]), tremPos_, p_[kTremRate], lfoAt_[2]));
  if (p_[kTrem2Depth] > 0.0f) {
    amp *= 1.0f - p_[kTrem2Depth] * (0.5f - 0.5f * lfo(static_cast<int>(p_[kTrem2Shape]), trem2Pos_, p_[kTrem2Rate], lfoAt_[3]));
  }
  const float pan = static_cast<float>(glide(pan_));
  stepL_ = (amp * std::min(1.0f, 1.0f - pan) - ampL_) / kChunk;
  stepR_ = (amp * std::min(1.0f, 1.0f + pan) - ampR_) / kChunk;
  widthNow_ = static_cast<float>(glide(width_));

  if (static_cast<int>(p_[kFilterType]) != 0) {
    float cut = static_cast<float>(glide(filterLog_) + octaves);
    if (p_[kFilterLfoDepth] != 0.0f) {
      cut += p_[kFilterLfoDepth] * lfo(static_cast<int>(p_[kFilterLfoShape]), filterPos_, p_[kFilterLfoRate], lfoAt_[4]);
    }
    if (steps > 0) cut += p_[kFilterEnv] * filterEnv_;
    coefs_.set(std::exp2(cut), p_[kFilterQ]);
  }

  seconds_ += dt;
  sweepPos_ += dt / std::max(p_[kSweepTime], 0.02f);
  vibPos_ += dt * p_[kVibRate];
  vib2Pos_ += dt * p_[kVib2Rate];
  tremPos_ += dt * p_[kTremRate];
  trem2Pos_ += dt * p_[kTrem2Rate];
  filterPos_ += dt * p_[kFilterLfoRate];
}

float ToneLayer::noise(Wave w) {
  const float white = rng_.bipolar();
  if (w == Wave::WhiteNoise) return white;
  return w == Wave::PinkNoise ? color_.pink(white) : color_.brown(white);
}

inline float ToneLayer::sample(const Source& s, double phase, float width) {
  auto wrap = [](double x) { return x - std::floor(x); };
  const bool old = &s == &before_;
  const auto& a = old ? pa_ : la_;
  const auto& b = old ? pb_ : lb_;
  const float m = old ? mixBefore_ : mix_;
  auto look = [&](double p) {
    const float x = WaveTable::read(a, p);
    return m > 0.0f ? x + (WaveTable::read(b, p) - x) * m : x;
  };
  if (s.wave == Wave::Pulse) {
    const float scale = 1.0f / std::max(2.0f * width, 2.0f - 2.0f * width);
    return (look(wrap(phase - width + 0.5)) - look(wrap(phase + 0.5))) * scale;
  }
  return look(phase);
}

void ToneLayer::render(const MixBus& bus, int n, float norm, float normStep, const Guard& guard) {
  const auto type = static_cast<FilterType>(static_cast<int>(p_[kFilterType]));
  const float drive = p_[kDrive], sendR = p_[kSendReverb], sendD = p_[kSendDelay];
  constexpr float driveCoef = static_cast<float>(kTwoPi) * 6.0f / kSampleRateF;
  constexpr float fadeStep = 1.0f / (kFadeSeconds * kSampleRateF);
  int i = 0;
  while (i < n) {
    if (left_ == 0) {
      beginChunk(guard);
      left_ = kChunk;
    }
    const int end = i + std::min(n - i, left_);
    left_ -= end - i;
    if (fresh_) {  // entrou no meio de um pedaço das outras: começa com elas no próximo
      norm += normStep * static_cast<float>(end - i);
      i = end;
      continue;
    }
    const float gainNow = trim(now_.wave), gainBefore = trim(before_.wave);
    for (; i < end; ++i) {
      double ph = phase_;
      if (p_[kFmIndex] != 0.0f) {
        ph += p_[kFmIndex] / kTwoPi * std::sin(kTwoPi * fmPhase_);
        ph -= std::floor(ph);
        fmPhase_ += inc_ * p_[kFmRatio];
        fmPhase_ -= std::floor(fmPhase_);
      }
      float x = gainNow * (now_.table != nullptr ? sample(now_, ph, widthNow_) : noise(now_.wave));
      if (fade_ > 0.0f) {
        const float y = gainBefore * (before_.table != nullptr ? sample(before_, ph, widthNow_) : noise(before_.wave));
        x += (y - x) * smoothstep(fade_);
        fade_ -= fadeStep;
      }
      inc_ += incStep_;
      phase_ += inc_;
      if (phase_ >= 1.0) phase_ -= std::floor(phase_);
      if (p_[kRingDepth] > 0.0f) {
        x *= 1.0f - p_[kRingDepth] + p_[kRingDepth] * static_cast<float>(std::sin(kTwoPi * ringPhase_));
        ringPhase_ += ringInc_;
        if (ringPhase_ >= 1.0) ringPhase_ -= 1.0;
      }
      if (type != FilterType::Off) x = svf_.tick(coefs_, type, x);
      if (drive > 0.0f) {
        x = softClip(x * (1.0f + drive * 8.0f)) / (1.0f + drive * 1.2f);
        // Uma onda torta sai da distorção deslocada do zero, e esse deslocamento bate no alto-falante a cada passo.
        driveMean_ += (x - driveMean_) * driveCoef;
        x -= driveMean_;
      }
      ampL_ += stepL_;
      ampR_ += stepR_;
      norm += normStep;
      const float l = x * ampL_ * norm, r = x * ampR_ * norm;
      bus.dry.l[i] += l;
      bus.dry.r[i] += r;
      if (sendR > 0.0f) {
        bus.reverb.l[i] += l * sendR;
        bus.reverb.r[i] += r * sendR;
      }
      if (sendD > 0.0f) {
        bus.delay.l[i] += l * sendD;
        bus.delay.r[i] += r * sendD;
      }
    }
  }
}

// ---- gerador ----

ToneGenerator::ToneGenerator() {
  LayerParams p = defaultLayerParams();
  for (auto& bank : banks_) {
    for (size_t i = 0; i < bank.size(); ++i) {
      p[kOn] = i == 0 ? 1.0f : 0.0f;
      bank[i].load(p, nullptr, i + 1);
    }
  }
}

void ToneGenerator::setParam(int layer, int id, float value) {
  if (layer < 0 || layer >= ToneScene::kLayers || id < 0 || id >= kLayerParamCount || !std::isfinite(value)) return;
  const auto at = static_cast<size_t>(layer);
  if (waiting_) {
    next_.layers[at][static_cast<size_t>(id)] = value;
    return;
  }
  auto& bank = banks_[static_cast<size_t>(active_)];
  const bool enters = id == kOn && value > 0.5f && !bank[at].audible();
  bank[at].set(id, value);
  if (!enters) return;
  const auto lead = std::find_if(bank.begin(), bank.end(), [&](const ToneLayer& l) { return &l != &bank[at] && l.audible(); });
  bank[at].enter(lead != bank.end() ? &*lead : nullptr);
}

void ToneGenerator::setCustom(int layer, const WaveTable* table) {
  if (layer < 0 || layer >= ToneScene::kLayers) return;
  const auto at = static_cast<size_t>(layer);
  if (waiting_) next_.custom[at] = table;
  else banks_[static_cast<size_t>(active_)][at].setCustom(table);
}

bool ToneGenerator::uses(const void* table) const {
  const auto in = [&](const Bank& bank) {
    return std::any_of(bank.begin(), bank.end(), [&](const ToneLayer& l) { return l.uses(table); });
  };
  if (in(banks_[static_cast<size_t>(active_)]) || (cross_ < 1.0f && in(banks_[static_cast<size_t>(active_ ^ 1)]))) return true;
  return waiting_ && std::find(next_.custom.begin(), next_.custom.end(), table) != next_.custom.end();
}

void ToneGenerator::loadScene(const ToneScene& scene) {
  if (cross_ < 1.0f && power_ > 0.0f) {
    // Os dois bancos ainda soam, e tomar o lugar de um daria um estalo: a cena espera a passagem acabar, e só a última pedida entra.
    next_ = scene;
    waiting_ = true;
    return;
  }
  enter(scene);
}

void ToneGenerator::enter(const ToneScene& scene) {
  waiting_ = false;
  active_ ^= 1;
  auto& bank = banks_[static_cast<size_t>(active_)];
  float sum = 0.0f;
  for (size_t i = 0; i < bank.size(); ++i) {
    bank[i].load(scene.layers[i], scene.custom[i], i + 1);
    sum += bank[i].loudness();
  }
  norm_[static_cast<size_t>(active_)] = 1.0f / std::max(1.0f, sum);
  cross_ = power_ > 0.0f ? 0.0f : 1.0f;
}

void ToneGenerator::play(bool on) {
  if (on && !playing_ && power_ <= 0.0f) {
    if (waiting_) enter(next_);
    cross_ = 1.0f;  // a passagem que o silêncio interrompeu não continua
    auto& bank = banks_[static_cast<size_t>(active_)];
    for (size_t i = 0; i < bank.size(); ++i) bank[i].restart(i + 1);
  }
  playing_ = on;
}

void ToneGenerator::renderBank(Bank& bank, const MixBus& bus, int n, float from, float to, float& norm) {
  // Várias ondas juntas dividem o espaço: a soma dos volumes nunca passa de 1, sem depender do limitador.
  float sum = 0.0f;
  for (const auto& l : bank) sum += l.loudness();
  const float target = 1.0f / std::max(1.0f, sum);
  const float next = norm + (target - norm) * std::min(1.0f, static_cast<float>(n) / (0.02f * kSampleRateF));
  const float start = norm * from, step = (next * to - start) / static_cast<float>(n);
  for (auto& l : bank) {
    if (l.audible()) l.render(bus, n, start, step, guard_);
  }
  norm = next;
}

void ToneGenerator::render(const MixBus& bus, int n) {
  if (silent()) return;
  const float before = power_;
  if (playing_) power_ = std::min(1.0f, power_ + static_cast<float>(n) / (powerOn_ * kSampleRateF));
  else power_ = std::max(0.0f, power_ - static_cast<float>(n) / (kPowerOff * kSampleRateF));
  const float levelBefore = static_cast<float>(level_.value());
  for (int i = 0; i < n && !level_.settled(); ++i) level_.next();
  const float a = smoothstep(before) * levelBefore, b = smoothstep(power_) * static_cast<float>(level_.value());

  const float crossBefore = cross_;
  cross_ = std::min(1.0f, cross_ + static_cast<float>(n) / ((waiting_ ? kHurrySeconds : kCrossSeconds) * kSampleRateF));
  const auto on = static_cast<size_t>(active_), off = static_cast<size_t>(active_ ^ 1);
  renderBank(banks_[on], bus, n, a * std::sin(crossBefore * static_cast<float>(kPi) * 0.5f),
             b * std::sin(cross_ * static_cast<float>(kPi) * 0.5f), norm_[on]);
  if (crossBefore < 1.0f) {
    renderBank(banks_[off], bus, n, a * std::cos(crossBefore * static_cast<float>(kPi) * 0.5f),
               b * std::cos(cross_ * static_cast<float>(kPi) * 0.5f), norm_[off]);
  }
  if (waiting_ && cross_ >= 1.0f) enter(next_);
}

}  // namespace ressoa
