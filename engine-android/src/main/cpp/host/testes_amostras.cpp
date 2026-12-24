// Instrumentos a partir de gravações, conjuntos de bateria e o exemplo que junta tudo.
#include <atomic>
#include <cmath>
#include <functional>
#include <thread>
#include <vector>

#include "../core/tone.h"
#include "flac_de_teste.h"
#include "medidas.h"
#include "palco.h"
#include "teste.h"

using namespace palco;
using medidas::db;

namespace {

double cents(double medido, double certo) { return 1200.0 * std::log2(medido / certo); }

std::unique_ptr<SampleData> gravacao(int quadros, int canais, const std::function<double(double, int)>& onda) {
  std::vector<float> x(static_cast<size_t>(quadros * canais));
  for (int i = 0; i < quadros; ++i) {
    for (int c = 0; c < canais; ++c) x[static_cast<size_t>(i * canais + c)] = static_cast<float>(onda(i / kSampleRate, c));
  }
  return SampleData::fromFloat(x.data(), quadros, canais);
}
std::unique_ptr<SampleData> senoDe(double hz, double segundos, double amplitude = 0.5) {
  return gravacao(static_cast<int>(segundos * kSampleRate), 1, [=](double t, int) { return amplitude * std::sin(kTwoPi * hz * t); });
}

// Um instrumento de uma gravação só.
Instrument* simples(Palco& p, int canal, std::unique_ptr<SampleData> dados, const ZoneSpec& zona, const Ajustes& ajustes = {}) {
  auto novo = Instrument::sampled(ajustesDe(ajustes), {zona}, 7);
  Instrument* quem = novo.get();
  quem->zone(0)->put(std::move(dados));
  p.da(canal, std::move(novo));
  return quem;
}

double nivel(const std::vector<float>& x, double de, double ate) {
  double e = 0.0;
  const auto a = static_cast<size_t>(de * kSampleRate), b = static_cast<size_t>(ate * kSampleRate);
  for (size_t i = a; i < b; ++i) e += static_cast<double>(x[i]) * static_cast<double>(x[i]);
  return std::sqrt(e / static_cast<double>(b - a));
}

// Uma nota sustentada com harmônicos, em que o loop cabe num número inteiro de voltas.
constexpr int kVolta = 240;  // 200 Hz
double sustentada(double t, int canal) {
  double x = 0.0;
  for (int h = 1; h <= 20; ++h) x += std::sin(kTwoPi * 200.0 * h * t + h * h * 0.7 + canal) / h;
  return 0.25 * x * std::min(1.0, t / 0.02);
}

}  // namespace

CASO("amostras: FLAC de 24 bits abre sem perder um bit") {
  const auto d = SampleData::fromFlac(kFlacDeTeste, sizeof kFlacDeTeste);
  CONFERE(d != nullptr && d->frames() == 300 && d->channels() == 2 && d->rate() == 48000.0 && d->bytes() == 1800, "cabeçalho");
  std::vector<float> l(300), r(300);
  d->unpack(0, 300, l.data(), r.data());
  int erros = 0;
  for (int i = 0; i < 300; ++i) {
    const auto at = static_cast<size_t>(i);
    erros += std::lround(static_cast<double>(l[at]) * 8388608.0) != std::lround(4000000.0 * std::sin(kTwoPi * i / 50.0));
    erros += std::lround(static_cast<double>(r[at]) * 8388608.0) != i * 20000 - 3000000;
  }
  CONFERE(erros == 0, "%d números diferentes", erros);
  CONFERE(SampleData::fromFlac(kFlacDeTeste, sizeof kFlacDeTeste / 2) == nullptr, "arquivo cortado foi aceito");
  CONFERE(SampleData::fromFlac("não é flac", 10) == nullptr, "lixo foi aceito");
}

CASO("amostras: afinação de até 1 cent, descontando o desvio da gravação") {
  double pior = 0.0;
  for (const float altura : {45.0f, 57.0f, 64.0f, 69.0f, 74.0f, 81.0f, 93.0f}) {
    Palco p;
    ZoneSpec z;
    z.root = 69.0f;
    z.cents = 17.0f;
    simples(p, 0, senoDe(440.0 * std::exp2(17.0 / 1200.0), 6.0), z);
    p.toca(0, 1, altura);
    const auto s = p.grava(1.0);
    const double certo = midiToHz(static_cast<double>(altura));
    pior = std::max(pior, std::abs(cents(medidas::ajusta(s.l, certo, 4800, 40000).hz, certo)));
  }
  std::printf("  pior erro %.4f cent\n", pior);
  CONFERE(pior < 1.0, "%.3f", pior);
}

CASO("amostras: esticar 5 semitons para cima ou para baixo deixa menos de -80 dB de sujeira") {
  for (const double hz : {200.0, 1000.0, 4000.0, 8000.0}) {
    for (const float semitons : {-5.0f, -2.3f, 2.3f, 5.0f}) {
      Palco p;
      simples(p, 0, senoDe(hz, 4.0), {});
      p.toca(0, 1, 60.0f + semitons);
      const auto s = p.grava(1.5);
      const double certo = hz * std::exp2(static_cast<double>(semitons) / 12.0);
      const double sujeira = db(medidas::ajusta(s.l, certo, 9600, 67200).resto);
      if (std::abs(semitons) == 5.0f) std::printf("  %5.0f Hz %+.0f: %.1f dB\n", hz, static_cast<double>(semitons), sujeira);
      CONFERE(sujeira < -80.0, "%.0f Hz %+.1f: %.1f dB", hz, static_cast<double>(semitons), sujeira);
    }
  }
}

CASO("amostras: o loop não tem emenda, nem com a altura mudada") {
  const int inicio = 4800, fim = inicio + 11 * kVolta;
  for (const float semitons : {0.0f, 3.7f, -4.2f}) {
    for (const int canais : {1, 2}) {
      Palco p;
      ZoneSpec z;
      z.loopStart = inicio;
      z.loopEnd = fim;
      // O arquivo termina logo depois do loop: dali em diante só o loop pode soar.
      simples(p, 0, gravacao(fim + 32, canais, sustentada), z);
      p.toca(0, 1, 60.0f + semitons);
      const auto s = p.grava(3.0);
      // Sobra o que não é harmônico da nota. Um pulo na emenda espalharia energia por todo o espectro.
      const double hz = 200.0 * std::exp2(static_cast<double>(semitons) / 12.0);
      constexpr size_t n = 1 << 16;
      const auto m = medidas::espectro(s.r, 48000, n);
      double dentro = 0.0, fora = 0.0;
      for (size_t k = 8; k < m.size(); ++k) {
        const double f = static_cast<double>(k) * kSampleRate / static_cast<double>(n);
        (std::abs(f - std::round(f / hz) * hz) < 8.0 ? dentro : fora) += m[k] * m[k];
      }
      std::printf("  %+.1f semitons, %d canais: %.1f dB fora dos harmônicos\n", static_cast<double>(semitons), canais,
                  10.0 * std::log10(fora / dentro));
      CONFERE(10.0 * std::log10(fora / dentro) < -80.0, "%.1f dB", 10.0 * std::log10(fora / dentro));
    }
  }
}

CASO("amostras: soltar, calar e chegar ao fim da gravação não estala") {
  // A gravação nasce em 5 ms, como uma de verdade: a quina que ela trouxesse seria dela, e a voz a repetiria.
  auto grave = gravacao(static_cast<int>(0.504 * kSampleRate), 1, [](double t, int) {
    return std::sin(kTwoPi * 60.0 * t) * static_cast<double>(smoothstep(static_cast<float>(t / 0.005)));
  });
  Palco p;
  simples(p, 0, std::move(grave), {}, {{param::kSampleGain, 3.01f}, {param::kSampleRelease, 0.08f}});
  Som s;
  p.grava(s, 0.05);
  p.toca(0, 1, 60.0f);
  p.grava(s, 0.2);
  p.solta(0, 1);
  p.grava(s, 0.2);
  p.toca(0, 2, 60.0f);  // vai até o corte seco no pico do seno
  p.grava(s, 0.6);
  CONFERE(p.vozes.sounding() == 0, "%d vozes", p.vozes.sounding());
  p.toca(0, 3, 60.0f);
  p.grava(s, 0.137);
  p.cala(0);
  p.grava(s, 0.1);
  const double pior = medidas::acimaDe(s.l, 10000.0);
  std::printf("  pior janela: %.1f dBFS\n", pior);
  CONFERE(pior < -80.0, "%.1f dBFS", pior);
}

CASO("amostras: solta no tempo pedido, força muda o volume e o brilho") {
  Palco p;
  simples(p, 0, gravacao(96000, 1, [](double t, int) { return 0.2 * std::sin(kTwoPi * 200.0 * t) + 0.2 * std::sin(kTwoPi * 6000.0 * t); }),
          {}, {{param::kSampleRelease, 0.2f}, {param::kSampleBright, 3.0f}});
  p.toca(0, 1, 60.0f, 0.8f);
  const auto forte = p.grava(0.5);
  p.solta(0, 1);
  p.grava(0.195);
  CONFERE(p.vozes.sounding() == 1, "acabou cedo");
  p.grava(0.01);
  CONFERE(p.vozes.sounding() == 0, "não acabou");
  p.toca(0, 2, 60.0f, 0.2f);
  const auto fraca = p.grava(0.5);
  auto em = [](const Som& s, double hz) { return medidas::amplitudeEm(s.l, hz, 4800, 24000); };
  const double grave = db(em(fraca, 200.0) / em(forte, 200.0)), agudo = db(em(fraca, 6000.0) / em(forte, 6000.0));
  std::printf("  um quarto da força: grave %.2f dB, agudo %.2f dB\n", grave, agudo);
  CONFERE(std::abs(grave - db(std::pow(0.25, 1.8))) < 0.1, "%.2f dB", grave);
  CONFERE(agudo < grave - 4.0, "%.2f dB", agudo);
}

CASO("amostras: onde uma gravação só serve a todas as forças, o toque leve escurece mais") {
  auto agudo = [](int velHigh, float forca) {
    Palco p;
    ZoneSpec zona;
    zona.velHigh = velHigh;
    simples(p, 0,
            gravacao(96000, 1,
                     [](double t, int) { return 0.2 * std::sin(kTwoPi * 200.0 * t) + 0.2 * std::sin(kTwoPi * 6000.0 * t); }),
            zona);
    p.toca(0, 1, 60.0f, forca);
    const auto s = p.grava(0.5);
    return db(medidas::amplitudeEm(s.l, 6000.0, 4800, 24000) / medidas::amplitudeEm(s.l, 200.0, 4800, 24000));
  };
  // 102 de 127 é a força 0,8, em que as duas estão abertas: só muda haver outra gravação para bater mais forte.
  const double sozinha = agudo(127, 0.2f), acompanhada = agudo(102, 0.2f), forte = agudo(127, 0.8f);
  std::printf("  agudo no toque leve: %.1f dB com uma gravação só, %.1f dB com outras; no forte, %.1f dB\n", sozinha, acompanhada, forte);
  CONFERE(sozinha < acompanhada - 4.0 && acompanhada < forte - 2.0, "%.1f e %.1f dB", sozinha, acompanhada);
}

CASO("amostras: o toque leve também escurece uma nota grave de som escuro") {
  // Como a flauta no dó central: o décimo harmônico já fica abaixo de 3 kHz, e não há nada acima de 4 kHz para tirar.
  auto decimo = [](float forca) {
    Palco p;
    const double hz = midiToHz(60.0);
    simples(p, 0,
            gravacao(96000, 1,
                     [=](double t, int) { return 0.2 * std::sin(kTwoPi * hz * t) + 0.05 * std::sin(kTwoPi * 10.0 * hz * t); }),
            {});
    p.toca(0, 1, 60.0f, forca);
    const auto s = p.grava(0.5);
    return db(medidas::amplitudeEm(s.l, 10.0 * hz, 4800, 24000) / medidas::amplitudeEm(s.l, hz, 4800, 24000));
  };
  const double forte = decimo(0.8f), leve = decimo(0.25f);
  std::printf("  décimo harmônico do dó central: %.1f dB no forte, %.1f dB no leve\n", forte, leve);
  CONFERE(leve < forte - 3.0, "só %.1f dB a menos", forte - leve);
}

CASO("amostras: gravação de um ou de dois microfones soa no volume em que o arquivo foi medido") {
  for (const int canais : {1, 2}) {
    // Amplitude que põe o arquivo em -18 LUFS, contando a energia dos canais que ele tem.
    const double topo = static_cast<double>(kUnitLevel) * (canais == 1 ? std::sqrt(2.0) : 1.0);
    Palco p;
    simples(p, 0, gravacao(96000, canais, [=](double t, int) { return topo * std::sin(kTwoPi * midiToHz(60.0) * t); }), {});
    p.toca(0, 1, 60.0f);
    const double nivel = lufs(p.grava(1.9), 0.3, 1.8);
    std::printf("  %d canais: %.2f LUFS\n", canais, nivel);
    CONFERE(std::abs(nivel + 18.0) < 0.3, "%.2f LUFS", nivel);
  }
}

CASO("amostras: vibrato entra depois do atraso") {
  Palco p;
  simples(p, 0, senoDe(880.0, 4.0), {},
          {{param::kSampleVibratoDepth, 0.5f},
           {param::kSampleVibratoHz, 5.0f},
           {param::kSampleVibratoDelay, 0.5f},
           {param::kSampleVibratoRise, 0.2f}});
  p.toca(0, 1, 60.0f);
  const auto s = p.grava(2.0);
  auto faixa = [&](double de, double ate) {
    double menor = 1e9, maior = 0.0;
    for (double t = de; t < ate; t += 0.01) {
      const double hz = medidas::ajusta(s.l, 880.0, static_cast<size_t>(t * kSampleRate), static_cast<size_t>((t + 0.01) * kSampleRate)).hz;
      menor = std::min(menor, hz);
      maior = std::max(maior, hz);
    }
    return cents(maior, menor) / 2.0;
  };
  std::printf("  antes ±%.2f cents, depois ±%.1f cents\n", faixa(0.05, 0.45), faixa(1.0, 1.9));
  CONFERE(faixa(0.05, 0.45) < 0.5, "cedo demais");
  CONFERE(std::abs(faixa(1.0, 1.9) - 50.0) < 4.0, "±%.1f cents", faixa(1.0, 1.9));
}

CASO("amostras: zona certa por nota e força; na falta dela, a mais próxima; sem nenhuma, silêncio") {
  // Cada zona toca um seno diferente para se denunciar.
  std::vector<ZoneSpec> zonas;
  for (int nota = 0; nota < 3; ++nota) {
    for (int camada = 0; camada < 2; ++camada) {
      ZoneSpec z;
      z.root = static_cast<float>(48 + nota * 12);
      z.low = nota == 0 ? 0 : 42 + nota * 12;
      z.high = nota == 2 ? 127 : 53 + nota * 12;
      z.velLow = camada == 0 ? 1 : 65;
      z.velHigh = camada == 0 ? 64 : 127;
      zonas.push_back(z);
    }
  }
  auto novo = Instrument::sampled(ajustesDe({}), zonas, 0);
  Instrument* i = novo.get();
  Palco p;
  p.da(0, std::move(novo));
  p.toca(0, 1, 60.0f);
  const auto nada = p.grava(0.1);
  CONFERE(p.vozes.sounding() == 0 && nivel(nada.l, 0.0, 0.1) == 0.0, "devia ficar mudo");

  auto hz = [](int zona) { return 1000.0 + 300.0 * zona; };
  auto toca = [&](float altura, float forca) {
    const float raiz = std::round(altura / 12.0f) * 12.0f;
    p.cala(0);
    p.grava(0.02);
    p.toca(0, 1, raiz, forca);
    const auto s = p.grava(0.2);
    int melhor = -1;
    double maior = 1.0e-4;
    for (int z = 0; z < 6; ++z) {
      const double afinado =
          hz(z) * std::exp2((static_cast<double>(raiz) - static_cast<double>(zonas[static_cast<size_t>(z)].root)) / 12.0);
      const double a = medidas::amplitudeEm(s.l, afinado, 1200, 9000);
      if (a > maior) {
        maior = a;
        melhor = z;
      }
    }
    return melhor;
  };
  for (int z = 0; z < 6; ++z) i->zone(z)->put(senoDe(hz(z), 1.0));
  CONFERE(toca(48.0f, 0.3f) == 0 && toca(48.0f, 0.9f) == 1 && toca(60.0f, 0.3f) == 2 && toca(72.0f, 0.9f) == 5, "zona errada");
  i->zone(3)->take();
  CONFERE(toca(60.0f, 0.9f) == 2, "devia usar a outra força da mesma nota, usou %d", toca(60.0f, 0.9f));
  i->zone(2)->take();
  CONFERE(toca(60.0f, 0.9f) == 1 || toca(60.0f, 0.9f) == 5, "devia usar a nota vizinha com a mesma força, usou %d", toca(60.0f, 0.9f));
}

CASO("amostras: tirar a gravação durante a nota não a interrompe, e a memória volta quando ela acaba") {
  Palco p;
  Instrument* i = simples(p, 0, senoDe(440.0, 1.0), {});
  p.toca(0, 1, 60.0f);
  p.grava(0.2);
  i->zone(0)->take();
  CONFERE(!i->zone(0)->loaded() && i->zone(0)->sweep() == 48000 * 3, "%zu bytes", i->zone(0)->sweep());
  const auto s = p.grava(0.3);
  CONFERE(std::abs(nivel(s.l, 0.0, 0.3) - 0.25) < 0.005, "%.3f", nivel(s.l, 0.0, 0.3));
  p.grava(0.6);
  CONFERE(i->zone(0)->sweep() == 0, "%zu bytes", i->zone(0)->sweep());
}

CASO("amostras: carregar e descarregar sem parar enquanto toca") {
  Palco p;
  std::vector<ZoneSpec> zonas(4);
  for (int z = 0; z < 4; ++z) zonas[static_cast<size_t>(z)] = {static_cast<float>(60 + z), 0.0f, 60 + z, 60 + z, 1, 127, 1.0f, 0, 0};
  auto novo = Instrument::sampled(ajustesDe({{param::kSampleRelease, 0.005f}}), zonas, 0);
  Instrument* i = novo.get();
  p.da(0, std::move(novo));
  std::atomic<bool> para{false};
  std::atomic<int> trocas{0};
  std::thread controle([&] {
    int k = 0;
    while (!para.load()) {
      i->zone(k % 4)->put(senoDe(440.0, 0.05));
      i->zone((k + 2) % 4)->take();
      ++k;
      trocas.store(k);
    }
  });
  bool finito = true;
  double total = 0.0;
  while (trocas.load() < 1500) {
    for (int n = 0; n < 4; ++n) p.toca(0, n, 60.0f + static_cast<float>(n));
    const auto s = p.grava(0.004);
    for (const float x : s.l) {
      finito = finito && std::abs(x) < 10.0f;
      total += static_cast<double>(std::abs(x));
    }
    for (int n = 0; n < 4; ++n) p.solta(0, n);
  }
  para.store(true);
  controle.join();
  p.cala(-1);
  p.grava(0.1);
  size_t sobra = 0;
  for (int z = 0; z < 4; ++z) {
    i->zone(z)->take();
    sobra += i->zone(z)->sweep();
  }
  CONFERE(finito && total > 0.0 && sobra == 0, "finito %d, sobra %zu bytes", finito, sobra);
}

namespace {

// Conjunto 808 só com parâmetros: serve de teste e de primeiro rascunho para quem desenha os timbres.
void poe(Instrument& kit, int peca, const Ajustes& ajustes, int choke = 0, float ganhoDb = 0.0f, float lado = 0.0f) {
  KitPiece p;
  p.patch = patchDe(ajustes);
  p.choke = choke;
  p.gain = dbToGain(ganhoDb);
  p.pan = lado;
  CONFERE(kit.setPiece(peca, std::move(p)), "peça %d", peca);
}
Ajustes chimbal(float queda) {
  return {{osc(0, param::kOscWave), static_cast<float>(kMetalWave)},
          {osc(0, param::kOscHz), 410.0f},
          {param::kAmpAttack, 0.0f},
          {param::kAmpDecay, queda},
          {param::kAmpSustain, 0.0f},
          {filtro(0, param::kFilterKind), 3.0f},
          {filtro(0, param::kFilterCut), 9500.0f},
          {filtro(1, param::kFilterKind), 2.0f},
          {filtro(1, param::kFilterCut), 7000.0f},
          {param::kGain, 9.0f}};
}
std::unique_ptr<Instrument> kit808() {
  auto kit = Instrument::kit(ajustesDe({}), 1);
  poe(*kit, 36,
      {{osc(0, param::kOscHz), 48.0f},
       {osc(0, param::kOscPhaseMode), 1.0f},
       {param::kAmpAttack, 0.0f},
       {param::kAmpDecay, 0.9f},
       {param::kAmpSustain, 0.0f},
       {param::kDropSemis, 26.0f},
       {param::kDropTime, 0.012f},
       {param::kDrop2Semis, 5.0f},
       {param::kDrop2Time, 0.06f},
       {param::kGain, 9.0f}});
  poe(*kit, 38,
      {{osc(0, param::kOscHz), 180.0f},
       {osc(0, param::kOscRoute), 3.0f},
       {osc(0, param::kOscDecay), 0.12f},
       {osc(0, param::kOscSustain), 0.0f},
       {osc(1, param::kOscHz), 330.0f},
       {osc(1, param::kOscLevel), 0.6f},
       {osc(1, param::kOscRoute), 3.0f},
       {osc(1, param::kOscDecay), 0.07f},
       {osc(1, param::kOscSustain), 0.0f},
       {osc(2, param::kOscWave), 8.0f},
       {osc(2, param::kOscLevel), 0.7f},
       {filtro(0, param::kFilterKind), 2.0f},
       {filtro(0, param::kFilterCut), 1800.0f},
       {param::kAmpAttack, 0.0f},
       {param::kAmpDecay, 0.2f},
       {param::kAmpSustain, 0.0f},
       {param::kGain, 4.0f}});
  poe(*kit, 39,
      {{osc(0, param::kOscWave), 8.0f},
       {osc(0, param::kOscSpread), 0.6f},
       {filtro(0, param::kFilterKind), 3.0f},
       {filtro(0, param::kFilterCut), 1100.0f},
       {filtro(0, param::kFilterRes), 0.25f},
       {param::kAmpAttack, 0.0005f},
       {param::kAmpDecay, 0.18f},
       {param::kAmpSustain, 0.0f},
       {param::kBurstCount, 4.0f},
       {param::kBurstGap, 0.011f},
       {param::kBurstDecay, 0.004f},
       {param::kGain, 8.0f}});
  poe(*kit, 42, chimbal(0.06f), 1, 0.0f, 0.2f);
  poe(*kit, 46, chimbal(0.5f), 1, 0.0f, 0.2f);
  poe(*kit, 56,
      {{osc(0, param::kOscWave), 2.0f},
       {osc(0, param::kOscHz), 540.0f},
       {osc(1, param::kOscWave), 2.0f},
       {osc(1, param::kOscHz), 800.0f},
       {osc(1, param::kOscLevel), 1.0f},
       {filtro(0, param::kFilterKind), 3.0f},
       {filtro(0, param::kFilterCut), 2640.0f},
       {param::kAmpAttack, 0.0f},
       {param::kAmpDecay, 0.35f},
       {param::kAmpSustain, 0.0f}});
  return kit;
}

}  // namespace

CASO("bateria: chimbal fechado cala o aberto, soltar não corta e peça ausente não faz nada") {
  Palco p;
  p.da(0, kit808());
  p.toca(0, 1, 46.0f);
  p.solta(0, 1);
  const auto aberto = p.grava(0.2);
  CONFERE(nivel(aberto.l, 0.1, 0.2) > 0.003, "soltar cortou o prato: %.5f", nivel(aberto.l, 0.1, 0.2));
  p.toca(0, 2, 42.0f);
  p.grava(0.01);
  CONFERE(p.vozes.sounding() == 1, "%d vozes", p.vozes.sounding());
  const auto depois = p.grava(0.2);
  CONFERE(nivel(depois.l, 0.1, 0.2) < 1.0e-5, "o aberto continuou: %.6f", nivel(depois.l, 0.1, 0.2));
  p.toca(0, 3, 36.0f);
  p.toca(0, 4, 46.0f);
  p.toca(0, 5, 99.0f);
  p.grava(0.01);
  CONFERE(p.vozes.sounding() == 2, "%d vozes", p.vozes.sounding());
  p.grava(3.0);
  CONFERE(p.vozes.sounding() == 0, "%d vozes não acabaram sozinhas", p.vozes.sounding());
}

CASO("bateria: gravações se alternam a cada golpe e as camadas seguem a força") {
  auto kit = Instrument::kit(ajustesDe({}), 0);
  for (int z = 0; z < 5; ++z) kit->zone(kit->addZone({}))->put(senoDe(500.0 + 200.0 * z, 0.3));
  KitPiece peca;
  peca.layers = {{1, 80, 0, 2}, {81, 127, 2, 3}};
  CONFERE(kit->setPiece(38, std::move(peca)), "peça");
  KitPiece errada;
  errada.layers = {{1, 127, 3, 5}};
  CONFERE(!kit->setPiece(40, std::move(errada)), "aceitou gravação que não existe");
  Palco p;
  Instrument* dono = kit.get();
  p.da(0, std::move(kit));
  auto golpe = [&](float forca) {
    p.cala(0);
    p.grava(0.02);
    p.toca(0, 1, 38.0f, forca);
    const auto s = p.grava(0.1);
    for (int z = 0; z < 5; ++z) {
      if (medidas::amplitudeEm(s.l, 500.0 + 200.0 * z, 480, 4800) > 0.02) return z;
    }
    return -1;
  };
  const int fortes[4] = {golpe(1.0f), golpe(1.0f), golpe(1.0f), golpe(1.0f)};
  std::printf("  golpes fortes nas gravações %d %d %d %d\n", fortes[0], fortes[1], fortes[2], fortes[3]);
  CONFERE(fortes[0] == 2 && fortes[1] == 3 && fortes[2] == 4 && fortes[3] == 2, "ordem");
  const int a = golpe(0.4f), b = golpe(0.4f);
  CONFERE(a != b && a < 2 && b < 2 && a >= 0 && b >= 0, "%d %d", a, b);
  dono->zone(3)->take();
  for (int k = 0; k < 6; ++k) CONFERE(golpe(1.0f) >= 2, "golpe mudo com uma gravação faltando");
}

CASO("amostras: custo de 64 vozes") {
  Palco p;
  ZoneSpec z;
  z.loopStart = 4800;
  z.loopEnd = 4800 + 11 * kVolta;
  simples(p, 0, gravacao(z.loopEnd + 32, 2, sustentada), z, {{param::kSampleVibratoDepth, 0.1f}});
  for (int i = 0; i < VoicePool::kVoices; ++i) p.toca(0, i, 50.0f + static_cast<float>(i % 20) + 0.3f, 0.5f);
  const auto gasto = custo(p);
  std::printf("  estéreo, afinação mudada, filtro e vibrato: %.0f notas de seno, %.1f%% de um núcleo agora\n", gasto.notas, gasto.porcento);
  if (!kVerificador) CONFERE(gasto.notas < 210.0 * folga(), "%.0f notas", gasto.notas);
}

CASO("exemplo: baixo ácido, supersaw, conjunto 808 e instrumento de amostras tocam juntos") {
  Palco p;
  p.sintese(0, {{osc(0, param::kOscWave), 3.0f},
                {filtro(0, param::kFilterKind), 6.0f},
                {filtro(0, param::kFilterCut), 260.0f},
                {filtro(0, param::kFilterRes), 0.82f},
                {filtro(0, param::kFilterDrive), 6.0f},
                {liga(param::kFromEnv, param::kToCut0), 3.2f},
                {param::kEnvDecay, 0.22f},
                {param::kEnvSustain, 0.0f},
                {param::kAmpAttack, 0.002f},
                {param::kAmpDecay, 0.6f},
                {param::kAmpSustain, 0.3f},
                {param::kAmpRelease, 0.02f},
                {param::kMono, 2.0f},
                {param::kGlide, 0.06f},
                {param::kAccentAt, 0.9f},
                {param::kDriveKind, 1.0f},
                {param::kDriveDb, 6.0f},
                {param::kGain, -2.0f}});
  p.sintese(1, {{osc(0, param::kOscWave), 3.0f},
                {osc(0, param::kOscUnison), 7.0f},
                {osc(0, param::kOscDetune), 28.0f},
                {osc(0, param::kOscSpread), 1.0f},
                {osc(1, param::kOscWave), 3.0f},
                {osc(1, param::kOscSemis), -12.0f},
                {osc(1, param::kOscLevel), 0.5f},
                {filtro(0, param::kFilterKind), 5.0f},
                {filtro(0, param::kFilterCut), 900.0f},
                {liga(param::kFromProgress, param::kToCut0), 3.5f},
                {param::kAmpAttack, 0.02f},
                {param::kAmpRelease, 0.3f},
                {param::kGain, -8.0f}});
  p.da(2, kit808());
  ZoneSpec z;
  z.loopStart = 4800;
  z.loopEnd = 4800 + 11 * kVolta;
  z.root = static_cast<float>(hzToMidi(200.0));
  simples(p, 3, gravacao(z.loopEnd + 32, 2, sustentada), z,
          {{param::kSampleGain, -12.0f}, {param::kSampleVibratoDepth, 0.2f}, {param::kSampleRelease, 0.3f}});

  Som s;
  const double passo = 60.0 / 126.0 / 4.0;
  p.vozes.setBeat(126.0 / 60.0, 0.0);
  const int baixo[16] = {33, 33, 45, 33, 36, 33, 0, 33, 45, 33, 40, 43, 33, 0, 31, 32};
  const float melodia[8] = {69.0f, 72.0f, 76.0f, 74.0f, 72.0f, 71.0f, 69.0f, 64.0f};
  int id = 1000;
  for (int i = 0; i < 64; ++i) {
    const int t = i % 16;
    if (baixo[t] != 0) p.toca(0, i, static_cast<float>(baixo[t]), t % 5 == 0 ? 1.0f : 0.75f);
    if (i % 16 == 0) {
      for (const float n : {57.0f, 60.0f, 64.0f})
        p.toca(1, 100 + static_cast<int>(n), n + (i / 16 % 2 == 1 ? -2.0f : 0.0f), 0.8f, static_cast<float>(passo * 15.0));
    }
    if (t % 4 == 0) p.toca(2, ++id, 36.0f, 0.95f);
    if (t % 8 == 4) p.toca(2, ++id, i < 32 ? 38.0f : 39.0f, 0.8f);
    p.toca(2, ++id, t % 4 == 2 ? 46.0f : 42.0f, 0.6f);
    if (i % 8 == 0) p.toca(3, 1, melodia[i / 8], 0.7f);
    p.grava(s, passo * 0.9);
    if (baixo[(t + 1) % 16] == 0 || t % 5 != 2) p.solta(0, i);  // as outras se ligam à seguinte
    if (i % 16 == 15) p.vozes.releaseAll(1);
    p.grava(s, passo * 0.1);
  }
  for (int c = 0; c < 4; ++c) {
    CONFERE(p.ativos[static_cast<size_t>(c)], "canal %d mudo", c);
    p.vozes.releaseAll(c);
  }
  p.grava(s, 2.5);
  salva(s, "exemplo");
  double pico = 0.0;
  for (const float x : s.l) pico = std::max(pico, std::abs(static_cast<double>(x)));
  std::printf("  %.1f s de som, pico %.2f dBFS, volume médio %.1f dB\n", static_cast<double>(s.l.size()) / kSampleRate, db(pico),
              db(nivel(s.l, 0.5, 7.0)));
  CONFERE(std::isfinite(pico) && pico > 0.1 && pico < 1.5, "pico %.2f", pico);
  CONFERE(p.vozes.sounding() == 0, "%d vozes presas", p.vozes.sounding());
}
