// O motor inteiro com as vozes de verdade: partitura, mesa, efeitos e instrumentos juntos.
#include <algorithm>
#include <cmath>
#include <memory>
#include <vector>

#include "medidas.h"
#include "palco.h"
#include "palco_musica.h"
#include "teste.h"

using namespace ressoa;

namespace {

using palco::Ajustes;

// Um motor com instrumentos de verdade, que saem de cena depois dele.
struct Conjunto {
  std::vector<std::unique_ptr<Instrument>> instrumentos;
  Engine motor;

  Instrument* poe(int canal, std::unique_ptr<Instrument> i) {
    instrumentos.push_back(std::move(i));
    motor.setInstrument(canal, instrumentos.back().get());
    return instrumentos.back().get();
  }
  Instrument* sintese(int canal, const Ajustes& ajustes) { return poe(canal, Instrument::synth(palco::patchDe(ajustes), 7)); }
  void manda(Cmd tipo, int a = 0, double x = 0.0, int b = 0, double y = 0.0) {
    Command c;
    c.type = tipo;
    c.a = a;
    c.b = b;
    c.x = x;
    c.y = y;
    motor.post(c);
  }
  Gravacao grava(double segundos) {
    Gravacao g;
    std::vector<float> buf(384);
    for (int64_t falta = std::llround(segundos * kSampleRate); falta > 0; falta -= 192) {
      motor.render(buf.data(), 192);
      for (size_t i = 0; i < 192; ++i) {
        g.l.push_back(buf[i * 2]);
        g.r.push_back(buf[i * 2 + 1]);
      }
    }
    return g;
  }
};

double pico(const Gravacao& g, double de, double ate) {
  double maior = 0.0;
  for (auto i = static_cast<size_t>(de * kSampleRate); i < std::min(g.l.size(), static_cast<size_t>(ate * kSampleRate)); ++i)
    maior = std::max({maior, std::abs(static_cast<double>(g.l[i])), std::abs(static_cast<double>(g.r[i]))});
  return maior;
}

const Ajustes kCurto = {{param::kAmpDecay, 0.1f}, {param::kAmpSustain, 0.0f}, {param::kAmpRelease, 0.02f}};

Ajustes com(Ajustes base, int id, float valor) {
  base.emplace_back(id, valor);
  return base;
}

}  // namespace

CASO("união: o envio próprio do timbre deixa a sala soar depois da nota, e obedece ao volume da faixa") {
  auto cauda = [](float sala, double volume) {
    Conjunto c;
    c.sintese(16, com(kCurto, param::kSendReverb, sala));
    c.manda(Cmd::ChannelControl, 16, volume, static_cast<int>(Control::GainDb));
    c.grava(0.1);
    c.manda(Cmd::LiveStart, 16, 69.0, 1, 0.8);
    const auto g = c.grava(0.8);
    return pico(g, 0.35, 0.8);
  };
  const double seca = cauda(0.0f, 0.0), sala = cauda(0.5f, 0.0), baixa = cauda(0.5f, -20.0);
  std::printf("  depois da nota: %.1f dBFS sem envio, %.1f com envio, %.1f com a faixa a -20 dB\n", medidas::db(seca), medidas::db(sala),
              medidas::db(baixa));
  CONFERE(medidas::db(seca) < -90.0 && medidas::db(sala) > -50.0, "a sala não soou");
  CONFERE(std::abs(medidas::db(baixa) - medidas::db(sala) + 20.0) < 1.0, "a sala não seguiu o volume");
}

CASO("união: na mesma bateria, a palma tem sala e o bumbo não") {
  auto cauda = [](int peca, bool ligada) {
    Conjunto c;
    auto conjunto = Instrument::kit(palco::ajustesDe({}), 0);
    for (const auto& [numero, sala] : {std::pair{36, 0.0f}, std::pair{39, 0.6f}}) {
      KitPiece k;
      k.patch = palco::patchDe(com(kCurto, param::kSendReverb, sala));
      conjunto->setPiece(numero, std::move(k));
    }
    c.poe(0, std::move(conjunto));
    auto s = partitura(1, 1920 * 2);
    s.notes.push_back({0, 60, 0, peca, 0.8f});
    c.motor.loadSong(Score::build(std::move(s)));
    c.manda(Cmd::TrackOn, 0, 0.0, ligada ? 1 : 0);
    c.grava(0.1);
    c.manda(Cmd::SongPlay);
    return pico(c.grava(0.8), 0.35, 0.8);
  };
  const double bumbo = cauda(36, true), palma = cauda(39, true), muda = cauda(39, false);
  std::printf("  depois do golpe: bumbo %.1f dBFS, palma %.1f, palma com a faixa desligada %.1f\n", medidas::db(bumbo), medidas::db(palma),
              medidas::db(muda));
  CONFERE(medidas::db(bumbo) < -90.0 && medidas::db(palma) > -50.0 && medidas::db(muda) < -90.0, "envio da peça errado");
}

CASO("união: instrumento aposentado no meio da nota termina de soar e só então é apagado") {
  static int apagados;
  apagados = 0;
  auto apaga = [](void* p) {
    ++apagados;
    dropInstrument(p);
  };
  {
    Conjunto c;
    auto* a = Instrument::synth(palco::patchDe({{param::kAmpRelease, 0.2f}}), 0).release();
    c.motor.setInstrument(16, a);
    c.manda(Cmd::LiveStart, 16, 60.0, 1, 0.8);
    c.grava(0.2);
    c.sintese(16, {});
    c.motor.retireInstrument(a, apaga);
    const auto presa = c.grava(0.3);
    c.motor.collect();
    CONFERE(apagados == 0 && pico(presa, 0.2, 0.3) > 0.05, "a nota presa parou de soar");
    c.manda(Cmd::LiveRelease, 16, 0.0, 1);
    c.grava(1.5);
    c.motor.collect();
    CONFERE(apagados == 1, "%d apagados depois da nota", apagados);
    auto* b = Instrument::synth(palco::patchDe({}), 0).release();
    c.motor.setInstrument(17, b);
    c.manda(Cmd::LiveStart, 17, 60.0, 2, 0.8);
    c.motor.retireInstrument(b, apaga);
    c.grava(0.05);
  }
  CONFERE(apagados == 2, "quem fecha o motor apaga os que ainda soam: %d", apagados);
}

CASO("união: tocar, trocar de música ou voltar enquanto a anterior some não devolve o volume dela") {
  ScoreSource longa = partitura(1, 480 * 32);
  longa.notes.push_back({0, 480 * 32, 0, 84, 0.8f});  // aguda: 4 ms já mostram o pico dela
  ScoreSource muda = partitura(1, 480 * 32);
  muda.notes.push_back({480 * 16, 480, 0, 84, 0.8f});
  const char* nomes[] = {"trocar", "tocar de novo", "voltar ao começo"};
  for (int caso = 0; caso < 3; ++caso) {
    Conjunto c;
    c.sintese(0, {});
    c.motor.loadSong(Score::build(longa));
    c.manda(Cmd::SongPlay);
    (void)c.grava(1.0);
    const double some = caso == 2 ? 0.040 : 0.300;  // a pausa tem o tempo dela
    c.manda(caso == 2 ? Cmd::SongPause : Cmd::SongStop, 0, some);
    const auto fim = c.grava(some * 0.8);
    const double antes = pico(fim, some * 0.8 - 0.004, 1.0);
    if (caso == 0) {
      c.motor.loadSong(Score::build(muda));
      c.manda(Cmd::SongPlay);
    } else if (caso == 1) {
      c.manda(Cmd::SongPlay);
    } else {
      c.manda(Cmd::SongSeek, 0, 960.0);
    }
    const auto depois = c.grava(0.100);
    const double volta = pico(depois, 0.0, 0.005 + Limiter::kLatency / kSampleRate);
    std::printf("  %s: pico de %.4f antes e de %.4f logo depois\n", nomes[caso], antes, volta);
    CONFERE(volta < antes * 1.05, "%s: %.4f contra %.4f", nomes[caso], volta, antes);
    if (caso == 1) CONFERE(pico(depois, 0.05, 1.0) > 5.0 * antes, "a música não voltou a soar");
  }
}

CASO("união: três faixas de verdade tocam até o fim, sem estourar e sem sobrar som") {
  Conjunto c;
  c.sintese(0, {{palco::osc(0, param::kOscWave), 3.0f},
                {palco::filtro(0, param::kFilterKind), 1.0f},
                {palco::filtro(0, param::kFilterCut), 2000.0f}});
  c.sintese(1, {{param::kMono, 2.0f}, {param::kGlide, 0.05f}});
  auto conjunto = Instrument::kit(palco::ajustesDe({}), 0);
  KitPiece bumbo;
  bumbo.patch = palco::patchDe(
      {{param::kDropSemis, 24.0f}, {param::kDropTime, 0.02f}, {param::kAmpDecay, 0.3f}, {param::kAmpSustain, 0.0f}});
  bumbo.note = 36.0f;
  conjunto->setPiece(36, std::move(bumbo));
  c.poe(2, std::move(conjunto));
  auto s = partitura(3, 1920 * 4);
  for (int i = 0; i < 32; ++i) s.notes.push_back({i * 240, 200, 0, 60 + (i * 7) % 12, 0.8f});
  for (int i = 0; i < 16; ++i) s.notes.push_back({i * 480, 470, 1, 36 + i % 5, 0.8f});
  for (int i = 0; i < 16; ++i) s.notes.push_back({i * 480, 60, 2, 36, 0.9f});
  c.motor.loadSong(Score::build(std::move(s)));
  c.manda(Cmd::SongPlay);
  const auto g = c.grava(8.0);
  const auto fim = c.grava(4.0);
  Snapshot foto;
  c.motor.snapshotAt(c.motor.frames(), foto);
  const double maior = pico(g, 0.0, 8.0);
  std::printf("  pico de %.1f dBFS; depois do fim, %.1f\n", medidas::db(maior), medidas::db(pico(fim, 3.0, 4.0)));
  CONFERE(maior > 0.1 && maior < 0.9, "volume estranho: %.2f", maior);
  CONFERE(pico(fim, 3.0, 4.0) == 0.0 && c.motor.idle() && foto.count == 0, "sobrou som: %d notas", foto.count);
}
