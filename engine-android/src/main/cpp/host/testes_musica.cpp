// Sequenciador: amostra exata, andamento, pular, laços, drop, fim, notas ao vivo, posse de instrumentos e resistência.
#include <cmath>
#include <map>
#include <set>

#include "medidas.h"
#include "palco_musica.h"
#include "teste.h"

using namespace ressoa;
using medidas::db;

namespace {

double maiorDiferenca(const std::vector<float>& a, const std::vector<float>& b, size_t de = 0) {
  double pior = 0.0;
  for (size_t i = de; i < std::min(a.size(), b.size()); ++i) pior = std::max(pior, static_cast<double>(std::abs(a[i] - b[i])));
  return pior;
}

// Quatro compassos com melodia, baixo, camada longa e bateria, passando por todos os recursos da mesa.
ScoreSource completa(double bpm = 131.0) {
  auto s = partitura(4, 1920 * 4, bpm);
  s.tempos.push_back({1920 * 2, bpm * 1.21});
  s.sections = {{0, 1}, {1920 * 2, 6}, {1920 * 3, 1}};
  s.master = {0.4f, 0.5f, 0.75f, 0.35f, 0.4f, 1.0f};
  const auto fixa = [&](size_t t, Control c, float v) { s.tracks[t].fixed[static_cast<size_t>(c)] = v; };
  fixa(0, Control::GainDb, -9.0f);
  fixa(0, Control::Reverb, 0.3f);
  fixa(0, Control::Delay, 0.3f);
  fixa(0, Control::Pan, 0.3f);
  fixa(1, Control::GainDb, -9.0f);
  fixa(1, Control::Drive, 0.4f);
  fixa(1, Control::Duck, 0.7f);
  fixa(1, Control::Mono, 2.0f);
  fixa(2, Control::GainDb, -14.0f);
  fixa(2, Control::Chorus, 0.3f);
  fixa(2, Control::HighPassHz, 150.0f);
  s.tracks[3].drums = true;
  s.lanes.push_back({2, Control::LowPassHz, {{0, 300.0f}, {1920 * 4, 9000.0f}}});
  s.lanes.push_back({0, Control::Pan, {{0, -0.5f}, {1920, 0.5f}, {3840, -0.5f}}});
  const int melodia[] = {60, 64, 67, 72, 71, 67, 64, 62};
  for (int i = 0; i < 32; ++i) s.notes.push_back({i * 240, 200, 0, melodia[i % 8], 0.7f});
  for (int i = 0; i < 16; ++i) s.notes.push_back({i * 480 + 240, 230, 1, 33 + (i / 4) * 2, 0.9f});
  for (int i = 0; i < 2; ++i) s.notes.push_back({i * 3840, 3840, 2, 55 + i * 3, 0.8f});
  for (int i = 0; i < 16; ++i) s.notes.push_back({i * 480, 60, 3, i % 4 == 2 ? 38 : 36, 0.8f});
  return s;
}

// Quatro compassos de uma nota por tempo, em uma sala grande e com muito eco.
ScoreSource emSalaGrande() {
  auto s = partitura(1, 1920 * 4);
  s.master[static_cast<size_t>(MasterParam::ReverbSize)] = 0.9f;
  s.master[static_cast<size_t>(MasterParam::DelayFeedback)] = 0.7f;
  for (const Control envio : {Control::Reverb, Control::Delay}) s.tracks[0].fixed[static_cast<size_t>(envio)] = 0.8f;
  for (int i = 0; i < 16; ++i) s.notes.push_back({i * 480, 240, 0, 60, 0.5f});
  return s;
}

}  // namespace

CASO("a nota sai na amostra exata, com o mesmo som em qualquer tamanho de bloco") {
  Gravacao base;
  for (const int bloco : {64, 1, 17, 480, 1024}) {
    Palco p;
    p.notas->som[3] = Gerador::Som::Estalo;
    p.motor->loadSong(Score::build(completa()));
    p.manda(Cmd::SongPlay);
    Gravacao g;
    p.grava(g, 6 * 48000, bloco);
    if (bloco == 64) base = g;
    const double pior = std::max(maiorDiferenca(g.l, base.l), maiorDiferenca(g.r, base.r));
    std::printf("  bloco de %4d: maior diferença %.1f dBFS\n", bloco, db(pior));
    CONFERE(db(pior) < -110.0, "bloco %d: %.1f dBFS", bloco, db(pior));
  }
  // Sozinha e sem efeitos, a batida tem um único valor diferente de zero: dá para conferir a amostra de cada uma.
  for (const double bpm : {120.0, 131.0, 174.0, 97.3}) {
    auto s = partitura(1, 1920 * 8, bpm);
    s.tracks[0].drums = true;
    std::vector<int64_t> esperado;
    for (int i = 0; i < 64; ++i) {
      const int32_t tique = i * 240 + (i % 3) * 7;
      s.notes.push_back({tique, 60, 0, 42, 0.5f});
      esperado.push_back(std::llround(tique * 60.0 * 48000.0 / (bpm * 480.0)));
    }
    Palco p;
    p.notas->som[0] = Gerador::Som::Estalo;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongPlay);
    const auto achado = estalos(p.grava(1920 * 8 * 60.0 / (bpm * 480.0) + 0.5, 480).l);
    CONFERE(achado == esperado, "%.1f BPM: %zu batidas de %zu, ou fora do lugar", bpm, achado.size(), esperado.size());
    const auto avisos = p.avisos(EventType::NoteOn);
    CONFERE(avisos.size() == esperado.size() && avisos[5].frame == esperado[5] + Limiter::kLatency, "aviso fora da amostra");
  }
}

CASO("andamento no áudio igual ao declarado, com mudança no meio e em três velocidades") {
  for (const double velocidade : {0.5, 1.0, 2.0}) {
    auto s = partitura(2, 1920 * 16, 126.0);
    s.tempos.push_back({1920 * 8, 98.0});
    s.tracks[0].drums = true;
    for (int i = 0; i < 64; ++i) s.notes.push_back({i * 480, 60, 0, 42, 0.5f});
    Palco p;
    p.notas->som[0] = Gerador::Som::Estalo;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongSpeed, 0, velocidade);
    p.manda(Cmd::SongPlay);
    const auto e = estalos(p.grava(36.0 / velocidade, 480).l);
    CONFERE(e.size() == 64, "%zu batidas", e.size());
    if (e.size() != 64) continue;
    const auto bpm = [&](size_t de, size_t ate) {
      return 60.0 * kSampleRate * static_cast<double>(ate - de) / static_cast<double>(e[ate] - e[de]);
    };
    const double antes = bpm(0, 32), depois = bpm(32, 63);
    std::printf("  velocidade %3.0f%%: %.4f e %.4f BPM (pedido %.1f e %.1f)\n", velocidade * 100, antes, depois, 126.0 * velocidade,
                98.0 * velocidade);
    CONFERE(std::abs(antes / (126.0 * velocidade) - 1.0) < 1.0e-5, "%.5f BPM", antes);
    CONFERE(std::abs(depois / (98.0 * velocidade) - 1.0) < 1.0e-5, "%.5f BPM", depois);
  }
  // A velocidade não mexe na altura.
  for (const double velocidade : {0.5, 1.0, 2.0}) {
    auto s = partitura(1, 1920 * 8);
    s.notes.push_back({0, 1920 * 8, 0, 69, 0.5f});
    Palco p;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongSpeed, 0, velocidade);
    p.manda(Cmd::SongPlay);
    const auto g = p.grava(2.0);
    const auto m = medidas::ajusta(g.l, 440.0, 24000, 90000);
    CONFERE(std::abs(m.hz - 440.0) < 0.001, "%.4f Hz a %.0f%%", m.hz, velocidade * 100);
  }
}

CASO("transposição muda a melodia, inclusive a nota que já soa, e não muda a bateria") {
  auto s = partitura(2, 1920 * 4);
  s.tracks[1].drums = true;
  s.notes = {{0, 1920 * 4, 0, 69, 0.5f}, {960, 60, 1, 42, 0.5f}, {1920, 60, 1, 42, 0.5f}};
  Palco p;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  p.grava(0.5);
  p.manda(Cmd::SongTranspose, -12);
  const auto g = p.grava(2.0);
  CONFERE(std::abs(medidas::ajusta(g.l, 220.0, 72000, 95000).hz - 220.0) < 0.05, "%.3f Hz", medidas::ajusta(g.l, 220.0, 72000, 95000).hz);
  for (const auto& r : p.notas->registro) {
    if (r.pedido == Gerador::Pedido::Comeca && r.canal == 1) CONFERE(r.altura == 42.0f, "bateria em %.0f", static_cast<double>(r.altura));
  }
}

CASO("pular para o meio soa igual a chegar lá tocando") {
  const auto monta = [](Palco& p) {
    auto s = completa(120.0);
    s.tempos.resize(1);
    p.notas->som[3] = Gerador::Som::Estalo;
    p.motor->loadSong(Score::build(s));
  };
  for (const double tique : {1920.0, 3000.0, 5500.5}) {
    Palco a, b;
    monta(a);
    monta(b);
    const double segundos = tique / 960.0;
    a.manda(Cmd::SongPlay);
    a.grava(segundos);
    const auto direto = a.grava(2.0);
    b.manda(Cmd::SongSeek, 0, tique);
    b.manda(Cmd::SongPlay);
    const auto pulado = b.grava(2.0);
    const auto rms = [](const std::vector<float>& x, size_t de, size_t ate) {
      double e = 0.0;
      for (size_t i = de; i < ate; ++i) e += static_cast<double>(x[i]) * static_cast<double>(x[i]);
      return std::sqrt(e / static_cast<double>(ate - de));
    };
    // As fases dos senos e as caudas de antes são outras; o volume de cada trecho e o começo de cada nota, não.
    double pior = 0.0;
    for (size_t at = 24000; at + 24000 <= direto.l.size(); at += 24000) {
      pior = std::max(pior, std::abs(db(rms(pulado.l, at, at + 24000) / rms(direto.l, at, at + 24000))));
    }
    std::printf("  tique %.1f: volume por meio segundo difere no máximo %.2f dB\n", tique, pior);
    CONFERE(pior < 1.0, "%.2f dB", pior);
    CONFERE(a.notas->presas() == b.notas->presas(), "%d notas presas contra %d", a.notas->presas(), b.notas->presas());
    const auto fa = a.foto(), fb = b.foto();
    CONFERE(std::abs(a.posicao() - b.posicao()) < 0.02, "tique %.3f contra %.3f", a.posicao(), b.posicao());
    CONFERE(fa.section == fb.section && fa.bar == fb.bar, "seção %d/%d compasso %d/%d", fa.section, fb.section, fa.bar, fb.bar);
  }
  // Sem efeitos nem notas atravessando o ponto, as duas chegadas são iguais bit a bit.
  Palco a, b;
  for (auto* p : {&a, &b}) {
    auto s = partitura(1, 1920 * 4);
    for (int i = 0; i < 16; ++i) s.notes.push_back({i * 480, 240, 0, 60 + i, 0.5f});
    s.lanes.push_back({0, Control::GainDb, {{0, -20.0f}, {1920 * 4, 0.0f}}});
    p->motor->loadSong(Score::build(s));
  }
  a.manda(Cmd::SongPlay);
  a.grava(2.0);
  const auto direto = a.grava(2.0);
  b.manda(Cmd::SongSeek, 0, 1920.0);
  b.manda(Cmd::SongPlay);
  const double pior = maiorDiferenca(direto.l, b.grava(2.0).l, 4800);
  std::printf("  trecho seco: diferença de %.1f dBFS\n", db(pior));
  CONFERE(db(pior) < -60.0, "%.1f dBFS", db(pior));
}

CASO("laço A-B: volta na amostra exata, sem nota presa nem buraco, e a camada longa não é cortada") {
  auto s = partitura(3, 1920 * 8);
  s.tracks[0].drums = true;
  for (int i = 0; i < 32; ++i) s.notes.push_back({i * 480, 60, 0, 42, 0.5f});
  s.notes.push_back({0, 1920 * 8, 1, 57, 0.4f});             // atravessa o laço inteiro
  for (int i = 0; i < 8; ++i) s.notes.push_back({i * 1920 + 960, 1920, 2, 64, 0.4f});  // atravessa a emenda
  Palco p;
  p.notas->som[0] = Gerador::Som::Estalo;
  p.manda(Cmd::TrackOn, 1, 0, 0);
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongLoop, 1920, 0, 3840);
  p.manda(Cmd::SongPlay);
  p.controle(1, Control::GainDb, -100);
  p.controle(2, Control::GainDb, -100);
  const auto e = estalos(p.grava(30.0).l);
  bool certo = e.size() == 60;
  for (size_t i = 0; i < e.size(); ++i) certo = certo && e[i] == static_cast<int64_t>(i) * 24000;
  CONFERE(certo, "%zu batidas, ou fora da grade de 24000 amostras", e.size());
  int comecos = 0;
  for (const auto& r : p.notas->registro) comecos += r.canal == 1 && r.pedido == Gerador::Pedido::Comeca;
  CONFERE(comecos == 1, "a camada longa recomeçou %d vezes", comecos);
  CONFERE(p.notas->presas(1) == 1 && p.notas->presas(2) <= 1, "presas: %d e %d", p.notas->presas(1), p.notas->presas(2));
  // Ao desligar o laço, a música segue até o fim e solta tudo.
  p.manda(Cmd::SongLoop, 0, 0, 0);
  p.grava(14.0);
  CONFERE(p.notas->presas() == 0 && p.motor->events().head() > 0, "%d presas no fim", p.notas->presas());
  CONFERE(p.avisos(EventType::NoteOn).size() == p.avisos(EventType::NoteOff).size(), "começos e fins não batem");
}

CASO("mil voltas em um laço de duração quebrada não atrasam nem uma amostra") {
  auto s = partitura(1, 1920 * 2, 173.0);
  s.tracks[0].drums = true;
  s.notes.push_back({0, 60, 0, 42, 0.5f});
  Palco p;
  p.notas->som[0] = Gerador::Som::Estalo;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongLoop, 0, 0, 480);
  p.manda(Cmd::SongPlay);
  const auto e = estalos(p.grava(1000 * 60.0 / 173.0, 1024).l);
  const double exato = 999 * 60.0 * 48000.0 / 173.0;
  CONFERE(e.size() >= 1000 && std::abs(static_cast<double>(e[999]) - exato) <= 0.5, "volta 1000 em %lld, certo %.2f",
          static_cast<long long>(e.size() >= 1000 ? e[999] : -1), exato);
}

CASO("repetir 1, 2 ou 4 compassos ao vivo entra e sai na virada certa") {
  for (const int compassos : {1, 2, 4}) {
    auto s = partitura(2, 1920 * 12);
    s.tracks[0].drums = true;
    for (int i = 0; i < 48; ++i) s.notes.push_back({i * 480, 60, 0, 42, 0.5f});
    for (int i = 0; i < 6; ++i) s.notes.push_back({i * 3840, 3840, 1, 50 + i, 0.4f});
    Palco p;
    p.notas->som[0] = Gerador::Som::Estalo;
    p.motor->loadSong(Score::build(s));
    p.controle(1, Control::GainDb, -100);
    p.manda(Cmd::SongPlay);
    p.grava(4.7);  // no meio do 3º compasso
    p.manda(Cmd::SongRepeat, compassos);
    p.grava(compassos * 2.0 * 3 - 0.2);  // três voltas, até o meio de um compasso
    p.manda(Cmd::SongRepeat, 0);
    p.grava(24.0);
    std::vector<int> ordem;
    for (const auto& e : p.avisos(EventType::Bar)) ordem.push_back(e.id);
    std::vector<int> certo{0, 1};
    for (int volta = 0; volta < 3; ++volta) {
      for (int c = 0; c < compassos; ++c) certo.push_back(2 + c);
    }
    // A saída foi pedida no meio da quarta volta quando a repetição é curta: ela termina antes de seguir.
    std::string texto;
    for (const int c : ordem) texto += std::to_string(c) + " ";
    std::printf("  %d compasso(s): %s\n", compassos, texto.c_str());
    bool ok = ordem.size() > certo.size();
    for (size_t i = 0; ok && i < certo.size(); ++i) ok = ordem[i] == certo[i];
    const auto batidas = p.avisos(EventType::Beat);
    for (size_t i = 1; ok && i < batidas.size(); ++i) ok = batidas[i].frame - batidas[i - 1].frame == 24000;
    CONFERE(ok, "ordem ou grade errada");
    CONFERE(ordem.back() == 11, "não chegou ao fim: %d", ordem.back());
    CONFERE(p.notas->presas() == 0, "%d presas", p.notas->presas());
  }
}

CASO("soltar o drop espera a virada do compasso e cai no próximo drop") {
  auto s = partitura(1, 1920 * 16);
  s.sections = {{0, 0}, {1920 * 6, 6}, {1920 * 8, 7}, {1920 * 12, 6}};
  for (int i = 0; i < 64; ++i) s.notes.push_back({i * 480, 240, 0, 60, 0.4f});
  Palco p;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  p.grava(3.1);
  p.manda(Cmd::SongDrop);
  p.grava(3.0);  // 6,1 s: um pouco depois do começo do 1º drop
  p.manda(Cmd::SongDrop);
  p.grava(3.0);
  p.manda(Cmd::SongDrop);  // não há outro à frente: volta ao primeiro
  p.grava(2.0);
  std::vector<std::pair<int, int64_t>> achado;
  for (const auto& e : p.avisos(EventType::Bar)) achado.emplace_back(e.id, (e.frame - Limiter::kLatency) / 96000);
  const std::vector<std::pair<int, int64_t>> certo{{0, 0}, {1, 1}, {6, 2}, {7, 3}, {12, 4}, {6, 5}};
  CONFERE(achado == certo, "%zu compassos", achado.size());
  const auto secoes = p.avisos(EventType::Section);
  CONFERE(secoes.size() == 4 && secoes[1].id == 1 && secoes[2].id == 3 && secoes[3].id == 1, "%zu trocas de seção", secoes.size());
  CONFERE(p.foto().section == 1, "seção %d", p.foto().section);
}

CASO("pausar guarda o ponto, retomar segue dele e parar some aos poucos") {
  auto s = partitura(2, 1920 * 8);
  s.tracks[0].drums = true;
  for (int i = 0; i < 32; ++i) s.notes.push_back({i * 480, 60, 0, 42, 0.5f});
  s.notes.push_back({0, 1920 * 8, 1, 45, 0.4f});
  Palco p;
  p.notas->som[0] = Gerador::Som::Estalo;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  // Pausa exatamente na amostra em que a 3ª batida sairia: ela tem que tocar ao retomar, e uma vez só.
  p.grava(1.0, 480);
  p.manda(Cmd::SongPause);
  p.grava(1.0);
  CONFERE(p.notas->presas() == 0 && std::abs(p.foto().tick - 960.0) < 0.05, "parado em %.3f", p.foto().tick);
  CONFERE(p.foto().phase == static_cast<int>(Phase::Paused), "fase %d", p.foto().phase);
  p.manda(Cmd::SongPlay);
  p.grava(0.6);
  int batidas = 0;
  for (const auto& r : p.notas->registro) batidas += r.canal == 0 && r.pedido == Gerador::Pedido::Comeca;
  CONFERE(batidas == 4, "%d batidas", batidas);
  CONFERE(p.notas->presas(1) == 1, "a nota longa não voltou");
  // Mudar de ideia antes de o som sumir não recomeça a nota.
  p.manda(Cmd::SongPause);
  p.grava(0.02);
  p.manda(Cmd::SongPlay);
  p.grava(0.1);
  int longas = 0;
  for (const auto& r : p.notas->registro) longas += r.canal == 1 && r.pedido == Gerador::Pedido::Comeca;
  CONFERE(longas == 2, "%d começos da nota longa", longas);
  p.manda(Cmd::SongStop, 0, 0.5);
  const auto g = p.grava(1.5);
  const double fim = medidas::amplitudeEm(g.l, midiToHz(45), 48000, 72000);
  const double meio = medidas::amplitudeEm(g.l, midiToHz(45), 9600, 16800);
  CONFERE(meio > 0.05 && meio < 0.35 && fim < 1.0e-5, "meio %.4f, fim %.6f", meio, fim);
  CONFERE(p.foto().phase == static_cast<int>(Phase::Stopped) && p.foto().tick == 0.0, "fase %d, tique %.2f", p.foto().phase, p.foto().tick);
}

CASO("pausar leva embora a sala e o eco em meio segundo, e a volta soa inteira") {
  Palco p;
  p.motor->loadSong(Score::build(emSalaGrande()));
  p.manda(Cmd::SongPlay);
  p.grava(2.0);
  p.manda(Cmd::SongPause);
  const auto g = p.grava(1.6);
  const double some = db(pico(g, 0.2, 0.25));
  CONFERE(some > -50.0 && pico(g, 0.52, 1.6) == 0.0, "aos 0,2 s %.1f dBFS, depois de meio segundo %.1f", some, db(pico(g, 0.52, 1.6)));
  CONFERE(p.motor->idle(), "o motor devia estar ocioso");

  // A volta soa como depois de um silêncio que veio sozinho, sem resto da cauda nem nota abafada.
  p.manda(Cmd::SongPlay);
  const auto volta = p.grava(0.05);
  Palco q;
  q.motor->loadSong(Score::build(emSalaGrande()));
  q.manda(Cmd::SongPlay);
  q.grava(1.0);
  q.manda(Cmd::SongStop, 0, 0.05);
  q.grava(20.0);
  CONFERE(q.motor->idle(), "a cauda não acabou sozinha");
  q.manda(Cmd::SongSeek, 0, 1920);
  q.manda(Cmd::SongPlay);
  const auto espera = q.grava(0.05);
  const double a = db(pico(volta, 0.0, 0.05)), b = db(pico(espera, 0.0, 0.05));
  CONFERE(std::abs(a - b) < 0.1, "%.2f e %.2f dBFS", a, b);
}

CASO("quem volta antes de a sala sumir a encontra inteira") {
  Palco p;
  p.motor->loadSong(Score::build(emSalaGrande()));
  p.manda(Cmd::SongPlay);
  p.grava(2.1);
  p.manda(Cmd::SongPause);
  p.grava(0.2);
  p.manda(Cmd::SongPlay);
  // A nota de 2,0 s acaba em 2,25 s e a próxima vem em 2,5: neste intervalo só a sala e o eco soam.
  const double sala = db(pico(p.grava(0.4), 0.33, 0.39));
  CONFERE(sala > -30.0, "%.1f dBFS", sala);
}

CASO("pausar na cauda do fim cala a música, e tocar de novo é do começo") {
  Palco p;
  p.motor->loadSong(Score::build(emSalaGrande()));
  p.manda(Cmd::SongPlay);
  p.grava(8.3);
  CONFERE(p.foto().phase == static_cast<int>(Phase::Ending), "fase %d", p.foto().phase);
  p.manda(Cmd::SongPause);
  const auto g = p.grava(1.6);
  CONFERE(pico(g, 0.0, 0.02) > 0.001 && pico(g, 0.52, 1.6) == 0.0, "%.1f e %.1f dBFS", db(pico(g, 0.0, 0.02)), db(pico(g, 0.52, 1.6)));
  CONFERE(p.motor->idle(), "o motor devia estar ocioso");
  CONFERE(p.foto().phase == static_cast<int>(Phase::Stopped) && p.foto().tick == 0.0, "fase %d, tique %.2f", p.foto().phase, p.foto().tick);
  p.manda(Cmd::SongPlay);
  p.grava(0.1);
  CONFERE(p.foto().tick > 50.0 && p.foto().tick < 100.0, "tique %.1f", p.foto().tick);
}

CASO("volume da música: vale desde a primeira nota e só escala o som") {
  auto s = partitura(1, 1920);
  s.master[static_cast<size_t>(MasterParam::Glue)] = 0.6f;
  s.tracks[0].fixed[static_cast<size_t>(Control::Reverb)] = 0.4f;
  for (int i = 0; i < 4; ++i) s.notes.push_back({i * 480, 400, 0, 60, 0.4f});
  Gravacao g[2];
  for (int k = 0; k < 2; ++k) {
    s.master[static_cast<size_t>(MasterParam::GainDb)] = k == 0 ? 0.0f : -9.0f;
    Palco p;
    p.motor->loadSong(Score::build(s));
    p.manda(Cmd::SongPlay);
    g[k] = p.grava(2.5);
  }
  const float ganho = dbToGain(-9.0f);
  double pior = 0.0;
  for (size_t i = 0; i < g[0].l.size(); ++i) pior = std::max(pior, static_cast<double>(std::abs(g[1].l[i] - g[0].l[i] * ganho)));
  CONFERE(pior < 1.0e-6, "diferença de %.2e", pior);
}

CASO("fim da música: a cauda soa inteira e o aviso vem uma vez só") {
  auto s = partitura(1, 1920);
  s.master[static_cast<size_t>(MasterParam::DelayFeedback)] = 0.5f;
  s.tracks[0].fixed[static_cast<size_t>(Control::Reverb)] = 0.5f;
  s.tracks[0].fixed[static_cast<size_t>(Control::Delay)] = 0.5f;
  for (int i = 0; i < 4; ++i) s.notes.push_back({i * 480, 240, 0, 60, 0.5f});
  Palco p;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  const auto g = p.grava(15.0);
  const auto fins = p.avisos(EventType::SongEnd);
  CONFERE(fins.size() == 1, "%zu avisos", fins.size());
  if (fins.empty()) return;
  const auto quando = static_cast<size_t>(fins[0].frame);
  double depois = 0.0, antes = 0.0;
  for (size_t i = quando; i < g.l.size(); ++i) depois = std::max(depois, static_cast<double>(std::abs(g.l[i])));
  for (size_t i = 100000; i < 110000; ++i) antes = std::max(antes, static_cast<double>(std::abs(g.l[i])));
  std::printf("  última nota em 2,0 s, aviso em %.2f s; pico logo depois da nota %.1f dBFS, depois do aviso %.1f dBFS\n",
              static_cast<double>(quando) / kSampleRate, db(antes), db(depois));
  CONFERE(db(antes) > -45.0 && db(depois) < -78.0, "%.1f e %.1f dBFS", db(antes), db(depois));
  CONFERE(p.foto().phase == static_cast<int>(Phase::Ended), "fase %d", p.foto().phase);
  CONFERE(p.motor->idle(), "o motor devia estar ocioso");
  // Tocar de novo recomeça do zero.
  p.manda(Cmd::SongPlay);
  p.grava(0.1);
  CONFERE(p.foto().tick > 50.0 && p.foto().tick < 100.0, "tique %.1f", p.foto().tick);
}

CASO("contagem de entrada: um clique por tempo e a música começa no lugar") {
  auto s = partitura(1, 1920 * 2);
  s.meters = {{0, 3, 4}};
  s.tracks[0].drums = true;
  s.notes.push_back({0, 60, 0, 42, 0.9f});
  Palco p;
  p.notas->som[0] = Gerador::Som::Estalo;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay, 1);
  p.grava(1.0);
  CONFERE(p.foto().phase == static_cast<int>(Phase::CountIn) && p.foto().tick < 0.0, "fase %d, tique %.1f", p.foto().phase, p.foto().tick);
  p.grava(1.0);
  int64_t nota = -1;
  for (const auto& r : p.notas->registro) {
    if (r.pedido == Gerador::Pedido::Comeca) nota = r.quadro;
  }
  int cliques = 0;
  for (const auto& e : p.avisos(EventType::Beat)) cliques += e.channel == -1;
  CONFERE(nota == 72000 && cliques == 3, "nota em %lld, %d cliques", static_cast<long long>(nota), cliques);
}

CASO("ligar notas: a nova chega antes de a velha ser solta") {
  auto s = partitura(1, 1920);
  s.tracks[0].legato = true;
  s.notes = {{0, 480, 0, 60, 0.5f}, {480, 480, 0, 64, 0.5f}, {960, 480, 0, 67, 0.5f}};
  Palco p;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  p.grava(1.2);
  CONFERE(p.notas->sounding() == 1, "%d vozes: a nota ligada recomeçou", p.notas->sounding());
  p.grava(1.0);
  CONFERE(p.notas->presas() == 0, "%d presas", p.notas->presas());
}

CASO("notas ao vivo: começar, deslizar, curvar, soltar, e não mexem nas faixas") {
  Palco p;
  p.manda(Cmd::LiveStart, 16, 69, 7, 0.5);
  auto g = p.grava(1.0);
  CONFERE(std::abs(medidas::ajusta(g.l, 440.0, 24000, 47000).hz - 440.0) < 0.01, "não é um lá");
  CONFERE(p.foto().count == 1 && p.foto().items[0].channel == 16, "%d na fotografia", p.foto().count);
  p.manda(Cmd::LiveSlide, 16, 81, 7, 0.1);
  g = p.grava(1.0);
  CONFERE(std::abs(medidas::ajusta(g.l, 880.0, 24000, 47000).hz - 880.0) < 0.05, "%.3f Hz", medidas::ajusta(g.l, 880.0, 24000, 47000).hz);
  p.manda(Cmd::LiveBend, 16, 1.0);
  p.manda(Cmd::LiveModulation, 16, 0.7);
  p.grava(0.1);
  CONFERE(p.notas->curva[16] == 1.0f && p.notas->modulacao[16] == 0.7f, "curva %.2f", static_cast<double>(p.notas->curva[16]));
  p.controle(16, Control::GainDb, -20.0);
  p.grava(0.2);
  g = p.grava(0.5);
  CONFERE(std::abs(medidas::amplitudeEm(g.l, midiToHz(82), 0, 24000) - 0.05) < 0.002, "volume do canal");
  p.manda(Cmd::LiveStart, 17, 60, 8, 0.5);
  p.manda(Cmd::LiveStart, 3, 60, 9, 0.5);  // canal de faixa: recusado
  p.grava(0.1);
  CONFERE(p.notas->presas(3) == 0 && p.notas->presas(17) == 1, "canal errado aceito");
  p.manda(Cmd::LiveReleaseAll, 16);
  p.manda(Cmd::LiveRelease, 17, 0.0, 8);
  p.grava(0.2);
  CONFERE(p.notas->presas() == 0 && p.avisos(EventType::NoteOff).size() == 2, "%d presas", p.notas->presas());
}

CASO("nota com hora marcada sai na amostra dela, seja qual for o pedido da saída") {
  for (const int bloco : {96, 480, 1921}) {
    Palco p;
    Rng sorte(7);
    std::vector<int64_t> horas;
    // Uma rajada como a do app: cada batida é pedida até 0,1 s antes, solta a anterior na mesma amostra, e os pedidos chegam em soluços.
    for (int i = 0; i < 40; ++i) horas.push_back(4801 + i * 1800LL + (i * i) % 7);
    Gravacao g;
    for (size_t i = 0; i < horas.size();) {
      while (i < horas.size() && horas[i] < p.motor->frames() + 4800) {
        const int id = static_cast<int>(i) + 1;
        p.manda(Cmd::LiveStart, 16, 60, id, 0.5, horas[i]);
        if (i > 0) p.manda(Cmd::LiveRelease, 16, 0.0, id - 1, 0.0, horas[i]);
        ++i;
      }
      p.grava(g, 1 + static_cast<int64_t>(sorte.next() % 3000), bloco);
    }
    p.grava(g, 9600, bloco);
    const auto comeca = p.avisos(EventType::NoteOn), acaba = p.avisos(EventType::NoteOff);
    CONFERE(comeca.size() == 40 && acaba.size() == 39, "%zu começos e %zu fins", comeca.size(), acaba.size());
    int fora = 0;
    for (size_t i = 0; i < comeca.size(); ++i) fora += comeca[i].frame != horas[i] ? 1 : 0;
    for (size_t i = 0; i < acaba.size(); ++i) fora += acaba[i].frame != horas[i + 1] ? 1 : 0;
    CONFERE(fora == 0, "%d fora da hora, em blocos de %d", fora, bloco);
    CONFERE(p.notas->presas() == 1, "%d presas", p.notas->presas());
  }
}

CASO("soltar antes da hora desmarca a nota, e a espera não deixa a saída fechar") {
  Palco p;
  p.grava(1.5);
  CONFERE(p.motor->idle(), "o motor devia estar ocioso");
  const int64_t agora = p.motor->frames();
  p.manda(Cmd::LiveStart, 16, 60, 1, 0.5, agora + 96000);
  p.manda(Cmd::LiveStart, 16, 64, 2, 0.5, agora + 96000);
  p.manda(Cmd::LiveStart, 17, 67, 3, 0.5, agora + 96000);
  p.manda(Cmd::LiveStart, 18, 72, 4, 0.5, agora + 96000);
  p.grava(1.5);
  CONFERE(!p.motor->idle(), "com nota marcada, ele não está ocioso");
  p.manda(Cmd::LiveRelease, 16, 0.0, 1);
  p.manda(Cmd::LiveReleaseAll, 17);
  p.grava(1.0);
  const auto comeca = p.avisos(EventType::NoteOn);
  CONFERE(comeca.size() == 2 && comeca[0].id == 2 && comeca[1].id == 4, "%zu começos", comeca.size());
  // Uma hora que já passou vale como agora.
  p.manda(Cmd::LiveStart, 16, 60, 5, 0.5, agora);
  p.grava(0.01);
  CONFERE(p.avisos(EventType::NoteOn).size() == 3, "a atrasada não soou");
}

CASO("hora marcada: a conta atravessa a volta dos 32 bits, e quem não tem lugar na fila soa já") {
  for (const int64_t agora : {int64_t{0}, (int64_t{1} << 31) - 100, (int64_t{1} << 32) - 100, (int64_t{7} << 32) + 5}) {
    for (const int64_t falta : {int64_t{-4800}, int64_t{0}, int64_t{1}, int64_t{4800}}) {
      const auto conta = framesUntil(static_cast<int32_t>(agora + falta), agora);
      CONFERE(conta == falta, "%lld em vez de %lld", static_cast<long long>(conta), static_cast<long long>(falta));
    }
  }
  Palco p;
  for (int i = 0; i < 258; ++i) p.manda(Cmd::LiveStart, 16, 60, i + 1, 0.5, 9600);
  p.grava(0.01);
  CONFERE(p.avisos(EventType::NoteOn).size() == 2, "%zu já", p.avisos(EventType::NoteOn).size());
  p.grava(0.3);
  CONFERE(p.avisos(EventType::NoteOn).size() == 258, "%zu no fim", p.avisos(EventType::NoteOn).size());
}

CASO("instrumento aposentado só vai para o lixo quando a última nota acaba") {
  static int apagados = 0;
  apagados = 0;
  int memoria[2] = {0, 0};
  const auto* a = reinterpret_cast<const Instrument*>(&memoria[0]);
  const auto* b = reinterpret_cast<const Instrument*>(&memoria[1]);
  const auto apaga = [](void*) { ++apagados; };
  {
    Palco p;
    p.motor->setInstrument(16, a);
    p.motor->setInstrument(17, a);
    p.manda(Cmd::LiveStart, 16, 60, 1, 0.5);
    p.grava(0.1);
    p.motor->setInstrument(16, b);
    p.motor->retireInstrument(a, apaga);
    p.grava(1.0);
    p.motor->collect();
    CONFERE(apagados == 0, "apagado com a nota soando e outro canal usando");
    p.motor->setInstrument(17, nullptr);
    p.manda(Cmd::LiveRelease, 16, 0.0, 1);
    p.grava(0.1);
    p.motor->collect();
    CONFERE(apagados == 1, "%d apagados depois da nota", apagados);
    p.motor->retireInstrument(b, apaga);  // ainda no canal 16: quem fecha o motor apaga
    p.grava(0.1);
  }
  CONFERE(apagados == 2, "%d apagados ao fechar", apagados);
}

CASO("tela apagada: a música segue, a posição continua certa e o visual não recebe nada") {
  Palco p;
  p.motor->loadSong(Score::build(completa()));
  p.manda(Cmd::SongPlay);
  p.manda(Cmd::Eco, 1);
  const auto g = p.grava(2.0);
  double pico = 0.0;
  for (const float v : g.l) pico = std::max(pico, static_cast<double>(std::abs(v)));
  std::vector<float> l(4800);
  p.motor->history().read(p.motor->frames(), l.data(), nullptr, 4800);
  double guardado = 0.0;
  for (const float v : l) guardado = std::max(guardado, static_cast<double>(std::abs(v)));
  const auto f = p.foto();
  CONFERE(pico > 0.05 && guardado == 0.0 && f.count == 0, "pico %.3f, histórico %.3f, %d itens", pico, guardado, f.count);
  CONFERE(std::abs(f.seconds - 2.0) < 0.01 && f.phase == static_cast<int>(Phase::Playing), "%.3f s", f.seconds);
  p.manda(Cmd::Eco, 0);
  p.grava(0.1);
  CONFERE(p.foto().count > 0, "a fotografia não voltou");
}

CASO("a fotografia diz onde a música estava na amostra ouvida, também no passado") {
  Palco p;
  p.motor->loadSong(Score::build(completa()));
  p.manda(Cmd::SongPlay);
  p.grava(5.0);
  const auto s = Score::build(completa());
  // O andamento sobe 21% no 3º compasso. A fotografia seguinte já traz o novo; até ela, o erro é de poucos tiques.
  const int64_t muda = std::llround(s->samplesAt(3840)) + Limiter::kLatency;
  double pior = 0.0, naMudanca = 0.0;
  for (int64_t quadro = 48000; quadro < 230000; quadro += 61) {
    Snapshot f;
    p.motor->snapshotAt(quadro, f);
    const double aqui = f.tick + static_cast<double>(quadro - f.frame) * f.ticksPerFrame;
    const double erro = std::abs(aqui - s->tickAt(static_cast<double>(quadro - Limiter::kLatency)));
    double& onde = quadro >= muda && quadro < muda + kSnapshotFrames ? naMudanca : pior;
    onde = std::max(onde, erro);
  }
  std::printf("  maior erro da posição: %.4f tique; nos 8 ms da mudança de andamento, %.2f\n", pior, naMudanca);
  CONFERE(pior < 0.01 && naMudanca < 2.0, "%.4f e %.2f tiques", pior, naMudanca);
}

CASO("resistência: 10 mil comandos sorteados sem valor inválido, sem travar e sem nota presa") {
  Palco p;
  Rng sorte(20261223);
  const auto ate = [&](int n) { return static_cast<int>(sorte.next() % static_cast<uint32_t>(n)); };
  std::vector<float> buf(2048);
  std::vector<std::shared_ptr<PcmSource>> arquivos;
  double pico = 0.0;
  bool finito = true;
  for (int i = 0; i < 10000; ++i) {
    switch (ate(30)) {
      case 0: {
        auto s = completa(60.0 + ate(140));
        s.tracks[static_cast<size_t>(ate(4))].legato = ate(2) == 0;
        p.motor->loadSong(ate(8) == 0 ? nullptr : Score::build(s));
        break;
      }
      case 1: case 2: case 3: case 4: p.manda(Cmd::SongPlay, ate(4) == 0 ? 1 : 0); break;
      case 5: p.manda(Cmd::SongPause); break;
      case 6: p.manda(Cmd::SongStop, 0, ate(100) * 0.01); break;
      case 7: case 8: p.manda(Cmd::SongSeek, 0, ate(9000) + 0.3); break;
      case 9: p.manda(Cmd::SongSpeed, 0, 0.3 + ate(20) * 0.1); break;
      case 10: p.manda(Cmd::SongTranspose, ate(30) - 15); break;
      case 11: p.manda(Cmd::SongLoop, ate(8000), 0, ate(8000)); break;
      case 12: p.manda(Cmd::SongRepeat, ate(5)); break;
      case 13: p.manda(Cmd::SongDrop); break;
      case 14: p.manda(Cmd::TrackOn, ate(18) - 1, 0, ate(2)); break;
      case 15: case 16: p.controle(ate(26) - 1, static_cast<Control>(ate(14)), ate(2) == 0 ? ate(200) * 0.01 - 0.5 : ate(20000)); break;
      case 17: p.mestre(static_cast<MasterParam>(ate(8)), ate(100) * 0.01); break;
      case 18: p.saida(static_cast<OutputParam>(ate(7)), ate(200) * 0.1 - 10.0); break;
      case 19: case 20: case 21: {
        const int64_t hora = ate(2) == 0 ? 0 : p.motor->frames() + ate(6000) - 1000;
        p.manda(ate(4) == 0 ? Cmd::LiveRelease : Cmd::LiveStart, 15 + ate(10), ate(128), ate(40), ate(10) * 0.1, hora);
        break;
      }
      case 22: case 23: p.manda(Cmd::LiveRelease, 16 + ate(8), 0, ate(40)); break;
      case 24: p.manda(Cmd::LiveSlide, 16 + ate(8), ate(128), ate(40), 0.1); break;
      case 25: p.manda(Cmd::LiveReleaseAll, 16 + ate(8)); break;
      case 26: p.manda(Cmd::TonePlay, ate(2)); break;
      case 27: p.controle(ate(24), static_cast<Control>(ate(13)), std::nan("")); break;
      case 28: {
        auto a = std::make_shared<PcmSource>(ate(2) == 0 ? 44100 : 48000);
        std::vector<float> x(8000);
        for (auto& v : x) v = sorte.bipolar();
        a->write(x.data(), 4000);
        a->setPlaying(true);
        p.motor->attachFile(ate(3) == 0 ? nullptr : a);
        break;
      }
      default: p.manda(Cmd::Kids, ate(2), 0.5); break;
    }
    const int n = 1 + ate(700);
    p.motor->render(buf.data(), n);
    for (int k = 0; k < n * 2; ++k) {
      finito = finito && std::isfinite(buf[static_cast<size_t>(k)]);
      pico = std::max(pico, static_cast<double>(std::abs(buf[static_cast<size_t>(k)])));
    }
  }
  std::printf("  10 mil comandos em %.0f s de áudio, pico %.2f dBFS\n", static_cast<double>(p.motor->frames()) / kSampleRate, db(pico));
  CONFERE(finito && pico <= 1.0, "pico %.3f", pico);
  p.manda(Cmd::SongStop);
  p.mestre(MasterParam::DelayFeedback, 0.3);  // com 98% de retorno, o eco dura mesmo minutos
  p.manda(Cmd::TonePlay, 0);
  p.motor->attachFile(nullptr);
  for (int c = kTracks; c < kChannels; ++c) p.manda(Cmd::LiveReleaseAll, c);
  p.mestre(MasterParam::DelayBeats, 0.25);
  p.grava(20.0);
  CONFERE(p.notas->presas() == 0 && p.notas->sounding() == 0, "%d presas, %d soando", p.notas->presas(), p.notas->sounding());
  CONFERE(p.motor->idle(), "o motor não sossegou");
}
