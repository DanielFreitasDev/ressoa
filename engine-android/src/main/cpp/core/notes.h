// Contrato entre quem pede notas (sequenciador, teclado, telas) e quem faz o som delas.
#pragma once

#include <array>
#include <cstdint>

#include "bus.h"

namespace ressoa {

// As faixas da música ficam nos primeiros canais; os seguintes são ao vivo: teclado, grade, teremim, bateria, criança...
inline constexpr int kTracks = 16;
inline constexpr int kLiveChannels = 8;
inline constexpr int kChannels = kTracks + kLiveChannels;
inline constexpr float kLeaveSeconds = 0.005f;  // quanto uma nota calada leva para sumir

struct NoteStart {
  int32_t id = 0;  // quem pediu usa o mesmo número para soltar
  int32_t channel = 0;
  float pitch = 60.0f;     // número MIDI, com frações para afinações fora do piano
  float velocity = 0.8f;   // 0 a 1
  float seconds = -1.0f;   // duração já sabida (sequenciador), ou -1 ao vivo: subidas e varreduras cabem na nota
};

// Um som de um canal: parâmetros de síntese, amostras de um instrumento real ou um conjunto de bateria.
// Imutável para a thread de áudio depois de entregue. Quem define os tipos é instrument.h.
class Instrument;

struct Snapshot;

// Quanto um som manda por conta própria a cada efeito, de 0 a 1. Soma-se ao envio da faixa.
struct OwnSends {
  float reverb = 0.0f, delay = 0.0f, chorus = 0.0f;
};

// As entradas dos efeitos, para as peças de bateria: dentro do mesmo canal, a palma pode ter sala e o bumbo não.
struct PieceSends {
  struct Group {  // a música e as notas ao vivo têm efeitos separados
    Bus reverb, delay, chorus;
    bool reverbFed = false, delayFed = false, chorusFed = false;  // quem soma avisa, e o efeito acorda
  };
  Group music, live;
  std::array<float, kChannels> from{}, to{};  // volume de cada canal no começo e no fim do bloco
  Group& of(int channel) { return channel < kTracks ? music : live; }
};

class NoteRenderer {
 public:
  virtual ~NoteRenderer() = default;

  // Tudo roda na thread de áudio: sem alocar, sem travar. O bloco já vem cortado no evento, então a nota
  // começa sempre na primeira amostra do próximo render().
  virtual void setInstrument(int channel, const Instrument* instrument) = 0;  // as notas que já soam terminam com o som antigo
  virtual void start(const NoteStart& note) = 0;
  virtual void release(int channel, int32_t id) = 0;
  virtual void releaseAll(int channel) = 0;  // solta tudo, com a cauda natural
  virtual void silence(int channel) = 0;     // cala em kLeaveSeconds, sem estalo; -1 vale para todos
  virtual void slide(int channel, int32_t id, float pitch, float seconds) = 0;  // teremim: a nota que soa anda até outra altura
  virtual void setBend(int channel, float semitones) = 0;  // em um conjunto de bateria, só o bumbo acompanha
  virtual void setModulation(int channel, float amount) = 0;  // 0 a 1: pressão da caneta, eixo vertical do teremim, automação
  virtual void setLegato(int channel, bool on) = 0;           // nota nova sobre nota presa desliza sem novo ataque
  virtual void setBeat(double beatsPerSecond, double beat) = 0;  // para movimentos presos ao andamento

  // O envio próprio do som que está no canal. Quem o aplica é a mesa, depois dos filtros e do volume da faixa.
  virtual OwnSends sends(int channel) const = 0;

  // Soma cada canal no bloco dele e marca em `active` os que produziram som. `pieces` pode ser nulo.
  virtual void render(std::array<BusBlock, kChannels>& out, std::array<bool, kChannels>& active, int frames, PieceSends* pieces) = 0;

  virtual int sounding() const = 0;
  virtual bool uses(const Instrument* instrument) const = 0;  // o motor só apaga um instrumento que ninguém usa mais
  virtual void describe(Snapshot& shot) const = 0;            // acrescenta à fotografia as notas que estão soando
};

}  // namespace ressoa
