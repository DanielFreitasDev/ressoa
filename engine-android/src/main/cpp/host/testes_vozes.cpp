// Vozes de síntese e troca de vozes: afinação, limpeza, movimentos, estalos e custo.
#include <algorithm>
#include <cmath>
#include <complex>
#include <vector>

#include "../core/tone.h"
#include "medidas.h"
#include "palco.h"
#include "teste.h"

using namespace palco;
using medidas::db;

namespace {

double cents(double medido, double certo) { return 1200.0 * std::log2(medido / certo); }

// Sem envelope nem curva de força no caminho: o som fica parado para ser medido.
Ajustes parado(Ajustes a) {
  a.push_back({param::kAmpAttack, 0.002f});
  a.push_back({param::kAmpSustain, 1.0f});
  return a;
}

Som nota(const Ajustes& ajustes, float altura, double segundos, float forca = 0.8f) {
  Palco p;
  p.sintese(0, ajustes);
  p.toca(0, 1, altura, forca);
  return p.grava(segundos);
}

// Energia fora dos harmônicos de `hz`, em dB abaixo da fundamental. `folga` em cents cobre a desafinação do uníssono.
double foraDosHarmonicos(const std::vector<float>& x, double hz, double folga = 0.0) {
  constexpr size_t n = 1 << 17;
  const double passo = kSampleRate / static_cast<double>(n);
  const auto m = medidas::espectro(x, 24000, n);
  double fundamental = 0.0, fora = 0.0;
  for (size_t k = 8; k < m.size(); ++k) {
    const double f = static_cast<double>(k) * passo;
    const double h = std::max(1.0, std::round(f / hz));
    const double largura = 9.0 * passo + h * hz * (std::exp2(folga / 1200.0) - 1.0);
    if (std::abs(f - h * hz) < largura) {
      if (h == 1.0) fundamental += m[k] * m[k] / 2.0;
    } else {
      fora += m[k] * m[k] / 2.0;
    }
  }
  return 10.0 * std::log10(fora / fundamental);
}

double rms(const std::vector<float>& x, double de, double ate) {
  double e = 0.0;
  const auto a = static_cast<size_t>(de * kSampleRate), b = std::min(x.size(), static_cast<size_t>(ate * kSampleRate));
  for (size_t i = a; i < b; ++i) e += static_cast<double>(x[i]) * static_cast<double>(x[i]);
  return std::sqrt(e / static_cast<double>(b - a));
}

double pico(const Som& s) {
  double p = 0.0;
  for (size_t i = 0; i < s.l.size(); ++i) p = std::max({p, std::abs(static_cast<double>(s.l[i])), std::abs(static_cast<double>(s.r[i]))});
  return p;
}

// Frequência instantânea, por cruzamentos de zero subindo com a posição interpolada: pares (instante, Hz).
std::vector<std::pair<double, double>> alturas(const std::vector<float>& x) {
  std::vector<std::pair<double, double>> out;
  double antes = -1.0;
  for (size_t i = 1; i < x.size(); ++i) {
    if (!(x[i - 1] < 0.0f && x[i] >= 0.0f)) continue;
    const double em = static_cast<double>(i - 1) + static_cast<double>(-x[i - 1] / (x[i] - x[i - 1]));
    if (antes >= 0.0) out.push_back({(em + antes) * 0.5 / kSampleRate, kSampleRate / (em - antes)});
    antes = em;
  }
  return out;
}

const Ajustes kSerra7 = {{osc(0, param::kOscWave), 3.0f},
                         {osc(0, param::kOscUnison), 7.0f},
                         {osc(0, param::kOscDetune), 20.0f},
                         {osc(0, param::kOscSpread), 0.8f}};

}  // namespace

CASO("vozes: afinação de até 0,1 cent em todas as ondas, da nota 21 à 108") {
  double pior = 0.0;
  for (const int onda : {0, 1, 2, 3, 4, 5, 6, 7, kMetalWave}) {
    double daOnda = 0.0;
    for (float altura = 21.0f; altura <= 108.0f; altura += 7.25f) {
      const auto s = nota(parado({{osc(0, param::kOscWave), static_cast<float>(onda)}}), altura, 2.2);
      const double certo = midiToHz(static_cast<double>(altura));
      const double erro = std::abs(cents(medidas::ajusta(s.l, certo, 9600, 105600).hz, certo));
      daOnda = std::max(daOnda, erro);
    }
    std::printf("  onda %2d: pior erro %.4f cent\n", onda, daOnda);
    pior = std::max(pior, daOnda);
  }
  CONFERE(pior <= 0.1, "%.3f cents", pior);
}

CASO("vozes: serra e quadrada agudas ficam 70 dB limpas, com e sem uníssono") {
  for (const int onda : {2, 3, 5}) {
    for (const float altura : {84.0f, 96.0f, 108.0f}) {
      const auto so = nota(parado({{osc(0, param::kOscWave), static_cast<float>(onda)}, {osc(0, param::kOscWidth), 0.3f}}), altura, 4.0);
      const auto sete = nota(parado({{osc(0, param::kOscWave), static_cast<float>(onda)},
                                     {osc(0, param::kOscUnison), 7.0f},
                                     {osc(0, param::kOscDetune), 12.0f},
                                     {osc(0, param::kOscSpread), 1.0f}}),
                             altura, 4.0);
      const double hz = midiToHz(static_cast<double>(altura));
      const double a = foraDosHarmonicos(so.l, hz), b = foraDosHarmonicos(sete.l, hz, 14.0);
      std::printf("  onda %d, %4.0f Hz: sozinha %.1f dB, com 7 cópias %.1f dB\n", onda, hz, a, b);
      CONFERE(a <= -70.0 && b <= -70.0, "%.1f e %.1f dB", a, b);
    }
  }
}

CASO("vozes: FM com as bandas laterais das funções de Bessel") {
  // Portadora em 3000 Hz e moduladora em 170 Hz: nenhuma banda dá a volta em zero nem encosta em outra.
  const auto altura = static_cast<float>(hzToMidi(3000.0));
  const auto razao = static_cast<float>(12.0 * std::log2(170.0 / 3000.0));
  for (const bool volta : {false, true}) {  // na volta, um oscilador de número menor modula o maior
    const int dela = volta ? 1 : 0, dele = volta ? 0 : 1;
    double pior = 0.0;
    for (const double indice : {0.5, 1.0, 2.4, 5.0}) {
      const auto s = nota(parado({{osc(0, param::kOscLevel), 0.0f},
                                  {osc(dela, param::kOscLevel), 1.0f},
                                  {osc(dele, param::kOscSemis), razao},
                                  {fm(dele, dela), static_cast<float>(indice)}}),
                          altura, 2.5);
      const double base = medidas::amplitudeEm(nota(parado({}), altura, 2.5).l, 3000.0, 24000, 120000);
      for (int k = -7; k <= 7; ++k) {
        const double certo = std::abs(std::cyl_bessel_j(static_cast<double>(std::abs(k)), indice));
        const double medido = medidas::amplitudeEm(s.l, 3000.0 + 170.0 * k, 24000, 120000) / base;
        pior = std::max(pior, std::abs(medido - certo));
      }
    }
    std::printf("  %s: maior diferença %.5f da portadora\n", volta ? "menor modula maior" : "maior modula menor", pior);
    CONFERE(pior < 0.002, "%.4f", pior);
  }
}

CASO("vozes: FM em nota aguda perde índice em vez de virar chiado") {
  const auto s = nota(parado({{osc(1, param::kOscSemis), 21.0f}, {fm(1, 0), 8.0f}}), 100.0f, 4.0);
  const double hz = midiToHz(100.0), moduladora = hz * std::exp2(21.0 / 12.0);
  constexpr size_t n = 1 << 17;
  const auto m = medidas::espectro(s.l, 24000, n);
  double total = 0.0, fora = 0.0;
  for (size_t k = 8; k < m.size(); ++k) {
    const double f = static_cast<double>(k) * kSampleRate / static_cast<double>(n);
    bool banda = false;
    for (int b = -12; b <= 12; ++b) banda = banda || std::abs(f - std::abs(hz + b * moduladora)) < 4.0;
    total += m[k] * m[k];
    if (!banda) fora += m[k] * m[k];
  }
  std::printf("  fora das bandas certas: %.1f dB\n", 10.0 * std::log10(fora / total));
  CONFERE(10.0 * std::log10(fora / total) < -40.0, "%.1f dB", 10.0 * std::log10(fora / total));
}

CASO("vozes: envelope chega aonde diz, no tempo que diz") {
  Palco p;
  p.sintese(0, {{param::kAmpAttack, 0.1f},
                {param::kAmpHold, 0.05f},
                {param::kAmpDecay, 0.2f},
                {param::kAmpSustain, 0.5f},
                {param::kAmpRelease, 0.3f},
                {param::kAmpCurve, 0.0f}});
  p.toca(0, 1, static_cast<float>(hzToMidi(4000.0)));
  Som s;
  p.grava(s, 0.6);
  p.solta(0, 1);
  p.grava(s, 0.6);
  // Nível de cada milissegundo em relação ao topo.
  auto em = [&](double t) { return rms(s.l, t - 0.001, t + 0.001) * std::sqrt(2.0) / static_cast<double>(kUnitLevel); };
  const double topo = em(0.12);
  std::printf("  topo %.3f; meio do ataque %.3f, fim da queda %.3f, meio da queda %.3f, meio da soltura %.3f, fim %.6f\n", topo, em(0.05),
              em(0.4), em(0.25), em(0.75), em(0.905));
  CONFERE(std::abs(topo - 1.0) < 0.01, "%.3f", topo);
  CONFERE(std::abs(em(0.05) - 0.5) < 0.02, "%.3f", em(0.05));
  CONFERE(std::abs(em(0.25) - 0.75) < 0.01, "%.3f", em(0.25));
  CONFERE(std::abs(em(0.38) - 0.5) < 0.02 && std::abs(em(0.5) - 0.5) < 0.005, "%.3f", em(0.5));
  CONFERE(std::abs(em(0.75) - 0.25) < 0.01, "%.3f", em(0.75));
  CONFERE(em(0.905) < 1.0e-6, "%.6f", em(0.905));
  CONFERE(p.vozes.sounding() == 0, "%d vozes", p.vozes.sounding());
}

CASO("vozes: a queda do bumbo segue as duas exponenciais") {
  const auto s = nota({{osc(0, param::kOscPhaseMode), 1.0f},
                       {param::kAmpAttack, 0.0f},
                       {param::kDropSemis, 24.0f},
                       {param::kDropTime, 0.04f},
                       {param::kDrop2Semis, 24.0f},
                       {param::kDrop2Time, 0.008f}},
                      33.0f, 0.6);
  double pior = 0.0;
  for (const auto& [t, hz] : alturas(s.l)) {
    const double certo = midiToHz(33.0 + 24.0 * std::exp(-t / 0.04) + 24.0 * std::exp(-t / 0.008));
    // Um ciclo inteiro mede a média da frequência dentro dele; no começo ela cai demais para comparar.
    if (t > 0.012) pior = std::max(pior, std::abs(cents(hz, certo)));
  }
  std::printf("  maior diferença depois de 12 ms: %.1f cents\n", pior);
  CONFERE(pior < 45.0, "%.1f cents", pior);
}

CASO("vozes: cada filtro corta onde diz, na inclinação certa") {
  auto ganho = [](float tipo, double hz, float res = 0.0f) {
    const auto altura = static_cast<float>(hzToMidi(hz));
    const Ajustes a =
        parado({{filtro(0, param::kFilterKind), tipo}, {filtro(0, param::kFilterCut), 1000.0f}, {filtro(0, param::kFilterRes), res}});
    return db(medidas::amplitudeEm(nota(a, altura, 1.0).l, hz, 12000, 45000) / static_cast<double>(kUnitLevel));
  };
  std::printf("  LP12 %.2f e %.1f; HP %.2f e %.1f; BP %.2f; LP24 %.2f e %.1f; notch %.1f dB\n", ganho(1, 1000), ganho(1, 4000),
              ganho(2, 1000), ganho(2, 250), ganho(3, 1000), ganho(5, 1000), ganho(5, 4000), ganho(4, 1000));
  CONFERE(std::abs(ganho(1, 1000) + 3.01) < 0.05 && std::abs(ganho(1, 4000) + 24.4) < 0.6, "LP12");
  CONFERE(std::abs(ganho(2, 1000) + 3.01) < 0.05 && std::abs(ganho(2, 250) + 24.1) < 0.6, "HP");
  CONFERE(std::abs(ganho(3, 1000)) < 0.05, "BP");
  CONFERE(std::abs(ganho(5, 1000) + 3.01) < 0.05 && std::abs(ganho(5, 4000) + 48.8) < 1.2, "LP24");
  CONFERE(ganho(4, 1000) < -40.0, "notch");
  CONFERE(ganho(1, 1000, 1.0f) > 28.0, "ressonância: %.1f", ganho(1, 1000, 1.0f));
}

CASO("vozes: filtros continuam sob controle com corte voando e ressonância no máximo") {
  for (int tipo = 1; tipo <= 6; ++tipo) {
    double maior = 0.0;
    for (const float onda : {3.0f, 8.0f}) {
      for (const float hz : {7.0f, 60.0f, 200.0f}) {
        const auto s = nota({{osc(0, param::kOscWave), onda},
                             {filtro(0, param::kFilterKind), static_cast<float>(tipo)},
                             {filtro(0, param::kFilterCut), 800.0f},
                             {filtro(0, param::kFilterRes), 1.0f},
                             {filtro(0, param::kFilterDrive), 24.0f},
                             {lfoDe(0, param::kLfoShape), 2.0f},
                             {lfoDe(0, param::kLfoHz), hz},
                             {liga(param::kFromLfo0, param::kToCut0), 5.0f}},
                            45.0f, 2.0);
        maior = std::max(maior, pico(s) / static_cast<double>(kUnitLevel));
      }
    }
    std::printf("  tipo %d: pico de %.1f vezes a entrada\n", tipo, maior);
    CONFERE(std::isfinite(maior) && maior < 40.0, "tipo %d: %.1f", tipo, maior);
  }
}

CASO("vozes: a escada canta afinada com a ressonância no máximo") {
  for (const float altura : {33.0f, 45.0f, 57.0f, 69.0f, 81.0f, 93.0f}) {
    // Um ruído quase inaudível acorda o filtro, que acompanha a nota.
    const auto s = nota(parado({{osc(0, param::kOscWave), 8.0f},
                                {osc(0, param::kOscLevel), 0.0005f},
                                {filtro(0, param::kFilterKind), 6.0f},
                                {filtro(0, param::kFilterCut), static_cast<float>(midiToHz(60.0))},
                                {filtro(0, param::kFilterRes), 1.0f},
                                {filtro(0, param::kFilterKey), 1.0f}}),
                        altura, 4.0);
    const double certo = midiToHz(static_cast<double>(altura));
    const auto m = medidas::ajusta(s.l, certo, 96000, 190000);
    std::printf("  %6.1f Hz: %+.2f cents, nível %.1f dB\n", certo, cents(m.hz, certo), db(m.amplitude / static_cast<double>(kUnitLevel)));
    CONFERE(std::abs(cents(m.hz, certo)) < 5.0, "%.2f cents", cents(m.hz, certo));
    CONFERE(db(m.amplitude / static_cast<double>(kUnitLevel)) > -15.0, "não cantou");
  }
}

CASO("vozes: banco modal nas frequências e quedas pedidas") {
  const float razoes[4] = {1.0f, 2.756f, 5.404f, 8.933f}, quedas[4] = {2.0f, 1.0f, 0.5f, 0.3f};
  Ajustes a = parado({{osc(0, param::kOscLevel), 0.0f}, {param::kModalLevel, 1.0f}, {param::kModalKey, 0.0f}});
  for (int k = 0; k < 4; ++k) {
    a.push_back({param::kModalRatio + k, razoes[k]});
    a.push_back({param::kModalGain + k, 0.25f});
    a.push_back({param::kModalDecay + k, quedas[k]});
  }
  const auto s = nota(a, 60.0f, 1.5);
  for (int k = 0; k < 4; ++k) {
    const double hz = midiToHz(60.0) * static_cast<double>(razoes[k]);
    const auto m = medidas::ajusta(s.l, hz, 2400, 12000);
    const double cedo = medidas::amplitudeEm(s.l, hz, 2400, 7200), tarde = medidas::amplitudeEm(s.l, hz, 9600, 14400);
    const double t60 = 60.0 * 0.15 / (db(cedo) - db(tarde));
    std::printf("  parcial %d: %.2f Hz (%+.2f cents), cai 60 dB em %.3f s\n", k + 1, m.hz, cents(m.hz, hz), t60);
    CONFERE(std::abs(cents(m.hz, hz)) < 1.0, "%.2f cents", cents(m.hz, hz));
    CONFERE(std::abs(t60 / static_cast<double>(quedas[k]) - 1.0) < 0.03, "%.3f s", t60);
  }
}

CASO("vozes: corda afinada a 1 cent da nota 28 à 103 e com a queda pedida") {
  double pior = 0.0;
  for (const float brilho : {0.2f, 0.9f}) {
    for (float altura = 28.0f; altura <= 103.0f; altura += 5.3f) {
      const auto s = nota(
          parado(
              {{osc(0, param::kOscLevel), 0.0f}, {param::kStringLevel, 1.0f}, {param::kStringBright, brilho}, {param::kStringDecay, 4.0f}}),
          altura, 2.2);
      const double certo = midiToHz(static_cast<double>(altura));
      const auto m = medidas::ajusta(s.l, certo, 9600, 57600);
      pior = std::max(pior, std::abs(cents(m.hz, certo)));
      const double t60 = 60.0 / (db(medidas::amplitudeEm(s.l, certo, 9600, 33600)) - db(medidas::amplitudeEm(s.l, certo, 57600, 81600)));
      CONFERE(std::abs(cents(m.hz, certo)) < 1.0, "nota %.1f: %.2f cents", static_cast<double>(altura), cents(m.hz, certo));
      if (altura < 90.0f) CONFERE(std::abs(t60 - 4.0) < 0.6, "nota %.1f: T60 de %.2f s", static_cast<double>(altura), t60);
    }
  }
  std::printf("  pior erro %.3f cent\n", pior);
}

CASO("vozes: a rajada repete no espaçamento pedido e só a última tem cauda") {
  const auto s = nota({{osc(0, param::kOscWave), 8.0f},
                       {param::kAmpAttack, 0.0005f},
                       {param::kAmpDecay, 0.15f},
                       {param::kAmpSustain, 0.0f},
                       {param::kBurstCount, 4.0f},
                       {param::kBurstGap, 0.012f},
                       {param::kBurstDecay, 0.003f}},
                      60.0f, 0.4);
  std::vector<double> golpes;
  double antes = 0.0;
  for (size_t i = 0; i + 24 < s.l.size(); i += 24) {  // meio milissegundo por passo
    double e = 0.0;
    for (size_t k = 0; k < 24; ++k) e = std::max(e, std::abs(static_cast<double>(s.l[i + k])));
    const double t = static_cast<double>(i) / kSampleRate;
    if (e > antes * 3.0 && e > 0.03 && (golpes.empty() || t - golpes.back() > 0.005)) golpes.push_back(t);
    antes = e;
  }
  std::printf("  golpes em ms:");
  for (const double g : golpes) std::printf(" %.1f", g * 1000.0);
  std::printf("\n");
  CONFERE(golpes.size() == 4, "%zu golpes", golpes.size());
  for (size_t i = 1; i < golpes.size(); ++i)
    CONFERE(std::abs(golpes[i] - golpes[i - 1] - 0.012) <= 0.001, "%.4f", golpes[i] - golpes[i - 1]);
  CONFERE(rms(s.l, 0.045, 0.055) > 0.2 * rms(s.l, 0.036, 0.039), "a cauda sumiu");
}

CASO("vozes: LFO em batidas segue o andamento e a posição da música") {
  for (const double bpm : {90.0, 140.0}) {
    Palco p;
    p.sintese(0, parado({{lfoDe(0, param::kLfoBeats), 0.5f}, {liga(param::kFromLfo0, param::kToGain), 1.0f}}));
    // A nota começa fora da batida de propósito: o balanço não pode começar com ela.
    p.vozes.setBeat(bpm / 60.0, 10.3);
    p.toca(0, 1, 100.0f);
    const auto s = p.grava(4.0);
    std::vector<float> nivel;
    for (size_t i = 0; i + 48 < s.l.size(); i += 48) {
      float m = 0.0f;
      for (size_t k = 0; k < 48; ++k) m = std::max(m, std::abs(s.l[i + k]));
      nivel.push_back(m);
    }
    // Fase e velocidade do balanço por projeção, em amostras de 1 ms.
    const double voltas = bpm / 60.0 * 2.0;
    std::complex<double> soma = 0.0, vizinha = 0.0;
    for (size_t i = 100; i < nivel.size(); ++i) {
      const double t = (static_cast<double>(i) + 0.5) / 1000.0;
      const double janela = 0.5 - 0.5 * std::cos(kTwoPi * static_cast<double>(i - 100) / static_cast<double>(nivel.size() - 100));
      soma += janela * static_cast<double>(nivel[i]) * std::polar(1.0, -kTwoPi * voltas * t);
      vizinha += janela * static_cast<double>(nivel[i]) * std::polar(1.0, -kTwoPi * voltas * 1.3 * t);
    }
    const double fase = std::arg(soma) / kTwoPi + 0.25, certa = 10.3 * 2.0;
    double erro = fase - certa;
    erro -= std::round(erro);
    std::printf("  %.0f BPM: fase %.4f volta fora da batida\n", bpm, erro);
    CONFERE(std::abs(erro) < 0.01, "%.4f", erro);
    CONFERE(std::abs(soma) > 20.0 * std::abs(vizinha), "não balança a %.2f Hz", voltas);
  }
}

CASO("vozes: arpejo de 8-bit troca de nota no ritmo e subida ocupa a nota inteira") {
  const auto s = nota(parado({{param::kArpCount, 3.0f}, {param::kArpHz, 20.0f}, {param::kArp1, 4.0f}, {param::kArp2, 7.0f}}), 81.0f, 0.6);
  const float passos[3] = {0.0f, 4.0f, 7.0f};
  for (int i = 0; i < 9; ++i) {
    const auto de = static_cast<size_t>((i * 0.05 + 0.01) * kSampleRate);
    const double certo = midiToHz(81.0 + static_cast<double>(passos[i % 3]));
    const double medido = medidas::ajusta(s.l, certo, de, de + 1600).hz;
    CONFERE(std::abs(cents(medido, certo)) < 2.0, "passo %d: %.1f Hz em vez de %.1f", i, medido, certo);
  }
  // A mesma subida em notas de 1 s e de 3 s: a altura no meio é a do meio do caminho.
  for (const float duracao : {1.0f, 3.0f}) {
    Palco p;
    p.sintese(0, parado({{liga(param::kFromProgress, param::kToPitch), 24.0f}}));
    p.toca(0, 1, 60.0f, 0.8f, duracao);
    const auto sobe = p.grava(static_cast<double>(duracao));
    const auto hz = alturas(sobe.l);
    double meio = 0.0;
    for (const auto& [t, f] : hz) {
      if (t <= static_cast<double>(duracao) / 2.0) meio = f;
    }
    std::printf("  subida de %.0f s: %.1f Hz no meio, %.1f Hz no fim\n", static_cast<double>(duracao), meio, hz.back().second);
    CONFERE(std::abs(cents(meio, midiToHz(72.0))) < 10.0 && std::abs(cents(hz.back().second, midiToHz(84.0))) < 15.0, "%.1f e %.1f", meio,
            hz.back().second);
  }
}

CASO("vozes: vogais com os formantes no lugar") {
  // Ruído branco mostra o desenho do filtro inteiro.
  const double certos[5][2] = {{350, 600}, {400, 800}, {650, 1080}, {400, 1700}, {290, 1870}};
  const char* nomes = "UOAEI";
  for (int v = 0; v < 5; ++v) {
    const auto s =
        nota(parado({{osc(0, param::kOscWave), 8.0f}, {param::kVowelMix, 1.0f}, {param::kVowel, static_cast<float>(v)}}), 60.0f, 6.0);
    constexpr size_t n = 4096;
    std::vector<double> media(n / 2);
    for (size_t de = 4800; de + n < s.l.size(); de += n / 2) {
      const auto m = medidas::espectro(s.l, de, n);
      for (size_t k = 0; k < media.size(); ++k) media[k] += m[k] * m[k];
    }
    for (const double hz : certos[v]) {
      size_t alto = 0;
      for (size_t k = static_cast<size_t>(hz * 0.85 * n / kSampleRate); k < static_cast<size_t>(hz * 1.15 * n / kSampleRate) + 1; ++k) {
        if (alto == 0 || media[k] > media[alto]) alto = k;
      }
      const double achado = static_cast<double>(alto) * kSampleRate / n;
      CONFERE(std::abs(achado - hz) < 40.0, "%c: %.0f Hz em vez de %.0f", nomes[v], achado, hz);
    }
  }
}

CASO("vozes: distorção limpa e com o mesmo volume da entrada") {
  for (const auto& [tipo, nome] : {std::pair{1.0f, "tanh"}, {2.0f, "dobra"}, {3.0f, "corte"}}) {
    for (const float forca : {12.0f, 24.0f}) {
      const Ajustes a = parado({{param::kDriveKind, tipo}, {param::kDriveDb, forca}});
      const double limpa = foraDosHarmonicos(nota(a, 57.0f, 4.0).l, midiToHz(57.0));
      const auto s = nota(a, 57.0f, 1.0);
      const double nivel = db(rms(s.l, 0.2, 0.9) * std::sqrt(2.0) / static_cast<double>(kUnitLevel));
      std::printf("  %-5s %2.0f dB: fora dos harmônicos %.1f dB, volume %+.2f dB\n", nome, static_cast<double>(forca), limpa, nivel);
      CONFERE(limpa < -70.0, "%.1f dB", limpa);
      CONFERE(std::abs(nivel) < 0.5, "%.2f dB", nivel);
    }
  }
}

CASO("vozes: nota média com força 0,8 em -18 LUFS e a força na curva combinada") {
  const auto s = nota({}, 60.0f, 3.0);
  const double nivel = lufs(s, 0.5, 3.0);
  const double fraca = db(rms(nota({}, 60.0f, 1.0, 0.4f).l, 0.3, 0.9) / rms(s.l, 0.3, 0.9));
  const double cheia = db(rms(nota({}, 60.0f, 1.0, 1.0f).l, 0.3, 0.9) / rms(s.l, 0.3, 0.9));
  const double insensivel = db(rms(nota({{param::kVelocity, 0.0f}}, 60.0f, 1.0, 0.2f).l, 0.3, 0.9) / rms(s.l, 0.3, 0.9));
  std::printf("  %.2f LUFS; metade da força %.2f dB, força 1 %+.2f dB, sem sensibilidade %+.2f dB\n", nivel, fraca, cheia, insensivel);
  CONFERE(std::abs(nivel + 18.0) < 0.3, "%.2f LUFS", nivel);
  CONFERE(
      std::abs(fraca - db(std::pow(0.5, 1.8))) < 0.05 && std::abs(cheia - db(std::pow(1.25, 1.8))) < 0.05 && std::abs(insensivel) < 0.02,
      "curva");
}

CASO("vozes: estalos abaixo de -80 dBFS acima de 10 kHz com 60 Hz") {
  const auto grave = static_cast<float>(hzToMidi(60.0));
  // O seno sai em 0 dBFS, o pior caso para ouvir uma quina.
  const float cheio = -gainToDb(kUnitLevel);
  auto mede = [](const char* nome, const Som& s) {
    const double pior = std::max(medidas::acimaDe(s.l, 10000.0), medidas::acimaDe(s.r, 10000.0));
    std::printf("  %-28s %.1f dBFS\n", nome, pior);
    CONFERE(pior < -80.0, "%s: %.1f dBFS", nome, pior);
  };
  const Ajustes base = {{param::kGain, cheio}, {param::kAmpAttack, 0.005f}, {param::kAmpRelease, 0.06f}, {param::kGlide, 0.05f}};
  {
    Palco p;
    p.sintese(0, base);
    Som s;
    p.grava(s, 0.05);
    p.toca(0, 1, grave);
    p.grava(s, 0.2);
    p.solta(0, 1);
    p.grava(s, 0.2);
    mede("começar e soltar", s);
  }
  {
    Palco p;
    p.sintese(0, base);
    Som s;
    p.grava(s, 0.05);
    for (int i = 0; i < 12; ++i) {
      p.toca(0, i, grave);
      p.grava(s, 0.0137);
      p.cala(0);
      p.grava(s, 0.011);
    }
    mede("calar no meio", s);
  }
  {
    // 64 notas no volume normal, quase em fase, e outras 40 que entram uma a cada 3 ms, cada uma tirando alguém.
    Palco p;
    const Ajustes normal = {{param::kAmpAttack, 0.005f}};
    p.sintese(0, normal);
    p.sintese(1, normal);
    Som s;
    for (int i = 0; i < VoicePool::kVoices; ++i) p.toca(0, i, grave + static_cast<float>(i % 5) * 0.01f);
    p.grava(s, 0.3);
    CONFERE(p.vozes.sounding() == 64, "%d", p.vozes.sounding());
    for (int i = 0; i < 40; ++i) {
      p.toca(1, 100 + i, grave);
      p.grava(s, 0.0031);
      CONFERE(p.vozes.sounding() <= VoicePool::kSlots, "%d", p.vozes.sounding());
    }
    p.grava(s, 0.2);
    CONFERE(p.vozes.sounding() == 64, "%d", p.vozes.sounding());
    mede("trocar de voz com 64 cheias", s);
  }
  {
    Palco p;
    p.sintese(0, base);
    p.vozes.setLegato(0, true);
    Som s;
    p.grava(s, 0.05);
    p.toca(0, 1, grave);
    p.grava(s, 0.15);
    p.toca(0, 2, grave + 7.0f);
    p.grava(s, 0.15);
    p.toca(0, 3, grave - 5.0f, 0.5f);
    p.grava(s, 0.15);
    p.solta(0, 3);
    p.grava(s, 0.15);
    CONFERE(p.vozes.sounding() == 1, "%d", p.vozes.sounding());
    p.solta(0, 2);
    p.solta(0, 1);
    p.grava(s, 0.2);
    CONFERE(p.vozes.sounding() == 0, "%d", p.vozes.sounding());
    mede("ligar notas", s);
  }
  {
    Palco p;
    p.sintese(0, base);
    Som s;
    p.grava(s, 0.05);
    p.toca(0, 1, grave);
    p.grava(s, 0.1);
    p.desliza(0, 1, grave + 12.0f, 0.03f);
    p.grava(s, 0.1);
    p.desliza(0, 1, grave, 0.0f);
    p.grava(s, 0.1);
    p.vozes.setBend(0, 2.0f);
    p.grava(s, 0.1);
    mede("deslizar e curvar", s);
  }
  {
    Palco p;
    Ajustes a = base;
    a.push_back({liga(param::kFromWheel, param::kToGain), 1.0f});
    a.push_back({filtro(0, param::kFilterKind), 5.0f});
    a.push_back({filtro(0, param::kFilterCut), 100.0f});
    a.push_back({filtro(0, param::kFilterRes), 0.3f});
    a.push_back({liga(param::kFromWheel, param::kToCut0), 5.0f});
    p.sintese(0, a);
    Som s;
    p.vozes.setModulation(0, 1.0f);
    p.grava(s, 0.1);
    p.toca(0, 1, grave);
    p.grava(s, 0.1);
    for (const float m : {0.0f, 1.0f, 0.3f, 0.8f, 0.0f}) {
      p.vozes.setModulation(0, m);
      p.grava(s, 0.07);
    }
    mede("mudar a modulação", s);
  }
  {
    // Dente de serra no volume: o salto do LFO ganha borda.
    Palco p;
    Ajustes a = base;
    a.push_back({lfoDe(0, param::kLfoShape), 3.0f});
    a.push_back({lfoDe(0, param::kLfoHz), 4.0f});
    a.push_back({liga(param::kFromLfo0, param::kToGain), 1.0f});
    p.sintese(0, a);
    Som s;
    p.grava(s, 0.05);
    p.toca(0, 1, grave);
    p.grava(s, 1.0);
    mede("volume em dente de serra", s);
  }
}

CASO("vozes: legato não ataca de novo, desliza no tempo pedido e volta à nota presa") {
  Palco p;
  p.sintese(0, parado({{param::kMono, 2.0f}, {param::kGlide, 0.1f}}));
  Som s;
  p.toca(0, 1, 69.0f);
  p.grava(s, 0.5);
  p.toca(0, 2, 81.0f);
  p.grava(s, 0.5);
  p.solta(0, 2);
  p.grava(s, 0.5);
  auto em = [&](double t) {
    double achado = 0.0;
    for (const auto& [quando, hz] : alturas(s.l)) {
      if (quando <= t) achado = hz;
    }
    return hzToMidi(achado);
  };
  std::printf("  antes %.2f, meio do deslize %.2f, depois %.2f, de volta %.2f\n", em(0.45), em(0.55), em(0.7), em(1.4));
  CONFERE(std::abs(em(0.45) - 69.0) < 0.02 && std::abs(em(0.55) - 75.0) < 0.2 && std::abs(em(0.7) - 81.0) < 0.02 &&
              std::abs(em(1.4) - 69.0) < 0.02,
          "alturas");
  double menor = 1.0;
  for (double t = 0.45; t < 1.4; t += 0.01) menor = std::min(menor, rms(s.l, t, t + 0.01));
  CONFERE(menor > 0.9 * rms(s.l, 0.2, 0.4), "o volume caiu para %.3f", menor / rms(s.l, 0.2, 0.4));
  CONFERE(p.vozes.sounding() == 1, "%d vozes", p.vozes.sounding());
}

CASO("vozes: a fotografia diz id, canal, altura, nível, lado e idade") {
  Palco p;
  p.sintese(3, parado({{param::kPan, 0.5f}, {param::kAmpRelease, 1.0f}}));
  p.toca(3, 42, 69.0f);
  p.vozes.setBend(3, 1.0f);
  p.grava(0.5);
  Snapshot foto;
  p.vozes.describe(foto);
  CONFERE(foto.count == 1, "%d", foto.count);
  const Sounding nota = foto.items[0];
  CONFERE(nota.id == 42 && nota.channel == 3 && nota.shape == 103, "%d %d %d", nota.id, nota.channel, nota.shape);
  CONFERE(std::abs(cents(static_cast<double>(nota.hz), midiToHz(70.0))) < 0.1, "%.3f Hz", static_cast<double>(nota.hz));
  CONFERE(std::abs(nota.level - kUnitLevel) < 0.01f && std::abs(nota.pan - 0.5f) < 0.02f && std::abs(nota.age - 0.5f) < 0.01f,
          "%.3f %.3f %.3f", static_cast<double>(nota.level), static_cast<double>(nota.pan), static_cast<double>(nota.age));
  p.solta(3, 42);
  p.grava(0.1);
  foto.count = 0;
  p.vozes.describe(foto);
  CONFERE(foto.count == 1 && std::abs(foto.items[0].age + 0.6f) < 0.01f, "%.3f", static_cast<double>(foto.items[0].age));
  // Mais notas do que lugares: ficam as mais fortes.
  for (int i = 0; i < 40; ++i) p.toca(3, i, 60.0f, i == 37 ? 1.0f : 0.5f);
  p.grava(0.1);
  foto.count = 0;
  p.vozes.describe(foto);
  bool forte = false;
  for (int i = 0; i < foto.count; ++i) forte = forte || foto.items[static_cast<size_t>(i)].id == 37;
  CONFERE(foto.count == Snapshot::kMax && forte, "%d", foto.count);
}

CASO("vozes: ondas próprias por harmônicos e por desenho") {
  std::array<float, 32> harmonicos{};
  harmonicos[0] = 1.0f;
  harmonicos[2] = 0.5f;
  harmonicos[31] = 0.25f;
  Patch::Tables tabelas;
  tabelas[0] = WaveTable::fromHarmonics(harmonicos.data(), nullptr, 32);
  std::array<float, 64> desenho{};
  for (size_t i = 0; i < desenho.size(); ++i) desenho[i] = std::sin(static_cast<float>(kTwoPi) * 2.0f * static_cast<float>(i) / 64.0f);
  tabelas[1] = WaveTable::fromCycle(desenho.data(), 64);
  Palco p;
  p.sintese(0,
            parado({{osc(0, param::kOscWave), 11.0f},
                    {osc(1, param::kOscWave), 11.0f},
                    {osc(1, param::kOscLevel), 1.0f},
                    {osc(1, param::kOscSemis), 5.0f}}),
            std::move(tabelas));
  p.toca(0, 1, 57.0f);
  const auto s = p.grava(2.0);
  auto em = [&](double hz) { return medidas::amplitudeEm(s.l, hz, 24000, 90000); };
  const double hz = 220.0, outra = 220.0 * std::exp2(5.0 / 12.0);
  std::printf("  3º harmônico %.4f e 32º %.4f do 1º; desenho com %.4f no 2º e %.6f no 1º\n", em(3 * hz) / em(hz), em(32 * hz) / em(hz),
              em(2 * outra) / em(hz), em(outra) / em(hz));
  CONFERE(std::abs(em(3 * hz) / em(hz) - 0.5) < 0.002 && std::abs(em(32 * hz) / em(hz) - 0.25) < 0.002, "harmônicos");
  CONFERE(em(2 * outra) > 100.0 * em(outra), "desenho");
}

CASO("vozes: acento soa mais forte, mais aberto e mais curto") {
  auto som = [](float forca) {
    return nota({{osc(0, param::kOscWave), 3.0f},
                 {filtro(0, param::kFilterKind), 6.0f},
                 {filtro(0, param::kFilterCut), 400.0f},
                 {param::kVelocity, 0.0f},
                 {param::kAmpDecay, 0.4f},
                 {param::kAmpSustain, 0.0f},
                 {param::kAccentAt, 0.9f},
                 {param::kAccentDb, 6.0f},
                 {param::kAccentCut, 1.5f}},
                45.0f, 0.5, forca);
  };
  const auto comum = som(0.85f), forte = som(0.95f);
  const double cedo = db(rms(forte.l, 0.0, 0.05) / rms(comum.l, 0.0, 0.05)),
               tarde = db(rms(forte.l, 0.25, 0.35) / rms(comum.l, 0.25, 0.35));
  auto agudos = [](const Som& s) { return medidas::amplitudeEm(s.l, 1100.0, 240, 4800) / medidas::amplitudeEm(s.l, 110.0, 240, 4800); };
  std::printf("  no começo %+.1f dB, no fim %+.1f dB, décimo harmônico %+.1f dB\n", cedo, tarde, db(agudos(forte) / agudos(comum)));
  CONFERE(cedo > 5.0 && tarde < cedo - 6.0 && db(agudos(forte) / agudos(comum)) > 6.0, "acento fraco");
}

CASO("vozes: na bateria a curva de altura afina só o bumbo") {
  const auto golpe = [](int numero, float curva) {
    Palco p;
    auto conjunto = Instrument::kit(ajustesDe({}), 0);
    KitPiece k;
    k.patch = patchDe(parado({}));
    k.note = 31.0f;
    conjunto->setPiece(numero, std::move(k));
    p.da(0, std::move(conjunto));
    p.vozes.setBend(0, curva);
    p.toca(0, 1, static_cast<float>(numero));
    return p.grava(1.0);
  };
  const double parada = midiToHz(31.0), subida = midiToHz(35.0);
  for (const int numero : {36, 38}) {
    const auto s = golpe(numero, 4.0f);
    const double nova = medidas::amplitudeEm(s.l, subida, 9600, 38400), velha = medidas::amplitudeEm(s.l, parada, 9600, 38400);
    CONFERE(numero == 36 ? nova > 10.0 * velha : velha > 10.0 * nova, "peça %d: %.3f na nota dela, %.3f na da curva", numero, velha, nova);
  }
}

CASO("vozes: cada peça da bateria manda o seu envio, no volume do canal") {
  Palco p;
  auto conjunto = Instrument::kit(ajustesDe({}), 0);
  auto peca = [&](int numero, float sala) {
    KitPiece k;
    k.patch = patchDe({{param::kSendReverb, sala}, {param::kAmpDecay, 0.2f}, {param::kAmpSustain, 0.0f}});
    conjunto->setPiece(numero, std::move(k));
  };
  peca(36, 0.0f);
  peca(39, 0.5f);
  p.da(3, std::move(conjunto));
  std::array<BusBlock, kChannels> canais;
  std::array<bool, kChannels> ativos{};
  std::array<BusBlock, 6> efeitos;
  auto toca = [&](int numero) {
    PieceSends envios;
    envios.music = {efeitos[0].bus(), efeitos[1].bus(), efeitos[2].bus()};
    envios.live = {efeitos[3].bus(), efeitos[4].bus(), efeitos[5].bus()};
    // O volume do canal sobe de 0,25 a 0,5 dentro do bloco.
    envios.from.fill(0.25f);
    envios.to.fill(0.5f);
    double maior = 0.0, som = 0.0, outros = 0.0;
    p.toca(3, numero, static_cast<float>(numero));
    for (int b = 0; b < 50; ++b) {
      for (auto& c : canais) c.clear();
      for (auto& e : efeitos) e.clear();
      p.vozes.render(canais, ativos, kMaxBlock, &envios);
      for (size_t i = 0; i < kMaxBlock; ++i) {
        const float volume = 0.25f + 0.25f * static_cast<float>(i) / static_cast<float>(kMaxBlock - 1);
        const float esperado = numero == 39 ? 0.5f * volume * canais[3].l[i] : 0.0f;
        maior = std::max(maior, std::abs(static_cast<double>(efeitos[0].l[i] - esperado)));
        som = std::max(som, std::abs(static_cast<double>(canais[3].l[i])));
        for (size_t e = 1; e < efeitos.size(); ++e) outros = std::max(outros, std::abs(static_cast<double>(efeitos[e].l[i])));
      }
    }
    CONFERE(som > 0.05, "a peça %d ficou muda", numero);
    CONFERE(maior < 1.0e-6 && outros == 0.0, "peça %d: diferença de %.2g, %.2g nos outros", numero, maior, outros);
    CONFERE(envios.music.reverbFed == (numero == 39) && !envios.live.reverbFed && !envios.music.delayFed, "aviso errado");
    p.vozes.silence(-1);
    p.grava(0.1);
  };
  toca(36);
  toca(39);
  CONFERE(p.vozes.sends(3).reverb == 0.0f && p.vozes.sends(4).reverb == 0.0f, "um conjunto não manda pela faixa");
  p.sintese(4, {{param::kSendDelay, 0.3f}});
  CONFERE(p.vozes.sends(4).delay == 0.3f, "o timbre manda pela faixa");
}

CASO("vozes: 200 conjuntos de parâmetros sorteados, com absurdos no meio, dão som finito") {
  Rng rng(2026);
  double maior = 0.0;
  int mudos = 0;
  for (int k = 0; k < 200; ++k) {
    PatchValues v;
    for (size_t i = 0; i < v.size(); ++i) {
      const auto& spec = patchSpecs()[i];
      v[i] = spec.low + (spec.high - spec.low) * rng.unipolar();
      const uint32_t azar = rng.next() % 60;
      if (azar == 0) v[i] = std::nanf("");
      if (azar == 1) v[i] = INFINITY;
      if (azar == 2) v[i] = -1.0e30f;
      if (azar == 3) v[i] = 1.0e30f;
    }
    v[static_cast<size_t>(osc(0, param::kOscLevel))] = 1.0f;
    v[param::kGain] = 0.0f;
    v[param::kAmpAttack] = 0.01f;
    v[param::kAmpDecay] *= 0.01f;
    Palco p;
    p.da(0, Instrument::synth(Patch::make(v.data(), static_cast<int>(v.size())), 0));
    Som s;
    for (int i = 0; i < 4; ++i) {
      p.toca(0, i, static_cast<float>(12 + rng.next() % 110), rng.unipolar(), rng.unipolar() * 2.0f);
      p.vozes.setModulation(0, rng.unipolar());
      p.vozes.setBend(0, rng.bipolar() * 12.0f);
      p.grava(s, 0.12, 1 + static_cast<int>(rng.next() % 64));
      if (i % 2 == 1) p.solta(0, i);
    }
    double daqui = 0.0;
    bool finito = true;
    for (const auto* x : {&s.l, &s.r}) {
      for (const float a : *x) {
        finito = finito && std::isfinite(a);
        daqui = std::max(daqui, std::abs(static_cast<double>(a)));
      }
    }
    CONFERE(finito, "conjunto %d", k);
    maior = std::max(maior, daqui);
    mudos += daqui < 1.0e-6;
  }
  std::printf("  maior amostra: %.2f; %d mudos\n", maior, mudos);
  CONFERE(maior < 40.0, "%.1f", maior);
  CONFERE(mudos < 20, "%d", mudos);
}

CASO("vozes: a vaga deixada por um timbre toca o próximo como se fosse nova") {
  const auto kFaixa = static_cast<float>(VoiceFilter::BandPass), kEscada = static_cast<float>(VoiceFilter::Ladder);
  const Ajustes cheio = {{osc(0, param::kOscWave), 3.0f}, {osc(1, param::kOscLevel), 0.7f}, {osc(1, param::kOscWave), 2.0f},
                         {filtro(0, param::kFilterKind), kFaixa}, {filtro(0, param::kFilterCut), 6000.0f},
                         {filtro(1, param::kFilterKind), kEscada}, {filtro(1, param::kFilterCut), 300.0f},
                         {filtro(1, param::kFilterRes), 0.7f}, {param::kVowelMix, 1.0f}, {param::kVowel, 2.0f},
                         {param::kDriveKind, 1.0f}, {param::kDriveDb, 24.0f}, {param::kModalLevel, 0.8f},
                         {param::kStringLevel, 0.8f}, {fm(1, 0), 3.0f}, {param::kAmpSustain, 1.0f}};
  const std::vector<std::pair<const char*, Ajustes>> timbres = {
      {"seno liso", {{osc(0, param::kOscWave), 0.0f}}},
      {"serra em uníssono", kSerra7},
      {"serra com um filtro",
       {{osc(0, param::kOscWave), 3.0f}, {filtro(0, param::kFilterKind), 1.0f}, {filtro(0, param::kFilterCut), 900.0f}}},
      {"serra com vogal", {{osc(0, param::kOscWave), 3.0f}, {param::kVowelMix, 1.0f}, {param::kVowel, 0.5f}}},
      {"seno distorcido", {{param::kDriveKind, 1.0f}, {param::kDriveDb, 12.0f}}},
      {"lâminas", {{osc(0, param::kOscLevel), 0.0f}, {param::kModalLevel, 1.0f}}},
      {"corda", {{osc(0, param::kOscLevel), 0.0f}, {param::kStringLevel, 1.0f}}},
      {"FM", {{osc(1, param::kOscWave), 0.0f}, {fm(1, 0), 2.0f}}},
  };
  // As duas mesas gastam os mesmos sorteios e o mesmo tempo: só muda quem ocupou as vagas antes.
  auto depoisDe = [](const Ajustes& antes, const Ajustes& agora) {
    Palco p;
    p.sintese(0, antes);
    for (int i = 0; i < VoicePool::kVoices; ++i) p.toca(0, i, static_cast<float>(40 + i % 40));
    p.grava(0.05);
    p.cala(0);
    p.grava(0.3);
    p.sintese(0, agora);
    p.toca(0, 1000, 57.0f);
    return p.grava(0.4);
  };
  for (const auto& [nome, agora] : timbres) {
    const Som limpa = depoisDe(agora, agora), usada = depoisDe(cheio, agora);
    double maior = 0.0;
    for (size_t i = 0; i < limpa.l.size(); ++i) {
      maior = std::max(maior, std::abs(static_cast<double>(limpa.l[i]) - static_cast<double>(usada.l[i])));
    }
    CONFERE(maior == 0.0, "%s: difere %.1f dBFS", nome, db(maior));
  }
}

CASO("vozes: troca de instrumento deixa a nota antiga terminar e avisa quando ninguém o usa") {
  Palco p;
  const auto* antigo = p.sintese(0, parado({{param::kAmpRelease, 0.1f}}));
  p.toca(0, 1, 60.0f);
  p.grava(0.1);
  const auto* novo = p.sintese(0, parado({}));
  CONFERE(p.vozes.uses(antigo) && p.vozes.uses(novo), "uso");
  p.solta(0, 1);
  p.grava(0.05);
  CONFERE(p.vozes.uses(antigo), "ainda soa");
  p.grava(0.2);
  CONFERE(!p.vozes.uses(antigo) && p.vozes.sounding() == 0, "já acabou");
}

CASO("vozes: custo de 64 vozes típicas e de 64 no pior caso") {
  auto mede = [](const char* nome, const Ajustes& a, double teto) {
    Palco p;
    p.sintese(0, a);
    for (int i = 0; i < VoicePool::kVoices; ++i) p.toca(0, i, 36.0f + static_cast<float>(i));
    p.vozes.setModulation(0, 0.5f);
    const auto gasto = custo(p);
    std::printf("  %-34s %4.0f notas de seno, %5.1f%% de um núcleo agora\n", nome, gasto.notas, gasto.porcento);
    CONFERE(p.vozes.sounding() == VoicePool::kVoices, "%d vozes", p.vozes.sounding());
    if (!kVerificador) CONFERE(gasto.notas < teto * folga(), "%s: %.0f notas", nome, gasto.notas);
  };
  const Ajustes comum = {{osc(0, param::kOscWave), 3.0f},
                         {osc(1, param::kOscLevel), 0.6f},
                         {osc(1, param::kOscWave), 2.0f},
                         {osc(1, param::kOscCents), 7.0f},
                         {filtro(0, param::kFilterKind), 5.0f},
                         {filtro(0, param::kFilterCut), 1500.0f},
                         {filtro(0, param::kFilterRes), 0.3f},
                         {liga(param::kFromEnv, param::kToCut0), 2.0f},
                         {liga(param::kFromLfo0, param::kToPitch), 0.1f}};
  mede("típica: 2 ondas, filtro, LFO", comum, 230.0);
  Ajustes pior = kSerra7;
  for (const auto& x : Ajustes{{filtro(0, param::kFilterKind), 5.0f},
                               {filtro(0, param::kFilterCut), 1500.0f},
                               {filtro(0, param::kFilterRes), 0.3f},
                               {liga(param::kFromEnv, param::kToCut0), 2.0f},
                               {liga(param::kFromLfo0, param::kToPitch), 0.1f}})
    pior.push_back(x);
  mede("7 serras em estéreo e filtro", pior, 390.0);
  mede("FM de 4 osciladores",
       {{osc(1, param::kOscSemis), 12.0f},
        {osc(2, param::kOscSemis), 19.0f},
        {osc(3, param::kOscSemis), 24.0f},
        {fm(1, 0), 2.0f},
        {fm(2, 1), 1.0f},
        {fm(3, 0), 1.0f}},
       245.0);
  mede("corda", {{osc(0, param::kOscLevel), 0.0f}, {param::kStringLevel, 1.0f}, {param::kStringDecay, 20.0f}}, 90.0);
  mede("escada com saturação",
       {{osc(0, param::kOscWave), 3.0f}, {filtro(0, param::kFilterKind), 6.0f}, {filtro(0, param::kFilterRes), 0.8f}}, 320.0);
  Ajustes tudo = kSerra7;
  for (const auto& x : Ajustes{
           {param::kDriveKind, 1.0f}, {param::kDriveDb, 18.0f}, {param::kVowelMix, 1.0f}, {liga(param::kFromLfo0, param::kToVowel), 2.0f}})
    tudo.push_back(x);
  mede("7 serras, distorção e vogal", tudo, 560.0);
}
