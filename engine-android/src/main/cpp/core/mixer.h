// A mesa de som: junta as faixas, os efeitos de envio e a cadeia de saída.
#pragma once

#include <array>

#include "bus.h"
#include "channel.h"
#include "fx_bass.h"
#include "fx_chorus.h"
#include "fx_compressor.h"
#include "fx_delay.h"
#include "fx_dj_filter.h"
#include "fx_ducker.h"
#include "fx_equalizer.h"
#include "fx_reverb.h"
#include "notes.h"
#include "score.h"

namespace ressoa {

// Controles ao vivo da saída. Os números fazem parte do contrato com o Kotlin.
enum class OutputParam : int32_t { BassDb = 0, TrebleDb, DjFilter, SpeakerLowHz, BassHarmonics, MusicGainDb, ShakeHz, ShakeDb, Count };

using Voices = std::array<BusBlock, kChannels>;
using Heard = std::array<bool, kChannels>;

class Mixer {
 public:
  Mixer();

  Channel& channel(int i) { return channels_[static_cast<size_t>(i)]; }
  const Channel& channel(int i) const { return channels_[static_cast<size_t>(i)]; }
  void setMaster(MasterParam param, float value);
  void setOutput(OutputParam param, float value);
  // Leva os acertos da saída direto ao valor pedido. Só com tudo em silêncio: com som, seria um estalo.
  void settleOutput();
  void setBeat(double seconds);  // quanto dura a semínima agora: prende o eco e a volta do abaixamento ao andamento
  void kick() { duck_.trigger(0); }

  // No começo de cada passo de controle. `gate` é o volume geral das faixas da música.
  void tick(float gate);
  // Quanto se ouve da sala, do eco e do chorus da música, também a cada passo.
  void setRoom(float level) { room_.next(level); }
  // Apaga o que ainda soaria neles. São até 2 MB zerados: só na pausa, e não a cada nota.
  void emptyRoom();

  // Limpa os envios. Quem soa fora das faixas (área Frequência) pode somar neles antes de process().
  MixBus begin(Bus dry);
  // As entradas para as peças de bateria. Depois que elas somarem, hear() acorda os efeitos que receberam som.
  PieceSends pieces(int at, int n);
  void hear(const PieceSends& pieces);
  // Soma tudo em `out`: faixas, notas ao vivo e `out` como veio (arquivo do celular, contagem), pela cadeia de saída.
  void process(Voices& voices, const Heard& heard, Bus out, int at, int n);
  // Troca por harmônicos o grave que a caixa em uso não toca. Vem à parte porque só interessa ao ouvido.
  bool reinforces() const { return harmonics_.active(); }
  void reinforce(Bus out, int n) { harmonics_.process(out, n); }

  bool asleep() const;
  // A música já acabou de soar, com cauda e tudo. Um eco lento tem buracos entre as repetições, e eles não contam.
  bool musicFaded() const;

 private:
  void retime();
  void settleGain();

  struct Rack {
    Reverb reverb;
    Delay delay;
    Chorus chorus;
    BusBlock toReverb, toDelay, toChorus;
    Rack();
    MixBus bus(Bus dry) { return {dry, toReverb.bus(), toDelay.bus(), toChorus.bus()}; }
    void clear();
    void hear(const Channel& channel);
    void hear(const PieceSends::Group& pieces);
    PieceSends::Group pieces() { return {toReverb.bus(), toDelay.bus(), toChorus.bus()}; }
    void process(Bus out, int n);
    void empty();
    bool tail() const { return reverb.tail() || delay.tail() || chorus.tail(); }
  };

  std::array<Channel, kChannels> channels_;
  // A música e as notas ao vivo têm efeitos separados: a sala da música, a cola e o ganho dela não mexem no teclado.
  Rack music_, live_;
  BusBlock musicOut_, roomOut_, duckEnvelope_;
  Ducker duck_;
  MonoBass monoBass_;
  Compressor glue_;
  Smoothed musicDb_;
  Smoothed songDb_;  // o volume que a própria música traz
  Ramp musicGain_, room_;
  Equalizer tone_;
  DjFilter dj_;
  BassEnhancer harmonics_;
  double delayBeats_ = 0.75, beat_ = 0.5;
  float delaySeconds_ = 0.375f;
  bool awake_ = false;  // a música soa, contando a cauda
  int faded_ = 1 << 24;
  float shakeHz_ = 60.0f, shakeDb_ = 0.0f;
};

}  // namespace ressoa
