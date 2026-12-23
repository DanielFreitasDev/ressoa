// Gerador de notas para os testes: sons simples e previsíveis no lugar das vozes, e um registro do que foi pedido a ele.
#pragma once

#include <array>
#include <cstdint>
#include <vector>

#include "../core/events.h"
#include "../core/notes.h"

namespace ressoa {

class Gerador : public NoteRenderer {
 public:
  enum class Som { Seno, Estalo, Ruido };
  enum class Pedido { Comeca, Solta, Cala };
  struct Registro {
    int64_t quadro;
    Pedido pedido;
    int canal, id;
    float altura, forca, segundos;
  };

  std::array<Som, kChannels> som{};
  std::array<float, kChannels> curva{}, modulacao{};
  std::vector<Registro> registro;
  double tempoPorSegundo = 0.0, tempo = 0.0;

  Gerador() { registro.reserve(1 << 17); }

  void setInstrument(int c, const Instrument* i) override { instrumento_[at(c)] = i; }
  void start(const NoteStart& n) override {
    anota(Pedido::Comeca, n.channel, n.id, n.pitch, n.velocity, n.seconds);
    Voz* livre = nullptr;
    for (auto& v : vozes_) {
      if (legato_[at(n.channel)] && v.canal == n.channel && v.presa) {
        v.id = n.id;
        v.altura = n.pitch;
        return;
      }
      if (v.canal < 0 && livre == nullptr) livre = &v;
    }
    if (livre == nullptr) return;
    *livre = Voz{};
    livre->id = n.id;
    livre->canal = n.channel;
    livre->altura = n.pitch;
    livre->agora = static_cast<double>(n.pitch);
    livre->forca = n.velocity;
    livre->presa = true;
    livre->instrumento = instrumento_[at(n.channel)];
  }
  void release(int c, int32_t id) override {
    anota(Pedido::Solta, c, id, 0, 0, 0);
    for (auto& v : vozes_) {
      if (v.canal == c && v.id == id) v.presa = false;
    }
  }
  void releaseAll(int c) override {
    for (auto& v : vozes_) {
      if (v.canal == c) v.presa = false;
    }
  }
  void silence(int c) override {
    anota(Pedido::Cala, c, 0, 0, 0, 0);
    for (auto& v : vozes_) {
      if (v.canal < 0 || (c >= 0 && v.canal != c)) continue;
      v.presa = false;
      v.calada = true;
    }
  }
  void slide(int c, int32_t id, float altura, float) override {
    for (auto& v : vozes_) {
      if (v.canal == c && v.id == id) v.altura = altura;
    }
  }
  void setBend(int c, float s) override { curva[at(c)] = s; }
  void setModulation(int c, float m) override { modulacao[at(c)] = m; }
  void setLegato(int c, bool on) override { legato_[at(c)] = on; }
  void setBeat(double porSegundo, double t) override {
    tempoPorSegundo = porSegundo;
    tempo = t;
  }

  OwnSends sends(int) const override { return {}; }
  void render(std::array<BusBlock, kChannels>& out, std::array<bool, kChannels>& ativo, int n, PieceSends*) override {
    for (auto& v : vozes_) {
      if (v.canal < 0) continue;
      ativo[at(v.canal)] = true;
      auto& b = out[at(v.canal)];
      const Som s = som[at(v.canal)];
      for (int i = 0; i < n; ++i) {
        // Sobe em 10 ms e cai em 30 ms com curva suave: o que os testes de estalo medem é o motor, e não a nota.
        v.volume += v.presa ? 1.0f / 480.0f : (v.calada ? -1.0f / 240.0f : -1.0f / 1440.0f);
        v.volume = std::clamp(v.volume, 0.0f, 1.0f);
        v.agora += (static_cast<double>(v.altura) - v.agora) * 0.002;
        const auto k = static_cast<size_t>(i);
        if (s == Som::Estalo) {
          const float y = v.idade == 0 ? v.forca : 0.0f;
          b.l[k] += y;
          b.r[k] += y;
        } else if (s == Som::Ruido) {
          b.l[k] += 0.25f * v.forca * v.volume * sorte_.bipolar();
          b.r[k] += 0.25f * v.forca * v.volume * sorte_.bipolar();
        } else {
          v.fase += midiToHz(v.agora + static_cast<double>(curva[at(v.canal)])) / kSampleRate;
          v.fase -= std::floor(v.fase);
          const float y = v.forca * smoothstep(v.volume) * static_cast<float>(std::sin(kTwoPi * v.fase));
          b.l[k] += y;
          b.r[k] += y;
        }
        ++v.idade;
      }
      if (!v.presa && v.volume <= 0.0f) v.canal = -1;
    }
    quadro_ += n;
  }

  int sounding() const override {
    int n = 0;
    for (const auto& v : vozes_) n += v.canal >= 0;
    return n;
  }
  int presas(int canal = -1) const {
    int n = 0;
    for (const auto& v : vozes_) n += v.canal >= 0 && v.presa && (canal < 0 || v.canal == canal);
    return n;
  }
  bool uses(const Instrument* i) const override {
    for (const auto* x : instrumento_) {
      if (x == i) return true;
    }
    for (const auto& v : vozes_) {
      if (v.canal >= 0 && v.instrumento == i) return true;
    }
    return false;
  }
  void describe(Snapshot& s) const override {
    for (const auto& v : vozes_) {
      if (v.canal < 0 || s.count >= Snapshot::kMax) continue;
      s.items[static_cast<size_t>(s.count++)] = {v.id, static_cast<int16_t>(v.canal), 0,
                                                 static_cast<float>(midiToHz(v.agora)), v.forca, 0.0f, 0.0f};
    }
  }

 private:
  struct Voz {
    int32_t id = 0;
    int canal = -1;
    bool presa = false, calada = false;
    double agora = 60.0;
    float altura = 60.0f, forca = 0.0f, volume = 0.0f;
    double fase = 0.0;
    int64_t idade = 0;
    const Instrument* instrumento = nullptr;
  };
  static size_t at(int c) { return static_cast<size_t>(c); }
  void anota(Pedido p, int c, int id, float altura, float forca, float segundos) {
    if (registro.size() < registro.capacity()) registro.push_back({quadro_, p, c, id, altura, forca, segundos});
  }

  std::array<Voz, 256> vozes_{};
  std::array<bool, kChannels> legato_{};
  std::array<const Instrument*, kChannels> instrumento_{};
  int64_t quadro_ = 0;
  Rng sorte_{7};
};

}  // namespace ressoa
