#include "synth_voice.h"

#include <bit>
#include <cmath>

#include "tone.h"

namespace ressoa {

namespace {

constexpr float kTickInverse = 1.0f / kVoiceTick;
constexpr float kTurns = 4294967296.0f;  // uma volta de fase em 32 bits: a conta dá a volta sozinha

uint32_t turns(float x) { return static_cast<uint32_t>(static_cast<int64_t>(x * kTurns)); }

float lookOne(const WaveTable::Level& level, uint32_t phase) {
  const int shift = std::countl_zero(static_cast<uint32_t>(level.size)) + 1;
  const float* p = level.data + (phase >> shift);
  const float t = static_cast<float>(static_cast<int32_t>(phase & ((1u << shift) - 1u))) / static_cast<float>(1u << shift);
  const float c1 = 0.5f * (p[1] - p[-1]);
  const float c2 = p[-1] - 2.5f * p[0] + 2.0f * p[1] - 0.5f * p[2];
  const float c3 = 0.5f * (p[2] - p[-1]) + 1.5f * (p[0] - p[1]);
  return ((c3 * t + c2) * t + c1) * t + p[0];
}

// A mesma leitura cúbica, quatro amostras por vez.
void look(const WaveTable::Level& level, const uint32_t* phase, float* out, int n) {
  const int shift = std::countl_zero(static_cast<uint32_t>(level.size)) + 1;
  const uint32_t mask = (1u << shift) - 1u;
  const float scale = 1.0f / static_cast<float>(1u << shift);
  const float* data = level.data - 1;
  int i = 0;
  for (; i + 4 <= n; i += 4) {
    const F4 r0 = load4(data + (phase[i] >> shift)), r1 = load4(data + (phase[i + 1] >> shift));
    const F4 r2 = load4(data + (phase[i + 2] >> shift)), r3 = load4(data + (phase[i + 3] >> shift));
    const F4 t =
        F4{static_cast<float>(static_cast<int32_t>(phase[i] & mask)), static_cast<float>(static_cast<int32_t>(phase[i + 1] & mask)),
           static_cast<float>(static_cast<int32_t>(phase[i + 2] & mask)), static_cast<float>(static_cast<int32_t>(phase[i + 3] & mask))} *
        scale;
    const F4 a = __builtin_shufflevector(r0, r1, 0, 4, 1, 5), b = __builtin_shufflevector(r2, r3, 0, 4, 1, 5);
    const F4 c = __builtin_shufflevector(r0, r1, 2, 6, 3, 7), d = __builtin_shufflevector(r2, r3, 2, 6, 3, 7);
    const F4 before = __builtin_shufflevector(a, b, 0, 1, 4, 5), here = __builtin_shufflevector(a, b, 2, 3, 6, 7);
    const F4 next = __builtin_shufflevector(c, d, 0, 1, 4, 5), after = __builtin_shufflevector(c, d, 2, 3, 6, 7);
    const F4 c1 = 0.5f * (next - before);
    const F4 c2 = before - 2.5f * here + 2.0f * next - 0.5f * after;
    const F4 c3 = 0.5f * (after - before) + 1.5f * (here - next);
    store4(out + i, ((c3 * t + c2) * t + c1) * t + here);
  }
  for (; i < n; ++i) out[i] = lookOne(level, phase[i]);
}

// Maior índice de FM em que a banda lateral de número `n` ainda fica 44 dB abaixo da portadora. Vem do primeiro termo da
// função de Bessel, (índice / 2)^n / n!, com o fatorial pela fórmula de Stirling para aceitar `n` quebrado.
float quietIndex(float n) {
  n = std::max(n, 1.0f);
  const float logFactorial = n * std::log(n) - n + 0.5f * std::log(static_cast<float>(kTwoPi) * n) + 1.0f / (12.0f * n);
  return 2.0f * std::exp((std::log(0.006f) + logFactorial) / n);
}

bool isGate(int dest) { return dest == param::kToGain || dest == param::kToFm || dest == param::kToDepth0 || dest == param::kToDepth1; }

}  // namespace

void SynthVoice::start(const Patch& patch, float pitch, float velocity, float seconds, uint64_t seed) {
  patch_ = &patch;
  rng_.reseed(seed);
  pitch_.jump(pitch);
  time_ = 0.0f;
  seconds_ = seconds > 0.0f ? seconds : patch.progressSeconds;
  accent(velocity);
  force_ = forceTo_;
  drop_ = patch.dropSemis;
  drop2_ = patch.drop2Semis;
  burst_ = 0;
  burstTime_ = 0.0f;
  burstLevel_ = 1.0f;
  released_ = ending_ = false;
  fresh_ = true;
  left_ = 0;
  ampL_ = ampR_ = ampStepL_ = ampStepR_ = 0.0f;
  amp_.start();
  env_.start();
  for (size_t i = 0; i < osc_.size(); ++i) {
    const OscSpec& spec = patch.osc[i];
    if (!spec.on) continue;
    Osc& o = osc_[i];
    o.env.start();
    o.last = o.older = 0.0f;
    for (auto& phase : o.phase) phase = spec.phaseMode == PhaseMode::Fixed ? turns(spec.phase) : rng_.next();
    if (spec.table == nullptr) {
      for (auto& source : noise_[i]) source.start((static_cast<uint64_t>(rng_.next()) << 32) | rng_.next());
    }
  }
  for (size_t i = 0; i < lfoPos_.size(); ++i) lfoPos_[i] = patch.lfo[i].random ? static_cast<double>(rng_.next() >> 12) : 0.0;
  if (patch.modalLevel > 0.0f) {
    modal_.reset();
    modal_.strike(patch, velocity);
  }
  for (auto& f : filter_) f.reset();
  if (patch.vowelMix > 0.0f) vowel_.reset();
  if (patch.drive != DriveKind::Off) shaper_.reset();
}

void SynthVoice::accent(float velocity) {
  velocity_ = std::clamp(velocity, 0.0f, 1.0f);
  accented_ = velocity_ >= patch_->accentAt;
  forceTo_ = forceGain(velocity_, patch_->velocity) * (accented_ ? patch_->accentGain : 1.0f);
  for (size_t i = 0; i < osc_.size(); ++i) osc_[i].force = forceGain(velocity_, patch_->osc[i].velocity);
}

void SynthVoice::release() {
  if (released_) return;
  released_ = true;
  amp_.release(patch_->amp);
  env_.release(patch_->env);
  for (size_t i = 0; i < osc_.size(); ++i) osc_[i].env.release(patch_->osc[i].env);
}

// Um passo de controle: calcula onde tudo deve estar daqui a kVoiceTick amostras. Com dt = 0, onde começa.
void SynthVoice::control(const ChannelMotion& motion, int at, float dt) {
  using namespace param;
  const Patch& p = *patch_;
  const bool now = dt == 0.0f;
  time_ += dt;

  const bool lastHit = burst_ + 1 >= p.burstCount || released_;
  if (!lastHit) {
    burstTime_ += dt;
    burstLevel_ *= std::exp(-dt / p.burstDecay);
    if (burstTime_ >= p.burstGap) {
      burstTime_ -= p.burstGap;
      ++burst_;
      amp_.start(amp_.value() * burstLevel_);
      burstLevel_ = 1.0f;
      env_.start(env_.value());
      for (auto& o : osc_) o.env.start(o.env.value());
      if (p.modalLevel > 0.0f) modal_.strike(p, velocity_);
    }
  }

  // De onde vêm os movimentos
  std::array<float, kDests> sum{}, gate;
  gate.fill(1.0f);
  const float wheel = motion.at(motion.wheelFrom, motion.wheelTo, at);
  const float decayScale = accented_ ? p.accentDecay : 1.0f;
  std::array<float, kSources> value{};
  value[kFromEnv] = env_.advance(p.env, dt, decayScale);
  value[kFromWheel] = wheel;
  value[kFromForce] = velocity_ / 0.8f - 1.0f;
  value[kFromProgress] = p.progressCurve.at(std::min(time_ / seconds_, 1.0f));
  std::array<float, 2> depth{};
  auto follow = [&](const Link& link) {
    const size_t from = link.source, to = link.dest;
    const bool lfoSource = from == kFromLfo0 || from == kFromLfo1;
    if (!isGate(link.dest)) {
      sum[to] += link.amount * value[from];
      return;
    }
    // Enquanto o LFO não sobe (atraso e subida), ele não fecha nada.
    const float reach = lfoSource ? depth[from - kFromLfo0] : 1.0f;
    const float raw = lfoSource ? value[from] : 0.0f;
    const float open = from == kFromForce ? 1.0f + value[from] : value[from];
    if (link.amount >= 0.0f)
      gate[to] *= 1.0f - link.amount * (lfoSource ? 0.5f * (reach - raw) : 1.0f - open);
    else
      gate[to] *= 1.0f + link.amount * (lfoSource ? 0.5f * (reach + raw) : open);
  };
  for (const Link& link : p.early) follow(link);
  for (size_t i = 0; i < 2; ++i) {
    const LfoSpec& l = p.lfo[i];
    if (!l.on) continue;
    const float faster = sum[kToRate0 + i];
    const float beatHz = static_cast<float>(motion.beatsPerSample * kSampleRate);
    float hz = l.beats > 0.0f ? beatHz / l.beats : l.hz;
    if (faster != 0.0f) hz *= std::exp2(faster);
    const float since = time_ - l.delay;
    if (since > 0.0f) lfoPos_[i] += static_cast<double>(std::min(dt, since) * hz);
    // Preso ao andamento, o LFO segue a batida da música, e não o começo da nota.
    const bool locked = l.beats > 0.0f && faster == 0.0f && !l.random;
    const double pos = locked ? (motion.beat + at * motion.beatsPerSample) / static_cast<double>(l.beats) : lfoPos_[i];
    float raw = lfo(l.shape, pos + static_cast<double>(l.phase), hz);
    if (l.shape >= static_cast<int>(LfoShape::RampUp) && l.shape <= static_cast<int>(LfoShape::Steps)) {
      // As formas que saltam ganham 3 ms de borda; um salto no volume ou no corte estalaria.
      if (now) lfoSlow_[i] = lfoSlower_[i] = raw;
      lfoSlow_[i] += (raw - lfoSlow_[i]) * 0.25f;
      lfoSlower_[i] += (lfoSlow_[i] - lfoSlower_[i]) * 0.25f;
      raw = lfoSlower_[i];
    }
    const float risen = since <= 0.0f ? 0.0f : (l.rise > 0.0f ? smoothstep(since / l.rise) : 1.0f);
    depth[i] = (l.delay > 0.0f || l.rise > 0.0f ? risen : 1.0f) * std::max(gate[kToDepth0 + i], 0.0f);
    value[kFromLfo0 + i] = raw * depth[i];
  }
  for (const Link& link : p.late) follow(link);

  // Altura
  const float pitch = pitch_.advance(dt);
  if (!now) {
    drop_ *= p.dropFade;
    drop2_ *= p.drop2Fade;
  }
  const float bend = motion.at(motion.bendFrom, motion.bendTo, at);
  float moved = bend + sum[kToPitch] + drop_ + drop2_;
  if (p.arpCount > 0) moved += p.arp[static_cast<size_t>(static_cast<int64_t>(time_ * p.arpHz + 1.0e-3f) % p.arpCount)];
  const float key = (pitch + bend - 60.0f) / 12.0f;
  const auto noteHz = [](float note) { return std::clamp(static_cast<float>(midiToHz(static_cast<double>(note))), 0.1f, 23000.0f); };
  const float hz = noteHz(pitch + moved);
  const float fixed = moved == 0.0f ? 1.0f : std::exp2(moved / 12.0f);
  hz_ = p.osc[0].on && p.osc[0].hz > 0.0f && p.osc[0].table != nullptr ? p.osc[0].hz * fixed : hz;

  // Osciladores e FM
  std::array<float, Patch::kOscs> oscHz{}, brightest{};
  for (size_t i = 0; i < Patch::kOscs; ++i) {
    const OscSpec& spec = p.osc[i];
    oscHz[i] = std::clamp(
        spec.hz > 0.0f ? spec.hz * fixed * static_cast<float>(spec.ratio) : static_cast<float>(static_cast<double>(hz) * spec.ratio), 0.0f,
        23000.0f);
    brightest[i] = oscHz[i] * spec.highest;
  }
  const float fmGate = std::max(gate[kToFm], 0.0f) * (p.fmKey == 0.0f ? 1.0f : std::exp2(-p.fmKey * key));
  for (size_t to = Patch::kOscs; to-- > 0;) {
    if (!p.modulated[to]) continue;
    float wider = 0.0f;
    for (size_t from = 0; from < Patch::kOscs; ++from) {
      if (p.fm[from][to] <= 0.0f) continue;
      float index = p.fm[from][to] * fmGate * osc_[from].force;
      if (p.osc[from].table != nullptr) {
        // Bandas laterais acima de 28 kHz voltariam para dentro do que se ouve. O índice para antes de criá-las.
        const float modulator = std::max(from > to ? brightest[from] : oscHz[from], 1.0f);
        const float bands = std::max(28000.0f - oscHz[to], 0.0f) / modulator;
        if (bands < 10.0f || index > 0.5f * bands) index = std::min(index, quietIndex(bands));
        wider += index * modulator;
      }
      index /= static_cast<float>(kTwoPi);
      if (now) index_[from][to] = index;
      indexStep_[from][to] = (index - index_[from][to]) * kTickInverse;
    }
    brightest[to] += wider;
  }
  for (size_t i = 0; i < Patch::kOscs; ++i) {
    const OscSpec& spec = p.osc[i];
    if (!spec.on) continue;
    Osc& o = osc_[i];
    const float amp = (spec.steady ? 1.0f : o.env.advance(spec.env, dt)) * o.force;
    if (now) o.amp = amp;
    o.ampStep = (amp - o.amp) * kTickInverse;
    if (spec.table == nullptr) continue;
    aim(i, oscHz[i], brightest[i], motion.clock + at, now);
    if (spec.wave == Wave::Pulse) {
      const float width = std::clamp(spec.width + sum[kToWidth], 0.02f, 0.98f);
      if (now) o.width = width;
      o.widthStep = (width - o.width) * kTickInverse;
    }
  }
  if (p.modalLevel > 0.0f) modal_.tune(p, p.modalHz > 0.0f ? p.modalHz * fixed : hz, pitch);
  if (p.stringLevel > 0.0f) {
    if (now)
      string_.pluck(p, hz, velocity_, rng_.next());
    else
      string_.tune(hz);
  }

  // Filtros e distorção
  for (size_t i = 0; i < 2; ++i) {
    const FilterSpec& f = p.filter[i];
    if (f.kind == VoiceFilter::Off) continue;
    filter_[i].set(f, f.logCut + f.key * key + sum[kToCut0 + i] + (accented_ ? p.accentCut : 0.0f),
                   f.resonance + (accented_ ? p.accentRes : 0.0f), now);
  }
  if (p.vowelMix > 0.0f) vowel_.set(p, p.vowel + sum[kToVowel], now);
  shaper_.set(p.drive, std::clamp(p.driveDb + sum[kToDrive], 0.0f, 60.0f), now);

  // Volume e lado
  force_ += (forceTo_ - force_) * (now ? 1.0f : 0.1f);
  float level = amp_.advance(p.amp, dt, decayScale) * burstLevel_ * std::max(gate[kToGain], 0.0f) * force_ * p.gain;
  if (now) level = 0.0f;  // toda voz nasce em silêncio e sobe em 0,33 ms no mínimo
  const float pan = std::clamp(p.pan + sum[kToPan], -1.0f, 1.0f);
  ampStepL_ = (level * std::min(1.0f, 1.0f - pan) - ampL_) * kTickInverse;
  ampStepR_ = (level * std::min(1.0f, 1.0f + pan) - ampR_) * kTickInverse;
  ending_ = !now && amp_.finished() && (lastHit || amp_.released());
}

void SynthVoice::aim(size_t i, float hz, float brightest, int64_t clock, bool now) {
  const OscSpec& spec = patch_->osc[i];
  Osc& o = osc_[i];
  const auto copies = static_cast<size_t>(spec.copies);
  for (size_t c = 0; c < copies; ++c) {
    const double turnsPerSample = static_cast<double>(hz) * static_cast<double>(spec.tune[c]) / kSampleRate;
    const auto step = static_cast<uint32_t>(std::min(turnsPerSample, 0.49) * static_cast<double>(kTurns));
    if (now) {
      o.step[c] = o.stepTo[c] = step;
      // Livre: a fase é a de um oscilador que nunca parou, como nos sintetizadores analógicos.
      if (spec.phaseMode == PhaseMode::Free) {
        const double at = static_cast<double>(clock) * turnsPerSample;
        o.phase[c] = static_cast<uint32_t>((at - std::floor(at)) * static_cast<double>(kTurns));
      }
    }
    o.step[c] = o.stepTo[c];
    o.stepDelta[c] = static_cast<uint32_t>((static_cast<int64_t>(step) - static_cast<int64_t>(o.step[c])) / kVoiceTick);
    o.stepTo[c] = step;
    if (c == 0 || spec.metal) {
      const float top = spec.metal ? hz * spec.tune[c] + (brightest - hz * spec.highest) : brightest;
      const int level = spec.table->pick(static_cast<double>(top), o.mix[c]);
      o.low[c] = spec.table->level(level);
      o.high[c] = spec.table->level(std::min(level + 1, spec.table->levelCount() - 1));
      if (o.low[c].data == o.high[c].data) o.mix[c] = 0.0f;
    } else {
      o.low[c] = o.low[0];
      o.high[c] = o.high[0];
      o.mix[c] = o.mix[0];
    }
  }
}

// Calcula as amostras [from, from + n) do oscilador i, já com o envelope próprio e sem o nível de saída.
void SynthVoice::oscillator(size_t i, int from, int n, Scratch& s) {
  const Patch& p = *patch_;
  const OscSpec& spec = p.osc[i];
  Osc& o = osc_[i];
  float* l = s.osc[i][0].data() + from;
  float* r = s.osc[i][1].data() + from;
  alignas(16) Lane y, z, bend;

  bool bent = false, loops = false;
  if (p.modulated[i]) {
    bend.fill(0.0f);
    for (size_t j = 0; j < Patch::kOscs; ++j) {
      if (p.fm[j][i] <= 0.0f) continue;
      if (j == i) {
        loops = true;
        continue;
      }
      bent = true;
      const float index = index_[j][i], step = indexStep_[j][i];
      const float* signal = s.signal[j].data() + from;
      // Um modulador de número menor ainda não foi calculado nesta amostra: vale a anterior.
      const float previous = osc_[j].last;
      for (int k = 0; k < n; ++k)
        bend[static_cast<size_t>(k)] += (index + step * static_cast<float>(from + k + 1)) * (j > i ? signal[k] : previous);
    }
  }

  std::fill(l, l + n, 0.0f);
  if (spec.stereo) std::fill(r, r + n, 0.0f);
  if (loops) {
    feedback(i, from, n, bent ? bend.data() : nullptr, s);
  } else if (spec.table == nullptr) {
    noise_[i][0].render(spec.wave, spec.hz, y.data(), n);
    if (spec.stereo) {
      noise_[i][1].render(spec.wave, spec.hz, z.data(), n);
      for (int k = 0; k < n; ++k) {
        const auto at = static_cast<size_t>(k);
        l[k] = y[at] * spec.left[0];
        r[k] = y[at] * spec.right[0] + z[at] * spec.right[1];
      }
    } else {
      std::copy_n(y.data(), n, l);
    }
  } else {
    alignas(16) std::array<uint32_t, kVoiceTick> at;
    auto read = [&](size_t c, float* out) {
      look(o.low[c], at.data(), out, n);
      if (o.mix[c] <= 0.0f) return;
      alignas(16) Lane next;
      look(o.high[c], at.data(), next.data(), n);
      for (int k = 0; k < n; ++k) out[k] += (next[static_cast<size_t>(k)] - out[k]) * o.mix[c];
    };
    for (size_t c = 0; c < static_cast<size_t>(spec.copies); ++c) {
      uint32_t phase = o.phase[c], step = o.step[c];
      for (size_t k = 0; k < static_cast<size_t>(n); ++k) {
        at[k] = phase;
        step += o.stepDelta[c];
        phase += step;
      }
      o.phase[c] = phase;
      o.step[c] = step;
      if (bent) {
        for (size_t k = 0; k < static_cast<size_t>(n); ++k) at[k] += turns(bend[k]);
      }
      if (spec.wave == Wave::Pulse) {  // duas serras deslocadas: a distância entre elas é a largura
        for (size_t k = 0; k < static_cast<size_t>(n); ++k) at[k] += 0x80000000u;
        read(c, z.data());
        const float first = o.width + o.widthStep * static_cast<float>(from);
        for (size_t k = 0; k < static_cast<size_t>(n); ++k) at[k] -= turns(first + o.widthStep * static_cast<float>(k + 1));
        read(c, y.data());
        const float scale = 1.0f / std::max(2.0f * first, 2.0f - 2.0f * first);
        for (size_t k = 0; k < static_cast<size_t>(n); ++k) y[k] = (y[k] - z[k]) * scale;
      } else {
        read(c, y.data());
      }
      const float gl = spec.left[c], gr = spec.right[c];
      for (int k = 0; k < n; ++k) l[k] += y[static_cast<size_t>(k)] * gl;
      if (spec.stereo) {
        for (int k = 0; k < n; ++k) r[k] += y[static_cast<size_t>(k)] * gr;
      }
    }
  }

  const float amp = o.amp + o.ampStep * static_cast<float>(from);
  for (int k = 0; k < n; ++k) l[k] *= amp + o.ampStep * static_cast<float>(k + 1);
  if (spec.stereo) {
    for (int k = 0; k < n; ++k) r[k] *= amp + o.ampStep * static_cast<float>(k + 1);
  }
  if (p.modulates[i]) {
    float* signal = s.signal[i].data() + from;
    for (int k = 0; k < n; ++k) signal[k] = spec.stereo ? 0.5f * (l[k] + r[k]) : l[k];
    o.last = signal[n - 1];
  }
}

// O oscilador modula a si mesmo: cada amostra depende da anterior, então não há como calcular quatro de uma vez.
void SynthVoice::feedback(size_t i, int from, int n, const float* bend, Scratch& s) {
  const OscSpec& spec = patch_->osc[i];
  Osc& o = osc_[i];
  float* l = s.osc[i][0].data() + from;
  float* r = s.osc[i][1].data() + from;
  const float index = index_[i][i], indexStep = indexStep_[i][i];
  float last = o.last, older = o.older;
  for (int k = 0; k < n; ++k) {
    // A média das duas últimas saídas evita que índices altos virem um apito na metade da taxa.
    const float back = (index + indexStep * static_cast<float>(from + k + 1)) * 0.5f * (last + older);
    const uint32_t shift = turns(back + (bend != nullptr ? bend[k] : 0.0f));
    float left = 0.0f, right = 0.0f;
    for (size_t c = 0; c < static_cast<size_t>(spec.copies); ++c) {
      auto read = [&](uint32_t phase) {
        const float x = lookOne(o.low[c], phase);
        return o.mix[c] > 0.0f ? x + (lookOne(o.high[c], phase) - x) * o.mix[c] : x;
      };
      const uint32_t phase = o.phase[c] + shift;
      float y;
      if (spec.wave == Wave::Pulse) {
        const float width = o.width + o.widthStep * static_cast<float>(from + k + 1);
        y = (read(phase + 0x80000000u - turns(width)) - read(phase + 0x80000000u)) / std::max(2.0f * width, 2.0f - 2.0f * width);
      } else {
        y = read(phase);
      }
      left += y * spec.left[c];
      right += y * spec.right[c];
      o.step[c] += o.stepDelta[c];
      o.phase[c] += o.step[c];
    }
    l[k] = left;
    if (spec.stereo) r[k] = right;
    older = last;
    last = (spec.stereo ? 0.5f * (left + right) : left) * (o.amp + o.ampStep * static_cast<float>(from + k + 1));
  }
  o.last = last;
  o.older = older;
}

void SynthVoice::add(SourceRoute route, float level, const float* l, const float* r, int n, Scratch& s) {
  auto into = [&](size_t bus) {
    if (!s.used[bus]) {
      for (auto& side : s.bus[bus]) side.fill(0.0f);
      s.used[bus] = true;
    }
    float* a = s.bus[bus][0].data();
    for (int k = 0; k < n; ++k) a[k] += l[k] * level;
    if (!patch_->stereo) return;
    float* b = s.bus[bus][1].data();
    for (int k = 0; k < n; ++k) b[k] += r[k] * level;
  };
  const bool parallel = patch_->parallel;
  if (route == SourceRoute::Direct) return into(2);
  if (route == SourceRoute::Filter1) return into(1);
  into(0);
  if (route == SourceRoute::Filters && parallel) into(1);
}

void SynthVoice::piece(float* l, float* r, int n, Scratch& s) {
  const Patch& p = *patch_;
  s.used.fill(false);
  if (p.sampleBySample) {
    for (int k = 0; k < n; ++k) {
      for (size_t i = Patch::kOscs; i-- > 0;) {
        if (p.osc[i].on) oscillator(i, k, 1, s);
      }
    }
  } else {
    for (size_t i = Patch::kOscs; i-- > 0;) {
      if (p.osc[i].on) oscillator(i, 0, n, s);
    }
  }
  const auto steps = static_cast<float>(n);
  for (size_t i = 0; i < Patch::kOscs; ++i) {
    const OscSpec& spec = p.osc[i];
    if (!spec.on) continue;
    Osc& o = osc_[i];
    o.amp += o.ampStep * steps;
    o.width += o.widthStep * steps;
    if (spec.level > 0.0f) add(spec.route, spec.level, s.osc[i][0].data(), s.osc[i][spec.stereo ? 1 : 0].data(), n, s);
  }
  for (size_t from = 0; from < Patch::kOscs; ++from) {
    for (size_t to = 0; to < Patch::kOscs; ++to) index_[from][to] += indexStep_[from][to] * steps;
  }
  if (p.modalLevel > 0.0f) {
    modal_.render(s.extra.data(), n);
    add(p.modalRoute, p.modalLevel, s.extra.data(), s.extra.data(), n, s);
  }
  if (p.stringLevel > 0.0f) {
    string_.render(s.extra.data(), n);
    add(p.stringRoute, p.stringLevel, s.extra.data(), s.extra.data(), n, s);
  }

  for (size_t bus = 0; bus < 2; ++bus) {
    if (!s.used[bus]) {
      for (auto& side : s.bus[bus]) side.fill(0.0f);
    }
  }
  float* a = s.bus[0][0].data();
  float* b = p.stereo ? s.bus[0][1].data() : nullptr;
  float* a2 = s.bus[1][0].data();
  float* b2 = p.stereo ? s.bus[1][1].data() : nullptr;
  auto mix = [&](const std::array<Lane, 2>& from) {
    for (int k = 0; k < n; ++k) a[k] += from[0][static_cast<size_t>(k)];
    if (b == nullptr) return;
    for (int k = 0; k < n; ++k) b[k] += from[1][static_cast<size_t>(k)];
  };
  if (p.driveAt == DriveAt::Before) shaper_.process(a, b, n);
  filter_[0].process(a, b, n);
  if (p.driveAt == DriveAt::Middle) shaper_.process(a, b, n);
  if (p.parallel) {
    filter_[1].process(a2, b2, n);
    mix(s.bus[1]);
  } else {
    if (s.used[1]) mix(s.bus[1]);
    filter_[1].process(a, b, n);
  }
  if (s.used[2]) mix(s.bus[2]);
  if (p.driveAt == DriveAt::After) shaper_.process(a, b, n);
  if (p.vowelMix > 0.0f) vowel_.process(a, b, n, p.vowelMix);

  const float* right = b != nullptr ? b : a;
  for (int k = 0; k < n; ++k) {
    const float at = static_cast<float>(k + 1);
    l[k] = a[k] * (ampL_ + ampStepL_ * at);
    r[k] = right[k] * (ampR_ + ampStepR_ * at);
  }
  ampL_ += ampStepL_ * steps;
  ampR_ += ampStepR_ * steps;
}

bool SynthVoice::render(float* l, float* r, int n, const ChannelMotion& motion, Scratch& scratch) {
  int i = 0;
  while (i < n) {
    if (left_ == 0) {
      if (ending_) {
        std::fill(l + i, l + n, 0.0f);
        std::fill(r + i, r + n, 0.0f);
        return false;
      }
      if (fresh_) {
        control(motion, i, 0.0f);
        fresh_ = false;
      }
      control(motion, i + kVoiceTick, kVoiceTickSeconds);
      left_ = kVoiceTick;
    }
    const int m = std::min(n - i, left_);
    piece(l + i, r + i, m, scratch);
    i += m;
    left_ -= m;
  }
  return !(ending_ && left_ == 0);
}

}  // namespace ressoa
