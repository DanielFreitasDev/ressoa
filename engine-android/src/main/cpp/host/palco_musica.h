// O que os testes de música e de mesa têm em comum: montar partituras, mandar comandos e gravar a saída.
#pragma once

#include <algorithm>
#include <cmath>
#include <memory>
#include <vector>

#include "../core/engine.h"
#include "gerador.h"

namespace ressoa {

struct Gravacao {
  std::vector<float> l, r;
};

struct Palco {
  Gerador* notas;
  std::unique_ptr<Engine> motor;

  Palco() {
    auto g = std::make_unique<Gerador>();
    notas = g.get();
    motor = std::make_unique<Engine>(std::move(g));
  }

  // `hora` é a amostra em que um pedido ao vivo deve valer; zero é agora.
  void manda(Cmd tipo, int a = 0, double x = 0.0, int b = 0, double y = 0.0, int64_t hora = 0) {
    Command c;
    c.type = tipo;
    c.a = a;
    c.b = b;
    c.c = static_cast<int32_t>(hora);
    c.x = x;
    c.y = y;
    motor->post(c);
  }
  void controle(int canal, Control c, double v) { manda(Cmd::ChannelControl, canal, v, static_cast<int>(c)); }
  void saida(OutputParam p, double v) { manda(Cmd::OutputControl, 0, v, static_cast<int>(p)); }
  void mestre(MasterParam p, double v) { manda(Cmd::MasterControl, 0, v, static_cast<int>(p)); }

  void grava(Gravacao& g, int64_t quadros, int bloco = 192) {
    std::vector<float> buf(static_cast<size_t>(bloco) * 2);
    while (quadros > 0) {
      const int n = static_cast<int>(std::min<int64_t>(quadros, bloco));
      motor->render(buf.data(), n);
      for (int i = 0; i < n; ++i) {
        g.l.push_back(buf[static_cast<size_t>(i) * 2]);
        g.r.push_back(buf[static_cast<size_t>(i) * 2 + 1]);
      }
      quadros -= n;
    }
  }
  Gravacao grava(double segundos, int bloco = 192) {
    Gravacao g;
    grava(g, std::llround(segundos * kSampleRate), bloco);
    return g;
  }

  Snapshot foto() const {
    Snapshot s;
    motor->snapshotAt(motor->frames() + Limiter::kLatency, s);
    return s;
  }
  // Posição da música na última amostra calculada, somando à fotografia o que passou desde ela.
  double posicao() const {
    const auto f = foto();
    return f.tick + static_cast<double>(motor->frames() + Limiter::kLatency - f.frame) * f.ticksPerFrame;
  }
  std::vector<Event> avisos(EventType tipo) {
    std::vector<Event> out, lote(4096);
    uint64_t cursor = 0;
    const int n = motor->events().read(cursor, lote.data(), 4096);
    for (int i = 0; i < n; ++i) {
      if (lote[static_cast<size_t>(i)].type == static_cast<int32_t>(tipo)) out.push_back(lote[static_cast<size_t>(i)]);
    }
    return out;
  }
};

// Uma faixa sem filtro, sem envio e no volume original.
inline ScoreSource partitura(int faixas, int32_t tiques, double bpm = 120.0) {
  ScoreSource s;
  s.length = tiques;
  s.tracks.resize(static_cast<size_t>(faixas));
  s.tempos.push_back({0, bpm});
  s.meters.push_back({0, 4, 4});
  return s;
}

// O pico entre dois instantes, em segundos, nos dois lados.
inline double pico(const Gravacao& g, double de, double ate) {
  double maior = 0.0;
  const size_t fim = std::min(g.l.size(), static_cast<size_t>(ate * kSampleRate));
  for (auto i = static_cast<size_t>(de * kSampleRate); i < fim; ++i) {
    maior = std::max({maior, static_cast<double>(std::abs(g.l[i])), static_cast<double>(std::abs(g.r[i]))});
  }
  return maior;
}

// Amostras em que um estalo passa: o gerador faz um único valor diferente de zero por nota.
inline std::vector<int64_t> estalos(const std::vector<float>& x, float limiar = 0.05f) {
  std::vector<int64_t> out;
  for (size_t i = 0; i < x.size(); ++i) {
    if (std::abs(x[i]) > limiar) out.push_back(static_cast<int64_t>(i) - Limiter::kLatency);
  }
  return out;
}

}  // namespace ressoa
