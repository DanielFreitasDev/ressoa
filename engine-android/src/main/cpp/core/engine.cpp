#include "engine.h"

namespace ressoa {

namespace {
void dropTable(void* p) { delete static_cast<WaveTable*>(p); }
void dropScene(void* p) { delete static_cast<ToneScene*>(p); }
}  // namespace

Engine::Engine() {
  WaveBank::shared();  // monta as tabelas agora, e não na primeira nota
  kidsA_.set(7600.0f, 0.5412f);  // Butterworth de 4ª ordem
  kidsB_.set(7600.0f, 1.3066f);
}

Engine::~Engine() {
  Command c;
  while (commands_.pop(c)) apply(c);
  for (int i = 0; i < retiredCount_; ++i) retired_[static_cast<size_t>(i)].drop(retired_[static_cast<size_t>(i)].ptr);
  for (const auto* t : drawn_) delete t;
  collect();
}

bool Engine::post(const Command& c) {
  collect();
  std::lock_guard<std::mutex> lock(producer_);
  return commands_.push(c);
}

void Engine::collect() {
  std::lock_guard<std::mutex> lock(collector_);
  Garbage g;
  while (garbage_.pop(g)) g.drop(g.ptr);
}

void Engine::retire(void* ptr, Deleter drop) {
  if (ptr == nullptr) return;
  // Uma troca de onda ainda mistura a antiga por alguns milissegundos: ela só vai embora meio segundo depois.
  const Garbage g{ptr, drop, now_ + 24000};
  if (retiredCount_ < static_cast<int>(retired_.size())) retired_[static_cast<size_t>(retiredCount_++)] = g;
  else garbage_.push(g);
}

void Engine::sweep() {
  for (int i = 0; i < retiredCount_;) {
    auto& g = retired_[static_cast<size_t>(i)];
    if (g.after <= now_ && garbage_.push(g)) g = retired_[static_cast<size_t>(--retiredCount_)];
    else ++i;
  }
}

void Engine::apply(const Command& c) {
  switch (c.type) {
    case Cmd::ToneParam: tone_.setParam(c.a, c.b, static_cast<float>(c.x)); break;
    case Cmd::ToneWave: {
      auto* table = static_cast<WaveTable*>(c.ptr);
      if (c.a < 0 || c.a >= ToneScene::kLayers) {
        retire(table, dropTable);
        break;
      }
      auto& slot = drawn_[static_cast<size_t>(c.a)];
      tone_.setCustom(c.a, table);
      retire(const_cast<WaveTable*>(slot), dropTable);
      slot = table;
      break;
    }
    case Cmd::ToneScene: {
      auto* scene = static_cast<ToneScene*>(c.ptr);
      tone_.loadScene(*scene);
      for (size_t i = 0; i < drawn_.size(); ++i) {
        if (drawn_[i] != scene->custom[i]) retire(const_cast<WaveTable*>(drawn_[i]), dropTable);
        drawn_[i] = scene->custom[i];
      }
      retire(scene, dropScene);
      break;
    }
    case Cmd::TonePlay:
      if ((c.a != 0) != tone_.playing()) {
        events_.push({now_ + Limiter::kLatency, static_cast<int32_t>(c.a != 0 ? EventType::ToneOn : EventType::ToneOff), 0, 0,
                      static_cast<float>(tone_.mainHz()), 0.0f, 0.0f});
      }
      tone_.play(c.a != 0);
      break;
    case Cmd::ToneLevel: tone_.setLevel(static_cast<float>(c.x)); break;
    case Cmd::Guard: tone_.setGuard({static_cast<float>(c.x), static_cast<float>(c.y), c.a != 0}); break;
    case Cmd::ToneRamp: tone_.setRampSeconds(static_cast<float>(c.x)); break;
    case Cmd::Kids:
      kids_ = c.a != 0;
      if (c.x > 0.0) kidsCap_ = static_cast<float>(c.x);
      break;
    case Cmd::Eco: eco_ = c.a != 0; break;
  }
}

void Engine::photograph() {
  shot_.frame = now_ + Limiter::kLatency;
  int count = 0;
  if (!tone_.silent()) {
    const float power = tone_.power();
    for (int i = 0; i < ToneScene::kLayers && count < Snapshot::kMax; ++i) {
      const auto& l = tone_.layer(i);
      const float level = l.amplitude() * power;
      if (!l.audible() || level < 1.0e-4f) continue;
      shot_.items[static_cast<size_t>(count++)] = {i, -1, static_cast<int16_t>(l.wave()), static_cast<float>(l.playedHz()), level, l.side(), 0.0f};
    }
  }
  shot_.count = count;
  snapshots_.push(shot_);
}

bool Engine::snapshotAt(int64_t frame, Snapshot& out) const {
  const uint64_t head = snapshots_.head();
  if (head == 0) return false;
  const uint64_t oldest = head > 1000 ? head - 1000 : 0;
  // As fotografias têm intervalo fixo, então dá para ir quase direto à certa.
  uint64_t at = head - 1;
  if (!snapshots_.peek(at, out)) return false;
  if (out.frame > frame) {
    const auto back = static_cast<uint64_t>((out.frame - frame + kSnapshotFrames - 1) / kSnapshotFrames);
    at = at > oldest + back ? at - back : oldest;
    if (!snapshots_.peek(at, out)) return false;
  }
  return true;
}

void Engine::block(int n) {
  dry_.clear();
  reverbSend_.clear();
  delaySend_.clear();
  chorusSend_.clear();
  const MixBus bus{dry_.bus(), reverbSend_.bus(), delaySend_.bus(), chorusSend_.bus()};
  auto& left = dry_.l;
  auto& right = dry_.r;
  tone_.render(bus, n);

  const float kidsTo = kids_ ? 1.0f : 0.0f;
  if (kids_ || kidsMix_ > 0.0f) {
    const float step = 1.0f / (0.05f * kSampleRateF);
    for (int i = 0; i < n; ++i) {
      kidsMix_ = kidsMix_ < kidsTo ? std::min(kidsTo, kidsMix_ + step) : std::max(kidsTo, kidsMix_ - step);
      const auto at = static_cast<size_t>(i);
      const float l = kidsFilter_[1].tick(kidsB_, FilterType::LowPass, kidsFilter_[0].tick(kidsA_, FilterType::LowPass, left[at])) * kidsCap_;
      const float r = kidsFilter_[3].tick(kidsB_, FilterType::LowPass, kidsFilter_[2].tick(kidsA_, FilterType::LowPass, right[at])) * kidsCap_;
      left[at] += (l - left[at]) * kidsMix_;
      right[at] += (r - right[at]) * kidsMix_;
    }
  }

  const float g = limiter_.process(left.data(), right.data(), n);
  limiterGain_.store(g, std::memory_order_relaxed);
  if (eco_) history_.skip(n);
  else history_.write(left.data(), right.data(), n);
}

void Engine::render(float* out, int frames) noexcept RESSOA_RT {
  const FlushDenormals guard;
  Command c;
  while (commands_.pop(c)) apply(c);
  if (retiredCount_ > 0) sweep();

  int done = 0;
  while (done < frames) {
    const int n = std::min(kMaxBlock, frames - done);
    block(n);
    untilSnapshot_ -= n;
    if (untilSnapshot_ <= 0) {
      untilSnapshot_ += kSnapshotFrames;
      if (!eco_) photograph();
    }
    for (int i = 0; i < n; ++i) {
      out[(done + i) * 2] = dry_.l[static_cast<size_t>(i)];
      out[(done + i) * 2 + 1] = dry_.r[static_cast<size_t>(i)];
    }
    done += n;
    now_ += n;
  }
  quiet_ = tone_.silent() ? std::min(quiet_ + frames, 1 << 24) : 0;
  idle_.store(quiet_ > 48000, std::memory_order_relaxed);
  toneHz_.store(tone_.silent() ? 0.0 : tone_.mainHz(), std::memory_order_relaxed);
  frames_.store(now_, std::memory_order_release);
}

}  // namespace ressoa
