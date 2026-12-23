// Frequência, pureza, aliasing, estalos e limitador: as quatro primeiras linhas da tabela de testes do pedido.
#include <cmath>
#include <memory>
#include <vector>

#include "../core/engine.h"
#include "medidas.h"
#include "teste.h"

using namespace ressoa;
using medidas::db;

namespace {

struct Sinal {
  std::vector<float> l, r;
};

void param(Engine& e, int camada, int id, double v) {
  Command c;
  c.type = Cmd::ToneParam;
  c.a = camada;
  c.b = id;
  c.x = v;
  e.post(c);
}
void toca(Engine& e, bool liga) {
  Command c;
  c.type = Cmd::TonePlay;
  c.a = liga ? 1 : 0;
  e.post(c);
}
void semProtecao(Engine& e) {
  Command c;
  c.type = Cmd::Guard;
  e.post(c);
}
void grava(Engine& e, Sinal& s, double segundos, int bloco = 192) {
  std::vector<float> buf(static_cast<size_t>(bloco) * 2);
  const auto total = static_cast<size_t>(segundos * kSampleRate);
  for (size_t feito = 0; feito < total; feito += static_cast<size_t>(bloco)) {
    e.render(buf.data(), bloco);
    for (int i = 0; i < bloco; ++i) {
      s.l.push_back(buf[static_cast<size_t>(i) * 2]);
      s.r.push_back(buf[static_cast<size_t>(i) * 2 + 1]);
    }
  }
}

Sinal tom(Wave w, double hz, double segundos, double ganho = 0.5) {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  param(*e, 0, kWave, static_cast<double>(w));
  param(*e, 0, kFreq, hz);
  param(*e, 0, kGain, ganho);
  toca(*e, true);
  Sinal s;
  grava(*e, s, segundos);
  return s;
}

}  // namespace

CASO("frequência exata: erro de até 0,01 Hz em 10 s") {
  for (const double hz : {20.0, 60.0, 440.0, 1000.0, 10000.0}) {
    const auto s = tom(Wave::Sine, hz, 11.0);
    const auto m = medidas::ajusta(s.l, hz, 48000, 48000 + 480000);
    std::printf("  %8.2f Hz: medido %.6f, erro %+.2e Hz\n", hz, m.hz, m.hz - hz);
    CONFERE(std::abs(m.hz - hz) <= 0.01, "medido %.5f", m.hz);
  }
}

CASO("pureza do seno: THD+N de -100 dB ou melhor a -6 dBFS") {
  for (const double hz : {20.0, 60.0, 440.0, 997.0, 5000.0, 10000.0, 18000.0}) {
    const auto s = tom(Wave::Sine, hz, 3.0, 0.5);
    const auto m = medidas::ajusta(s.l, hz, 48000, 144000);
    std::printf("  %8.2f Hz: THD+N %.1f dB, nível %.2f dBFS\n", hz, db(m.resto), db(m.amplitude));
    CONFERE(db(m.resto) <= -100.0, "%.1f dB", db(m.resto));
    CONFERE(std::abs(db(m.amplitude) + 6.02) < 0.1, "nível %.2f", db(m.amplitude));
  }
}

CASO("quadrada, serra e as outras: fora dos harmônicos, 70 dB abaixo da fundamental") {
  constexpr size_t n = 1 << 17;
  const double passo = kSampleRate / static_cast<double>(n);
  for (const Wave w : {Wave::Square, Wave::SawUp, Wave::SawDown, Wave::Triangle, Wave::Pulse, Wave::HalfSine, Wave::Stairs}) {
    for (const double alvo : {110.0, 1000.0, 5000.0, 9000.0}) {
      const auto s = tom(w, alvo, 4.0, 0.5);
      const auto m = medidas::espectro(s.l, 48000, n);
      double fundamental = 0.0, fora = 0.0;
      for (size_t k = 8; k < m.size(); ++k) {
        const double hz = static_cast<double>(k) * passo;
        const double h = std::round(hz / alvo);
        if (h >= 1.0 && std::abs(hz - h * alvo) < 9.0 * passo) {
          if (h == 1.0) fundamental = std::max(fundamental, m[k]);
        } else {
          fora += m[k] * m[k] / 2.0;  // a janela espalha cada linha por cerca de 2 divisões
        }
      }
      const double relacao = db(std::sqrt(fora)) - db(fundamental);
      if (alvo == 5000.0) std::printf("  onda %d em 5 kHz: %.1f dB\n", static_cast<int>(w), relacao);
      CONFERE(relacao <= -70.0, "onda %d em %.0f Hz: %.1f dB", static_cast<int>(w), alvo, relacao);
    }
  }
}

CASO("a fundamental mantém o volume em todas as alturas e o limitador fica parado") {
  for (const Wave w : {Wave::Square, Wave::SawUp, Wave::Triangle, Wave::Pulse, Wave::HalfSine, Wave::Stairs}) {
    double menor = 1e9, maior = 0.0;
    for (double hz = 27.5; hz < 11000.0; hz *= 1.37) {
      auto e = std::make_unique<Engine>();
      semProtecao(*e);
      param(*e, 0, kWave, static_cast<double>(w));
      param(*e, 0, kFreq, hz);
      param(*e, 0, kGain, 0.5);
      toca(*e, true);
      Sinal s;
      grava(*e, s, 1.5);
      const double a = medidas::amplitudeEm(s.l, hz, 36000, 72000);
      menor = std::min(menor, a);
      maior = std::max(maior, a);
      CONFERE(e->limiterGain() == 1.0f, "onda %d em %.1f Hz: limitador em %.3f", static_cast<int>(w), hz,
              static_cast<double>(e->limiterGain()));
    }
    CONFERE(db(maior / menor) < 0.05, "onda %d varia %.2f dB", static_cast<int>(w), db(maior / menor));
  }
}

CASO("estalos: ligar, desligar e mudar um seno de 60 Hz fica abaixo de -80 dBFS acima de 10 kHz") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  param(*e, 0, kFreq, 60.0);
  param(*e, 0, kGain, 1.0);
  Sinal s;
  grava(*e, s, 0.1);
  toca(*e, true);
  grava(*e, s, 0.7);
  for (const double hz : {61.0, 50.0, 200.0, 60.0, 1000.0, 60.0}) {
    param(*e, 0, kFreq, hz);
    grava(*e, s, 0.21);
  }
  param(*e, 0, kGain, 0.2);
  grava(*e, s, 0.2);
  param(*e, 0, kGain, 1.0);
  param(*e, 0, kPan, -1.0);
  grava(*e, s, 0.2);
  param(*e, 0, kPan, 0.0);
  grava(*e, s, 0.11);
  toca(*e, false);
  grava(*e, s, 0.03);  // religa no meio da descida
  toca(*e, true);
  grava(*e, s, 0.5);
  toca(*e, false);
  grava(*e, s, 0.3);
  const double pior = std::max(medidas::acimaDe(s.l, 10000.0), medidas::acimaDe(s.r, 10000.0));
  std::printf("  pior janela: %.1f dBFS\n", pior);
  CONFERE(pior < -80.0, "%.1f dBFS", pior);
  CONFERE(s.l.back() == 0.0f && s.r.back() == 0.0f, "não terminou em silêncio");
}

CASO("a varredura de 30 a 200 Hz também não estala") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  param(*e, 0, kSweepFrom, 30.0);
  param(*e, 0, kSweepTo, 200.0);
  param(*e, 0, kSweepTime, 2.0);
  param(*e, 0, kSweepMode, static_cast<double>(SweepMode::PingPong));
  toca(*e, true);
  Sinal s;
  grava(*e, s, 5.0);
  const double pior = medidas::acimaDe(s.l, 10000.0);
  std::printf("  pior janela: %.1f dBFS\n", pior);
  CONFERE(pior < -80.0, "%.1f dBFS", pior);
}

CASO("limitador: quatro ondas fortes juntas não passam de -1 dBTP") {
  Limiter lim;
  Rng rng(7);
  std::vector<float> l, r;
  // Pior caso: agudos perto da metade da taxa, onde o pico verdadeiro mais se esconde, com rajadas repentinas.
  double p1 = 0, p2 = 0, p3 = 0;
  for (int b = 0; b < 3000; ++b) {
    float a[64], c[64];
    const float forca = (b / 40) % 3 == 0 ? 0.2f : ((b / 40) % 3 == 1 ? 3.0f : 1.4f);
    for (int i = 0; i < 64; ++i) {
      p1 += 11025.3 / kSampleRate;
      p2 += 12000.0 / kSampleRate;
      p3 += 57.0 / kSampleRate;
      const double x = 0.5 * std::sin(kTwoPi * p1) + 0.4 * std::sin(kTwoPi * p2 + 0.785) + 0.6 * std::sin(kTwoPi * p3) +
                       0.1 * static_cast<double>(rng.bipolar());
      a[i] = static_cast<float>(x) * forca;
      c[i] = static_cast<float>(-x * 0.7) * forca;
    }
    lim.process(a, c, 64);
    l.insert(l.end(), a, a + 64);
    r.insert(r.end(), c, c + 64);
  }
  const double pico = std::max(medidas::picoVerdadeiro(l), medidas::picoVerdadeiro(r));
  std::printf("  pico verdadeiro: %.2f dBTP\n", db(pico));
  CONFERE(db(pico) <= -1.0, "%.2f dBTP", db(pico));
}

CASO("limitador: som baixo passa sem nenhuma alteração") {
  Limiter lim;
  std::vector<float> entrada, saida;
  for (int b = 0; b < 200; ++b) {
    float a[64], c[64];
    for (int i = 0; i < 64; ++i) {
      a[i] = 0.5f * static_cast<float>(std::sin(kTwoPi * 440.0 * (b * 64 + i) / kSampleRate));
      c[i] = a[i];
      entrada.push_back(a[i]);
    }
    lim.process(a, c, 64);
    saida.insert(saida.end(), a, a + 64);
  }
  size_t diferentes = 0;
  for (size_t i = Limiter::kLatency; i < saida.size(); ++i) diferentes += saida[i] != entrada[i - Limiter::kLatency];
  CONFERE(diferentes == 0, "%zu amostras mudaram", diferentes);
}

CASO("protecao: 30 Hz em caixa de 60 Hz cai 12 dB e 20 kHz também cai") {
  for (const auto& [hz, esperado] : {std::pair{30.0, -12.04}, {60.0, 0.0}, {1000.0, 0.0}, {20000.0, -13.31}}) {
    auto e = std::make_unique<Engine>();
    Command c;
    c.type = Cmd::Guard;
    c.a = 1;
    c.x = 60.0;
    c.y = 12000.0;
    e->post(c);
    param(*e, 0, kFreq, hz);
    param(*e, 0, kGain, 0.5);
    toca(*e, true);
    Sinal s;
    grava(*e, s, 2.0);
    const auto m = medidas::ajusta(s.l, hz, 48000, 90000);
    CONFERE(std::abs(db(m.amplitude) + 6.02 - esperado) < 0.15, "%.0f Hz: %.2f dB", hz, db(m.amplitude) + 6.02);
  }
}

CASO("quatro ondas somadas não estouram nem chamam o limitador") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  for (int i = 0; i < 4; ++i) {
    param(*e, i, kOn, 1.0);
    param(*e, i, kFreq, 60.0 + i);
    param(*e, i, kGain, 0.85);
  }
  toca(*e, true);
  Sinal s;
  grava(*e, s, 3.0);
  float pico = 0.0f;
  for (const float v : s.l) pico = std::max(pico, std::abs(v));
  std::printf("  pico: %.2f dBFS\n", db(static_cast<double>(pico)));
  CONFERE(pico <= 0.8661f, "pico %.3f", static_cast<double>(pico));
}

namespace {

// Uma cena de uma onda só.
void trocaCena(Engine& e, double hz, double ganho = 1.0) {
  auto cena = std::make_unique<ToneScene>();
  for (auto& camada : cena->layers) camada = defaultLayerParams();
  cena->layers[0][kOn] = 1.0f;
  cena->layers[0][kFreq] = static_cast<float>(hz);
  cena->layers[0][kGain] = static_cast<float>(ganho);
  Command c;
  c.type = Cmd::ToneScene;
  c.ptr = cena.get();
  if (e.post(c)) (void)cena.release();
}

// Um ciclo com a fundamental e um harmônico, como quem desenha a onda com o dedo.
void desenha(Engine& e, int camada, double fundamental, double harmonico, int qual = 2) {
  std::array<float, 256> ciclo{};
  for (size_t i = 0; i < ciclo.size(); ++i) {
    const double x = kTwoPi * static_cast<double>(i) / static_cast<double>(ciclo.size());
    ciclo[i] = static_cast<float>(fundamental * std::sin(x) + harmonico * std::sin(qual * x));
  }
  auto tabela = WaveTable::fromCycle(ciclo.data(), static_cast<int>(ciclo.size()));
  Command c;
  c.type = Cmd::ToneWave;
  c.a = camada;
  c.ptr = tabela.get();
  if (e.post(c)) (void)tabela.release();
}

}  // namespace

CASO("trocar de cena com o som ligado não estala") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  param(*e, 0, kFreq, 60.0);
  toca(*e, true);
  Sinal s;
  grava(*e, s, 0.6);
  for (const double hz : {45.0, 60.0, 45.0}) {
    trocaCena(*e, hz);
    grava(*e, s, 0.3);
  }
  const double pior = medidas::acimaDe(s.l, 10000.0);
  std::printf("  pior janela: %.1f dBFS\n", pior);
  CONFERE(pior < -80.0, "%.1f dBFS", pior);
}

CASO("cena pedida no meio da passagem de outra não estala, e a última é a que fica") {
  double pior = -200.0;
  for (const double intervalo : {0.008, 0.020, 0.040, 0.060, 0.080, 0.100, 0.120, 0.140}) {
    auto e = std::make_unique<Engine>();
    semProtecao(*e);
    trocaCena(*e, 100.0, 0.5);
    toca(*e, true);
    Sinal s;
    grava(*e, s, 0.6);
    for (const double hz : {150.0, 200.0, 130.0, 170.0}) {
      trocaCena(*e, hz, 0.5);
      grava(*e, s, intervalo);
    }
    // Um ajuste logo depois do pedido vale para a cena que ainda espera.
    param(*e, 0, kFreq, 180.0);
    const size_t de = s.l.size();
    grava(*e, s, 0.7);
    pior = std::max(pior, medidas::acimaDe(s.l, 10000.0));
    const auto m = medidas::ajusta(s.l, 180.0, de + 14400, s.l.size());
    CONFERE(std::abs(m.hz - 180.0) < 0.01 && db(m.resto) < -80.0, "a cada %.0f ms ficou em %.2f Hz, resto %.1f dB", intervalo * 1000, m.hz,
            db(m.resto));
  }
  std::printf("  pior janela: %.1f dBFS\n", pior);
  CONFERE(pior < -80.0, "%.1f dBFS", pior);
}

CASO("desenhar a onda com o som ligado não estala, e o último desenho é o que fica") {
  for (const int quadros : {384, 768, 4800}) {
    auto e = std::make_unique<Engine>();
    semProtecao(*e);
    param(*e, 0, kFreq, 80.0);
    param(*e, 0, kGain, 0.5);
    param(*e, 0, kWave, static_cast<double>(Wave::Custom));
    desenha(*e, 0, 0.9, 0.0);
    toca(*e, true);
    Sinal s;
    grava(*e, s, 0.6);
    for (int i = 1; i <= 24; ++i) {
      desenha(*e, 0, 0.9 - 0.03 * i, 0.03 * i);
      grava(*e, s, quadros / kSampleRate);
    }
    grava(*e, s, 0.7);
    const double pior = medidas::acimaDe(s.l, 10000.0);
    const double um = medidas::amplitudeEm(s.l, 80.0, s.l.size() - 24000, s.l.size());
    const double dois = medidas::amplitudeEm(s.l, 160.0, s.l.size() - 24000, s.l.size());
    std::printf("  a cada %3d ms: pior janela %.1f dBFS, harmônico em %.3f da fundamental\n", quadros / 48, pior, dois / um);
    CONFERE(pior < -80.0, "a cada %d ms: %.1f dBFS", quadros / 48, pior);
    CONFERE(std::abs(dois / um - 0.72 / 0.18) < 0.05, "ficou em %.3f", dois / um);
  }
}

CASO("desenho trocado com o som parado, ou com a onda desligada, começa sozinho, sem nada do anterior") {
  // O de antes já pode ter sido apagado: misturá-lo no começo leria memória solta, além de soar errado.
  for (const bool desligada : {false, true}) {
    auto e = std::make_unique<Engine>();
    semProtecao(*e);
    Command rampa;
    rampa.type = Cmd::ToneRamp;
    rampa.x = 0.02;
    e->post(rampa);
    param(*e, 0, kFreq, 400.0);
    param(*e, 0, kWave, static_cast<double>(Wave::Custom));
    desenha(*e, 0, 0.0, 0.9, 3);
    toca(*e, true);
    Sinal s;
    grava(*e, s, 0.5);
    if (desligada) param(*e, 0, kOn, 0.0);
    else toca(*e, false);
    grava(*e, s, 0.5);
    desenha(*e, 0, 0.9, 0.0);
    grava(*e, s, 1.0);
    const size_t de = s.l.size() + static_cast<size_t>(Limiter::kLatency);
    if (desligada) param(*e, 0, kOn, 1.0);
    else toca(*e, true);
    grava(*e, s, 0.1);
    const double novo = medidas::amplitudeEm(s.l, 400.0, de, de + 1200), velho = medidas::amplitudeEm(s.l, 1200.0, de, de + 1200);
    std::printf("  %s: nos primeiros 25 ms, o anterior em %.5f do novo\n", desligada ? "onda desligada" : "som parado", velho / novo);
    CONFERE(novo > 0.01 && velho < 0.02 * novo, "anterior em %.4f, novo em %.4f", velho, novo);
  }
}

CASO("ligar e desligar a proteção com um grave soando não estala") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  param(*e, 0, kFreq, 40.0);
  toca(*e, true);
  Sinal s;
  grava(*e, s, 0.6);
  for (const double limite : {60.0, 0.0, 150.0, 0.0}) {
    Command c;
    c.type = Cmd::Guard;
    c.a = limite > 0.0 ? 1 : 0;
    c.x = limite;
    e->post(c);
    grava(*e, s, 0.3);
  }
  const double pior = medidas::acimaDe(s.l, 10000.0);
  std::printf("  pior janela: %.1f dBFS\n", pior);
  CONFERE(pior < -80.0, "%.1f dBFS", pior);
}

CASO("onda que entra no meio de uma varredura com vibrato anda junto com as outras, e mexer no vibrato não a recomeça") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  for (int camada = 0; camada < 2; ++camada) {
    param(*e, camada, kFreq, 100.0 * (1.0 + 0.5 * camada));
    param(*e, camada, kGain, 0.4);
    param(*e, camada, kSweepFrom, 100.0 * (1.0 + 0.5 * camada));
    param(*e, camada, kSweepTo, 800.0 * (1.0 + 0.5 * camada));
    param(*e, camada, kSweepTime, 4.0);
    param(*e, camada, kSweepMode, static_cast<double>(SweepMode::PingPong));
    param(*e, camada, kVibRate, 5.0);
    param(*e, camada, kVibDepth, 1.0);
  }
  toca(*e, true);
  Sinal s;
  grava(*e, s, 1.37);
  param(*e, 1, kOn, 1.0);
  double pior = 0.0, antes = 0.0, salto = 0.0;
  for (int i = 0; i < 100; ++i) {
    if (i == 50) {
      param(*e, 0, kVibDepth, 0.9);
      param(*e, 1, kVibDepth, 0.9);
    }
    grava(*e, s, 0.008);  // o intervalo entre duas fotografias
    Snapshot foto;
    e->snapshotAt(e->frames() + Limiter::kLatency, foto);
    if (i < 5 || foto.count < 2) continue;  // a onda nova ainda abre
    const double hz = static_cast<double>(foto.items[0].hz);
    pior = std::max(pior, std::abs(std::log2(static_cast<double>(foto.items[1].hz) / hz / 1.5)) * 1200.0);
    if (antes > 0.0) salto = std::max(salto, std::abs(std::log2(hz / antes)) * 1200.0);
    antes = hz;
  }
  std::printf("  pior distância da quinta: %.4f cents; maior passo da altura em 8 ms: %.1f cents\n", pior, salto);
  CONFERE(pior < 0.1, "%.3f cents", pior);
  // O vibrato anda até 25 cents nesse tempo, e a varredura, 7. Recomeçar saltaria oitavas.
  CONFERE(salto < 35.0, "%.1f cents", salto);
}

CASO("cem mil ajustes com a saída fechada não impedem o tocar, e vale o último de cada controle") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  const auto manda = [&](Cmd tipo, int a, int b, double x) {
    Command c;
    c.type = tipo;
    c.a = a;
    c.b = b;
    c.x = x;
    return e->post(c);
  };
  int recusados = 0;
  for (int i = 0; i < 50000; ++i) {
    recusados += manda(Cmd::ToneParam, 0, kFreq, 100.0 + i * 0.002) ? 0 : 1;
    recusados += manda(Cmd::SongTranspose, i % 25 - 12, 0, 0.0) ? 0 : 1;
  }
  CONFERE(recusados == 0, "%d ajustes recusados", recusados);
  CONFERE(manda(Cmd::ToneParam, 0, kFreq, 440.0) && manda(Cmd::TonePlay, 1, 0, 0.0), "o tocar foi recusado");
  Sinal s;
  grava(*e, s, 1.5);
  const auto m = medidas::ajusta(s.l, 440.0, 48000, 72000);
  CONFERE(std::abs(m.hz - 440.0) < 0.01, "tocou em %.2f Hz", m.hz);
  // Quem pediu espera a conta bater para confiar na posição da música: os que foram trocados também contam.
  Snapshot foto;
  e->snapshotAt(e->frames() + Limiter::kLatency, foto);
  CONFERE(foto.songCommands == 50000, "%d comandos de música contados", foto.songCommands);
}

// Toca uma cena montada à mão, com o som ligado do começo.
Sinal cena(const std::vector<LayerParams>& camadas, double segundos) {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  auto* nova = new ToneScene();
  for (auto& c : nova->layers) c = defaultLayerParams();
  for (size_t i = 0; i < camadas.size(); ++i) {
    nova->layers[i] = camadas[i];
    nova->layers[i][kOn] = 1.0f;
  }
  Command c;
  c.type = Cmd::ToneScene;
  c.ptr = nova;
  e->post(c);
  toca(*e, true);
  Sinal s;
  grava(*e, s, segundos);
  return s;
}

LayerParams batida(double porSegundo) {
  LayerParams p = defaultLayerParams();
  p[kFreq] = 1000.0f;
  p[kGain] = 0.5f;
  p[kStepCount] = 1.0f;
  p[kStepRate] = static_cast<float>(porSegundo);
  p[kEnvAttack] = 0.001f;
  p[kEnvDecay] = 0.03f;
  return p;
}

// Instantes, em segundos, em que o som sai do silêncio.
std::vector<double> comecos(const std::vector<float>& x) {
  std::vector<double> out;
  size_t quieto = 48000;
  for (size_t i = 0; i < x.size(); ++i) {
    if (std::abs(x[i]) > 0.01f) {
      if (quieto > 960) out.push_back(static_cast<double>(i) / kSampleRate);
      quieto = 0;
    } else {
      ++quieto;
    }
  }
  return out;
}

CASO("passos: atraso, aceleração dentro da volta e sorteio de força") {
  LayerParams p = batida(4.0);
  p[kStepCount] = 4.0f;
  p[kStepWarp] = 2.0f;
  p[kStepDelay] = 0.5f;
  const auto t = comecos(cena({p}, 3.0).l);
  CONFERE(t.size() >= 6, "%zu batidas", t.size());
  if (t.size() < 6) return;
  CONFERE(std::abs(t[0] - 0.5) < 0.01, "começou em %.3f s", t[0]);
  // De 4 a 8 batidas por segundo ao longo da volta, e de novo 4 na volta seguinte.
  const double esperado[] = {0.25, 0.25 / std::exp2(1.0 / 3.0), 0.25 / std::exp2(2.0 / 3.0), 0.125, 0.25};
  for (size_t i = 0; i < 5; ++i) CONFERE(std::abs(t[i + 1] - t[i] - esperado[i]) < 0.002, "intervalo %zu: %.4f s", i, t[i + 1] - t[i]);

  LayerParams q = batida(10.0);
  q[kStepGainRandom] = 0.8f;
  const auto s = cena({q}, 6.0);
  float menor = 1.0f, maior = 0.0f;
  for (size_t b = 10; b < 58; ++b) {
    float pico = 0.0f;
    for (size_t i = b * 4800; i < (b + 1) * 4800; ++i) pico = std::max(pico, std::abs(s.l[i]));
    menor = std::min(menor, pico);
    maior = std::max(maior, pico);
  }
  CONFERE(maior > 0.4f && maior < 0.51f && menor > 0.09f && menor < 0.2f, "de %.3f a %.3f", static_cast<double>(menor),
          static_cast<double>(maior));
}

CASO("camadas com a mesma semente batem juntas, mesmo com ruído e passos pulados") {
  LayerParams a = batida(3.0), b = batida(3.0);
  a[kStepJitter] = b[kStepJitter] = 0.6f;
  a[kStepSeed] = b[kStepSeed] = 7.0f;
  a[kPan] = -1.0f;
  b[kPan] = 1.0f;
  b[kWave] = static_cast<float>(Wave::WhiteNoise);
  b[kStepCount] = 2.0f;
  b[kStepVelocity + 1] = 0.0f;
  const auto juntas = cena({a, b}, 10.0);
  const auto ta = comecos(juntas.l), tb = comecos(juntas.r);
  CONFERE(ta.size() > 20 && tb.size() >= ta.size() / 2, "%zu e %zu batidas", ta.size(), tb.size());
  double pior = 0.0;
  for (const double b2 : tb) {
    double perto = 1.0;
    for (const double a1 : ta) perto = std::min(perto, std::abs(a1 - b2));
    pior = std::max(pior, perto);
  }
  CONFERE(pior < 0.002, "desencontro de %.4f s", pior);
}

CASO("transposição muda altura e filtro sem recomeçar nem estalar") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  param(*e, 0, kFreq, 60.0);
  param(*e, 0, kGain, 0.5);
  toca(*e, true);
  Sinal s;
  grava(*e, s, 1.0);
  param(*e, 0, kTranspose, 12.0);
  grava(*e, s, 1.0);
  param(*e, 0, kMakeup, 0.5);
  grava(*e, s, 1.0);
  CONFERE(std::abs(medidas::ajusta(s.l, 120.0, 72000, 95000).hz - 120.0) < 0.001, "não foi para 120 Hz");
  CONFERE(std::abs(medidas::ajusta(s.l, 120.0, 120000, 143000).amplitude - 0.25) < 0.001, "volume final errado");
  CONFERE(medidas::acimaDe(s.l, 10000.0) < -80.0, "%.1f dBFS", medidas::acimaDe(s.l, 10000.0));
}

CASO("passo com escorregão passa pelas alturas do caminho; sem ele, salta") {
  LayerParams p = batida(4.0);
  p[kStepCount] = 2.0f;
  p[kEnvHold] = 1.0f;
  p[kStepPitch + 1] = 12.0f;
  for (const float escorrega : {0.0f, 0.15f}) {
    p[kStepGlide] = escorrega;
    const auto s = cena({p}, 2.0);
    // O segundo passo começa em 1,25 s, já fora da subida de volume: mede a altura 20 ms depois.
    int cruza = 0;
    for (size_t i = 61200; i < 62160; ++i) cruza += s.l[i] < 0.0f && s.l[i + 1] >= 0.0f;
    CONFERE(escorrega > 0.0f ? (cruza > 22 && cruza < 36) : cruza >= 39, "%d ciclos em 20 ms", cruza);
  }
}

CASO("pausa no fim da sequência alonga só o último intervalo") {
  LayerParams p = batida(8.0);
  p[kStepCount] = 3.0f;
  p[kStepRest] = 0.5f;
  const auto t = comecos(cena({p}, 3.0).l);
  CONFERE(t.size() >= 9, "%zu batidas", t.size());
  if (t.size() < 9) return;
  // A primeira batida pode se perder na subida de volume, então conta a partir da segunda volta.
  size_t i = 0;
  while (t[i] < 0.8) ++i;
  CONFERE(std::abs(t[i + 1] - t[i] - 0.125) < 0.002 && std::abs(t[i + 3] - t[i + 2] - 0.625) < 0.002, "%.3f e %.3f s", t[i + 1] - t[i],
          t[i + 3] - t[i + 2]);
}

CASO("movimentos sorteados: sementes diferentes andam diferente, iguais andam juntas") {
  LayerParams a = defaultLayerParams();
  a[kFreq] = 500.0f;
  a[kGain] = 0.5f;
  a[kTremRate] = 6.0f;
  a[kTremDepth] = 1.0f;
  a[kTremShape] = static_cast<float>(LfoShape::Drift);
  a[kLfoSeed] = 11.0f;
  a[kPan] = -1.0f;
  for (const float semente : {11.0f, 12.0f}) {
    LayerParams b = a;
    b[kLfoSeed] = semente;
    b[kPan] = 1.0f;
    const auto s = cena({a, b}, 5.0);
    double dif = 0.0, soma = 0.0;
    for (size_t i = 24000; i < s.l.size(); ++i) {
      dif += std::pow(s.l[i] - s.r[i], 2.0);
      soma += std::pow(s.l[i], 2.0);
    }
    CONFERE(semente == 11.0f ? dif < 1.0e-6 * soma : dif > 0.05 * soma, "semente %.0f: diferença de %.5f",
            static_cast<double>(semente), dif / soma);
  }
}

CASO("distorção não desloca o som do zero") {
  LayerParams p = defaultLayerParams();
  p[kWave] = static_cast<float>(Wave::Pulse);
  p[kWidth] = 0.08f;
  p[kFreq] = 80.0f;
  p[kGain] = 0.5f;
  p[kDrive] = 1.0f;
  const auto s = cena({p}, 2.0);
  double media = 0.0;
  for (size_t i = 48000; i < 96000; ++i) media += static_cast<double>(s.l[i]) / 48000.0;
  CONFERE(std::abs(media) < 0.003, "média %.4f", media);
}

CASO("recomeçar o vibrato a cada passo repete o mesmo desenho de altura") {
  LayerParams p = batida(3.0);
  p[kEnvHold] = 0.1f;
  p[kVibRate] = 5.3f;
  p[kVibDepth] = 12.0f;
  p[kLfoRestart] = 1.0f;
  const auto s = cena({p}, 3.0);
  // Cruzamentos por zero nos 50 ms depois de cada começo: iguais em todas as batidas.
  const auto t = comecos(s.l);
  int menor = 1 << 20, maior = 0;
  for (size_t b = 1; b + 1 < t.size(); ++b) {
    const auto de = static_cast<size_t>(t[b] * kSampleRate);
    int cruza = 0;
    for (size_t i = de; i < de + 2400; ++i) cruza += s.l[i] < 0.0f && s.l[i + 1] >= 0.0f;
    menor = std::min(menor, cruza);
    maior = std::max(maior, cruza);
  }
  CONFERE(maior - menor <= 1 && maior > 60, "de %d a %d ciclos", menor, maior);
}

CASO("histórico e avisos dizem a mesma hora que a saída") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  param(*e, 0, kFreq, 440.0);
  Sinal s;
  grava(*e, s, 0.5);
  toca(*e, true);
  grava(*e, s, 0.5);
  std::vector<float> l(4800), r(4800);
  e->history().read(e->frames(), l.data(), r.data(), 4800);
  size_t erros = 0;
  for (size_t i = 0; i < l.size(); ++i) erros += l[i] != s.l[s.l.size() - l.size() + i];
  CONFERE(erros == 0, "%zu amostras diferentes", erros);
  uint64_t cursor = 0;
  Event ev[8];
  const int n = e->events().read(cursor, ev, 8);
  CONFERE(n == 1 && ev[0].type == static_cast<int32_t>(EventType::ToneOn), "%d avisos", n);
  size_t primeiro = 0;
  while (primeiro < s.l.size() && s.l[primeiro] == 0.0f) ++primeiro;
  CONFERE(std::abs(static_cast<double>(ev[0].frame) - static_cast<double>(primeiro)) < 40, "aviso em %lld, som em %zu",
          static_cast<long long>(ev[0].frame), primeiro);
}

CASO("a fotografia do instante diz a frequência que estava soando, inclusive no passado") {
  auto e = std::make_unique<Engine>();
  semProtecao(*e);
  param(*e, 0, kFreq, 100.0);
  param(*e, 1, kOn, 1.0);
  param(*e, 1, kFreq, 150.0);
  param(*e, 1, kWave, static_cast<double>(Wave::Square));
  toca(*e, true);
  Sinal s;
  grava(*e, s, 1.0);
  const int64_t antes = e->frames();
  param(*e, 0, kFreq, 400.0);
  grava(*e, s, 1.0);
  Snapshot foto;
  CONFERE(e->snapshotAt(antes, foto) && foto.count == 2, "%d itens", foto.count);
  CONFERE(std::abs(foto.items[0].hz - 100.0f) < 0.01f, "%.3f Hz", static_cast<double>(foto.items[0].hz));
  CONFERE(antes >= foto.frame && antes - foto.frame <= kSnapshotFrames, "atraso de %lld", static_cast<long long>(antes - foto.frame));
  CONFERE(e->snapshotAt(e->frames(), foto) && std::abs(foto.items[0].hz - 400.0f) < 0.01f, "%.3f Hz",
          static_cast<double>(foto.items[0].hz));
  CONFERE(foto.items[1].shape == static_cast<int16_t>(Wave::Square), "forma %d", foto.items[1].shape);
}

int main(int argc, char** argv) { return teste::main(argc, argv); }
