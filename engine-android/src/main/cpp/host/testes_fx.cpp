// Efeitos: reverb, eco, chorus, equalizador, compressor, reforço de grave, grave em mono, filtro de DJ e abaixamento.
#include <algorithm>
#include <cmath>
#include <complex>
#include <cstring>
#include <ctime>
#include <functional>
#include <limits>
#include <memory>
#include <vector>

#include "../core/fft.h"
#include "../core/fx_bass.h"
#include "../core/fx_chorus.h"
#include "../core/fx_compressor.h"
#include "../core/fx_delay.h"
#include "../core/fx_dj_filter.h"
#include "../core/fx_ducker.h"
#include "../core/fx_equalizer.h"
#include "../core/fx_reverb.h"
#include "medidas.h"
#include "teste.h"

using namespace ressoa;
using medidas::db;

namespace {

struct Som {
  std::vector<float> l, r;
  explicit Som(size_t n = 0) : l(n, 0.0f), r(n, 0.0f) {}
  size_t size() const { return l.size(); }
};

size_t amostras(double segundos) { return static_cast<size_t>(segundos * kSampleRate); }

Som seno(double hz, double amplitude, double segundos) {
  Som s(amostras(segundos));
  for (size_t i = 0; i < s.size(); ++i) {
    // Entra em 50 ms: o que se quer medir é o estalo do efeito, e não o do começo do próprio seno.
    const double sobe = static_cast<double>(smoothstep(static_cast<float>(i) / 2400.0f));
    s.l[i] = s.r[i] = static_cast<float>(sobe * amplitude * std::sin(kTwoPi * std::fmod(hz * static_cast<double>(i) / kSampleRate, 1.0)));
  }
  return s;
}

Som ruido(double segundos, float forca, uint64_t semente = 5) {
  Som s(amostras(segundos));
  Rng rng(semente);
  for (size_t i = 0; i < s.size(); ++i) {
    s.l[i] = forca * rng.bipolar();
    s.r[i] = forca * rng.bipolar();
  }
  return s;
}

Som impulso(double segundos, float l = 1.0f, float r = 1.0f) {
  Som s(amostras(segundos));
  s.l[0] = l;
  s.r[0] = r;
  return s;
}

template <class Fx>
constexpr bool kEnvio = std::is_same_v<Fx, Reverb> || std::is_same_v<Fx, Delay> || std::is_same_v<Fx, Chorus>;

// Passa o som pelo efeito e devolve só o que ele produz. `muda` é chamada antes de cada bloco, com a posição dele.
template <class Fx>
Som passa(Fx& fx, const Som& entrada, int bloco = kMaxBlock, const std::function<void(size_t)>& muda = {}) {
  const FlushDenormals guarda;
  Som s = entrada;
  if constexpr (kEnvio<Fx>) s = Som(entrada.size());
  for (size_t i = 0; i < s.size(); i += static_cast<size_t>(bloco)) {
    if (muda) muda(i);
    const int n = static_cast<int>(std::min(s.size() - i, static_cast<size_t>(bloco)));
    if constexpr (kEnvio<Fx>) fx.process(&entrada.l[i], &entrada.r[i], &s.l[i], &s.r[i], n);
    else fx.process(Bus{&s.l[i], &s.r[i]}, n);
  }
  return s;
}

double rms(const std::vector<float>& x, size_t de, size_t ate) {
  double e = 0.0;
  for (size_t i = de; i < ate; ++i) e += static_cast<double>(x[i]) * static_cast<double>(x[i]);
  return std::sqrt(e / static_cast<double>(ate - de));
}

// Passa-faixa de uma oitava, em precisão dupla e com duas seções.
std::vector<double> oitava(const std::vector<float>& x, double hz) {
  std::vector<double> y(x.begin(), x.end());
  const double g = std::tan(kPi * hz / kSampleRate), k = 1.0 / 1.8;
  for (int secao = 0; secao < 2; ++secao) {
    double a = 0.0, b = 0.0;
    for (auto& v : y) {
      const double h = (v - (g + k) * a - b) / (1.0 + g * (g + k));
      const double faixa = g * h + a, grave = g * faixa + b;
      a = g * h + faixa;
      b = g * faixa + grave;
      v = k * faixa;
    }
  }
  return y;
}

// RT60 por integração de Schroeder: soma a energia de trás para a frente e ajusta uma reta entre -5 e -35 dB.
double rt60(const std::vector<float>& x, double hz) {
  const auto y = oitava(x, hz);
  std::vector<double> e(y.size() + 1, 0.0);
  for (size_t i = y.size(); i-- > 0;) e[i] = e[i + 1] + y[i] * y[i];
  double n = 0, st = 0, sv = 0, stt = 0, stv = 0;
  for (size_t i = 0; i < y.size(); i += 16) {
    const double v = 10.0 * std::log10(e[i] / e[0] + 1.0e-30), t = static_cast<double>(i) / kSampleRate;
    if (v > -5.0) continue;
    if (v < -35.0) break;
    n += 1;
    st += t;
    sv += v;
    stt += t * t;
    stv += t * v;
  }
  return -60.0 / ((n * stv - st * sv) / (n * stt - st * st));
}

double correlacao(const std::vector<double>& a, const std::vector<double>& b, size_t de, size_t ate) {
  double ab = 0, aa = 0, bb = 0;
  for (size_t i = de; i < ate; ++i) {
    ab += a[i] * b[i];
    aa += a[i] * a[i];
    bb += b[i] * b[i];
  }
  return ab / std::sqrt(aa * bb);
}

double estalo(const Som& s) { return std::max(medidas::acimaDe(s.l, 10000.0), medidas::acimaDe(s.r, 10000.0)); }

void confereEstalo(const char* nome, const Som& s) {
  const double pior = estalo(s);
  std::printf("  %-28s %7.1f dBFS\n", nome, pior);
  CONFERE(pior < -80.0, "%s: %.1f dBFS", nome, pior);
}

// Amplitude da resposta a um impulso em qualquer frequência, em dB.
struct Resposta {
  std::vector<std::complex<double>> h;
  explicit Resposta(const std::vector<float>& x) : h(x.begin(), x.end()) {
    size_t n = 1;
    while (n < x.size()) n *= 2;
    h.resize(n);
    fft(h, false);
  }
  double hz(size_t k) const { return static_cast<double>(k) * kSampleRate / static_cast<double>(h.size()); }
  double em(double f) const { return db(std::abs(h[static_cast<size_t>(std::lround(f * static_cast<double>(h.size()) / kSampleRate))])); }
};

double cpuAgora() {
  timespec t{};
  clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t);
  return static_cast<double>(t.tv_sec) + 1.0e-9 * static_cast<double>(t.tv_nsec);
}

}  // namespace

// ---------------------------------------------------------------- Reverb

CASO("reverb: RT60 em 1 kHz com erro de até 15% em cinco tamanhos") {
  for (const float tamanho : {0.0f, 0.25f, 0.5f, 0.75f, 1.0f}) {
    const double esperado = static_cast<double>(Reverb::rt60(tamanho));
    for (const float abafa : {0.0f, 0.4f, 1.0f}) {
      Reverb fx;
      fx.setSize(tamanho);
      fx.setDamp(abafa);
      fx.clear();
      const auto s = passa(fx, impulso(esperado * 1.3 + 0.3));
      const double medio = 0.5 * (rt60(s.l, 1000.0) + rt60(s.r, 1000.0));
      std::printf("  tamanho %.2f, abafamento %.1f: %.2f s, pedido %.2f (%+.1f%%); 125 Hz %.2f, 500 Hz %.2f, 4 kHz %.2f, 10 kHz %.2f\n",
                  static_cast<double>(tamanho), static_cast<double>(abafa), medio, esperado, 100.0 * (medio / esperado - 1.0),
                  rt60(s.l, 125.0), rt60(s.l, 500.0), rt60(s.l, 4000.0), rt60(s.l, 10000.0));
      CONFERE(std::abs(medio / esperado - 1.0) < 0.15, "%.2f s", medio);
      CONFERE(rt60(s.l, 125.0) < 1.15 * esperado, "grave dura %.2f s", rt60(s.l, 125.0));
    }
  }
}

namespace {
struct Metal {
  double crista = 0.0, cristaEm = 0.0;  // dB acima da vizinhança, e em que frequência
  double pico = 0.0, picoEm = 0.0;      // autocorrelação, e em quantos ms
};
// Procura notas grudadas em uma cauda: uma linha do espectro que passa das vizinhas ou um eco que se repete.
Metal metal(const std::vector<float>& s, size_t de, size_t n, double rt) {
  std::vector<std::complex<double>> f(n * 2);
  for (size_t i = 0; i < n; ++i) {
    // Tira a queda da cauda, para ela virar um ruído parado.
    const double x = static_cast<double>(s[de + i]) * std::pow(10.0, 3.0 * static_cast<double>(i) / kSampleRate / rt);
    f[i] = x * (0.5 - 0.5 * std::cos(kTwoPi * static_cast<double>(i) / static_cast<double>(n)));
  }
  fft(f, false);
  std::vector<double> soma(n + 1, 0.0);
  for (size_t k = 0; k < n; ++k) soma[k + 1] = soma[k] + std::norm(f[k]);
  std::vector<std::complex<double>> branco(n * 2);
  Metal m;
  for (size_t k = 1; k < n; ++k) {
    const double hz = static_cast<double>(k) * kSampleRate / static_cast<double>(2 * n);
    if (hz < 300.0 || hz > 10000.0) continue;
    // Cada linha contra a média de 1/6 de oitava em volta dela.
    const auto a = static_cast<size_t>(static_cast<double>(k) * 0.944),
               b = std::min(n, static_cast<size_t>(static_cast<double>(k) * 1.059) + 1);
    const double relativa = std::norm(f[k]) / ((soma[b] - soma[a]) / static_cast<double>(b - a));
    branco[k] = branco[2 * n - k] = relativa;
    if (relativa > m.crista) {
      m.crista = relativa;
      m.cristaEm = hz;
    }
  }
  m.crista = 10.0 * std::log10(m.crista);
  fft(branco, true);
  for (size_t t = amostras(0.002); t < std::min(n / 2, amostras(0.2)); ++t) {
    if (std::abs(branco[t].real()) > m.pico) {
      m.pico = std::abs(branco[t].real());
      m.picoEm = 1000.0 * static_cast<double>(t) / kSampleRate;
    }
  }
  m.pico /= branco[0].real();
  return m;
}
}  // namespace

CASO("reverb: a cauda fica densa em menos de 60 ms") {
  for (const float tamanho : {0.0f, 0.5f, 1.0f}) {
    for (const float lado : {1.0f, 0.0f}) {
      Reverb fx;
      fx.setSize(tamanho);
      fx.clear();
      const auto s = passa(fx, impulso(0.4, lado, 1.0f - lado));
      // Densidade de ecos (Abel e Huang): em ruído gaussiano, 31,7% das amostras passam de um desvio padrão. 1 = denso.
      // Vale o instante a partir do qual ela não cai mais, até 0,3 s.
      double densoEm = 0.0;
      for (size_t c = 480; c + 480 < amostras(0.3); c += 240) {
        const double desvio = rms(s.l, c - 480, c + 480);
        int fora = 0;
        for (size_t i = c - 480; i < c + 480; ++i) fora += static_cast<double>(std::abs(s.l[i])) > desvio;
        if (fora / 960.0 / 0.3173 < 0.85) densoEm = 1000.0 * static_cast<double>(c + 240) / kSampleRate;
      }
      std::printf("  tamanho %.1f, impulso %s: densa a partir de %.0f ms\n", static_cast<double>(tamanho),
                  lado > 0.0f ? "do mesmo lado" : "do outro lado", densoEm);
      CONFERE(densoEm < 60.0, "densa em %.0f ms", densoEm);
    }
  }
}

CASO("reverb: nenhuma reflexão sozinha se destaca como um eco solto") {
  for (const float tamanho : {0.0f, 0.5f, 1.0f}) {
    Reverb fx;
    fx.setSize(tamanho);
    fx.clear();
    const auto s = passa(fx, impulso(0.2));
    for (const auto* lado : {&s.l, &s.r}) {
      double total = 0.0, maior = 0.0;
      for (const float v : *lado) total += static_cast<double>(v) * static_cast<double>(v);
      // Energia em janelas de 0,1 ms: um estalo limpo concentra tudo em uma delas.
      for (size_t i = 0; i + 5 < lado->size(); ++i) maior = std::max(maior, std::pow(rms(*lado, i, i + 5), 2.0) * 5.0);
      std::printf("  tamanho %.1f: o maior estalo tem %.1f%% da energia dos primeiros 200 ms\n", static_cast<double>(tamanho),
                  100.0 * maior / total);
      CONFERE(maior / total < 0.05, "%.1f%%", 100.0 * maior / total);
    }
  }
}

CASO("reverb: a cauda não tem som metálico, nem no fim") {
  struct Trecho {
    float tamanho;
    double de;
    size_t n;
  };
  // Um modo que dura mais que os outros só aparece quando os outros já caíram: por isso o trecho que começa em 2 s.
  for (const auto& [tamanho, de, n] : {Trecho{0.0f, 0.1, 1 << 14}, {0.5f, 0.1, 1 << 16}, {1.0f, 0.1, 1 << 16}, {1.0f, 2.0, 1 << 17}}) {
    const double rt = static_cast<double>(Reverb::rt60(tamanho));
    // A régua é uma cauda perfeita: ruído gaussiano caindo no mesmo tempo. O acaso dela já tem cristas e picos.
    double cristaIdeal = 0.0, picoIdeal = 0.0, crista = 0.0, pico = 0.0;
    Rng rng(17);
    constexpr int medidas = 8;
    for (int volta = 0; volta < medidas; ++volta) {
      std::vector<float> x(n);
      for (size_t i = 0; i < n; ++i) {
        float g = 0.0f;
        for (int k = 0; k < 12; ++k) g += rng.bipolar();
        x[i] = g * static_cast<float>(std::pow(10.0, -3.0 * static_cast<double>(i) / kSampleRate / rt));
      }
      const auto m = metal(x, 0, n, rt);
      cristaIdeal += m.crista / medidas;
      picoIdeal += m.pico / medidas;
    }
    for (int volta = 0; volta < medidas; volta += 2) {
      Reverb fx;
      fx.setSize(tamanho);
      fx.setDamp(0.2f);
      fx.clear();
      // As linhas balançam devagar: começar em momentos diferentes dá caudas diferentes.
      passa(fx, impulso(0.1 + 0.7 * volta, 1.0e-3f, 0.0f));
      auto entrada = impulso(de + static_cast<double>(n) / kSampleRate + 0.1, volta % 4 == 0 ? 1.0f : 0.0f, volta % 4 == 0 ? 0.0f : 1.0f);
      const auto s = passa(fx, entrada);
      for (const auto* lado : {&s.l, &s.r}) {
        const auto m = metal(*lado, amostras(de), n, rt);
        crista += m.crista / medidas;
        pico += m.pico / medidas;
      }
    }
    std::printf("  tamanho %.1f a partir de %.1f s: crista %.1f dB (cauda perfeita %.1f), autocorrelação %.3f (%.3f)\n",
                static_cast<double>(tamanho), de, crista, cristaIdeal, pico, picoIdeal);
    CONFERE(crista < cristaIdeal + 1.5, "%.1f dB", crista);
    CONFERE(pico < picoIdeal * 1.5, "%.3f", pico);
  }
}

CASO("reverb: uma nota longa continua afinada na cauda") {
  // O balanço que tira o som metálico também desafina, um pouco a cada volta. O ouvido percebe uns 5 centésimos.
  for (const double hz : {220.0, 440.0, 2000.0}) {
    Reverb fx;
    fx.setSize(0.8f);
    fx.clear();
    const auto s = passa(fx, seno(hz, 0.5, 8.0));
    const auto m = medidas::espectro(s.l, amostras(5.0), 1 << 17);
    double e = 0.0, media = 0.0, espalha = 0.0;
    for (size_t k = 1; k < m.size(); ++k) {
      const double cents = 1200.0 * std::log2(static_cast<double>(k) * kSampleRate / (1 << 17) / hz);
      if (std::abs(cents) > 200.0) continue;
      e += m[k] * m[k];
      media += cents * m[k] * m[k];
      espalha += cents * cents * m[k] * m[k];
    }
    media /= e;
    espalha = std::sqrt(espalha / e - media * media);
    std::printf("  %.0f Hz: desvio médio %+.1f, espalhamento %.1f centésimos de semitom\n", hz, media, espalha);
    CONFERE(std::abs(media) < 1.0 && espalha < 5.0, "%.1f e %.1f", media, espalha);
  }
}

CASO("reverb: os dois lados não se parecem, e a cauda é igual em volume") {
  for (const float tamanho : {0.0f, 0.5f, 1.0f}) {
    Reverb fx;
    fx.setSize(tamanho);
    fx.clear();
    const auto s = passa(fx, impulso(2.5, 1.0f, 1.0f));
    const size_t de = amostras(0.06), ate = amostras(0.06 + 0.5 * std::min(4.0, static_cast<double>(Reverb::rt60(tamanho))));
    for (const double hz : {250.0, 1000.0, 4000.0}) {
      const double c = correlacao(oitava(s.l, hz), oitava(s.r, hz), de, ate);
      std::printf("  tamanho %.1f, %.0f Hz: correlação %+.3f\n", static_cast<double>(tamanho), hz, c);
      // A faixa estreita e curta tem poucas amostras independentes: o acaso já dá valores deste porte.
      const double acaso = 3.0 / std::sqrt(static_cast<double>(ate - de) / kSampleRate * hz * 0.7);
      CONFERE(std::abs(c) < std::max(0.15, acaso), "%.3f", c);
    }
    const double lados = db(rms(s.l, de, ate) / rms(s.r, de, ate));
    CONFERE(std::abs(lados) < 1.0, "um lado soa %.1f dB mais alto", lados);
  }
}

CASO("reverb: volume parecido em todos os tamanhos, cauda que termina e silêncio de verdade") {
  double menor = 1e9, maior = -1e9;
  for (const float tamanho : {0.0f, 0.5f, 1.0f}) {
    auto fx = std::make_unique<Reverb>();
    fx->setSize(tamanho);
    fx->clear();
    CONFERE(!fx->tail(), "novo e já soando");
    const double rt = static_cast<double>(Reverb::rt60(tamanho));
    auto entrada = ruido(rt + 1.0, 0.5f);
    const size_t fim = entrada.size();
    entrada.l.resize(fim + amostras(rt * 2.2 + 1.5));
    entrada.r.resize(entrada.l.size());
    const auto s = passa(*fx, entrada);
    const double ganho = db(rms(s.l, fim - 24000, fim) / rms(entrada.l, fim - 24000, fim));
    std::printf("  tamanho %.1f: ruído contínuo sai a %.1f dB da entrada\n", static_cast<double>(tamanho), ganho);
    menor = std::min(menor, ganho);
    maior = std::max(maior, ganho);
    CONFERE(!fx->tail(), "não percebeu o fim da cauda");
    CONFERE(s.l.back() == 0.0f && s.r.back() == 0.0f, "sobrou som");
  }
  CONFERE(maior - menor < 6.0, "varia %.1f dB", maior - menor);
  CONFERE(maior < 3.0 && menor > -12.0, "de %.1f a %.1f dB", menor, maior);
}

// ---------------------------------------------------------------- Estalos

CASO("estalos: mudar qualquer parâmetro com 60 Hz passando fica abaixo de -80 dBFS acima de 10 kHz") {
  const auto entrada = seno(60.0, 0.8, 1.6);
  // Cada medida começa com o efeito vazio: o seno acaba de repente, e essa quina soaria na cauda da medida seguinte.
  const auto passa = [](auto& fx, const Som& s, int bloco = 64, const std::function<void(size_t)>& muda = {}) {
    fx.clear();
    return ::passa(fx, s, bloco, muda);
  };
  // Troca o parâmetro a cada 0,11 s, em pontos que não caem sempre na mesma fase do seno.
  const auto alterna = [](const std::function<void(float)>& f, std::vector<float> valores) {
    return [f, valores, passo = size_t{0}](size_t i) mutable {
      if (i >= 14400 + passo * 5312) f(valores[passo++ % valores.size()]);
    };
  };
  {
    Reverb fx;
    fx.clear();
    confereEstalo("reverb tamanho", passa(fx, entrada, 64, alterna([&](float v) { fx.setSize(v); }, {1.0f, 0.0f, 0.6f})));
    confereEstalo("reverb abafamento", passa(fx, entrada, 64, alterna([&](float v) { fx.setDamp(v); }, {1.0f, 0.0f})));
    confereEstalo("reverb pré-atraso", passa(fx, entrada, 64, alterna([&](float v) { fx.setPreDelay(v); }, {0.1f, 0.0f, 0.25f})));
  }
  {
    Delay fx;
    fx.setTime(0.1f);
    fx.clear();
    confereEstalo("eco tempo", passa(fx, entrada, 64, alterna([&](float v) { fx.setTime(v); }, {0.31f, 0.012f, 0.2f})));
    confereEstalo("eco realimentação", passa(fx, entrada, 64, alterna([&](float v) { fx.setFeedback(v); }, {0.9f, 0.0f})));
    confereEstalo("eco filtros", passa(fx, entrada, 64, alterna([&](float v) { fx.setTone(v, 20000.0f - 9.0f * v); }, {2000.0f, 20.0f})));
    confereEstalo("eco pingue-pongue", passa(fx, entrada, 64, alterna([&](float v) { fx.setPingPong(v); }, {0.0f, 1.0f})));
  }
  {
    Chorus fx;
    confereEstalo("chorus velocidade", passa(fx, entrada, 64, alterna([&](float v) { fx.setRate(v); }, {5.0f, 0.1f})));
    confereEstalo("chorus profundidade", passa(fx, entrada, 64, alterna([&](float v) { fx.setDepth(v); }, {1.0f, 0.0f})));
  }
  {
    const char* nomes[] = {"corte grave", "prateleira grave", "sino 1", "sino 2", "prateleira aguda", "corte agudo"};
    for (int b = 0; b < Equalizer::kBands; ++b) {
      Equalizer fx;
      const auto banda = static_cast<EqBand>(b);
      const std::string nome = std::string("eq ") + nomes[b];
      fx.setBand(banda, 60.0f, 0.0f, 1.0f);
      confereEstalo((nome + " liga").c_str(), passa(fx, entrada, 64, alterna([&](float v) {
        fx.setBand(banda, 60.0f, 12.0f, 1.0f);
        fx.setEnabled(banda, v > 0.0f);
      }, {1.0f, 0.0f})));
      fx.setEnabled(banda, true);
      confereEstalo((nome + " frequência").c_str(),
                    passa(fx, entrada, 64, alterna([&](float v) { fx.setBand(banda, v, 12.0f, 1.0f); }, {5000.0f, 30.0f, 200.0f})));
      confereEstalo((nome + " ganho").c_str(),
                    passa(fx, entrada, 64, alterna([&](float v) { fx.setBand(banda, 60.0f, v, 1.0f); }, {-24.0f, 6.0f, 0.0f})));
      confereEstalo((nome + " q").c_str(),
                    passa(fx, entrada, 64, alterna([&](float v) { fx.setBand(banda, 60.0f, 6.0f, v); }, {10.0f, 0.3f})));
      // Acima de 1 kHz o projeto dos coeficientes é outro, e perto de 0 dB ele passa de um para o outro.
      fx.setBand(banda, 4000.0f, 12.0f, 0.7f);
      const auto liga = alterna([&](float v) { fx.setEnabled(banda, v > 0.0f); }, {0.0f, 1.0f});
      confereEstalo((nome + " 4 kHz liga").c_str(), passa(fx, entrada, 64, liga));
      fx.setEnabled(banda, true);
      const auto ganho = alterna([&](float v) { fx.setBand(banda, 4000.0f, v, 0.7f); }, {-24.0f, 24.0f, 0.001f, -3.0f});
      confereEstalo((nome + " 4 kHz ganho").c_str(), passa(fx, entrada, 64, ganho));
    }
  }
  {
    Compressor fx;
    fx.setRatio(4.0f);
    fx.setThreshold(-20.0f);
    fx.setAttack(1.0f);
    confereEstalo("compressor parado", passa(fx, entrada));
    confereEstalo("compressor limiar", passa(fx, entrada, 64, alterna([&](float v) { fx.setThreshold(v); }, {-50.0f, 0.0f})));
    confereEstalo("compressor razão", passa(fx, entrada, 64, alterna([&](float v) { fx.setRatio(v); }, {1.0f, 100.0f})));
    confereEstalo("compressor joelho", passa(fx, entrada, 64, alterna([&](float v) { fx.setKnee(v); }, {24.0f, 0.0f})));
    confereEstalo("compressor ganho", passa(fx, entrada, 64, alterna([&](float v) { fx.setMakeup(v); }, {12.0f, 0.0f})));
    confereEstalo("compressor compensação", passa(fx, entrada, 64, alterna([&](float v) { fx.setAutoMakeup(v > 0.0f); }, {1.0f, 0.0f})));
    confereEstalo("compressor tempos", passa(fx, entrada, 64, alterna([&](float v) {
      fx.setAttack(v);
      fx.setRelease(v * 10.0f);
    }, {30.0f, 0.5f})));
  }
  {
    BassEnhancer fx;
    confereEstalo("reforço quantidade", passa(fx, entrada, 64, alterna([&](float v) { fx.setAmount(v); }, {1.0f, 0.0f, 0.5f})));
    confereEstalo("reforço limite", passa(fx, entrada, 64, alterna([&](float v) { fx.setLimitHz(v); }, {90.0f, 0.0f, 200.0f, 44.0f})));
  }
  {
    MonoBass fx;
    auto lados = entrada;
    for (auto& v : lados.r) v *= -0.3f;
    confereEstalo("grave em mono liga", passa(fx, lados, 64, alterna([&](float v) { fx.setEnabled(v > 0.0f); }, {1.0f, 0.0f})));
  }
  {
    DjFilter fx;
    confereEstalo("dj gira de ponta a ponta",
                  passa(fx, entrada, 64, alterna([&](float v) { fx.setPosition(v); }, {-1.0f, 1.0f, 0.0f, 0.5f, -0.5f, 0.0f})));
  }
  {
    Ducker fx;
    fx.setDepth(1.0f);
    fx.setAttack(4.0f);
    confereEstalo("abaixamento disparo",
                  passa(fx, entrada, 64, alterna([&](float v) { fx.trigger(static_cast<int>(v)); }, {17.0f, 40.0f})));
    confereEstalo("abaixamento profundidade", passa(fx, entrada, 64, alterna([&](float v) {
      fx.setDepth(v);
      fx.trigger(0);
    }, {0.2f, 1.0f})));
  }
}

// ---------------------------------------------------------------- Eco e chorus

CASO("eco: cada repetição no tempo certo, alternando os lados e perdendo volume") {
  Delay fx;
  fx.setTime(0.25f);
  fx.setFeedback(0.5f);
  fx.setTone(20.0f, 20000.0f);
  fx.clear();
  const auto s = passa(fx, impulso(1.2, 0.5f, 0.5f));
  double antes = 0.0;
  for (int k = 1; k <= 4; ++k) {
    const auto em = static_cast<size_t>(12000 * k);
    const auto& forte = k % 2 == 1 ? s.l : s.r;
    const auto& fraco = k % 2 == 1 ? s.r : s.l;
    const auto maior = std::max_element(forte.begin() + static_cast<long>(em) - 200, forte.begin() + static_cast<long>(em) + 200);
    const auto pos = static_cast<size_t>(maior - forte.begin());
    // O corte agudo em 20 kHz atrasa até meia amostra a cada volta.
    CONFERE(pos >= em && pos <= em + static_cast<size_t>(k / 2), "eco %d em %zu, esperado %zu", k, pos, em);
    CONFERE(db(rms(fraco, em - 200, em + 200) / rms(forte, em - 200, em + 200)) < -40.0, "eco %d vazou para o outro lado", k);
    const double agora = rms(forte, em - 200, em + 200);
    if (k > 1) CONFERE(std::abs(db(agora / antes) + 6.02) < 0.8, "eco %d: %.2f dB", k, db(agora / antes));
    antes = agora;
  }
}

CASO("eco: trocar o tempo não muda o tom do que já está soando") {
  Delay fx;
  fx.setTime(0.4f);
  fx.setFeedback(0.5f);
  fx.clear();
  const auto entrada = seno(1000.0, 0.5, 3.0);
  const auto s = passa(fx, entrada, 64, [&](size_t i) {
    if (i == amostras(1.0) / 64 * 64) fx.setTime(0.15f);
    if (i == amostras(1.8) / 64 * 64) fx.setTime(0.5f);
  });
  // Uma fita acelerando passaria por várias alturas. Aqui a energia tem que continuar em 1 kHz. Só entra na conta de
  // 500 a 2000 Hz: em 3 kHz está o harmônico que a saturação da realimentação cria de propósito.
  for (const double quando : {0.95, 1.75}) {
    const auto m = medidas::espectro(s.l, amostras(quando), 1 << 14);
    double dentro = 0.0, fora = 0.0;
    for (size_t k = 1; k < m.size(); ++k) {
      const double hz = static_cast<double>(k) * kSampleRate / (1 << 14);
      if (hz < 500.0 || hz > 2000.0) continue;
      (std::abs(hz - 1000.0) < 60.0 ? dentro : fora) += m[k] * m[k];
    }
    const double relacao = 10.0 * std::log10(fora / dentro);
    std::printf("  troca em %.1f s: energia fora de 1 kHz %.1f dB\n", quando, relacao);
    CONFERE(relacao < -60.0, "%.1f dB", relacao);
  }
}

CASO("chorus: não apaga os agudos, abre o estéreo e não chia") {
  const auto nivel = [](double hz) {
    Chorus fx;
    fx.setDepth(1.0f);
    fx.setRate(0.6f);
    fx.clear();
    const auto s = passa(fx, seno(hz, 0.5, 14.0));
    return db(std::hypot(rms(s.l, 48000, s.size()), rms(s.r, 48000, s.size())) / (0.5 * std::sqrt(2.0) / std::sqrt(2.0)));
  };
  const double base = nivel(1500.0);
  for (const double hz : {5000.0, 10000.0, 15000.0, 18000.0}) {
    const double v = nivel(hz) - base;
    std::printf("  %5.0f Hz: %+.2f dB em relação a 1,5 kHz\n", hz, v);
    CONFERE(std::abs(v) < 0.8, "%.2f dB", v);
  }
  Chorus fx;
  fx.setDepth(1.0f);
  fx.clear();
  const auto agudo = passa(fx, seno(8000.0, 0.5, 4.0));
  const auto m = medidas::espectro(agudo.l, 48000, 1 << 17);
  double fora = 0.0, dentro = 0.0;
  for (size_t k = 40; k < m.size(); ++k) {
    const double hz = static_cast<double>(k) * kSampleRate / (1 << 17);
    (std::abs(hz - 8000.0) < 400.0 ? dentro : fora) += m[k] * m[k];
  }
  std::printf("  chiado em volta de um seno de 8 kHz: %.1f dB\n", 10.0 * std::log10(fora / dentro));
  CONFERE(10.0 * std::log10(fora / dentro) < -80.0, "%.1f dB", 10.0 * std::log10(fora / dentro));

  Som mono = ruido(6.0, 0.5f);
  mono.r = mono.l;
  Chorus deMono;
  const auto t = passa(deMono, mono);
  const std::vector<double> l(t.l.begin(), t.l.end()), r(t.r.begin(), t.r.end());
  std::printf("  entrada mono: correlação entre os lados %+.3f\n", correlacao(l, r, 4800, l.size()));
  CONFERE(std::abs(correlacao(l, r, 4800, l.size())) < 0.2, "estreito");
}

// ---------------------------------------------------------------- Equalizador

namespace {
// Resposta do circuito analógico que cada banda imita (as fórmulas do "Audio EQ Cookbook", antes de virarem digitais).
double analogico(EqBand banda, double hz, double f0, double ganho, double q) {
  const std::complex<double> s(0.0, hz / f0);
  const double a = std::pow(10.0, ganho / 40.0), ra = std::sqrt(a);
  switch (banda) {
    case EqBand::LowCut: return db(std::abs(s * s / (s * s + s / q + 1.0)));
    case EqBand::HighCut: return db(std::abs(1.0 / (s * s + s / q + 1.0)));
    case EqBand::Bell1:
    case EqBand::Bell2: return db(std::abs((s * s + s * a / q + 1.0) / (s * s + s / (a * q) + 1.0)));
    case EqBand::LowShelf: return db(std::abs(a * (s * s + ra / q * s + a) / (a * s * s + ra / q * s + 1.0)));
    case EqBand::HighShelf: return db(std::abs(a * (a * s * s + ra / q * s + 1.0) / (s * s + ra / q * s + a)));
  }
  return 0.0;
}

struct Banda {
  EqBand tipo;
  float hz, ganho, q;
};
Som impulsoNoEq(const std::vector<Banda>& bandas) {
  Equalizer fx;
  for (const auto& b : bandas) {
    fx.setBand(b.tipo, b.hz, b.ganho, b.q);
    fx.setEnabled(b.tipo, true);
  }
  fx.clear();
  return passa(fx, impulso(1.36));
}
}  // namespace

CASO("equalizador: resposta medida bate com o circuito analógico em 0,25 dB até 16 kHz") {
  std::vector<Banda> todas;
  for (const float g : {-12.0f, -6.0f, 6.0f, 12.0f}) {
    for (const float hz : {40.0f, 120.0f, 1000.0f, 4000.0f, 8000.0f, 12000.0f}) {
      todas.push_back({EqBand::LowShelf, hz, g, 0.707f});
      todas.push_back({EqBand::HighShelf, hz, g, 0.707f});
    }
    for (const float hz : {40.0f, 200.0f, 1000.0f, 3000.0f}) {
      for (const float q : {0.7f, 1.4f, 4.0f}) todas.push_back({EqBand::Bell1, hz, g, q});
    }
  }
  for (const float g : {-6.0f, 6.0f}) {
    for (const float hz : {5000.0f, 8000.0f, 11000.0f}) {
      for (const float q : {1.0f, 2.0f}) todas.push_back({EqBand::Bell2, hz, g, q});
    }
  }
  for (const float hz : {20.0f, 40.0f, 120.0f, 1000.0f, 8000.0f}) todas.push_back({EqBand::LowCut, hz, 0.0f, 0.707f});
  for (const float hz : {500.0f, 2000.0f, 5000.0f, 8000.0f, 12000.0f, 16000.0f}) todas.push_back({EqBand::HighCut, hz, 0.0f, 0.707f});
  const auto piorErro = [](const std::vector<Banda>& ajustes, double limite) {
    double pior = 0.0;
    for (const auto& b : ajustes) {
      double erroDaBanda = 0.0;
      const Resposta h(impulsoNoEq({b}).l);
      for (double f = 20.0; f <= 16000.0; f *= 1.03) {
        const auto k = static_cast<size_t>(std::lround(f * static_cast<double>(h.h.size()) / kSampleRate));
        const double teoria = analogico(b.tipo, h.hz(k), static_cast<double>(b.hz), static_cast<double>(b.ganho), static_cast<double>(b.q));
        if (teoria < -40.0) continue;  // 40 dB abaixo, um décimo de dB não significa nada
        const double erro = db(std::abs(h.h[k])) - teoria;
        if (std::abs(erro) > std::abs(erroDaBanda)) erroDaBanda = erro;
      }
      if (std::abs(erroDaBanda) > std::abs(pior)) pior = erroDaBanda;
      CONFERE(std::abs(erroDaBanda) <= limite, "banda %d em %.0f Hz, %+.0f dB, q %.2f: erro %.2f dB", static_cast<int>(b.tipo),
              static_cast<double>(b.hz), static_cast<double>(b.ganho), static_cast<double>(b.q), erroDaBanda);
    }
    return pior;
  };
  std::printf("  %zu ajustes; pior erro até 16 kHz: %+.3f dB\n", todas.size(), piorErro(todas, 0.25));

  // Sinos muito largos e fortes nos agudos são o limite de um filtro de 2ª ordem em 48 kHz: a curva analógica ainda
  // está inclinada em 24 kHz, e a digital só pode chegar lá plana.
  std::vector<Banda> extremos;
  for (const float hz : {4000.0f, 8000.0f, 12000.0f}) {
    for (const float g : {-12.0f, 12.0f}) {
      for (const float q : {0.5f, 0.7f, 1.0f}) extremos.push_back({EqBand::Bell2, hz, g, q});
    }
  }
  std::printf("  sinos de 12 dB, largos e agudos: pior erro %+.3f dB\n", piorErro(extremos, 0.55));

  // As bandas em série somam em dB.
  const std::vector<Banda> juntas{{EqBand::LowCut, 35.0f, 0.0f, 0.707f},      {EqBand::LowShelf, 110.0f, 4.0f, 0.707f},
                                  {EqBand::Bell1, 350.0f, -4.0f, 1.0f},       {EqBand::Bell2, 3000.0f, 3.0f, 0.9f},
                                  {EqBand::HighShelf, 8000.0f, 4.0f, 0.707f}, {EqBand::HighCut, 16000.0f, 0.0f, 0.707f}};
  const Resposta h(impulsoNoEq(juntas).l);
  double piorJuntas = 0.0;
  for (double f = 20.0; f <= 16000.0; f *= 1.03) {
    const auto k = static_cast<size_t>(std::lround(f * static_cast<double>(h.h.size()) / kSampleRate));
    double teoria = 0.0;
    for (const auto& b : juntas)
      teoria += analogico(b.tipo, h.hz(k), static_cast<double>(b.hz), static_cast<double>(b.ganho), static_cast<double>(b.q));
    piorJuntas = std::max(piorJuntas, std::abs(db(std::abs(h.h[k])) - teoria));
  }
  std::printf("  seis bandas juntas: pior erro %.3f dB\n", piorJuntas);
  CONFERE(piorJuntas <= 0.25, "%.2f dB", piorJuntas);
}

// ---------------------------------------------------------------- Compressor

CASO("compressor: curva estática, joelho e compensação") {
  for (const float joelho : {0.0f, 12.0f}) {
    double pior = 0.0;
    for (double nivel = -50.0; nivel <= 0.0; nivel += 2.5) {
      Compressor fx;
      fx.setThreshold(-24.0f);
      fx.setRatio(4.0f);
      fx.setKnee(joelho);
      fx.setAttack(1.0f);
      fx.setRelease(50.0f);
      fx.clear();
      Som s(24000);
      for (auto* lado : {&s.l, &s.r}) std::fill(lado->begin(), lado->end(), dbToGain(static_cast<float>(nivel)));
      const auto y = passa(fx, s);
      const double passou = nivel + 24.0, k = static_cast<double>(joelho);
      double reducao = passou > 0.0 ? 0.75 * passou : 0.0;
      if (2.0 * std::abs(passou) < k) reducao = 0.75 * (passou + k / 2.0) * (passou + k / 2.0) / (2.0 * k);
      const double erro = db(static_cast<double>(y.l.back())) - (nivel - reducao);
      pior = std::max(pior, std::abs(erro));
      CONFERE(std::abs(static_cast<double>(fx.reductionDb()) - reducao) < 0.02, "medidor %.2f, esperado %.2f",
              static_cast<double>(fx.reductionDb()), reducao);
    }
    std::printf("  joelho %.0f dB: pior erro da curva %.4f dB\n", static_cast<double>(joelho), pior);
    CONFERE(pior < 0.05, "%.3f dB", pior);
  }
  Compressor fx;
  fx.setThreshold(-24.0f);
  fx.setRatio(4.0f);
  fx.setKnee(0.0f);
  fx.setAutoMakeup(true);
  fx.clear();
  Som baixo(4800);
  for (auto* lado : {&baixo.l, &baixo.r}) std::fill(lado->begin(), lado->end(), 0.001f);
  CONFERE(std::abs(db(static_cast<double>(passa(fx, baixo).l.back()) / 0.001) - 9.0) < 0.01, "compensação errada");
}

CASO("compressor: tempos, lados ligados e sidechain externa") {
  Compressor fx;
  fx.setThreshold(-20.0f);
  fx.setRatio(100.0f);
  fx.setKnee(0.0f);
  fx.setAttack(10.0f);
  fx.setRelease(100.0f);
  fx.clear();
  // O outro som comanda: silêncio, depois volume máximo por 0,5 s, depois silêncio.
  const FlushDenormals guarda;
  std::vector<float> chave(72000, 0.0f);
  std::fill(chave.begin() + 4800, chave.begin() + 28800, 1.0f);
  Som s(chave.size());
  std::fill(s.l.begin(), s.l.end(), 0.5f);
  std::fill(s.r.begin(), s.r.end(), 0.25f);
  for (size_t i = 0; i < s.size(); i += 64) fx.process(Bus{&s.l[i], &s.r[i]}, 64, &chave[i], &chave[i]);
  const double total = -db(static_cast<double>(s.l[28799]) / 0.5);
  const double subida = -db(static_cast<double>(s.l[4800 + 479]) / 0.5) / total;
  const double descida = -db(static_cast<double>(s.l[28800 + 4799]) / 0.5) / total;
  std::printf("  redução %.2f dB; em 10 ms fez %.1f%%; 100 ms depois restam %.1f%%\n", total, 100.0 * subida, 100.0 * descida);
  CONFERE(std::abs(total - 19.8) < 0.05, "%.2f dB", total);
  CONFERE(std::abs(subida - 0.632) < 0.01, "%.3f", subida);
  CONFERE(std::abs(descida - 0.368) < 0.01, "%.3f", descida);
  size_t tortos = 0;
  for (size_t i = 0; i < s.size(); ++i) tortos += std::abs(s.l[i] - 2.0f * s.r[i]) > 1.0e-6f;
  CONFERE(tortos == 0, "%zu amostras com ganho diferente entre os lados", tortos);
  CONFERE(s.l[4000] == 0.5f, "mexeu no som sem a chave");
}

// ---------------------------------------------------------------- Graves

CASO("reforço de grave: nascem só o 2º ao 5º harmônico, na mesma proporção em qualquer volume") {
  for (const double hz : {35.0, 50.0, 70.0}) {
    for (const double nivel : {0.5, 0.05}) {
      BassEnhancer fx;
      fx.setLimitHz(90.0f);
      fx.setAmount(1.0f);
      fx.clear();
      const auto s = passa(fx, seno(hz, nivel, 4.0));
      std::printf("  %.0f Hz a %.0f dBFS:", hz, db(nivel));
      double maior = 0.0;
      for (int h = 1; h <= 8; ++h) {
        const double v = db(medidas::amplitudeEm(s.l, hz * h, 96000, 192000) / nivel);
        std::printf(" %d:%.1f", h, v);
        if (h >= 2 && h <= 5) maior = std::max(maior, std::pow(10.0, v / 20.0));
        if (h > 5) CONFERE(v < -60.0, "sobrou o harmônico %d: %.1f dB", h, v);
      }
      const double parada = std::abs(medidas::amplitudeEm(s.l, 0.0, 96000, 192000)) * 0.5 / nivel;
      std::printf("; contínua %.1f dB\n", db(parada));
      CONFERE(db(parada) < -70.0, "contínua %.1f dB", db(parada));
      CONFERE(db(maior) > -12.0, "reforço fraco: %.1f dB", db(maior));
      const double corte = db(medidas::amplitudeEm(s.l, hz, 96000, 192000) / nivel);
      const double esperado = -10.0 * std::log10(1.0 + std::pow(90.0 / hz, 8.0));
      CONFERE(std::abs(corte - esperado) < 0.5, "a fundamental caiu %.1f dB, esperado %.1f", corte, esperado);
    }
  }
}

CASO("reforço de grave: acorde não embola e o que está acima do limite não muda") {
  // Baixo em 41,2 Hz (mi) e 61,7 Hz (si): a distorção comum criaria 20,5 Hz e 82,4 - 61,7 Hz.
  Som s = seno(41.2, 0.35, 4.0);
  const Som outra = seno(61.7, 0.35, 4.0);
  for (size_t i = 0; i < s.size(); ++i) s.l[i] = s.r[i] = s.l[i] + outra.l[i];
  BassEnhancer fx;
  fx.setAmount(1.0f);  // sem corte: dá para ver o que nasce embaixo
  fx.clear();
  const auto y = passa(fx, s);
  const double diferenca = db(medidas::amplitudeEm(y.l, 20.5, 96000, 192000) / 0.35);
  const double soma = db(medidas::amplitudeEm(y.l, 102.9, 96000, 192000) / 0.35);
  std::printf("  mi + si graves: diferença (20,5 Hz) %.1f dB, soma (102,9 Hz) %.1f dB\n", diferenca, soma);
  CONFERE(diferenca < -45.0, "%.1f dB", diferenca);

  Som acorde(amostras(4.0));
  const double notas[] = {392.0, 493.88, 587.33};
  for (size_t i = 0; i < acorde.size(); ++i) {
    double v = 0.0;
    for (const double n : notas) v += 0.2 * std::sin(kTwoPi * std::fmod(n * static_cast<double>(i) / kSampleRate, 1.0));
    acorde.l[i] = acorde.r[i] = static_cast<float>(v);
  }
  BassEnhancer outro;
  outro.setLimitHz(90.0f);
  outro.setAmount(1.0f);
  outro.clear();
  const auto z = medidas::espectro(passa(outro, acorde).l, 48000, 1 << 17);
  double pior = 0.0, onde = 0.0;
  for (size_t k = 30; k < z.size(); ++k) {
    const double hz = static_cast<double>(k) * kSampleRate / (1 << 17);
    bool nota = false;
    for (const double n : notas) nota = nota || std::abs(hz - n) < 5.0;
    if (!nota && z[k] > pior) {
      pior = z[k];
      onde = hz;
    }
  }
  std::printf("  acorde de sol maior com o reforço no máximo: maior intruso %.1f dB, em %.0f Hz\n", db(pior / 0.2), onde);
  CONFERE(db(pior / 0.2) < -46.0, "%.1f dB", db(pior / 0.2));
}

CASO("grave em mono: 40 dB abaixo de 110 Hz, e o cruzamento não abre buraco") {
  MonoBass fx;
  fx.setEnabled(true);
  fx.clear();
  const auto y = passa(fx, ruido(12.0, 0.7f));
  std::vector<float> soma(y.size()), diferenca(y.size());
  for (size_t i = 0; i < y.size(); ++i) {
    soma[i] = y.l[i] + y.r[i];
    diferenca[i] = y.l[i] - y.r[i];
  }
  const auto a = medidas::espectro(soma, 24000, 1 << 18), b = medidas::espectro(diferenca, 24000, 1 << 18);
  const auto faixa = [](const std::vector<double>& m, double de, double ate) {
    double e = 0.0;
    for (size_t k = 0; k < m.size(); ++k) {
      const double hz = static_cast<double>(k) * kSampleRate / (1 << 18);
      if (hz >= de && hz <= ate) e += m[k] * m[k];
    }
    return std::sqrt(e);
  };
  for (const double f : {30.0, 40.0, 60.0, 80.0, 100.0}) {
    const double v = db(faixa(b, f, f * 1.1) / faixa(a, f, f * 1.1));
    std::printf("  %3.0f a %3.0f Hz: diferença %.1f dB abaixo da soma\n", f, f * 1.1, -v);
    CONFERE(v <= -40.0, "%.1f dB", v);
  }
  MonoBass centro, lado;
  for (auto* f : {&centro, &lado}) {
    f->setEnabled(true);
    f->clear();
  }
  const auto c = passa(centro, impulso(1.36));
  const auto d = passa(lado, impulso(1.36, 1.0f, -1.0f));
  const Resposta hc(c.l), hd(d.l);
  double pior = 0.0;
  for (double f = 20.0; f < 20000.0; f *= 1.05) pior = std::max(pior, std::abs(hc.em(f)));
  std::printf("  centro: ondula %.4f dB de 20 Hz a 20 kHz; lados: %.2f dB em 300 Hz, %.2f dB em 400 Hz\n", pior, hd.em(300.0),
              hd.em(400.0));
  CONFERE(pior < 0.02, "%.3f dB", pior);
  CONFERE(std::abs(hd.em(400.0)) < 0.1, "o estéreo perde %.2f dB em 400 Hz", hd.em(400.0));
}

// ---------------------------------------------------------------- Filtro de DJ e abaixamento

CASO("filtro de DJ: as pontas isolam graves e agudos, e a ressonância fica contida") {
  const auto resposta = [](float posicao) {
    DjFilter fx;
    fx.setPosition(posicao);
    fx.clear();
    return Resposta(passa(fx, impulso(1.36)).l);
  };
  const auto grave = resposta(-1.0f), agudo = resposta(1.0f);
  std::printf("  -1: 50 Hz %.1f dB, 1 kHz %.1f dB; +1: 100 Hz %.1f dB, 15 kHz %.1f dB\n", grave.em(50.0), grave.em(1000.0), agudo.em(100.0),
              agudo.em(15000.0));
  CONFERE(std::abs(grave.em(50.0)) < 3.0 && grave.em(1000.0) < -80.0, "ponta grave");
  CONFERE(std::abs(agudo.em(15000.0)) < 3.0 && agudo.em(100.0) < -100.0, "ponta aguda");
  double maior = 0.0;
  for (float p = -1.0f; p <= 1.0f; p += 0.1f) {
    const auto h = resposta(p);
    for (double f = 20.0; f < 20000.0; f *= 1.04) maior = std::max(maior, h.em(f));
  }
  std::printf("  maior pico em todo o curso: %.1f dB\n", maior);
  CONFERE(maior > 3.0 && maior < 7.0, "%.1f dB", maior);
}

CASO("abaixamento: dispara na amostra exata, chega ao fundo no tempo e volta por inteiro") {
  Ducker fx;
  fx.setDepth(0.8f);
  fx.setAttack(5.0f);
  fx.setHold(20.0f);
  fx.setRelease(200.0f);
  fx.clear();
  Som s(24000);
  std::fill(s.l.begin(), s.l.end(), 1.0f);
  std::fill(s.r.begin(), s.r.end(), 1.0f);
  // 100 passa do bloco de 64: o disparo tem que esperar pelo bloco seguinte.
  const auto y = passa(fx, s, 64, [&](size_t i) {
    if (i == 6400) fx.trigger(100);
  });
  size_t primeira = 0;
  while (primeira < y.size() && y.l[primeira] == 1.0f) ++primeira;
  // A curva começa com derivada zero: a primeira amostra ainda pode arredondar para 1.
  CONFERE(primeira >= 6500 && primeira <= 6503, "começou em %zu", primeira);
  CONFERE(std::abs(y.l[6500 + 240] - 0.2f) < 1.0e-4f, "no fundo: %.4f", static_cast<double>(y.l[6500 + 240]));
  CONFERE(std::abs(y.l[6500 + 1199] - 0.2f) < 1.0e-4f, "não segurou");
  CONFERE(std::abs(y.l[6500 + 1200 + 4800] - 0.6f) < 0.01f, "meio da volta: %.3f", static_cast<double>(y.l[6500 + 6000]));
  CONFERE(y.l[6500 + 1200 + 9600] == 1.0f && y.l.back() == 1.0f, "não voltou por inteiro");
}

// ---------------------------------------------------------------- O que vale para todos

CASO("posições neutras: o som sai bit a bit igual") {
  Som x = ruido(1.0, 1.2f);
  x.l[100] = -0.0f;
  x.l[101] = 1.0e-20f;
  const auto igual = [&](const char* nome, auto& fx) {
    const auto y = passa(fx, x);
    size_t erros = 0;
    for (size_t i = 0; i < x.size(); ++i) erros += std::memcmp(&x.l[i], &y.l[i], 4) != 0 || std::memcmp(&x.r[i], &y.r[i], 4) != 0;
    CONFERE(erros == 0, "%s mudou %zu amostras", nome, erros);
  };
  Equalizer eq;
  Compressor comp;
  BassEnhancer reforco;
  MonoBass mono;
  DjFilter dj;
  Ducker duck;
  igual("equalizador novo", eq);
  igual("compressor novo", comp);
  igual("reforço novo", reforco);
  igual("mono novo", mono);
  igual("dj novo", dj);
  igual("abaixamento novo", duck);

  // Usado e devolvido ao neutro, volta a não tocar no som.
  eq.setBand(EqBand::Bell1, 500.0f, 9.0f, 1.0f);
  for (int b = 0; b < Equalizer::kBands; ++b) eq.setEnabled(static_cast<EqBand>(b), true);
  comp.setRatio(8.0f);
  comp.setMakeup(5.0f);
  reforco.setLimitHz(90.0f);
  reforco.setAmount(1.0f);
  mono.setEnabled(true);
  dj.setPosition(0.7f);
  duck.setDepth(1.0f);
  duck.trigger(10);
  passa(eq, x);
  passa(comp, x);
  passa(reforco, x);
  passa(mono, x);
  passa(dj, x);
  passa(duck, x);
  for (int b = 0; b < Equalizer::kBands; ++b) eq.setEnabled(static_cast<EqBand>(b), false);
  comp.setRatio(1.0f);
  comp.setMakeup(0.0f);
  comp.setRelease(20.0f);
  reforco.setLimitHz(0.0f);
  reforco.setAmount(0.0f);
  mono.setEnabled(false);
  dj.setPosition(0.0f);
  const Som espera = ruido(2.0, 0.5f);
  passa(eq, espera);
  passa(comp, espera);
  passa(reforco, espera);
  passa(mono, espera);
  passa(dj, espera);
  igual("equalizador devolvido", eq);
  igual("compressor devolvido", comp);
  igual("reforço devolvido", reforco);
  igual("mono devolvido", mono);
  igual("dj devolvido", dj);
  igual("abaixamento devolvido", duck);
}

namespace {
struct Todos {
  Reverb reverb;
  Delay delay;
  Chorus chorus;
  Equalizer eq;
  Compressor comp;
  BassEnhancer reforco;
  MonoBass mono;
  DjFilter dj;
  Ducker duck;

  void liga() {
    for (int b = 0; b < Equalizer::kBands; ++b) eq.setEnabled(static_cast<EqBand>(b), true);
    eq.setBand(EqBand::LowShelf, 110.0f, 3.0f, 0.707f);
    eq.setBand(EqBand::Bell1, 350.0f, -3.0f, 1.0f);
    eq.setBand(EqBand::Bell2, 3000.0f, 2.0f, 1.0f);
    eq.setBand(EqBand::HighShelf, 9000.0f, 3.0f, 0.707f);
    comp.setRatio(3.0f);
    comp.setAutoMakeup(true);
    reforco.setLimitHz(90.0f);
    reforco.setAmount(0.6f);
    mono.setEnabled(true);
    dj.setPosition(-0.3f);
    duck.setDepth(0.7f);
  }
  // A ordem de um mestre de verdade: envios somados, depois os efeitos em série.
  void bloco(const float* l, const float* r, float* outL, float* outR, int n) {
    std::copy(l, l + n, outL);
    std::copy(r, r + n, outR);
    chorus.process(l, r, outL, outR, n);
    delay.process(l, r, outL, outR, n);
    reverb.process(l, r, outL, outR, n);
    const Bus bus{outL, outR};
    duck.process(bus, n);
    dj.process(bus, n);
    eq.process(bus, n);
    comp.process(bus, n);
    reforco.process(bus, n);
    mono.process(bus, n);
  }
};

void sacode(Todos& t, Rng& rng) {
  const auto v = [&] { return rng.unipolar(); };
  switch (rng.next() % 12) {
    case 0: t.reverb.setSize(v()); break;
    case 1: t.reverb.setDamp(v()); break;
    case 2: t.reverb.setPreDelay(v() * 0.25f); break;
    case 3: t.delay.setTime(v() * 2.5f); break;
    case 4: t.delay.setFeedback(v() < 0.5f ? 0.98f : v()); break;
    case 5: t.delay.setTone(20.0f + v() * 1980.0f, 500.0f + v() * 19500.0f); break;
    case 6: t.chorus.setRate(v() * 5.0f); break;
    case 7:
      t.eq.setBand(static_cast<EqBand>(rng.next() % 6), 20.0f * std::pow(1000.0f, v()), 48.0f * v() - 24.0f, 0.3f + 9.7f * v() * v());
      break;
    case 8: t.comp.setThreshold(-60.0f * v()); break;
    case 9: t.reforco.setLimitHz(v() < 0.2f ? 0.0f : 30.0f + 170.0f * v()); break;
    case 10: t.dj.setPosition(2.0f * v() - 1.0f); break;
    default: t.duck.trigger(static_cast<int>(rng.next() % 200)); break;
  }
}
}  // namespace

CASO("estabilidade: 60 s de ruído forte com todos os parâmetros mudando sem parar") {
  const FlushDenormals guarda;
  auto t = std::make_unique<Todos>();
  t->liga();
  t->reverb.setSize(1.0f);
  t->delay.setFeedback(0.98f);
  Rng rng(99);
  float l[64], r[64], a[64], b[64];
  float maior = 0.0f;
  size_t invalidas = 0;
  const auto roda = [&](size_t blocos, float forca, bool muda) {
    for (size_t i = 0; i < blocos; ++i) {
      if (muda && i % 8 == 0) sacode(*t, rng);
      for (int k = 0; k < 64; ++k) {
        l[k] = forca * rng.bipolar();
        r[k] = forca * rng.bipolar();
      }
      const int n = muda ? static_cast<int>(rng.next() % 64) + 1 : 64;
      t->bloco(l, r, a, b, n);
      for (int k = 0; k < n; ++k) {
        invalidas += !std::isfinite(a[k]) || !std::isfinite(b[k]);
        maior = std::max({maior, std::abs(a[k]), std::abs(b[k])});
      }
    }
  };
  roda(45000 * 2, 4.0f, true);  // blocos de tamanho sorteado: em média 60 s
  std::printf("  maior amostra na saída, com ruído de +12 dBFS na entrada: %.1f\n", static_cast<double>(maior));
  CONFERE(invalidas == 0, "%zu amostras inválidas", invalidas);
  CONFERE(maior < 4000.0f, "%.1f", static_cast<double>(maior));

  // Os envios sozinhos, no pior ajuste e parados: 60 s sem crescer.
  Reverb reverb;
  Delay delay;
  reverb.setSize(1.0f);
  reverb.setDamp(1.0f);
  delay.setFeedback(0.98f);
  delay.setTone(20.0f, 20000.0f);
  delay.setTime(0.01f);
  const auto entrada = ruido(60.0, 4.0f);
  const auto s = passa(reverb, entrada), e = passa(delay, entrada);
  for (const auto* som : {&s, &e}) {
    const double cedo = rms(som->l, amostras(18.0), amostras(28.0)), tarde = rms(som->l, amostras(50.0), amostras(60.0));
    std::printf("  %s: de 18 a 28 s %.2f, de 50 a 60 s %.2f\n", som == &s ? "reverb" : "eco", cedo, tarde);
    CONFERE(std::abs(db(tarde / cedo)) < 0.5, "cresceu %.2f dB", db(tarde / cedo));
  }
}

CASO("entrada inválida: NaN e infinito não ficam presos em nenhum efeito") {
  const FlushDenormals guarda;
  auto t = std::make_unique<Todos>();
  t->liga();
  t->reverb.setSize(0.0f);
  t->delay.setTime(0.05f);
  constexpr float nan = std::numeric_limits<float>::quiet_NaN(), inf = std::numeric_limits<float>::infinity();
  // Parâmetros inválidos também chegam: um arquivo de música corrompido, por exemplo.
  for (const float v : {nan, inf, -inf}) {
    t->reverb.setSize(v);
    t->reverb.setDamp(v);
    t->reverb.setPreDelay(v);
    t->delay.setTime(v);
    t->delay.setFeedback(v);
    t->delay.setTone(v, v);
    t->delay.setPingPong(v);
    t->chorus.setRate(v);
    t->chorus.setDepth(v);
    t->eq.setBand(EqBand::Bell1, v, v, v);
    t->comp.setThreshold(v);
    t->comp.setRatio(v);
    t->comp.setKnee(v);
    t->comp.setAttack(v);
    t->comp.setRelease(v);
    t->comp.setMakeup(v);
    t->reforco.setLimitHz(v);
    t->reforco.setAmount(v);
    t->dj.setPosition(v);
    t->duck.setDepth(v);
    t->duck.setAttack(v);
    t->duck.setRelease(v);
  }
  t->reverb.setSize(0.0f);
  t->delay.setTime(0.05f);
  t->delay.setFeedback(0.3f);
  Rng rng(3);
  float a[64], b[64];
  size_t tortas = 0;
  for (int i = 0; i < 6000; ++i) {
    float l[64], r[64];
    for (int k = 0; k < 64; ++k) {
      l[k] = r[k] = i < 3000 ? 0.3f * rng.bipolar() : 0.0f;
      if (i > 100 && i < 200 && k % 7 == 0) l[k] = k % 2 == 0 ? nan : inf;
      if (i > 100 && i < 200 && k % 11 == 0) r[k] = -inf;
    }
    if (i > 100 && i < 200) {
      // Cada efeito em série recebe o valor inválido direto, sem o anterior para limpar.
      Som s(64);
      for (int k = 0; k < 64; ++k) {
        s.l[static_cast<size_t>(k)] = l[k];
        s.r[static_cast<size_t>(k)] = r[k];
      }
      const auto direto = [&](auto& fx) {
        Som c = s;
        fx.process(Bus{c.l.data(), c.r.data()}, 64);
      };
      direto(t->dj);
      direto(t->eq);
      direto(t->comp);
      direto(t->reforco);
      direto(t->mono);
    }
    t->bloco(l, r, a, b, 64);
    if (i >= 200) {
      for (int k = 0; k < 64; ++k) tortas += !std::isfinite(a[k]) || !std::isfinite(b[k]) || std::abs(a[k]) > 20.0f;
    }
  }
  CONFERE(tortas == 0, "%zu amostras inválidas depois da falha", tortas);
  CONFERE(std::abs(a[63]) < 1.0e-6f, "sobrou %.2e no silêncio", static_cast<double>(a[63]));
}

CASO("o tamanho do bloco não muda o resultado") {
  const auto entrada = ruido(0.7, 0.5f);
  const auto roda = [&](int bloco) {
    const FlushDenormals guarda;
    auto t = std::make_unique<Todos>();
    t->liga();
    Som s(entrada.size());
    Rng rng(4);
    for (size_t i = 0; i < s.size();) {
      const int n = std::min(static_cast<int>(s.size() - i), bloco > 0 ? bloco : static_cast<int>(rng.next() % 64) + 1);
      t->bloco(&entrada.l[i], &entrada.r[i], &s.l[i], &s.r[i], n);
      i += static_cast<size_t>(n);
    }
    return s;
  };
  const auto a = roda(64);
  for (const int bloco : {1, 0}) {
    const auto b = roda(bloco);
    double pior = 0.0;
    for (size_t i = 0; i < a.size(); ++i) pior = std::max(pior, static_cast<double>(std::abs(a.l[i] - b.l[i])));
    std::printf("  bloco %s: maior diferença %.1f dBFS\n", bloco == 1 ? "de 1" : "sorteado", db(pior));
    CONFERE(db(pior) < -90.0, "%.1f dBFS", db(pior));
  }
}

CASO("custo: todos os efeitos ligados usam até 6% de um núcleo") {
  const FlushDenormals guarda;
  auto t = std::make_unique<Todos>();
  t->liga();
  const auto entrada = ruido(2.0, 0.3f);
  Som s(entrada.size());
  const auto mede = [&](const std::function<void(size_t)>& f) {
    double melhor = 1e9;
    for (int volta = 0; volta < 6; ++volta) {
      const double antes = cpuAgora();
      for (size_t i = 0; i + 64 <= s.size(); i += 64) f(i);
      melhor = std::min(melhor, cpuAgora() - antes);
    }
    return 100.0 * melhor / 2.0;
  };
  const auto envio = [&](const char* nome, auto& fx) {
    std::printf("  %-14s %.2f%%\n", nome, mede([&](size_t i) { fx.process(&entrada.l[i], &entrada.r[i], &s.l[i], &s.r[i], 64); }));
    std::fill(s.l.begin(), s.l.end(), 0.0f);
    std::fill(s.r.begin(), s.r.end(), 0.0f);
  };
  envio("reverb", t->reverb);
  envio("eco", t->delay);
  envio("chorus", t->chorus);
  s = entrada;
  const auto serie = [&](const char* nome, auto& fx) {
    std::printf("  %-14s %.2f%%\n", nome, mede([&](size_t i) {
      std::copy_n(&entrada.l[i], 64, &s.l[i]);
      std::copy_n(&entrada.r[i], 64, &s.r[i]);
      fx.process(Bus{&s.l[i], &s.r[i]}, 64);
    }));
  };
  serie("equalizador", t->eq);
  serie("compressor", t->comp);
  serie("reforço", t->reforco);
  serie("mono", t->mono);
  serie("dj", t->dj);
  const double total = mede([&](size_t i) {
    if (i % 24000 < 64) t->duck.trigger(0);
    t->bloco(&entrada.l[i], &entrada.r[i], &s.l[i], &s.r[i], 64);
  });
  std::printf("  todos juntos   %.2f%% de um núcleo\n", total);
  CONFERE(total < 6.0, "%.2f%%", total);
}
