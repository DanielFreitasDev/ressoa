// Ponte entre o Kotlin e o motor. A mesma biblioteca atende o celular e os testes no Linux.
#include <jni.h>

#include <memory>
#include <vector>

#include "../core/engine.h"
#include "../core/voice_parts.h"

using namespace ressoa;

#define ENGINE(ret, name) extern "C" JNIEXPORT ret JNICALL Java_app_ressoa_engine_NativeEngine_##name

static Engine* engine(jlong handle) { return reinterpret_cast<Engine*>(handle); }

ENGINE(void, prepare)(JNIEnv*, jobject) { WaveBank::shared(); }

ENGINE(jlong, create)(JNIEnv*, jobject) { return reinterpret_cast<jlong>(new Engine()); }

ENGINE(void, destroy)(JNIEnv*, jobject, jlong handle) { delete engine(handle); }

ENGINE(jboolean, command)(JNIEnv*, jobject, jlong handle, jint type, jint a, jint b, jint c, jdouble x, jdouble y) {
  Command cmd;
  cmd.type = static_cast<Cmd>(type);
  cmd.a = a;
  cmd.b = b;
  cmd.c = c;
  cmd.x = x;
  cmd.y = y;
  return engine(handle)->post(cmd) ? JNI_TRUE : JNI_FALSE;
}

static std::unique_ptr<WaveTable> tableFrom(JNIEnv* env, jfloatArray cycle) {
  if (cycle == nullptr) return nullptr;
  const jsize n = env->GetArrayLength(cycle);
  std::vector<float> data(static_cast<size_t>(n));
  env->GetFloatArrayRegion(cycle, 0, n, data.data());
  return WaveTable::fromCycle(data.data(), n);
}

ENGINE(jboolean, toneWave)(JNIEnv* env, jobject, jlong handle, jint layer, jfloatArray cycle) {
  auto table = tableFrom(env, cycle);
  Command cmd;
  cmd.type = Cmd::ToneWave;
  cmd.a = layer;
  cmd.ptr = table.get();
  if (!engine(handle)->post(cmd)) return JNI_FALSE;
  (void)table.release();
  return JNI_TRUE;
}

// `params`: kLayers blocos de kLayerParamCount valores. `drawn`: um ciclo desenhado por camada, ou nulo.
ENGINE(jboolean, toneScene)(JNIEnv* env, jobject, jlong handle, jfloatArray params, jobjectArray drawn) {
  auto scene = std::make_unique<ToneScene>();
  if (env->GetArrayLength(params) != ToneScene::kLayers * kLayerParamCount) return JNI_FALSE;
  std::array<std::unique_ptr<WaveTable>, ToneScene::kLayers> tables;
  for (int i = 0; i < ToneScene::kLayers; ++i) {
    const auto at = static_cast<size_t>(i);
    env->GetFloatArrayRegion(params, i * kLayerParamCount, kLayerParamCount, scene->layers[at].data());
    if (drawn == nullptr || i >= env->GetArrayLength(drawn)) continue;
    auto cycle = static_cast<jfloatArray>(env->GetObjectArrayElement(drawn, i));
    tables[at] = tableFrom(env, cycle);
    scene->custom[at] = tables[at].get();
    if (cycle != nullptr) env->DeleteLocalRef(cycle);
  }
  Command cmd;
  cmd.type = Cmd::ToneScene;
  cmd.ptr = scene.get();
  if (!engine(handle)->post(cmd)) return JNI_FALSE;
  (void)scene.release();
  for (auto& t : tables) (void)t.release();
  return JNI_TRUE;
}

ENGINE(jfloatArray, defaultLayer)(JNIEnv* env, jobject) {
  const LayerParams p = defaultLayerParams();
  jfloatArray out = env->NewFloatArray(kLayerParamCount);
  if (out != nullptr) env->SetFloatArrayRegion(out, 0, kLayerParamCount, p.data());
  return out;
}

// Um ciclo da onda ideal, para desenhar o símbolo com a mesma função que gera o som.
ENGINE(void, idealWave)(JNIEnv* env, jobject, jint wave, jfloat width, jfloatArray out) {
  const jsize n = env->GetArrayLength(out);
  std::vector<float> data(static_cast<size_t>(n));
  if (isNoise(static_cast<Wave>(wave))) {
    NoiseSource noise;
    noise.start(static_cast<uint64_t>(wave) * 77 + 5);
    // Os filtros mais lentos precisam de tempo para chegar ao nível deles.
    std::vector<float> before(8192);
    noise.render(static_cast<Wave>(wave), 0.0f, before.data(), static_cast<int>(before.size()));
    noise.render(static_cast<Wave>(wave), 0.0f, data.data(), n);
    // Um pedaço curto de ruído marrom fica longe do zero: o desenho mostra a forma, centrada e na altura toda.
    float mean = 0.0f, peak = 1.0e-6f;
    for (const float v : data) mean += v / static_cast<float>(n);
    for (auto& v : data) peak = std::max(peak, std::abs(v -= mean));
    for (auto& v : data) v /= peak;
  } else {
    for (jsize i = 0; i < n; ++i) {
      data[static_cast<size_t>(i)] = static_cast<float>(
          idealWave(static_cast<Wave>(wave), static_cast<double>(i) / (n - 1) * 0.999999, static_cast<double>(width)));
    }
  }
  env->SetFloatArrayRegion(out, 0, n, data.data());
}

// Calcula áudio fora do tempo real: testes, exportação e ouvir antes de salvar. `out` é intercalado.
ENGINE(void, render)(JNIEnv* env, jobject, jlong handle, jfloatArray out, jint frames) {
  std::vector<float> buffer(static_cast<size_t>(frames) * 2);
  engine(handle)->render(buffer.data(), frames);
  env->SetFloatArrayRegion(out, 0, frames * 2, buffer.data());
}

ENGINE(jlong, frames)(JNIEnv*, jobject, jlong handle) { return engine(handle)->frames(); }
ENGINE(jdouble, toneHz)(JNIEnv*, jobject, jlong handle) { return engine(handle)->toneHz(); }
ENGINE(jfloat, limiterGain)(JNIEnv*, jobject, jlong handle) { return engine(handle)->limiterGain(); }
ENGINE(jboolean, idle)(JNIEnv*, jobject, jlong handle) { return engine(handle)->idle() ? JNI_TRUE : JNI_FALSE; }

ENGINE(void, history)(JNIEnv* env, jobject, jlong handle, jlong end, jfloatArray left, jfloatArray right, jint count) {
  thread_local std::vector<float> l, r;
  l.resize(static_cast<size_t>(count));
  r.resize(static_cast<size_t>(count));
  engine(handle)->history().read(end, l.data(), r.data(), count);
  if (left != nullptr) env->SetFloatArrayRegion(left, 0, count, l.data());
  if (right != nullptr) env->SetFloatArrayRegion(right, 0, count, r.data());
}

// O que soa no instante `frame`: sete valores por item (id, canal, forma, Hz, nível, lado, idade).
ENGINE(jint, snapshot)(JNIEnv* env, jobject, jlong handle, jlong frame, jfloatArray out) {
  Snapshot s;
  if (!engine(handle)->snapshotAt(frame, s)) return 0;
  // Fotografia velha demais: o motor está parado ou no modo econômico.
  if (frame - s.frame > 24000) return 0;
  const int n = std::min<int>(s.count, env->GetArrayLength(out) / 7);
  jfloat d[Snapshot::kMax * 7];
  for (int i = 0; i < n; ++i) {
    const auto& it = s.items[static_cast<size_t>(i)];
    d[i * 7] = static_cast<float>(it.id);
    d[i * 7 + 1] = static_cast<float>(it.channel);
    d[i * 7 + 2] = static_cast<float>(it.shape);
    d[i * 7 + 3] = it.hz;
    d[i * 7 + 4] = it.level;
    d[i * 7 + 5] = it.pan;
    d[i * 7 + 6] = it.age;
  }
  env->SetFloatArrayRegion(out, 0, n * 7, d);
  return n;
}

// Copia os avisos novos: `frames` recebe a amostra de cada um; `data`, seis valores (tipo, canal, id, a, b, c).
ENGINE(jint, events)(JNIEnv* env, jobject, jlong handle, jlongArray cursor, jlongArray frames, jfloatArray data) {
  constexpr int kMax = 256;
  Event ev[kMax];
  jlong at = 0;
  env->GetLongArrayRegion(cursor, 0, 1, &at);
  auto c = static_cast<uint64_t>(at);
  const int room = std::min<int>(kMax, std::min(env->GetArrayLength(frames), env->GetArrayLength(data) / 6));
  const int n = engine(handle)->events().read(c, ev, room);
  at = static_cast<jlong>(c);
  env->SetLongArrayRegion(cursor, 0, 1, &at);
  jlong f[kMax];
  jfloat d[kMax * 6];
  for (int i = 0; i < n; ++i) {
    f[i] = ev[i].frame;
    d[i * 6] = static_cast<float>(ev[i].type);
    d[i * 6 + 1] = static_cast<float>(ev[i].channel);
    d[i * 6 + 2] = static_cast<float>(ev[i].id);
    d[i * 6 + 3] = ev[i].a;
    d[i * 6 + 4] = ev[i].b;
    d[i * 6 + 5] = ev[i].c;
  }
  env->SetLongArrayRegion(frames, 0, n, f);
  env->SetFloatArrayRegion(data, 0, n * 6, d);
  return n;
}
