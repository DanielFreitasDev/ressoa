// Um VoicePool pronto para os testes: monta timbres por parâmetros, toca e grava.
#pragma once

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <ctime>
#include <fstream>
#include <memory>
#include <string>
#include <utility>
#include <vector>

#include "../core/engine.h"
#include "../core/instrument.h"
#include "../core/voice_pool.h"

namespace palco {

using namespace ressoa;

// O verificador de tempo real pesa no relógio: com ele ligado, o custo só é mostrado.
#if __has_feature(realtime_sanitizer) || __has_feature(address_sanitizer)
inline constexpr bool kVerificador = true;
#else
inline constexpr bool kVerificador = false;
#endif

struct Som {
  std::vector<float> l, r;
};

using Ajustes = std::vector<std::pair<int, float>>;

// Parâmetro de um oscilador, de um filtro, de um LFO e de uma ligação da matriz.
inline int osc(int i, int id) { return param::kOsc + i * param::kOscStride + id; }
inline int filtro(int i, int id) { return param::kFilter + i * param::kFilterStride + id; }
inline int lfoDe(int i, int id) { return param::kLfo + i * param::kLfoStride + id; }
inline int fm(int de, int para) { return param::kFm + de * 4 + para; }
inline int liga(int de, int para) { return param::kMatrix + de * param::kDestStride + para; }

inline std::unique_ptr<Patch> patchDe(const Ajustes& ajustes, Patch::Tables tabelas = {}) {
  PatchValues v = defaultPatchValues();
  for (const auto& [id, valor] : ajustes) v[static_cast<size_t>(id)] = valor;
  return Patch::make(v.data(), static_cast<int>(v.size()), std::move(tabelas));
}

inline SampleSettings ajustesDe(const Ajustes& ajustes) {
  std::array<float, param::kSampleParamCount> v{};
  for (size_t i = 0; i < v.size(); ++i) v[i] = sampleSpecs()[i].base;
  for (const auto& [id, valor] : ajustes) v[static_cast<size_t>(id)] = valor;
  return SampleSettings::make(v.data(), static_cast<int>(v.size()));
}

class Palco {
  // Vem antes das vozes para morrer depois delas, que ainda devolvem as gravações que seguram.
  std::vector<std::unique_ptr<Instrument>> guardados_;

 public:
  VoicePool vozes;

  const Instrument* da(int canal, std::unique_ptr<Instrument> instrumento) {
    guardados_.push_back(std::move(instrumento));
    vozes.setInstrument(canal, guardados_.back().get());
    return guardados_.back().get();
  }
  const Instrument* sintese(int canal, const Ajustes& ajustes, Patch::Tables tabelas = {}) {
    return da(canal, Instrument::synth(patchDe(ajustes, std::move(tabelas)), canal + 100));
  }
  // Tudo o que mexe nas vozes roda como na thread de áudio: com o verificador ligado, uma alocação derruba o teste.
  void toca(int canal, int id, float altura, float forca = 0.8f, float segundos = -1.0f) noexcept RESSOA_RT {
    vozes.start({id, canal, altura, forca, segundos});
  }
  void solta(int canal, int id) noexcept RESSOA_RT { vozes.release(canal, id); }
  void cala(int canal) noexcept RESSOA_RT { vozes.silence(canal); }
  void desliza(int canal, int id, float altura, float segundos) noexcept RESSOA_RT { vozes.slide(canal, id, altura, segundos); }

  // Grava a soma dos canais. O som vai para o fim de `som`.
  void grava(Som& som, double segundos, int bloco = kMaxBlock) {
    auto falta = static_cast<int>(std::lround(segundos * kSampleRate));
    while (falta > 0) {
      const int n = std::min(bloco, falta);
      for (auto& b : saida_) b.clear();
      {
        const FlushDenormals zero;
        bloco_(n);
      }
      for (int i = 0; i < n; ++i) {
        float l = 0.0f, r = 0.0f;
        for (const auto& b : saida_) {
          l += b.l[static_cast<size_t>(i)];
          r += b.r[static_cast<size_t>(i)];
        }
        som.l.push_back(l);
        som.r.push_back(r);
      }
      falta -= n;
    }
  }
  Som grava(double segundos) {
    Som som;
    grava(som, segundos);
    return som;
  }

  std::array<bool, kChannels> ativos{};

 private:
  void bloco_(int n) noexcept RESSOA_RT { vozes.render(saida_, ativos, n, nullptr); }

  std::array<BusBlock, kChannels> saida_;
};

// Volume integrado pela norma ITU-R BS.1770, sem as portas de silêncio.
inline double lufs(const Som& s, double de, double ate) {
  double soma = 0.0;
  for (const auto* x : {&s.l, &s.r}) {
    double a1 = 0, a2 = 0, b1 = 0, b2 = 0, c1 = 0, c2 = 0, d1 = 0, d2 = 0, e = 0.0;
    const auto ini = static_cast<size_t>(de * kSampleRate), fim = static_cast<size_t>(ate * kSampleRate);
    for (size_t i = 0; i < fim; ++i) {
      const double v = (*x)[i];
      const double y = 1.53512485958697 * v - 2.69169618940638 * a1 + 1.19839281085285 * a2 + 1.69065929318241 * b1 - 0.73248077421585 * b2;
      a2 = a1;
      a1 = v;
      b2 = b1;
      b1 = y;
      const double z = y - 2.0 * c1 + c2 + 1.99004745483398 * d1 - 0.99007225036621 * d2;
      c2 = c1;
      c1 = y;
      d2 = d1;
      d1 = z;
      if (i >= ini) e += z * z;
    }
    soma += e / static_cast<double>(fim - ini);
  }
  return -0.691 + 10.0 * std::log10(soma);
}

// Segundos de processador que esta thread já gastou. O do relógio não serve: a máquina é dividida com outros trabalhos.
inline double cpuAgora() {
  timespec t{};
  clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t);
  return static_cast<double>(t.tv_sec) + 1.0e-9 * static_cast<double>(t.tv_nsec);
}

// Quanto custa um trabalho. A porcentagem de um núcleo só serve para mostrar: ela muda com o computador e, no mesmo computador, sobe
// mais de metade quando os outros programas apertam. O limite de um teste é em notas de seno do próprio motor, medidas alternadas com
// o trabalho: a régua sofre os mesmos vizinhos. Em um Ryzen 5 4600G livre, cem notas são uns 6% de um núcleo.
struct Custo {
  double porcento, notas;
};

// Quanto o limite de um teste pode esticar. Ele foi medido em um Ryzen 5 4600G, e lá não estica nada. Em outro processador a proporção
// entre as contas é outra: no do GitHub, a escada com saturação passa de 258 para 347 notas com o mesmo código, porque o seno barateou
// mais que ela. Fora daqui, então, o teste só acusa o que ficou uma vez e meia mais caro.
inline double folga() {
  std::ifstream processador("/proc/cpuinfo");
  for (std::string linha; std::getline(processador, linha);) {
    if (linha.starts_with("model name")) return linha.find("Ryzen 5 4600G") != std::string::npos ? 1.0 : 1.5;
  }
  return 1.5;
}

// `trabalho` calcula `segundos` de som. Dos dois lados vale a melhor de várias voltas.
template <class F>
Custo custo(F&& trabalho, double segundos) {
  Palco regua;
  regua.sintese(0, {});
  for (int i = 0; i < VoicePool::kVoices; ++i) regua.toca(0, i, 36.0f + static_cast<float>(i));
  Som s;
  constexpr double kTrecho = 0.2;
  const auto volta = [](auto&& f, double quanto) {
    const double antes = cpuAgora();
    f();
    return (cpuAgora() - antes) / quanto;
  };
  double melhor = 1.0e9, seno = 1.0e9;
  for (int k = 0; k < 16; ++k) {
    s.l.clear();
    s.r.clear();
    seno = std::min(seno, volta([&] { regua.grava(s, kTrecho); }, kTrecho));
    melhor = std::min(melhor, volta(trabalho, segundos));
  }
  return {melhor * 100.0, melhor / seno * VoicePool::kVoices};
}

// O das vozes que já soam em `p`.
inline Custo custo(Palco& p) {
  p.grava(0.2);
  Som s;
  s.l.reserve(9600);
  s.r.reserve(9600);
  return custo(
      [&] {
        s.l.clear();
        s.r.clear();
        p.grava(s, 0.2);
      },
      0.2);
}

// WAV de 16 bits, para ouvir o que os testes tocam. Só grava se RESSOA_WAV disser em que pasta.
inline void salva(const Som& som, const std::string& nome) {
  const char* pasta = std::getenv("RESSOA_WAV");
  if (pasta == nullptr) return;
  std::FILE* f = std::fopen((std::string(pasta) + "/" + nome + ".wav").c_str(), "wb");
  if (f == nullptr) return;
  const auto bytes = static_cast<uint32_t>(som.l.size() * 4);
  auto u32 = [f](uint32_t v) { std::fwrite(&v, 4, 1, f); };
  auto u16 = [f](uint16_t v) { std::fwrite(&v, 2, 1, f); };
  std::fwrite("RIFF", 1, 4, f);
  u32(36 + bytes);
  std::fwrite("WAVEfmt ", 1, 8, f);
  u32(16);
  u16(1);
  u16(2);
  u32(48000);
  u32(48000 * 4);
  u16(4);
  u16(16);
  std::fwrite("data", 1, 4, f);
  u32(bytes);
  for (size_t i = 0; i < som.l.size(); ++i) {
    for (const float x : {som.l[i], som.r[i]}) {
      const auto v = static_cast<int16_t>(std::lround(std::clamp(x, -1.0f, 1.0f) * 32767.0f));
      std::fwrite(&v, 2, 1, f);
    }
  }
  std::fclose(f);
}

}  // namespace palco
