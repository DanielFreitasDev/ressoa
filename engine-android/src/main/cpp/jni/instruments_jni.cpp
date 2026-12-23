// Ponte dos instrumentos: o Kotlin monta, guarda o endereço e o entrega ao motor.
#include <jni.h>

#include <algorithm>
#include <array>
#include <memory>
#include <vector>

#include "../core/instrument.h"
#include "../core/voice_pool.h"

using namespace ressoa;

#define INSTRUMENTS(ret, name) extern "C" JNIEXPORT ret JNICALL Java_app_ressoa_engine_NativeInstruments_##name

static Instrument* instrument(jlong handle) { return reinterpret_cast<Instrument*>(handle); }

static std::vector<float> floats(JNIEnv* env, jfloatArray from) {
  if (from == nullptr) return {};
  std::vector<float> out(static_cast<size_t>(env->GetArrayLength(from)));
  env->GetFloatArrayRegion(from, 0, static_cast<jsize>(out.size()), out.data());
  return out;
}

static std::vector<jint> ints(JNIEnv* env, jintArray from) {
  if (from == nullptr) return {};
  std::vector<jint> out(static_cast<size_t>(env->GetArrayLength(from)));
  env->GetIntArrayRegion(from, 0, static_cast<jsize>(out.size()), out.data());
  return out;
}

template <size_t N>
static jfloatArray specs(JNIEnv* env, const std::array<ParamSpec, N>& list) {
  std::vector<float> flat;
  for (const auto& s : list) flat.insert(flat.end(), {s.low, s.high, s.base});
  jfloatArray out = env->NewFloatArray(static_cast<jsize>(flat.size()));
  if (out != nullptr) env->SetFloatArrayRegion(out, 0, static_cast<jsize>(flat.size()), flat.data());
  return out;
}

// `cycles` e `harmonics` têm um lugar por oscilador, nulo onde não há onda própria. O que faltar em `values`, ou vier
// como NaN, fica no padrão.
static std::unique_ptr<Patch> patchFrom(JNIEnv* env, jfloatArray values, jobjectArray cycles, jobjectArray harmonics) {
  Patch::Tables tables;
  for (size_t i = 0; i < tables.size(); ++i) {
    for (const bool drawn : {true, false}) {
      jobjectArray list = drawn ? cycles : harmonics;
      if (list == nullptr || static_cast<jsize>(i) >= env->GetArrayLength(list)) continue;
      auto item = static_cast<jfloatArray>(env->GetObjectArrayElement(list, static_cast<jsize>(i)));
      const auto data = floats(env, item);
      if (item != nullptr) env->DeleteLocalRef(item);
      if (data.empty()) continue;
      const int count = static_cast<int>(data.size());
      tables[i] = drawn ? WaveTable::fromCycle(data.data(), count) : WaveTable::fromHarmonics(data.data(), nullptr, count);
    }
  }
  const auto v = floats(env, values);
  return Patch::make(v.data(), static_cast<int>(v.size()), std::move(tables));
}

static SampleSettings settingsFrom(JNIEnv* env, jfloatArray values) {
  const auto v = floats(env, values);
  return SampleSettings::make(v.data(), static_cast<int>(v.size()));
}

// Cada gravação ocupa 3 lugares em `numbers` (nota, cents, ganho) e 6 em `whole` (notas, forças e loop).
static std::vector<ZoneSpec> zonesFrom(JNIEnv* env, jfloatArray numbers, jintArray whole) {
  const auto n = floats(env, numbers);
  const auto w = ints(env, whole);
  std::vector<ZoneSpec> out(std::min(n.size() / 3, w.size() / 6));
  for (size_t i = 0; i < out.size(); ++i) {
    const float* a = &n[i * 3];
    const jint* b = &w[i * 6];
    out[i] = {a[0], a[1], b[0], b[1], b[2], b[3], a[2], b[4], b[5]};
  }
  return out;
}

INSTRUMENTS(jfloatArray, patchSpecs)(JNIEnv* env, jobject) { return specs(env, patchSpecs()); }
INSTRUMENTS(jfloatArray, sampleSpecs)(JNIEnv* env, jobject) { return specs(env, sampleSpecs()); }

INSTRUMENTS(jlong, synth)(JNIEnv* env, jobject, jfloatArray values, jobjectArray cycles, jobjectArray harmonics, jint shape) {
  return reinterpret_cast<jlong>(Instrument::synth(patchFrom(env, values, cycles, harmonics), shape).release());
}

INSTRUMENTS(jlong, sampled)(JNIEnv* env, jobject, jfloatArray settings, jfloatArray numbers, jintArray whole, jint shape) {
  return reinterpret_cast<jlong>(Instrument::sampled(settingsFrom(env, settings), zonesFrom(env, numbers, whole), shape).release());
}

INSTRUMENTS(jlong, kit)(JNIEnv* env, jobject, jfloatArray settings, jfloatArray numbers, jintArray whole, jint shape) {
  auto kit = Instrument::kit(settingsFrom(env, settings), shape);
  for (const auto& zone : zonesFrom(env, numbers, whole)) kit->addZone(zone);
  return reinterpret_cast<jlong>(kit.release());
}

INSTRUMENTS(jboolean, synthPiece)
(JNIEnv* env, jobject, jlong kit, jint drum, jint choke, jfloat gain, jfloat pan, jfloat note, jfloatArray values, jobjectArray cycles,
 jobjectArray harmonics) {
  KitPiece piece;
  piece.choke = choke;
  piece.gain = gain;
  piece.pan = pan;
  piece.note = note;
  piece.patch = patchFrom(env, values, cycles, harmonics);
  return instrument(kit)->setPiece(drum, std::move(piece)) ? JNI_TRUE : JNI_FALSE;
}

// `layers`: força mínima, força máxima, primeira gravação e quantas são, para cada camada.
INSTRUMENTS(jboolean, samplePiece)
(JNIEnv* env, jobject, jlong kit, jint drum, jint choke, jfloat gain, jfloat pan, jintArray layers) {
  const auto n = ints(env, layers);
  KitPiece piece;
  piece.choke = choke;
  piece.gain = gain;
  piece.pan = pan;
  for (size_t i = 0; i + 4 <= n.size(); i += 4) piece.layers.push_back({n[i], n[i + 1], n[i + 2], n[i + 3]});
  return instrument(kit)->setPiece(drum, std::move(piece)) ? JNI_TRUE : JNI_FALSE;
}

INSTRUMENTS(void, drop)(JNIEnv*, jobject, jlong handle) { dropInstrument(instrument(handle)); }

// ---- gravações ---- Abrir demora e não toca no instrumento; colocar é imediato.

INSTRUMENTS(jlong, decode)(JNIEnv* env, jobject, jbyteArray flac) {
  std::vector<jbyte> bytes(static_cast<size_t>(env->GetArrayLength(flac)));
  env->GetByteArrayRegion(flac, 0, static_cast<jsize>(bytes.size()), bytes.data());
  return reinterpret_cast<jlong>(SampleData::fromFlac(bytes.data(), bytes.size()).release());
}

INSTRUMENTS(jlong, recording)(JNIEnv* env, jobject, jfloatArray interleaved, jint channels) {
  const auto sound = floats(env, interleaved);
  return reinterpret_cast<jlong>(SampleData::fromFloat(sound.data(), static_cast<int>(sound.size()) / channels, channels).release());
}

INSTRUMENTS(void, dropRecording)(JNIEnv*, jobject, jlong recording) { delete reinterpret_cast<SampleData*>(recording); }

// Fica com a gravação, aceite ou não.
INSTRUMENTS(jboolean, putZone)(JNIEnv*, jobject, jlong handle, jint zone, jlong recording) {
  std::unique_ptr<SampleData> data(reinterpret_cast<SampleData*>(recording));
  SampleZone* place = instrument(handle)->zone(zone);
  return place != nullptr && data != nullptr && place->put(std::move(data)) ? JNI_TRUE : JNI_FALSE;
}

INSTRUMENTS(void, takeZone)(JNIEnv*, jobject, jlong handle, jint zone) {
  if (SampleZone* place = instrument(handle)->zone(zone)) place->take();
}

INSTRUMENTS(jlong, sweepZone)(JNIEnv*, jobject, jlong handle, jint zone) {
  SampleZone* place = instrument(handle)->zone(zone);
  return place != nullptr ? static_cast<jlong>(place->sweep()) : 0;
}

// Toca uma nota fora do tempo real, com vozes só dela. `out` intercala esquerda e direita.
INSTRUMENTS(void, play)
(JNIEnv* env, jobject, jlong handle, jfloat pitch, jfloat velocity, jfloat held, jfloat beatsPerSecond, jfloatArray out) {
  const jsize total = env->GetArrayLength(out) / 2;
  const auto release = static_cast<int64_t>(static_cast<double>(std::clamp(held, 0.0f, 3600.0f)) * kSampleRate);
  VoicePool voices;
  voices.setInstrument(0, instrument(handle));
  voices.setBeat(static_cast<double>(beatsPerSecond), 0.0);
  voices.start({1, 0, pitch, velocity, held});
  std::array<BusBlock, kChannels> blocks;
  std::array<bool, kChannels> active{};
  std::array<float, kMaxBlock * 2> piece;
  const FlushDenormals zero;
  for (jsize at = 0; at < total;) {
    int n = std::min<int>(kMaxBlock, total - at);
    if (at < release) n = static_cast<int>(std::min<int64_t>(n, release - at));
    if (at == release) voices.release(0, 1);
    blocks[0].clear();
    voices.render(blocks, active, n, nullptr);
    for (int i = 0; i < n; ++i) {
      piece[static_cast<size_t>(i * 2)] = blocks[0].l[static_cast<size_t>(i)];
      piece[static_cast<size_t>(i * 2 + 1)] = blocks[0].r[static_cast<size_t>(i)];
    }
    env->SetFloatArrayRegion(out, at * 2, n * 2, piece.data());
    at += n;
  }
}
