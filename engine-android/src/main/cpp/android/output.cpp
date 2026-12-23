#include "output.h"

#include <android/log.h>
#include <jni.h>

#include <ctime>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "Ressoa", __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, "Ressoa", __VA_ARGS__)

namespace ressoa {

static int64_t nowNanos() {
  timespec t{};
  clock_gettime(CLOCK_MONOTONIC, &t);
  return static_cast<int64_t>(t.tv_sec) * 1000000000LL + t.tv_nsec;
}

bool Output::open(bool live) {
  oboe::AudioStreamBuilder b;
  b.setDirection(oboe::Direction::Output)
      ->setFormat(oboe::AudioFormat::Float)
      ->setChannelCount(oboe::ChannelCount::Stereo)
      ->setSampleRate(static_cast<int32_t>(kSampleRate))
      ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::High)
      ->setUsage(oboe::Usage::Media)
      ->setContentType(oboe::ContentType::Music)
      ->setPerformanceMode(live ? oboe::PerformanceMode::LowLatency : oboe::PerformanceMode::None)
      ->setSharingMode(live ? oboe::SharingMode::Exclusive : oboe::SharingMode::Shared)
      ->setDataCallback(this)
      ->setErrorCallback(this);
  const auto result = b.openStream(stream_);
  if (result != oboe::Result::OK) {
    LOGW("não abriu a saída: %s", oboe::convertToText(result));
    return false;
  }
  rate_ = stream_->getSampleRate();
  burst_ = stream_->getFramesPerBurst();
  low_ = stream_->getPerformanceMode() == oboe::PerformanceMode::LowLatency;
  tuner_.reset();
  if (live) {
    stream_->setBufferSizeInFrames(burst_ * 2);
    tuner_ = std::make_unique<oboe::LatencyTuner>(*stream_);  // aumenta o buffer sozinho se o aparelho engasgar
    stream_->setPerformanceHintEnabled(true);
  } else {
    stream_->setBufferSizeInFrames(std::max(burst_ * 2, static_cast<int>(kSampleRate * 0.08)));
  }
  streamStart_ = engine_->frames();
  untilMark_ = 0;
  spent_.fill(0);
  markSeq_ = 0;
  LOGI("saída aberta: %d Hz, bloco %d, buffer %d de %d, %s, API %s", rate_.load(), burst_.load(), stream_->getBufferSizeInFrames(),
       stream_->getBufferCapacityInFrames(), oboe::convertToText(stream_->getPerformanceMode()),
       oboe::convertToText(stream_->getAudioApi()));
  return true;
}

// Conta no registro do Android como foi a saída que fechou: é o que prova, na versão final, que o cálculo coube no tempo.
void Output::report(int xruns) {
  int64_t total = 0, sum = 0;
  for (const int64_t n : spent_) total += n;
  if (total == 0) return;
  size_t slice = 0;
  while (slice + 1 < spent_.size() && (sum += spent_[slice]) * 100 < total * 99) ++slice;
  LOGI("saída fechada: %lld blocos, %d falhas, 99%% deles prontos em até %zu%% do tempo", static_cast<long long>(total), xruns,
       (slice + 1) * 5);
}

bool Output::start(bool live) {
  std::lock_guard<std::mutex> guard(lock_);
  if (stream_ != nullptr && live_ == live && running_) return true;
  if (stream_ != nullptr) close();
  live_ = live;
  if (!open(live)) {
    running_ = false;
    return false;
  }
  running_ = stream_->requestStart() == oboe::Result::OK;
  return running_;
}

void Output::stop() {
  std::lock_guard<std::mutex> guard(lock_);
  running_ = false;
  if (stream_ != nullptr) close();
}

void Output::close() {
  stream_->stop();
  const auto xruns = stream_->getXRunCount();
  stream_->close();
  tuner_.reset();
  stream_.reset();
  report(xruns ? xruns.value() : 0);
}

oboe::DataCallbackResult Output::onAudioReady(oboe::AudioStream* stream, void* data, int32_t frames) {
  const int64_t began = nowNanos();
  engine_->render(static_cast<float*>(data), frames);
  const int64_t room = static_cast<int64_t>(frames) * 1000000000LL / static_cast<int64_t>(kSampleRate);
  ++spent_[static_cast<size_t>(std::min<int64_t>((nowNanos() - began) * 20 / std::max<int64_t>(room, 1), 20))];
  if (tuner_ != nullptr) tuner_->tune();
  untilMark_ -= frames;
  if (untilMark_ <= 0) {
    untilMark_ = 2400;  // 20 vezes por segundo basta: entre uma medida e outra o relógio anda sozinho
    int64_t position = 0, nanos = 0;
    if (stream->getTimestamp(CLOCK_MONOTONIC, &position, &nanos) == oboe::Result::OK && position > 0) {
      const uint32_t s = markSeq_.load(std::memory_order_relaxed);
      markSeq_.store(s + 1, std::memory_order_relaxed);
      std::atomic_thread_fence(std::memory_order_release);
      markFrame_.store(streamStart_ + position, std::memory_order_relaxed);
      markNanos_.store(nanos, std::memory_order_relaxed);
      markSeq_.store(s + 2, std::memory_order_release);
    }
  }
  return oboe::DataCallbackResult::Continue;
}

void Output::onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) {
  // A caixinha saiu ou entrou, ou o fone foi puxado: abre de novo na saída atual e continua de onde estava.
  LOGW("saída interrompida: %s", oboe::convertToText(error));
  std::lock_guard<std::mutex> guard(lock_);
  // O aviso de uma saída que o app já trocou não pode abrir mais uma por cima da atual.
  if (!running_ || stream != stream_.get()) return;
  stream_.reset();
  running_ = open(live_) && stream_->requestStart() == oboe::Result::OK;
}

int64_t Output::audibleFrame(int64_t nanos) const {
  for (int attempt = 0; attempt < 4; ++attempt) {
    const uint32_t before = markSeq_.load(std::memory_order_acquire);
    const int64_t frame = markFrame_.load(std::memory_order_relaxed);
    const int64_t at = markNanos_.load(std::memory_order_relaxed);
    std::atomic_thread_fence(std::memory_order_acquire);
    if ((before & 1u) != 0 || markSeq_.load(std::memory_order_relaxed) != before) continue;
    if (before == 0) break;
    const int64_t f = frame + (nanos - at) * static_cast<int64_t>(kSampleRate) / 1000000000LL;
    return std::min(f, engine_->frames());
  }
  // Sem medida ainda: supõe que tudo o que está no buffer falta tocar.
  return engine_->frames() - 2 * std::max(burst_.load(), 192);
}

double Output::latencyMillis() const {
  if (markSeq_.load() == 0) return 0.0;
  return static_cast<double>(engine_->frames() - audibleFrame(nowNanos())) * 1000.0 / kSampleRate;
}

int Output::xruns() const {
  std::lock_guard<std::mutex> guard(lock_);
  if (stream_ == nullptr) return 0;
  const auto r = stream_->getXRunCount();
  return r ? r.value() : 0;
}

}  // namespace ressoa

#define OUTPUT(ret, name) extern "C" JNIEXPORT ret JNICALL Java_app_ressoa_engine_android_NativeOutput_##name
using ressoa::Output;
static Output* output(jlong h) { return reinterpret_cast<Output*>(h); }

OUTPUT(jlong, create)(JNIEnv*, jobject, jlong engine) {
  return reinterpret_cast<jlong>(new Output(reinterpret_cast<ressoa::Engine*>(engine)));
}
OUTPUT(void, destroy)(JNIEnv*, jobject, jlong h) { delete output(h); }
OUTPUT(jboolean, start)(JNIEnv*, jobject, jlong h, jboolean live) { return output(h)->start(live == JNI_TRUE) ? JNI_TRUE : JNI_FALSE; }
OUTPUT(void, stop)(JNIEnv*, jobject, jlong h) { output(h)->stop(); }
OUTPUT(jboolean, running)(JNIEnv*, jobject, jlong h) { return output(h)->running() ? JNI_TRUE : JNI_FALSE; }
OUTPUT(jlong, audibleFrame)(JNIEnv*, jobject, jlong h, jlong nanos) { return output(h)->audibleFrame(nanos); }
OUTPUT(jdouble, latencyMillis)(JNIEnv*, jobject, jlong h) { return output(h)->latencyMillis(); }
OUTPUT(jint, xruns)(JNIEnv*, jobject, jlong h) { return output(h)->xruns(); }
