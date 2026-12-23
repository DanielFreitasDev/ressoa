#include "samples.h"

#include <algorithm>
#include <cmath>
#include <cstring>

#define DR_FLAC_IMPLEMENTATION
#define DR_FLAC_NO_STDIO
#define DR_FLAC_NO_OGG
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wconversion"
#pragma clang diagnostic ignored "-Wunused-function"
#include "../third_party/dr_flac.h"
#pragma clang diagnostic pop

namespace ressoa {

namespace {
constexpr int kMaxFrames = 48000 * 120;  // um arquivo estragado não pode pedir a memória toda
}

SampleData::SampleData(int frames, int channels, double rate)
    // Um byte a mais no fim: a leitura pega 4 bytes de cada vez e descarta um.
    : frames_(frames),
      channels_(channels),
      rate_(rate),
      data_(new uint8_t[static_cast<size_t>(frames) * static_cast<size_t>(channels) * 3 + 1]()) {}

void SampleData::pack(const int32_t* interleaved, int from, int count) {
  uint8_t* out = data_.get() + static_cast<size_t>(from) * static_cast<size_t>(channels_) * 3;
  for (int i = 0; i < count * channels_; ++i) {
    const auto v = static_cast<uint32_t>(interleaved[i]);
    out[i * 3] = static_cast<uint8_t>(v >> 8);
    out[i * 3 + 1] = static_cast<uint8_t>(v >> 16);
    out[i * 3 + 2] = static_cast<uint8_t>(v >> 24);
  }
}

std::unique_ptr<SampleData> SampleData::fromFlac(const void* bytes, size_t size) {
  drflac* flac = drflac_open_memory(bytes, size, nullptr);
  if (flac == nullptr) return nullptr;
  std::unique_ptr<SampleData> out;
  const auto frames = static_cast<int64_t>(flac->totalPCMFrameCount);
  if (frames > 0 && frames <= kMaxFrames && flac->channels >= 1 && flac->channels <= 2 && flac->sampleRate >= 8000) {
    out.reset(new SampleData(static_cast<int>(frames), flac->channels, flac->sampleRate));
    std::vector<int32_t> piece(4096 * static_cast<size_t>(flac->channels));
    int done = 0;
    while (done < out->frames_) {
      const auto got = static_cast<int>(drflac_read_pcm_frames_s32(flac, 4096, piece.data()));
      if (got <= 0) break;
      const int use = std::min(got, out->frames_ - done);
      out->pack(piece.data(), done, use);
      done += use;
    }
    if (done < out->frames_) out.reset();  // arquivo cortado
  }
  drflac_close(flac);
  return out;
}

std::unique_ptr<SampleData> SampleData::fromFloat(const float* interleaved, int frames, int channels) {
  std::unique_ptr<SampleData> out(new SampleData(frames, channels, 48000.0));
  std::vector<int32_t> whole(static_cast<size_t>(frames) * static_cast<size_t>(channels));
  for (size_t i = 0; i < whole.size(); ++i) {
    const double v = std::round(static_cast<double>(std::clamp(interleaved[i], -1.0f, 1.0f)) * 8388607.0);
    whole[i] = static_cast<int32_t>(static_cast<uint32_t>(static_cast<int32_t>(v)) << 8);
  }
  out->pack(whole.data(), 0, frames);
  return out;
}

void SampleData::unpack(int from, int count, float* l, float* r) const {
  constexpr float scale = 1.0f / 2147483648.0f;
  const uint8_t* p = data_.get() + static_cast<size_t>(from) * static_cast<size_t>(channels_) * 3;
  auto read = [](const uint8_t* at) {
    uint32_t v;
    std::memcpy(&v, at, sizeof v);
    return static_cast<float>(static_cast<int32_t>(v << 8)) * scale;
  };
  if (channels_ == 1) {
    for (int i = 0; i < count; ++i) l[i] = read(p + i * 3);
  } else {
    for (int i = 0; i < count; ++i) {
      l[i] = read(p + i * 6);
      r[i] = read(p + i * 6 + 3);
    }
  }
}

// `hold` anuncia antes de olhar, e `take` esconde antes de contar. Nessa ordem (seq_cst), se a contagem chegou a zero
// depois que a gravação foi escondida, ninguém a tem nem vai conseguir pegar.
const SampleData* SampleZone::hold() const {
  holders_.fetch_add(1);
  const SampleData* data = data_.load();
  if (data == nullptr) holders_.fetch_sub(1);
  return data;
}

SampleZone::~SampleZone() { delete data_.load(); }

bool SampleZone::put(std::unique_ptr<SampleData> data) {
  if (data != nullptr && data->frames() < spec_.loopEnd) return false;
  const SampleData* old = data_.exchange(data.release());
  if (old != nullptr) leaving_.emplace_back(old);
  sweep();
  return true;
}

void SampleZone::take() { put(nullptr); }

size_t SampleZone::sweep() {
  if (!leaving_.empty() && holders_.load() == 0) leaving_.clear();
  size_t total = 0;
  for (const auto& d : leaving_) total += d->bytes();
  const SampleData* here = data_.load();
  return total + (here != nullptr ? here->bytes() : 0);
}

}  // namespace ressoa
