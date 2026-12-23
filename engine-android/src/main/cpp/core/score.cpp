#include "score.h"

#include <climits>

namespace ressoa {

namespace {

float finite(float v, float fallback) { return std::isfinite(v) ? v : fallback; }

template <class T>
std::vector<T> sortedByTick(std::vector<T> v) {
  std::stable_sort(v.begin(), v.end(), [](const T& a, const T& b) { return a.tick < b.tick; });
  return v;
}

int32_t pulseOf(const ScoreSource::Meter& m) {
  if (m.unit == 8 && m.beats >= 6 && m.beats % 3 == 0) return kTicksPerBeat * 3 / 2;
  return m.unit <= 2 ? kTicksPerBeat : kTicksPerBeat * 4 / m.unit;
}

template <class T>
int lastUpTo(const std::vector<T>& v, double tick) {
  const auto it = std::upper_bound(v.begin(), v.end(), tick, [](double t, const T& x) { return t < static_cast<double>(x.tick); });
  return static_cast<int>(it - v.begin()) - 1;
}

}  // namespace

float toInternal(Control control, float value) {
  switch (control) {
    case Control::GainDb: return std::clamp(finite(value, 0.0f), -100.0f, 24.0f);
    case Control::LowPassHz: return value > 0.0f ? std::clamp(std::log2(value), 4.3f, kLowPassOff) : kLowPassOff;
    case Control::HighPassHz: return value > 0.0f ? std::clamp(std::log2(value), kHighPassOff, 14.3f) : kHighPassOff;
    case Control::Pan: return std::clamp(finite(value, 0.0f), -1.0f, 1.0f);
    case Control::Bend: return std::clamp(finite(value, 0.0f), -48.0f, 48.0f);
    case Control::Mono: return value >= 1.5f ? 2.0f : (value >= 0.5f ? 1.0f : 0.0f);
    default: return std::clamp(finite(value, 0.0f), 0.0f, 1.0f);
  }
}

std::unique_ptr<const Score> Score::build(const ScoreSource& source) {
  if (source.length <= 0 || source.tracks.empty() || source.tracks.size() > static_cast<size_t>(kTracks)) return nullptr;
  auto out = std::make_unique<Score>();
  Score& s = *out;
  s.length = source.length;
  s.master = source.master;
  const auto trackCount = static_cast<int32_t>(source.tracks.size());
  for (const auto& t : source.tracks) {
    Track track{{}, t.drums, t.legato, 0};
    for (int c = 0; c < kControls; ++c) {
      track.fixed[static_cast<size_t>(c)] = toInternal(static_cast<Control>(c), t.fixed[static_cast<size_t>(c)]);
    }
    s.tracks.push_back(track);
  }

  for (const auto& n : source.notes) {
    if (n.track < 0 || n.track >= trackCount || n.tick < 0 || n.tick >= s.length || !(n.velocity > 0.0f)) continue;
    const int32_t end = n.length < s.length - n.tick ? n.tick + std::max(n.length, 1) : s.length;
    s.notes.push_back(
        {n.tick, end, static_cast<int16_t>(n.track), static_cast<int16_t>(std::clamp(n.pitch, 0, 127)), std::min(n.velocity, 1.0f)});
    s.longest = std::max(s.longest, end - n.tick);
  }
  std::sort(s.notes.begin(), s.notes.end(), [](const Note& a, const Note& b) {
    if (a.tick != b.tick) return a.tick < b.tick;
    return a.track != b.track ? a.track < b.track : a.pitch < b.pitch;
  });

  for (const auto& t : sortedByTick(source.tempos)) {
    const double bpm = std::clamp(std::isfinite(t.bpm) ? t.bpm : 120.0, 10.0, 999.0);
    const double perTick = 60.0 * kSampleRate / (bpm * kTicksPerBeat);
    if (s.spans.empty()) s.spans.push_back({0.0, 0.0, perTick, bpm});
    else {
      const Span last = s.spans.back();
      const Span next{static_cast<double>(t.tick), last.at + (t.tick - last.tick) * last.perTick, perTick, bpm};
      if (next.tick <= last.tick) s.spans.back() = {last.tick, last.at, perTick, bpm};
      else s.spans.push_back(next);
    }
  }
  if (s.spans.empty()) s.spans.push_back({0.0, 0.0, 60.0 * kSampleRate / (120.0 * kTicksPerBeat), 120.0});

  std::vector<ScoreSource::Meter> meters;
  for (const auto& m : sortedByTick(source.meters)) {
    if (m.beats > 0 && m.unit > 0 && m.unit <= 64 && kTicksPerBeat * 4 * m.beats / m.unit > 0) meters.push_back(m);
  }
  if (meters.empty()) meters.push_back({0, 4, 4});
  meters.front().tick = 0;
  for (size_t i = 0; i < meters.size(); ++i) {
    const auto& m = meters[i];
    const int32_t end = std::min(i + 1 < meters.size() ? meters[i + 1].tick : s.length, s.length);
    const int32_t step = kTicksPerBeat * 4 * m.beats / m.unit;
    for (int32_t at = m.tick; at < end; at += step) s.bars.push_back({at, pulseOf(m), m.beats, m.unit});
  }

  for (const auto& x : sortedByTick(source.sections)) {
    if (x.tick >= 0 && x.tick < s.length) s.sections.push_back({x.tick, x.kind});
  }

  for (const auto& l : source.lanes) {
    const int target = static_cast<int>(l.target);
    if (l.track < 0 || l.track >= trackCount || target < 0 || target > static_cast<int>(Control::Modulation) || l.points.empty()) continue;
    auto& track = s.tracks[static_cast<size_t>(l.track)];
    if ((track.automated & (1u << target)) != 0) continue;
    track.automated |= 1u << target;
    Lane lane{l.track, l.target, sortedByTick(l.points)};
    for (auto& p : lane.points) p.value = toInternal(l.target, p.value);
    s.lanes.push_back(std::move(lane));
  }
  return out;
}

const Score::Span& Score::spanAt(double tick) const { return spans[static_cast<size_t>(std::max(0, lastUpTo(spans, tick)))]; }

double Score::samplesAt(double tick) const {
  const Span& s = spanAt(tick);
  return s.at + (tick - s.tick) * s.perTick;
}

double Score::tickAt(double samples) const {
  const auto it = std::upper_bound(spans.begin(), spans.end(), samples, [](double v, const Span& x) { return v < x.at; });
  const Span& s = it == spans.begin() ? spans.front() : *(it - 1);
  return s.tick + (samples - s.at) / s.perTick;
}

int Score::barAt(double tick) const { return std::max(0, lastUpTo(bars, tick)); }
int Score::sectionAt(double tick) const { return lastUpTo(sections, tick); }

int32_t Score::barEnd(int bar) const {
  const auto next = static_cast<size_t>(bar) + 1;
  return next < bars.size() ? bars[next].tick : length;
}

int32_t Score::dropFrom(int32_t tick) const {
  int32_t first = -1;
  for (const auto& s : sections) {
    if (s.kind != kDrop) continue;
    if (s.tick >= tick) return s.tick;
    if (first < 0) first = s.tick;
  }
  return first;
}

}  // namespace ressoa
