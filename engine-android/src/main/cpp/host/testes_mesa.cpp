// Mesa de som: estalos, filtros, distorção, abaixamento, eco no andamento, grave em mono, arquivos do celular e custo.
#include <cmath>
#include <complex>
#include <functional>
#include <thread>

#include "../core/fft.h"
#include "medidas.h"
#include "palco.h"
#include "palco_musica.h"
#include "teste.h"

using namespace ressoa;
using medidas::db;

namespace {

double grauHz(double hz) { return hzToMidi(hz); }

// Uma nota de 60 Hz sem fim em uma faixa, com uma bateria muda na outra.
ScoreSource sustentada(double bpm = 120.0) {
  auto s = partitura(2, 1920 * 40, bpm);
  s.tracks[1].drums = true;
  s.tracks[1].fixed[0] = -100.0f;
  s.notes.push_back({0, 1920 * 40, 0, 60, 0.5f});
  return s;
}

// Resposta da faixa a um único valor diferente de zero, em dB por frequência.
struct Resposta {
  std::vector<std::complex<double>> h;
  explicit Resposta(const std::function<void(ScoreSource::Track&)>& ajusta) : h(1 << 15) {
    auto s = partitura(1, 1920 * 4);
    ajusta(s.tracks[0]);
    s.notes.push_back({0, 60, 0, 60, 0.5f});
    Palco p;
    p.notas->som[0] = Gerador::Som::Estalo;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongPlay);
    const auto g = p.grava(0.8);
    for (size_t i = 0; i < h.size(); ++i) h[i] = static_cast<double>(g.l[i]) / 0.5;
    fft(h, false);
  }
  double em(double hz) const { return db(std::abs(h[static_cast<size_t>(std::lround(hz * static_cast<double>(h.size()) / kSampleRate))])); }
};

}  // namespace

CASO("estalos: mexer em tudo com 60 Hz soando fica abaixo de -80 dBFS acima de 10 kHz") {
  struct Ajuste {
    const char* nome;
    std::function<void(Palco&, bool)> muda;
  };
  const auto controle = [](Control c, double a, double b) { return [=](Palco& p, bool x) { p.controle(0, c, x ? a : b); }; };
  const auto mestre = [](MasterParam c, double a, double b) { return [=](Palco& p, bool x) { p.mestre(c, x ? a : b); }; };
  const auto saida = [](OutputParam c, double a, double b) { return [=](Palco& p, bool x) { p.saida(c, x ? a : b); }; };
  const std::vector<Ajuste> ajustes = {
      {"faixa liga e desliga", [](Palco& p, bool x) { p.manda(Cmd::TrackOn, 0, 0, x ? 0 : 1); }},
      {"ganho", controle(Control::GainDb, -30, 0)},
      {"lado", controle(Control::Pan, -1, 1)},
      {"corta-agudo", controle(Control::LowPassHz, 80, 0)},
      {"corta-agudo em movimento", controle(Control::LowPassHz, 60, 6000)},
      {"corta-grave", controle(Control::HighPassHz, 400, 0)},
      {"corta-grave em movimento", controle(Control::HighPassHz, 30, 300)},
      {"distorção", controle(Control::Drive, 1, 0)},
      {"mono", controle(Control::Mono, 2, 0)},
      {"mono no grave", controle(Control::Mono, 1, 0)},
      {"envio de reverb", controle(Control::Reverb, 1, 0)},
      {"envio de eco", controle(Control::Delay, 0.6, 0)},
      {"envio de chorus", controle(Control::Chorus, 0.6, 0)},
      {"velocidade com eco", [](Palco& p, bool x) { p.controle(0, Control::Delay, 0.5); p.manda(Cmd::SongSpeed, 0, x ? 1.6 : 0.7); }},
      {"tempo do eco", [](Palco& p, bool x) { p.controle(0, Control::Delay, 0.5); p.mestre(MasterParam::DelayBeats, x ? 0.5 : 0.75); }},
      {"cola", mestre(MasterParam::Glue, 1, 0)},
      {"grave em mono", mestre(MasterParam::MonoBass, 1, 0)},
      {"volume da música", mestre(MasterParam::GainDb, 0, -12)},
      {"grave ao vivo", saida(OutputParam::BassDb, 9, -24)},
      {"agudo ao vivo", saida(OutputParam::TrebleDb, 9, -24)},
      {"filtro de DJ", saida(OutputParam::DjFilter, 0.7, -0.7)},
      {"harmônicos para caixinha", saida(OutputParam::BassHarmonics, 1, 0)},
      {"corte da caixinha", saida(OutputParam::SpeakerLowHz, 90, 0)},
      {"ganho da música", saida(OutputParam::MusicGainDb, -24, 0)},
      {"ponto da caixinha",
       [](Palco& p, bool x) {
         p.saida(OutputParam::ShakeHz, x ? 60 : 120);
         p.saida(OutputParam::ShakeDb, x ? 8 : 0);
       }},
      {"pausar e retomar", [](Palco& p, bool x) { p.manda(x ? Cmd::SongPause : Cmd::SongPlay); }},
      {"pausar e retomar com sala e eco",
       [](Palco& p, bool x) {
         p.controle(0, Control::Reverb, 1.0);
         p.controle(0, Control::Delay, 0.6);
         p.manda(x ? Cmd::SongPause : Cmd::SongPlay);
       }},
      {"parar e tocar", [](Palco& p, bool x) { p.manda(x ? Cmd::SongStop : Cmd::SongPlay, 0, x ? 0.05 : 0.0); }},
      {"pular", [](Palco& p, bool x) { p.manda(Cmd::SongSeek, 0, x ? 9600 : 4800); }},
      {"trocar de música", [](Palco& p, bool) { p.motor->loadSong(Score::build(sustentada(90))); p.manda(Cmd::SongPlay); }},
  };
  for (const auto& a : ajustes) {
    Palco p;
    p.notas->curva[0] = static_cast<float>(grauHz(60.0) - 60.0);
    auto s = sustentada();
    s.notes[0].pitch = 60;
    s.tracks[0].fixed[static_cast<size_t>(Control::Bend)] = p.notas->curva[0];
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongPlay);
    p.controle(0, Control::Bend, grauHz(60.0) - 60.0);
    p.manda(Cmd::ChannelControl, 0, grauHz(60.0) - 60.0, static_cast<int>(Control::Bend));
    Gravacao g;
    p.grava(g, 24000);
    for (int volta = 0; volta < 8; ++volta) {
      a.muda(p, volta % 2 == 0);
      p.controle(0, Control::Bend, grauHz(60.0) - 60.0);  // trocar de música zera a curva
      p.grava(g, 11000 + volta * 331);
    }
    const double pior = std::max(medidas::acimaDe(g.l, 10000.0), medidas::acimaDe(g.r, 10000.0));
    std::printf("  %-28s %7.1f dBFS\n", a.nome, pior);
    CONFERE(pior < -80.0, "%s: %.1f dBFS", a.nome, pior);
  }
}

CASO("estalos: automação com degraus e filtro que abre não chia") {
  const std::vector<std::pair<Control, std::vector<ScoreSource::Point>>> faixas = {
      {Control::GainDb, {{0, 0.0f}, {1920, -20.0f}, {1921, 0.0f}, {3840, -6.0f}}},
      {Control::LowPassHz, {{0, 60.0f}, {1920, 12000.0f}, {1921, 60.0f}, {3840, 20000.0f}}},
      {Control::HighPassHz, {{0, 20.0f}, {1920, 2000.0f}, {1921, 20.0f}}},
      {Control::Pan, {{0, -1.0f}, {960, 1.0f}, {961, -1.0f}}},
      {Control::Drive, {{0, 0.0f}, {1920, 1.0f}, {1921, 0.0f}}},
  };
  for (const auto& [alvo, pontos] : faixas) {
    auto s = sustentada();
    s.lanes.push_back({0, alvo, pontos});
    if (alvo == Control::LowPassHz) s.lanes.push_back({0, Control::Resonance, {{0, 0.0f}, {1920, 0.9f}, {1921, 0.0f}}});
    s.lanes.push_back({0, Control::Bend, {{0, static_cast<float>(grauHz(60.0) - 60.0)}}});
    Palco p;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongPlay);
    const auto g = p.grava(4.5);
    const double pior = std::max(medidas::acimaDe(g.l, 10000.0), medidas::acimaDe(g.r, 10000.0));
    std::printf("  controle %d: %.1f dBFS\n", static_cast<int>(alvo), pior);
    CONFERE(pior < -80.0, "%.1f dBFS", pior);
  }
}

CASO("automação: substitui o valor fixo e anda em linha reta, em dB no volume e em oitavas no filtro") {
  // Um compasso dura 2 s. Volume de cada instante, medido em 20 ms de um seno de 800 Hz.
  const auto toca = [](const ScoreSource::Lane& faixa, Control fixo, float valor) {
    auto s = partitura(1, 1920 * 4);
    s.notes.push_back({0, 1920 * 4, 0, 79, 0.5f});
    s.tracks[0].fixed[static_cast<size_t>(Control::Bend)] = static_cast<float>(grauHz(800.0) - 79.0);
    s.tracks[0].fixed[static_cast<size_t>(fixo)] = valor;
    s.lanes.push_back(faixa);
    Palco p;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongPlay);
    p.controle(0, fixo, valor);  // nem o ajuste ao vivo passa por cima
    return p.grava(7.5);
  };
  const auto volume = [](const Gravacao& g, double segundos) {
    const auto meio = static_cast<size_t>(segundos * kSampleRate) + Limiter::kLatency;
    return db(medidas::amplitudeEm(g.l, 800.0, meio - 480, meio + 480) / 0.5);
  };
  const auto ganho = toca({0, Control::GainDb, {{960, -24.0f}, {4800, 0.0f}}}, Control::GainDb, -40.0f);
  std::printf("  volume:");
  for (const double t : {0.5, 1.0, 2.0, 3.0, 4.0, 6.0}) {
    const double certo = std::clamp(-24.0 + (t - 1.0) * 6.0, -24.0, 0.0), medido = volume(ganho, t);
    std::printf("  %.1f s %.2f (%.2f)", t, medido, certo);
    CONFERE(std::abs(medido - certo) < 0.15, "%.1f s: %.2f dB, pedido %.2f", t, medido, certo);
  }
  // De 200 a 3200 Hz são quatro oitavas: no meio do caminho o corte está em 800 Hz, e ali ele tira 3 dB.
  const auto filtro = toca({0, Control::LowPassHz, {{0, 200.0f}, {3840, 3200.0f}}}, Control::LowPassHz, 100.0f);
  std::printf("\n  corta-agudo no meio de quatro oitavas: %.2f dB em 800 Hz\n", volume(filtro, 2.0));
  CONFERE(std::abs(volume(filtro, 2.0) + 3.0) < 0.3 && volume(filtro, 1.0) < -23.0 && std::abs(volume(filtro, 3.5)) < 0.1, "%.2f dB",
          volume(filtro, 2.0));
}

CASO("mesa neutra: a nota sai bit a bit como a voz a fez") {
  auto s = partitura(1, 1920 * 4);
  s.notes.push_back({0, 1920 * 4, 0, 64, 0.5f});
  Palco p;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  const auto g = p.grava(1.0);
  Gerador sozinho;
  sozinho.start({1, 0, 64.0f, 0.5f, 1.0f});
  auto blocos = std::make_unique<Voices>();
  Heard ouvido{};
  size_t erros = 0;
  for (size_t at = 0; at + 64 + Limiter::kLatency < g.l.size(); at += 64) {
    for (auto& b : *blocos) b.clear();
    sozinho.render(*blocos, ouvido, 64, nullptr);
    for (size_t i = 0; i < 64; ++i) erros += (*blocos)[0].l[i] != g.l[at + i + Limiter::kLatency];
  }
  CONFERE(erros == 0, "%zu amostras diferentes", erros);
}

CASO("filtros da faixa: 24 dB por oitava, no lugar certo, com ressonância") {
  const Resposta grave([](ScoreSource::Track& t) { t.fixed[static_cast<size_t>(Control::LowPassHz)] = 1000.0f; });
  const Resposta agudo([](ScoreSource::Track& t) { t.fixed[static_cast<size_t>(Control::HighPassHz)] = 1000.0f; });
  std::printf("  corta-agudo em 1 kHz: 250 Hz %.2f, 1 kHz %.2f, 2 kHz %.1f, 4 kHz %.1f dB\n", grave.em(250), grave.em(1000), grave.em(2000),
              grave.em(4000));
  std::printf("  corta-grave em 1 kHz: 4 kHz %.2f, 1 kHz %.2f, 500 Hz %.1f, 250 Hz %.1f dB\n", agudo.em(4000), agudo.em(1000),
              agudo.em(500), agudo.em(250));
  CONFERE(std::abs(grave.em(250)) < 0.1 && std::abs(grave.em(1000) + 3.0) < 0.2, "%.2f e %.2f", grave.em(250), grave.em(1000));
  CONFERE(std::abs(grave.em(2000) + 24.1) < 0.8 && std::abs(grave.em(4000) - grave.em(2000) + 24.0) < 1.6, "%.1f e %.1f", grave.em(2000),
          grave.em(4000));
  CONFERE(std::abs(agudo.em(4000)) < 0.1 && std::abs(agudo.em(1000) + 3.0) < 0.2, "%.2f e %.2f", agudo.em(4000), agudo.em(1000));
  CONFERE(std::abs(agudo.em(500) + 24.1) < 0.8 && std::abs(agudo.em(250) - agudo.em(500) + 24.0) < 1.0, "%.1f e %.1f", agudo.em(500),
          agudo.em(250));
  const Resposta canta([](ScoreSource::Track& t) {
    t.fixed[static_cast<size_t>(Control::LowPassHz)] = 1000.0f;
    t.fixed[static_cast<size_t>(Control::Resonance)] = 1.0f;
  });
  std::printf("  ressonância no máximo: %.1f dB em 1 kHz, %.1f dB em 100 Hz\n", canta.em(1000), canta.em(100));
  CONFERE(canta.em(1000) - canta.em(100) > 10.0 && canta.em(1000) < 15.0, "%.1f dB", canta.em(1000));
}

CASO("distorção: cria harmônicos, segura o volume e não devolve notas falsas") {
  auto s = partitura(1, 1920 * 4);
  s.tracks[0].fixed[static_cast<size_t>(Control::Drive)] = 0.8f;
  s.tracks[0].fixed[static_cast<size_t>(Control::Bend)] = static_cast<float>(hzToMidi(5000.0) - 108.0);
  s.notes.push_back({0, 1920 * 4, 0, 108, 0.35f});
  Palco p;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  const auto g = p.grava(2.0);
  const double um = medidas::amplitudeEm(g.l, 5000, 24000, 90000), tres = medidas::amplitudeEm(g.l, 15000, 24000, 90000);
  // O 7º harmônico (35 kHz) voltaria em 13 kHz, e o 9º (45 kHz) em 3 kHz.
  const double falsa = std::max(medidas::amplitudeEm(g.l, 13000, 24000, 90000), medidas::amplitudeEm(g.l, 3000, 24000, 90000));
  std::printf("  5 kHz: 3º harmônico %.1f dB, nota falsa mais forte %.1f dB, volume %.1f dB do original\n", db(tres / um), db(falsa / um),
              db(um / 0.35));
  CONFERE(db(tres / um) > -16.0 && db(falsa / um) < -40.0, "%.1f e %.1f dB", db(tres / um), db(falsa / um));
  CONFERE(std::abs(db(um / 0.35)) < 3.0, "%.1f dB", db(um / 0.35));
}

CASO("abaixamento pelo bumbo com a profundidade e o tempo pedidos") {
  for (const double bpm : {120.0, 174.0}) {
    for (const float fundo : {0.35f, 0.7f, 1.0f}) {
      auto s = partitura(3, 1920 * 4, bpm);
      s.tracks[0].fixed[static_cast<size_t>(Control::Duck)] = fundo;
      s.tracks[1].drums = true;
      s.tracks[1].fixed[0] = -100.0f;
      s.tracks[2].fixed[0] = -100.0f;
      s.notes = {{0, 1920 * 4, 0, 107, 0.5f}, {1920, 60, 1, 36, 0.8f}, {2880, 60, 1, 38, 0.8f}, {2880, 60, 2, 36, 0.8f}};
      Palco p;
      p.motor->loadSong(Score::build(s));
      p.manda(Cmd::SongPlay);
      const auto g = p.grava(4.0 * 120.0 / bpm);
      const auto bumbo = static_cast<size_t>(std::llround(4 * 60.0 * kSampleRate / bpm)) + Limiter::kLatency;
      // Volume medido em trechos de 1 ms: o seno de 4 kHz dá quatro ciclos em cada um.
      const auto volume = [&](double ms) {
        const auto at = static_cast<size_t>(static_cast<double>(bumbo) + ms * 48.0);
        double e = 0.0;
        for (size_t i = at; i < at + 48; ++i) e += static_cast<double>(g.l[i]) * static_cast<double>(g.l[i]);
        return std::sqrt(e / 48.0) * std::sqrt(2.0) / 0.5;
      };
      const double volta = std::min(220.0, 0.5 * 60000.0 / bpm);
      const double no = volume(10.0), meio = volume(34.0 + volta * 0.5), fim = volume(34.0 + volta + 2.0), antes = volume(-3.0);
      std::printf("  %.0f BPM, fundo %.2f: antes %.3f, no fundo %.3f, meio da volta %.3f, fim %.3f\n", bpm, static_cast<double>(fundo),
                  antes, no, meio, fim);
      CONFERE(std::abs(no - (1.0 - static_cast<double>(fundo))) < 0.02 && std::abs(antes - 1.0) < 0.02 && std::abs(fim - 1.0) < 0.02,
              "%.3f", no);
      CONFERE(std::abs(meio - (1.0 - static_cast<double>(fundo) * 0.5)) < 0.03, "%.3f", meio);
      CONFERE(p.avisos(EventType::Kick).size() == 1, "caixa, ou nota 36 fora da bateria, contou como bumbo");
    }
  }
}

CASO("eco no tempo da batida, em qualquer andamento e velocidade") {
  struct Caso { double bpm, velocidade, batidas; };
  for (const auto& c : {Caso{120, 1, 0.75}, Caso{128, 1, 0.5}, Caso{90, 1.5, 0.75}, Caso{140, 0.5, 1.0}}) {
    auto s = partitura(1, 1920 * 8, c.bpm);
    s.master[static_cast<size_t>(MasterParam::DelayBeats)] = static_cast<float>(c.batidas);
    s.tracks[0].fixed[static_cast<size_t>(Control::Delay)] = 1.0f;
    s.notes.push_back({1920, 60, 0, 60, 0.8f});
    Palco p;
    p.notas->som[0] = Gerador::Som::Estalo;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongSpeed, 0, c.velocidade);
    p.manda(Cmd::SongPlay);
    const auto g = p.grava(4 * 60.0 / (c.bpm * c.velocidade) + 2.5);
    size_t seco = 0;
    while (std::abs(g.l[seco]) < 0.4f) ++seco;
    size_t eco = seco + 200;
    for (size_t i = seco + 200; i < seco + 120000 && i < g.l.size(); ++i) {
      if (std::abs(g.l[i]) + std::abs(g.r[i]) > std::abs(g.l[eco]) + std::abs(g.r[eco])) eco = i;
    }
    const double pedido = c.batidas * 60.0 * kSampleRate / (c.bpm * c.velocidade);
    std::printf("  %.0f BPM a %.0f%%, %.2f batida: eco em %zu amostras, pedido %.1f\n", c.bpm, c.velocidade * 100, c.batidas, eco - seco,
                pedido);
    CONFERE(std::abs(static_cast<double>(eco - seco) - pedido) < 8.0, "%zu", eco - seco);
  }
}

CASO("grave em mono abaixo de 120 Hz, na saída e na faixa") {
  for (const int modo : {0, 1, 2}) {
    auto s = partitura(1, 1920 * 12);
    if (modo == 0) s.master[static_cast<size_t>(MasterParam::MonoBass)] = 1.0f;
    else s.tracks[0].fixed[static_cast<size_t>(Control::Mono)] = static_cast<float>(modo);
    s.notes.push_back({0, 1920 * 12, 0, 60, 1.0f});
    Palco p;
    p.notas->som[0] = Gerador::Som::Ruido;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongPlay);
    const auto g = p.grava(24.0);
    std::vector<float> soma(g.l.size()), resto(g.l.size());
    for (size_t i = 0; i < g.l.size(); ++i) {
      soma[i] = g.l[i] + g.r[i];
      resto[i] = g.l[i] - g.r[i];
    }
    const auto faixa = [&](const std::vector<float>& x, double de, double ate) {
      double e = 0.0;
      for (size_t at = 48000; at + 65536 <= x.size(); at += 65536) {
        const auto m = medidas::espectro(x, at, 65536);
        for (size_t k = static_cast<size_t>(de * 65536 / kSampleRate); k < static_cast<size_t>(ate * 65536 / kSampleRate); ++k)
          e += m[k] * m[k];
      }
      return 0.5 * db(e);
    };
    const double grave = faixa(resto, 25, 120) - faixa(soma, 25, 120), medio = faixa(resto, 1000, 4000) - faixa(soma, 1000, 4000);
    std::printf("  %s: diferença entre os lados %.1f dB abaixo de 120 Hz, %.1f dB de 1 a 4 kHz\n",
                modo == 0 ? "saída da música" : (modo == 1 ? "faixa, no grave" : "faixa inteira"), grave, medio);
    CONFERE(grave < -40.0 && (modo == 2 ? medio < -100.0 : std::abs(medio) < 1.0), "%.1f e %.1f dB", grave, medio);
  }
}

CASO("ganho e sala da música não mexem no teclado ao vivo nem na área Frequência") {
  Palco p;
  p.motor->loadSong(Score::build(sustentada()));
  p.manda(Cmd::SongPlay);
  p.saida(OutputParam::MusicGainDb, -60.0);
  p.manda(Cmd::LiveStart, 16, 81, 1, 0.3);
  p.manda(Cmd::ToneParam, 0, 300.0, kFreq);
  p.manda(Cmd::ToneParam, 0, 0.3, kGain);
  p.manda(Cmd::Guard);
  p.manda(Cmd::TonePlay, 1);
  const auto g = p.grava(2.0);
  const double musica = medidas::amplitudeEm(g.l, midiToHz(60), 48000, 96000), viva = medidas::amplitudeEm(g.l, 880, 48000, 96000);
  const double tom = medidas::amplitudeEm(g.l, 300, 48000, 96000);
  CONFERE(musica < 0.001 && std::abs(viva - 0.3) < 0.002 && std::abs(tom - 0.3) < 0.002, "%.4f, %.4f e %.4f", musica, viva, tom);
  CONFERE(p.foto().count == 3, "%d itens na fotografia", p.foto().count);
}

CASO("arquivo do celular: conversão de taxa com ruído abaixo de -90 dB") {
  for (const int taxa : {44100, 22050, 32000, 48000, 88200, 96000}) {
    for (const double hz : {997.0, 9000.0, 17000.0}) {
      if (hz > taxa * 0.42) continue;
      auto f = std::make_shared<PcmSource>(taxa, 4.0f);
      std::vector<float> x(static_cast<size_t>(taxa) * 3 * 2);
      for (size_t i = 0; i < x.size() / 2; ++i)
        x[i * 2] = x[i * 2 + 1] = static_cast<float>(0.5 * std::sin(kTwoPi * std::fmod(hz * static_cast<double>(i) / taxa, 1.0)));
      CONFERE(f->write(x.data(), taxa * 3) == taxa * 3, "não coube");
      f->finish();
      f->setPlaying(true);
      Palco p;
      p.motor->attachFile(f);
      const auto g = p.grava(2.9);
      const auto m = medidas::ajusta(g.l, hz, 24000, 120000);
      std::printf("  %5d Hz, seno de %5.0f Hz: ruído %.1f dB, volume %+.3f dB\n", taxa, hz, db(m.resto), db(m.amplitude / 0.5));
      CONFERE(db(m.resto) < -90.0 && std::abs(db(m.amplitude / 0.5)) < 0.05 && std::abs(m.hz - hz) < 0.001, "%.1f dB, %.4f Hz", db(m.resto),
              m.hz);
    }
  }
}

CASO("arquivo do celular: outra thread enche a fila e nenhuma amostra se perde") {
  constexpr int kTotal = 48000 * 20;
  std::vector<float> x(static_cast<size_t>(kTotal) * 2);
  Rng sorte(3);
  for (auto& v : x) v = 0.4f * sorte.bipolar();
  auto f = std::make_shared<PcmSource>(48000, 0.5f);
  Palco p;
  p.motor->attachFile(f);
  f->setPlaying(true);
  std::atomic<int> escritos{0};
  std::thread produtor([&] {
    Rng passo(9);
    int feito = 0;
    while (feito < kTotal) {
      const int n = f->write(&x[static_cast<size_t>(feito) * 2], std::min(kTotal - feito, 1 + static_cast<int>(passo.next() % 3000)));
      feito += n;
      escritos.store(feito);
      if (n == 0) std::this_thread::yield();
    }
    f->finish();
    escritos.store(kTotal + 1);
  });
  Gravacao g;
  std::vector<float> buf(512);
  // O teste roda mais depressa que o tempo real: espera a fila ter o que tocar, como a saída de som esperaria.
  while (!f->ended() && g.l.size() < static_cast<size_t>(kTotal) + 48000) {
    while (escritos.load() <= kTotal && escritos.load() - f->position() < 6000) std::this_thread::yield();
    p.grava(g, 192);
  }
  produtor.join();
  size_t erros = 0;
  for (size_t i = 0; i < static_cast<size_t>(kTotal); ++i)
    erros += g.l[i + Limiter::kLatency] != x[i * 2] || g.r[i + Limiter::kLatency] != x[i * 2 + 1];
  std::printf("  %d quadros, %zu diferentes, fila seca %d vezes\n", kTotal, erros, f->underruns());
  CONFERE(erros == 0 && f->underruns() == 0 && f->ended(), "%zu erros", erros);
}

CASO("ponto da caixinha: reforça o grave em volta dele e deixa o resto como estava") {
  const auto volume = [](double hz, double ponto, double reforco) {
    auto f = std::make_shared<PcmSource>(48000, 3.0f);
    std::vector<float> x(48000 * 2 * 2);
    for (size_t i = 0; i < x.size() / 2; ++i)
      x[i * 2] = x[i * 2 + 1] = static_cast<float>(0.1 * std::sin(kTwoPi * std::fmod(hz * static_cast<double>(i) / 48000.0, 1.0)));
    f->write(x.data(), 48000 * 2);
    f->setPlaying(true);
    Palco p;
    p.saida(OutputParam::ShakeHz, ponto);
    p.saida(OutputParam::ShakeDb, reforco);
    p.motor->attachFile(f);
    const auto g = p.grava(1.8);
    return db(medidas::amplitudeEm(g.l, hz, 24000, 84000) / 0.1);
  };
  for (const double ponto : {48.0, 62.0, 90.0}) {
    const double nele = volume(ponto, ponto, 8.0), acima = volume(ponto * 2.0, ponto, 8.0), voz = volume(1000.0, ponto, 8.0);
    std::printf("  %3.0f Hz: %+.2f dB nele, %+.2f uma oitava acima, %+.2f em 1 kHz\n", ponto, nele, acima, voz);
    CONFERE(std::abs(nele - 8.0) < 0.3 && acima < 3.0 && std::abs(voz) < 0.1, "%.2f, %.2f e %.2f dB", nele, acima, voz);
  }
  CONFERE(std::abs(volume(62.0, 62.0, 0.0)) < 0.001, "com 0 dB o som mudou");
}

CASO("caixa pequena: o ouvido recebe harmônicos, e o visual continua com o grave da música") {
  const auto toca = [](bool pequena, Gravacao& saida, Gravacao& guardado) {
    auto f = std::make_shared<PcmSource>(48000, 3.0f);
    std::vector<float> x(48000 * 2 * 2);
    for (size_t i = 0; i < x.size() / 2; ++i)
      x[i * 2] = x[i * 2 + 1] = static_cast<float>(0.3 * std::sin(kTwoPi * std::fmod(50.0 * static_cast<double>(i) / 48000.0, 1.0)));
    f->write(x.data(), 48000 * 2);
    f->setPlaying(true);
    Palco p;
    if (pequena) {
      p.saida(OutputParam::SpeakerLowHz, 180);
      p.saida(OutputParam::BassHarmonics, 1);
      p.grava(0.5);
    }
    p.motor->attachFile(f);
    saida = p.grava(1.8);
    guardado.l.resize(saida.l.size());
    guardado.r.resize(saida.r.size());
    p.motor->history().read(p.motor->frames(), guardado.l.data(), guardado.r.data(), static_cast<int>(guardado.l.size()));
  };
  Gravacao pura, puraGuardada, ajustada, ajustadaGuardada;
  toca(false, pura, puraGuardada);
  toca(true, ajustada, ajustadaGuardada);
  const auto em = [](const Gravacao& s, double hz) { return db(medidas::amplitudeEm(s.l, hz, 24000, 84000) / 0.3); };
  std::printf("  50 Hz: %.1f dB no ouvido, %.1f no visual; 150 Hz: %.1f no ouvido, %.1f no visual\n", em(ajustada, 50),
              em(ajustadaGuardada, 50), em(ajustada, 150), em(ajustadaGuardada, 150));
  CONFERE(em(ajustada, 50) < -30 && em(ajustada, 150) > -20, "a caixa pequena não recebeu os harmônicos");
  size_t erros = 0;
  for (size_t i = 24000; i < 84000; ++i) erros += ajustadaGuardada.l[i] != pura.l[i] || ajustadaGuardada.r[i] != pura.r[i];
  CONFERE(erros == 0, "%zu amostras do visual diferentes da música", erros);
}

CASO("acerto feito em silêncio já vale inteiro na primeira nota") {
  struct Acerto {
    const char* nome;
    std::function<void(Palco&)> manda;
  };
  const auto saida = [](OutputParam p, double v) { return [p, v](Palco& x) { x.saida(p, v); }; };
  const std::vector<Acerto> acertos{
      {"grave", saida(OutputParam::BassDb, 9)},
      {"agudo", saida(OutputParam::TrebleDb, -9)},
      {"filtro de DJ", saida(OutputParam::DjFilter, -0.5)},
      {"corte da caixinha", saida(OutputParam::SpeakerLowHz, 150)},
      {"harmônicos da caixinha", saida(OutputParam::BassHarmonics, 0.6)},
      {"ponto da caixinha", saida(OutputParam::ShakeDb, 9)},
      {"volume da música", saida(OutputParam::MusicGainDb, -20)},
      {"modo infantil", [](Palco& x) { x.manda(Cmd::Kids, 1, 0.3); }},
  };
  auto s = partitura(1, 1920 * 4);
  s.notes.push_back({0, 1920 * 4, 0, 60, 1.0f});
  for (const auto& a : acertos) {
    const auto toca = [&](double espera) {
      Palco p;
      p.notas->som[0] = Gerador::Som::Ruido;
      p.motor->loadSong(Score::build(s));
      p.grava(0.128);
      a.manda(p);
      if (espera > 0.0) p.grava(espera);
      p.manda(Cmd::SongPlay);
      return p.grava(0.5);
    };
    const auto certo = toca(1.024), agora = toca(0.0);
    double maior = 0.0;
    for (size_t i = 0; i < agora.l.size(); ++i) {
      maior = std::max(maior, static_cast<double>(std::max(std::abs(agora.l[i] - certo.l[i]), std::abs(agora.r[i] - certo.r[i]))));
    }
    std::printf("  %s: diferença de até %.1f dBFS\n", a.nome, db(maior));
    CONFERE(maior < 1.0e-5, "%s ainda estava entrando na primeira nota: %.1f dBFS", a.nome, db(maior));
  }
}

CASO("a música já começa com os acertos dela: a primeira vez é igual à segunda") {
  auto s = partitura(1, 1920);
  s.master[static_cast<size_t>(MasterParam::MonoBass)] = 1.0f;
  s.master[static_cast<size_t>(MasterParam::Glue)] = 1.0f;
  s.master[static_cast<size_t>(MasterParam::GainDb)] = -12.0f;
  s.tracks[0].fixed[static_cast<size_t>(Control::Pan)] = -1.0f;
  s.notes.push_back({0, 960, 0, 36, 1.0f});
  Palco p;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  const auto primeira = p.grava(1.024);
  p.manda(Cmd::SongStop);
  p.grava(4.096);
  p.manda(Cmd::SongPlay);
  const auto segunda = p.grava(1.024);
  double maior = 0.0, pico = 0.0;
  for (size_t i = 0; i < primeira.l.size(); ++i) {
    maior = std::max(maior, static_cast<double>(std::max(std::abs(primeira.l[i] - segunda.l[i]), std::abs(primeira.r[i] - segunda.r[i]))));
    pico = std::max(pico, static_cast<double>(std::abs(primeira.l[i])));
  }
  std::printf("  diferença de até %.1f dBFS, com pico em %.1f\n", db(maior), db(pico));
  CONFERE(pico > 0.01 && maior < 1.0e-5, "a primeira nota saiu diferente: %.1f dBFS", db(maior));
}

CASO("arquivo do celular: pausar, pular e secar não estala, e a posição acompanha") {
  constexpr int kTaxa = 44100;
  auto f = std::make_shared<PcmSource>(kTaxa, 0.5f);
  Palco p;
  p.motor->attachFile(f);
  int64_t arquivo = 0;
  const auto enche = [&](int quadros) {
    std::vector<float> x(static_cast<size_t>(quadros) * 2);
    for (int i = 0; i < quadros; ++i) {
      const auto v = static_cast<float>(0.5 * std::sin(kTwoPi * std::fmod(60.0 * static_cast<double>(arquivo + i) / kTaxa, 1.0)));
      x[static_cast<size_t>(i) * 2] = x[static_cast<size_t>(i) * 2 + 1] = v;
    }
    arquivo += f->write(x.data(), quadros);
  };
  Gravacao g;
  const auto toca = [&](double s, bool alimenta) {
    for (int64_t n = std::llround(s * kSampleRate); n > 0; n -= 192) {
      if (alimenta) enche(f->room());
      p.grava(g, 192);
    }
  };
  enche(f->room());
  f->setPlaying(true);
  toca(1.0, true);
  CONFERE(std::abs(static_cast<double>(f->position()) - kTaxa) < 200.0, "posição %lld", static_cast<long long>(f->position()));
  f->setPlaying(false);
  toca(0.5, true);
  const auto parada = f->position();
  toca(0.5, true);
  CONFERE(f->position() == parada && std::abs(g.l.back()) == 0.0f, "andou parada");
  f->setPlaying(true);
  toca(0.5, true);
  f->flush(kTaxa * 60);
  arquivo = kTaxa * 60;
  toca(1.0, true);
  CONFERE(std::abs(static_cast<double>(f->position()) - kTaxa * 61.0) < 5000.0, "posição %lld", static_cast<long long>(f->position()));
  CONFERE(f->underruns() == 0, "%d", f->underruns());
  toca(1.0, false);  // a decodificação travou
  CONFERE(f->underruns() == 1, "%d", f->underruns());
  toca(1.0, true);
  const double pior = medidas::acimaDe(g.l, 10000.0);
  std::printf("  pior janela: %.1f dBFS\n", pior);
  CONFERE(pior < -80.0, "%.1f dBFS", pior);
  // Passa pelos mesmos controles de saída.
  p.saida(OutputParam::BassDb, -24.0);
  g = {};
  toca(1.5, true);
  const double grave = medidas::amplitudeEm(g.l, 60.0, 24000, 72000);
  CONFERE(db(grave / 0.5) < -20.0, "%.1f dB", db(grave / 0.5));
}

CASO("custo: 16 faixas com todos os efeitos") {
  // Um gerador que quase não custa: aqui só interessa o preço do sequenciador, da mesa e da saída.
  class Barato : public Gerador {
   public:
    Barato() {
      Rng r(2);
      for (auto& v : ruido_) v = 0.05f * r.bipolar();
    }
    void render(std::array<BusBlock, kChannels>& out, std::array<bool, kChannels>& ativo, int n, PieceSends*) override {
      for (size_t c = 0; c < static_cast<size_t>(kTracks); ++c) {
        ativo[c] = true;
        for (size_t i = 0; i < static_cast<size_t>(n); ++i) {
          out[c].l[i] += ruido_[i];
          out[c].r[i] += ruido_[i + 64];
        }
      }
    }
   private:
    std::array<float, 128> ruido_{};
  };
  enum Parte { kDistorcao = 1, kGrave = 2, kAgudo = 4, kEnvios = 8, kMono = 16, kBumbo = 32, kSaida = 64, kTudo = 127 };
  const auto mede = [](int partes) {
    auto s = partitura(16, 1920 * 64);
    const auto tem = [&](int parte) { return (partes & parte) != 0; };
    s.master = {0.6f, 0.4f, 0.75f, 0.4f, tem(kSaida) ? 0.5f : 0.0f, tem(kSaida) ? 1.0f : 0.0f};
    for (int t = 0; t < 16; ++t) {
      auto& f = s.tracks[static_cast<size_t>(t)].fixed;
      if (tem(kDistorcao)) f[static_cast<size_t>(Control::Drive)] = 0.4f;
      if (tem(kGrave)) f[static_cast<size_t>(Control::HighPassHz)] = 100.0f;
      if (tem(kEnvios))
        f[static_cast<size_t>(Control::Reverb)] = f[static_cast<size_t>(Control::Delay)] = f[static_cast<size_t>(Control::Chorus)] = 0.2f;
      if (tem(kBumbo)) f[static_cast<size_t>(Control::Duck)] = 0.5f;
      if (tem(kMono)) f[static_cast<size_t>(Control::Mono)] = 1.0f;
      if (tem(kAgudo)) s.lanes.push_back({t, Control::LowPassHz, {{0, 200.0f}, {1920 * 64, 15000.0f}}});
      if (tem(kAgudo)) s.lanes.push_back({t, Control::GainDb, {{0, -12.0f}, {1920 * 64, 0.0f}}});
    }
    s.tracks[15].drums = true;
    for (int i = 0; i < 1024; ++i) s.notes.push_back({i * 120, 100, i % 16, 60, 0.5f});
    for (int i = 0; i < 256; ++i) s.notes.push_back({i * 480, 100, 15, 36, 0.5f});
    Engine e(std::make_unique<Barato>());
    e.loadSong(Score::build(s));
    Command c;
    c.type = Cmd::SongPlay;
    e.post(c);
    const std::array<double, 6> valores{4.0, 3.0, 0.4, 60.0, 0.7, -3.0};
    for (int p = 0; p < 6 && tem(kSaida); ++p) {
      Command o;
      o.type = Cmd::OutputControl;
      o.b = p;
      o.x = valores[static_cast<size_t>(p)];
      e.post(o);
    }
    std::vector<float> buf(384);
    for (int i = 0; i < 250; ++i) e.render(buf.data(), 192);
    const auto segundo = [&] {
      for (int i = 0; i < 250; ++i) e.render(buf.data(), 192);
    };
    return palco::custo(segundo, 1.0);
  };
  const double nada = mede(0).notas;
  std::printf("  16 faixas sem efeito nenhum: %.0f notas de seno\n", nada);
  const std::pair<const char*, int> partes[] = {{"distorção", kDistorcao}, {"corta-grave", kGrave},  {"corta-agudo em movimento", kAgudo},
                                                {"três envios", kEnvios},  {"mono no grave", kMono}, {"abaixamento", kBumbo},
                                                {"cola e saída", kSaida}};
  for (const auto& [nome, parte] : partes) std::printf("    %-26s +%.0f\n", nome, mede(parte).notas - nada);
  const auto cheio = mede(kTudo);
  std::printf("  tudo ligado nas 16: %.0f notas, %.2f%% de um núcleo agora\n", cheio.notas, cheio.porcento);
  if (!palco::kVerificador) CONFERE(cheio.notas < 180.0 * palco::folga(), "%.0f notas", cheio.notas);
}

CASO("modo infantil: dez dedos fortes param no teto, e ligar, mudar e desligar não estala") {
  for (const double teto : {0.3, 0.5, 1.0}) {
    Palco p;
    p.manda(Cmd::Kids, 1, teto);
    p.grava(0.2);
    for (int i = 0; i < 10; ++i) p.manda(Cmd::LiveStart, kTracks + i % 4, 48.0 + i * 3, i + 1, 1.0);
    const auto g = p.grava(2.0);
    const double pico = db(std::max(medidas::picoVerdadeiro(g.l), medidas::picoVerdadeiro(g.r)));
    std::printf("  teto %.1f: pico verdadeiro %.2f dBTP\n", teto, pico);
    CONFERE(pico <= -1.0 + db(teto), "%.2f dBTP com teto %.1f", pico, teto);
    CONFERE(pico > -4.0 + db(teto), "%.2f dBTP: o teto abaixou mais do que devia", pico);
  }
  Palco p;
  for (int i = 0; i < 4; ++i) p.manda(Cmd::LiveStart, kTracks, 45.0 + i * 7, i + 1, 0.9);
  Gravacao g;
  p.grava(g, 24000);
  for (const double teto : {0.5, 0.2, 0.9}) {
    p.manda(Cmd::Kids, 1, teto);
    p.grava(g, 12000);
  }
  p.manda(Cmd::Kids, 0, 0.0);
  p.grava(g, 12000);
  g.l.erase(g.l.begin(), g.l.begin() + 12000);
  const double chiado = medidas::acimaDe(g.l, 10000.0);
  std::printf("  acima de 10 kHz nas trocas: %.1f dBFS\n", chiado);
  CONFERE(chiado < -80.0, "%.1f dBFS", chiado);
}
