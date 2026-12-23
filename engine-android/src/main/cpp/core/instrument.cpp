#include "instrument.h"

#include <cmath>
#include <limits>
#include <utility>

namespace ressoa {

namespace {
int midiForce(float velocity) { return std::clamp(static_cast<int>(std::lround(velocity * 127.0f)), 1, 127); }
int outside(int x, int low, int high) { return x < low ? low - x : (x > high ? x - high : 0); }
}  // namespace

std::unique_ptr<Instrument> Instrument::synth(std::unique_ptr<Patch> patch, int shape) {
  std::unique_ptr<Instrument> out(new Instrument(Kind::Synth, shape));
  out->patch_ = std::move(patch);
  return out;
}

std::unique_ptr<Instrument> Instrument::sampled(const SampleSettings& settings, const std::vector<ZoneSpec>& zones, int shape) {
  std::unique_ptr<Instrument> out(new Instrument(Kind::Samples, shape));
  out->settings_ = settings;
  for (const auto& zone : zones) out->addZone(zone);
  return out;
}

std::unique_ptr<Instrument> Instrument::kit(const SampleSettings& settings, int shape) {
  std::unique_ptr<Instrument> out(new Instrument(Kind::Kit, shape));
  out->settings_ = settings;
  return out;
}

int Instrument::addZone(const ZoneSpec& zone) {
  ZoneSpec z = zone;
  if (z.loopStart < 0 || z.loopEnd - z.loopStart < Sinc::kTaps) z.loopStart = z.loopEnd = 0;  // curto demais para ser um loop
  zones_.push_back(std::make_unique<SampleZone>(z));
  return zoneCount() - 1;
}

bool Instrument::setPiece(int drum, KitPiece piece) {
  if (kind_ != Kind::Kit || drum < 0 || drum >= 128) return false;
  for (const auto& layer : piece.layers) {
    if (layer.first < 0 || layer.count < 1 || layer.first + layer.count > zoneCount()) return false;
  }
  if (piece.patch == nullptr && piece.layers.empty()) return false;
  pieces_[static_cast<size_t>(drum)] = std::make_unique<KitPiece>(std::move(piece));
  return true;
}

Instrument::Held Instrument::hold(float pitch, float velocity) const {
  const int note = static_cast<int>(std::lround(pitch)), force = midiForce(velocity);
  const SampleZone* best = nullptr;
  float least = std::numeric_limits<float>::max();
  for (const auto& zone : zones_) {
    if (!zone->loaded()) continue;
    const ZoneSpec& z = zone->spec();
    // A mesma nota com outra força engana melhor o ouvido do que a nota vizinha esticada.
    const float cost = static_cast<float>(outside(note, z.low, z.high)) + static_cast<float>(outside(force, z.velLow, z.velHigh)) / 128.0f;
    if (cost < least) {
      least = cost;
      best = zone.get();
    }
  }
  if (best == nullptr) return {};
  const SampleData* data = best->hold();
  return data != nullptr ? Held{best, data} : Held{};
}

Instrument::Held Instrument::hold(const KitPiece& piece, float velocity, uint32_t strike) const {
  const int force = midiForce(velocity);
  Held best;
  int least = std::numeric_limits<int>::max();
  for (const auto& layer : piece.layers) {
    const int cost = outside(force, layer.velLow, layer.velHigh);
    if (cost >= least) continue;
    for (int k = 0; k < layer.count; ++k) {
      const int at = layer.first + static_cast<int>((strike + static_cast<uint32_t>(k)) % static_cast<uint32_t>(layer.count));
      const SampleZone* zone = zones_[static_cast<size_t>(at)].get();
      const SampleData* data = zone->hold();
      if (data == nullptr) continue;
      if (best.zone != nullptr) best.zone->letGo();
      best = {zone, data};
      least = cost;
      break;
    }
  }
  return best;
}

void dropInstrument(void* instrument) { delete static_cast<Instrument*>(instrument); }

}  // namespace ressoa
