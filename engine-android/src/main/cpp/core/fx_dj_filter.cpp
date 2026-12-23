#include "fx_dj_filter.h"

#include "fx_common.h"

namespace ressoa {

namespace {
constexpr float kFlatK = 1.0f / 0.5412f;  // primeira seção do Butterworth de 4ª ordem
constexpr float kDead = 0.004f;           // o centro do botão é fácil de achar com o dedo
constexpr float kFadeWidth = 0.06f;       // perto do centro o filtro entra por mistura

inline SvfCoefs coefs(float g, float k) {
  SvfCoefs c;
  c.k = k;
  c.a1 = 1.0f / (1.0f + g * (g + k));
  c.a2 = g * c.a1;
  c.a3 = g * c.a2;
  return c;
}
}  // namespace

DjFilter::DjFilter() : position_(0.04f, 0.0) {}

void DjFilter::setPosition(float position) noexcept RESSOA_RT {
  if (!std::isfinite(position)) return;
  position = within(position, -1.0f, 1.0f);
  position_.set(std::abs(position) < kDead ? 0.0 : static_cast<double>(position));
}

void DjFilter::aim(float position) {
  // Ao cruzar o centro o filtro está mudo: é a hora de trocar de grave para agudo e recomeçar limpo.
  if (now_ * position <= 0.0f) state_ = {};
  now_ = position;
  const float t = std::abs(position);
  // O ouvido mede altura em oitavas, então o corte anda em oitavas.
  const float hz = position < 0.0f ? 20000.0f * std::pow(70.0f / 20000.0f, t) : 20.0f * std::pow(9000.0f / 20.0f, t);
  // A ressonância canta no meio do curso e some nas pontas, onde só faria o bumbo estourar ou o chiado doer.
  const float sing = std::min(1.0f, 4.8f * t * (1.0f - t));
  const float g = std::tan(static_cast<float>(kPi) * hz / kSampleRateF);
  flat_ = coefs(g, kFlatK);
  peak_ = coefs(g, 1.0f / (1.3066f + 2.1f * sing));
  mix_ = smoothstep(t / kFadeWidth);
}

void DjFilter::process(Bus bus, int n) noexcept RESSOA_RT {
  if (now_ == 0.0f && position_.settled() && position_.value() == 0.0) return;
  for (int i = 0; i < n; ++i) {
    // Com o botão girando, o corte é refeito a cada amostra: um giro rápido percorre oito oitavas em 40 ms.
    if (!position_.settled()) aim(static_cast<float>(position_.next()));
    const auto run = [&](std::array<Svf, 2>& s, float& sample) {
      const float x = clean(sample);
      float low, band, high;
      s[0].tick(flat_, x, low, band, high);
      s[1].tick(peak_, now_ > 0.0f ? high : low, low, band, high);
      sample = x + ((now_ > 0.0f ? high : low) - x) * mix_;
    };
    run(state_[0], bus.l[i]);
    run(state_[1], bus.r[i]);
  }
}

void DjFilter::clear() noexcept RESSOA_RT {
  position_.jump(position_.target());
  aim(static_cast<float>(position_.value()));
  state_ = {};
}

}  // namespace ressoa
