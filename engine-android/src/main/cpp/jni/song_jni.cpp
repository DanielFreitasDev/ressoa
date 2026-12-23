// Ponte da música: partitura, posição, instrumentos, arquivos do celular e medidor de volume.
#include <jni.h>

#include <algorithm>
#include <memory>
#include <vector>

#include "../core/engine.h"
#include "../core/instrument.h"
#include "../core/loudness.h"

using namespace ressoa;

#define ENGINE(ret, name) extern "C" JNIEXPORT ret JNICALL Java_app_ressoa_engine_NativeEngine_##name

namespace {

using File = std::shared_ptr<PcmSource>;

Engine* engine(jlong handle) { return reinterpret_cast<Engine*>(handle); }
File& file(jlong handle) { return *reinterpret_cast<File*>(handle); }
LoudnessMeter* meter(jlong handle) { return reinterpret_cast<LoudnessMeter*>(handle); }

std::vector<jint> ints(JNIEnv* env, jintArray from) {
  std::vector<jint> out(static_cast<size_t>(env->GetArrayLength(from)));
  env->GetIntArrayRegion(from, 0, static_cast<jsize>(out.size()), out.data());
  return out;
}

std::vector<jfloat> floats(JNIEnv* env, jfloatArray from) {
  std::vector<jfloat> out(static_cast<size_t>(env->GetArrayLength(from)));
  env->GetFloatArrayRegion(from, 0, static_cast<jsize>(out.size()), out.data());
  return out;
}

// Quadros estéreo que cabem mesmo no vetor, a partir de `offset`: um número errado do outro lado não pode ler fora dele.
jint framesIn(JNIEnv* env, jfloatArray data, jint offset, jint frames) {
  if (offset < 0) return 0;
  return std::clamp<jint>(frames, 0, std::max<jint>(0, env->GetArrayLength(data) / 2 - offset));
}

}  // namespace

// Os vetores são os de CompiledSong, no Kotlin. Nulo em `notes` tira a música.
ENGINE(jboolean, songLoad)(JNIEnv* env, jobject, jlong handle, jint length, jintArray notes, jintArray tempoTicks, jdoubleArray tempoBpm,
                           jintArray meters, jintArray sections, jintArray lanes, jintArray laneTicks, jfloatArray laneValues,
                           jfloatArray sounds, jintArray flags, jfloatArray master) {
  if (notes == nullptr) return engine(handle)->loadSong(nullptr) ? JNI_TRUE : JNI_FALSE;
  ScoreSource s;
  s.length = length;
  const auto n = ints(env, notes);
  for (size_t i = 0; i + 5 <= n.size(); i += 5)
    s.notes.push_back({n[i], n[i + 1], n[i + 2], n[i + 3], static_cast<float>(n[i + 4]) / 127.0f});
  const auto tt = ints(env, tempoTicks);
  std::vector<jdouble> bpm(static_cast<size_t>(env->GetArrayLength(tempoBpm)));
  env->GetDoubleArrayRegion(tempoBpm, 0, static_cast<jsize>(bpm.size()), bpm.data());
  for (size_t i = 0; i < std::min(tt.size(), bpm.size()); ++i) s.tempos.push_back({tt[i], bpm[i]});
  const auto m = ints(env, meters);
  for (size_t i = 0; i + 3 <= m.size(); i += 3) s.meters.push_back({m[i], m[i + 1], m[i + 2]});
  const auto sec = ints(env, sections);
  for (size_t i = 0; i + 2 <= sec.size(); i += 2) s.sections.push_back({sec[i], sec[i + 1]});

  const auto l = ints(env, lanes), lt = ints(env, laneTicks);
  const auto lv = floats(env, laneValues);
  size_t point = 0;
  const size_t points = std::min(lt.size(), lv.size());
  for (size_t i = 0; i + 3 <= l.size(); i += 3) {
    ScoreSource::Lane lane{l[i], static_cast<Control>(l[i + 1]), {}};
    for (jint k = 0; k < l[i + 2] && point < points; ++k, ++point) lane.points.push_back({lt[point], lv[point]});
    s.lanes.push_back(std::move(lane));
  }

  const auto sound = floats(env, sounds);
  const auto flag = ints(env, flags);
  if (sound.size() != flag.size() * kControls) return JNI_FALSE;
  for (size_t t = 0; t < flag.size(); ++t) {
    ScoreSource::Track track;
    std::copy_n(&sound[t * kControls], kControls, track.fixed.begin());
    track.drums = (flag[t] & 1) != 0;
    track.legato = (flag[t] & 2) != 0;
    s.tracks.push_back(track);
  }
  const auto mast = floats(env, master);
  std::copy_n(mast.begin(), std::min(mast.size(), s.master.size()), s.master.begin());

  auto score = Score::build(s);
  if (score == nullptr) return JNI_FALSE;
  return engine(handle)->loadSong(std::move(score)) ? JNI_TRUE : JNI_FALSE;
}

// A música na amostra `frame`: tique, segundos, BPM, fase, seção, compasso, posição no arquivo, comandos já aplicados.
ENGINE(jboolean, songState)(JNIEnv* env, jobject, jlong handle, jlong frame, jdoubleArray out) {
  Snapshot s;
  if (!engine(handle)->snapshotAt(frame, s)) return JNI_FALSE;
  // Anda da fotografia até a amostra pedida, mas não além da próxima: sem foto nova, o motor está parado.
  const auto past = static_cast<double>(std::clamp<jlong>(frame - s.frame, 0, kSnapshotFrames));
  const jdouble d[] = {s.tick + past * s.ticksPerFrame, s.seconds + past * s.secondsPerFrame, static_cast<jdouble>(s.bpm),
                       static_cast<jdouble>(s.phase), static_cast<jdouble>(s.section), static_cast<jdouble>(s.bar),
                       static_cast<jdouble>(s.fileFrame), static_cast<jdouble>(s.songCommands)};
  env->SetDoubleArrayRegion(out, 0, std::min<jsize>(env->GetArrayLength(out), static_cast<jsize>(std::size(d))), d);
  return JNI_TRUE;
}

ENGINE(jint, outputDelay)(JNIEnv*, jobject) { return Limiter::kLatency; }

// ---- instrumentos ---- `instrument` é o endereço de um Instrument.

ENGINE(jboolean, setInstrument)(JNIEnv*, jobject, jlong handle, jint channel, jlong instrument) {
  return engine(handle)->setInstrument(channel, reinterpret_cast<const Instrument*>(instrument)) ? JNI_TRUE : JNI_FALSE;
}

ENGINE(jboolean, retireInstrument)(JNIEnv*, jobject, jlong handle, jlong instrument) {
  return engine(handle)->retireInstrument(reinterpret_cast<const Instrument*>(instrument), dropInstrument) ? JNI_TRUE : JNI_FALSE;
}

// ---- áudio de arquivo ---- O Kotlin e o motor guardam uma parte cada um: a fila só morre quando os dois largam.

ENGINE(jlong, fileCreate)(JNIEnv*, jobject, jint rate, jfloat seconds) {
  return reinterpret_cast<jlong>(new File(std::make_shared<PcmSource>(rate, seconds)));
}

ENGINE(void, fileDestroy)(JNIEnv*, jobject, jlong handle) { delete &file(handle); }

ENGINE(jboolean, fileAttach)(JNIEnv*, jobject, jlong handle, jlong source) {
  return engine(handle)->attachFile(source == 0 ? nullptr : file(source)) ? JNI_TRUE : JNI_FALSE;
}

ENGINE(jint, fileWrite)(JNIEnv* env, jobject, jlong handle, jfloatArray data, jint offset, jint frames) {
  const jint n = std::min<jint>(framesIn(env, data, offset, frames), file(handle)->room());
  thread_local std::vector<float> copy;
  copy.resize(static_cast<size_t>(n) * 2);
  env->GetFloatArrayRegion(data, offset * 2, n * 2, copy.data());
  return file(handle)->write(copy.data(), n);
}

ENGINE(jint, fileRoom)(JNIEnv*, jobject, jlong handle) { return file(handle)->room(); }
ENGINE(void, fileFlush)(JNIEnv*, jobject, jlong handle, jlong position) { file(handle)->flush(position); }
ENGINE(void, fileFinish)(JNIEnv*, jobject, jlong handle) { file(handle)->finish(); }
ENGINE(void, filePlay)(JNIEnv*, jobject, jlong handle, jboolean on) { file(handle)->setPlaying(on == JNI_TRUE); }
ENGINE(jlong, filePosition)(JNIEnv*, jobject, jlong handle) { return file(handle)->position(); }
ENGINE(jboolean, fileEnded)(JNIEnv*, jobject, jlong handle) { return file(handle)->ended() ? JNI_TRUE : JNI_FALSE; }
ENGINE(jint, fileUnderruns)(JNIEnv*, jobject, jlong handle) { return file(handle)->underruns(); }

// ---- medidor de volume ----

ENGINE(jlong, meterCreate)(JNIEnv*, jobject) { return reinterpret_cast<jlong>(new LoudnessMeter()); }
ENGINE(void, meterDestroy)(JNIEnv*, jobject, jlong handle) { delete meter(handle); }
ENGINE(void, meterReset)(JNIEnv*, jobject, jlong handle) { meter(handle)->reset(); }

ENGINE(void, meterAdd)(JNIEnv* env, jobject, jlong handle, jfloatArray data, jint offset, jint frames) {
  const jint n = framesIn(env, data, offset, frames);
  std::vector<float> both(static_cast<size_t>(n) * 2), l(static_cast<size_t>(n)), r(static_cast<size_t>(n));
  env->GetFloatArrayRegion(data, offset * 2, n * 2, both.data());
  for (size_t i = 0; i < l.size(); ++i) {
    l[i] = both[i * 2];
    r[i] = both[i * 2 + 1];
  }
  meter(handle)->add(l.data(), r.data(), n);
}

// Integrado, curto prazo, momentâneo (LUFS) e pico verdadeiro (dBTP).
ENGINE(void, meterRead)(JNIEnv* env, jobject, jlong handle, jfloatArray out) {
  const auto* m = meter(handle);
  const jfloat d[] = {m->integrated(), m->shortTerm(), m->momentary(), m->truePeakDb()};
  env->SetFloatArrayRegion(out, 0, std::min<jsize>(env->GetArrayLength(out), 4), d);
}
