// Medidor de volume e de pico verdadeiro, conferidos contra o filtro ebur128 do ffmpeg.
#include <unistd.h>

#include <cmath>
#include <complex>
#include <cstdio>
#include <string>

#include "../core/fft.h"
#include "../core/loudness.h"
#include "medidas.h"
#include "palco_musica.h"
#include "teste.h"

using namespace ressoa;
using medidas::db;

namespace {

struct Medida {
  double integrado = 0.0, momentaneo = 0.0, curto = 0.0, pico = -200.0;
};

// O arquivo vai em ponto flutuante cru, para o ffmpeg ler exatamente as mesmas amostras.
Medida ffmpeg(const Gravacao& g) {
  char nome[] = "/tmp/ressoa_volume_XXXXXX";
  const int fd = mkstemp(nome);
  std::FILE* f = fdopen(fd, "wb");
  for (size_t i = 0; i < g.l.size(); ++i) {
    const float quadro[2] = {g.l[i], g.r[i]};
    std::fwrite(quadro, sizeof quadro, 1, f);
  }
  std::fclose(f);
  const std::string comando = std::string("ffmpeg -nostdin -hide_banner -loglevel error -f f32le -ar 48000 -ac 2 -i ") + nome +
                              " -af ebur128=peak=true:framelog=quiet:metadata=1,ametadata=mode=print:file=- -f null - 2>&1";
  Medida m;
  std::FILE* saida = popen(comando.c_str(), "r");
  char linha[256];
  while (std::fgets(linha, sizeof linha, saida) != nullptr) {
    double v = 0.0;
    if (std::sscanf(linha, "lavfi.r128.I=%lf", &v) == 1) m.integrado = v;
    else if (std::sscanf(linha, "lavfi.r128.M=%lf", &v) == 1) m.momentaneo = v;
    else if (std::sscanf(linha, "lavfi.r128.S=%lf", &v) == 1) m.curto = v;
    else if (std::sscanf(linha, "lavfi.r128.true_peaks_ch0=%lf", &v) == 1 || std::sscanf(linha, "lavfi.r128.true_peaks_ch1=%lf", &v) == 1)
      m.pico = std::max(m.pico, db(v));
  }
  pclose(saida);
  std::remove(nome);
  return m;
}

void compara(const char* nome, const Gravacao& g, bool pico = true) {
  LoudnessMeter medidor;
  // Em pedaços quebrados, como chegam de um motor de verdade.
  for (size_t at = 0; at < g.l.size();) {
    const auto n = static_cast<int>(std::min<size_t>(g.l.size() - at, 777));
    medidor.add(&g.l[at], &g.r[at], n);
    at += static_cast<size_t>(n);
  }
  const auto certo = ffmpeg(g);
  const double i = static_cast<double>(medidor.integrated()), m = static_cast<double>(medidor.momentary()),
               s = static_cast<double>(medidor.shortTerm());
  const double p = static_cast<double>(medidor.truePeakDb());
  std::printf("  %-22s integrado %6.2f (%6.2f)  0,4 s %6.2f (%6.2f)  3 s %6.2f (%6.2f)  pico %6.2f (%6.2f)\n", nome, i, certo.integrado, m,
              certo.momentaneo, s, certo.curto, p, certo.pico);
  CONFERE(certo.integrado < 0.0, "o ffmpeg não mediu nada");
  CONFERE(std::abs(i - certo.integrado) < 0.1, "integrado: %.3f contra %.3f", i, certo.integrado);
  CONFERE(std::abs(m - certo.momentaneo) < 0.1, "momentâneo: %.3f contra %.3f", m, certo.momentaneo);
  CONFERE(std::abs(s - certo.curto) < 0.1, "curto prazo: %.3f contra %.3f", s, certo.curto);
  if (pico) CONFERE(std::abs(p - certo.pico) < 0.1, "pico: %.3f contra %.3f", p, certo.pico);
}

Gravacao seno(double hz, double amplitude, double segundos, double fase = 0.0) {
  Gravacao g;
  for (int64_t i = 0; i < std::llround(segundos * kSampleRate); ++i) {
    g.l.push_back(static_cast<float>(amplitude * std::sin(kTwoPi * std::fmod(hz * static_cast<double>(i) / kSampleRate + fase, 1.0))));
  }
  g.r = g.l;
  return g;
}

}  // namespace

CASO("volume: igual ao ffmpeg em seno, ruído e música com pausas") {
  // A norma define: um seno de 997 Hz a 0 dBFS em um só lado mede -3,01 LUFS.
  auto referencia = seno(997.0, 1.0, 5.0);
  std::fill(referencia.r.begin(), referencia.r.end(), 0.0f);
  LoudnessMeter medidor;
  medidor.add(referencia.l.data(), referencia.r.data(), static_cast<int>(referencia.l.size()));
  std::printf("  referência da norma: %.3f LUFS (certo: -3,01)\n", static_cast<double>(medidor.integrated()));
  CONFERE(std::abs(static_cast<double>(medidor.integrated()) + 3.01) < 0.02, "%.3f", static_cast<double>(medidor.integrated()));

  compara("seno de 1 kHz", seno(1000.0, 0.1, 10.0));
  compara("seno de 60 Hz", seno(60.0, 0.5, 10.0));
  Gravacao ruido;
  Rng sorte(4);
  for (int i = 0; i < 48000 * 10; ++i) {
    ruido.l.push_back(0.3f * sorte.bipolar());
    ruido.r.push_back(0.2f * sorte.bipolar());
  }
  // Acima de 22 kHz nenhum filtro de 4 vezes a taxa lê o pico direito (o do ffmpeg erra mais): aqui só o volume vale.
  compara("ruído branco", ruido, false);

  // Trechos fortes, fracos e mudos: é aqui que os dois portões fazem diferença.
  auto s = partitura(3, 1920 * 12);
  s.master = {0.5f, 0.5f, 0.75f, 0.35f, 0.4f, 0.0f};
  s.tracks[0].fixed[static_cast<size_t>(Control::Reverb)] = 0.3f;
  s.tracks[1].fixed[static_cast<size_t>(Control::Drive)] = 0.5f;
  s.tracks[2].drums = true;
  for (int i = 0; i < 24; ++i) s.notes.push_back({i * 240, 220, 0, 60 + (i * 7) % 24, 0.5f});
  for (int i = 0; i < 12; ++i) s.notes.push_back({1920 * 3 + i * 480, 400, 1, 36 + i % 5, 0.4f});
  for (int i = 0; i < 40; ++i) s.notes.push_back({1920 * 5 + i * 120, 100, 2, 42, 0.03f});
  for (int i = 0; i < 8; ++i) s.notes.push_back({1920 * 11 + i * 240, 200, 0, 72, 0.6f});
  Palco p;
  p.notas->som[2] = Gerador::Som::Ruido;
  p.motor->loadSong(Score::build(s));
  p.manda(Cmd::SongPlay);
  compara("música com pausas", p.grava(26.0));
}

CASO("pico verdadeiro: a até 0,1 dB do valor exato e do ffmpeg em ruído até 20 kHz") {
  constexpr size_t kN = 1 << 18, kVezes = 4;
  for (const uint32_t semente : {4u, 5u, 6u}) {
    std::vector<std::complex<double>> x(kN), fino(kN * kVezes);
    Rng sorte(semente);
    for (auto& v : x) v = 0.3 * static_cast<double>(sorte.bipolar());
    fft(x, false);
    for (size_t k = 0; k < kN; ++k) {
      const size_t dobra = std::min(k, kN - k);
      if (static_cast<double>(dobra) * kSampleRate / static_cast<double>(kN) > 20000.0) x[k] = 0.0;
      // Encher de zeros o meio do espectro é a interpolação perfeita, sem filtro nenhum para errar.
      fino[k < kN / 2 ? k : kN * (kVezes - 1) + k] = x[k] * static_cast<double>(kVezes);
    }
    fft(x, true);
    fft(fino, true);
    double exato = 0.0;
    for (const auto& v : fino) exato = std::max(exato, std::abs(v.real()));
    Gravacao g;
    for (const auto& v : x) g.l.push_back(static_cast<float>(v.real()));
    g.r = g.l;
    LoudnessMeter medidor;
    medidor.add(g.l.data(), g.r.data(), static_cast<int>(kN));
    const double achado = static_cast<double>(medidor.truePeakDb());
    std::printf("  exato %.3f dBTP, medido %.3f\n", db(exato), achado);
    CONFERE(std::abs(achado - db(exato)) < 0.1, "%.3f contra %.3f", achado, db(exato));
    compara("ruído até 20 kHz", g);
  }
}

CASO("pico verdadeiro: acha o que se esconde entre as amostras") {
  // Um quarto da taxa, com 45 graus de fase: todas as amostras param em 0,707 e a onda chega a 1.
  for (const auto& [hz, fase] : {std::pair{12000.0, 0.125}, std::pair{997.0, 0.0}, std::pair{6000.0, 0.0625}, std::pair{9500.0, 0.3}}) {
    const auto g = seno(hz, 0.5, 2.0, fase);
    // Entrada suave: ligar o seno de repente criaria um pico só dele.
    LoudnessMeter meio;
    std::vector<float> entra(g.l);
    for (size_t i = 0; i < 9600; ++i) entra[i] *= smoothstep(static_cast<float>(i) / 9600.0f);
    meio.add(entra.data(), entra.data(), static_cast<int>(entra.size()));
    const double achado = static_cast<double>(meio.truePeakDb());
    std::printf("  %5.0f Hz: %.3f dBTP (certo: %.3f)\n", hz, achado, db(0.5));
    CONFERE(std::abs(achado - db(0.5)) < 0.1, "%.3f", achado);
  }
}
