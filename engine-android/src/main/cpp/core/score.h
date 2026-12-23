// A música compilada: imutável, montada fora da thread de áudio e entregue pronta para tocar.
#pragma once

#include <array>
#include <cstdint>
#include <memory>
#include <vector>

#include "common.h"
#include "notes.h"

namespace ressoa {

inline constexpr int kTicksPerBeat = 480;  // semínima

// Controles de um canal. Os dez primeiros seguem AutomationTarget do Kotlin; os números fazem parte do contrato.
enum class Control : int32_t {
  GainDb = 0, LowPassHz, HighPassHz, Resonance, Reverb, Delay, Drive, Pan, Bend, Modulation,
  Chorus, Duck, Mono,  // Mono: 0 não, 1 abaixo de 120 Hz, 2 a faixa inteira
  Count
};
inline constexpr int kControls = static_cast<int>(Control::Count);

enum class MasterParam : int32_t { ReverbSize = 0, ReverbDamp, DelayBeats, DelayFeedback, Glue, MonoBass, GainDb, Count };
inline constexpr int kMasterParams = static_cast<int>(MasterParam::Count);

// Os filtros andam em oitavas, que é como o ouvido mede altura. Zero ou menos em Hz quer dizer desligado.
inline constexpr float kLowPassOff = 14.5f, kHighPassOff = 3.4f;
float toInternal(Control control, float value);

// O que chega do Kotlin, em vetores simples e sem ordem obrigatória.
struct ScoreSource {
  struct Note { int32_t tick, length, track, pitch; float velocity; };
  struct Tempo { int32_t tick; double bpm; };
  struct Meter { int32_t tick, beats, unit; };
  struct Section { int32_t tick, kind; };
  struct Point { int32_t tick; float value; };
  struct Lane { int32_t track; Control target; std::vector<Point> points; };
  struct Track { std::array<float, kControls> fixed{}; bool drums = false, legato = false; };

  int32_t length = 0;
  std::vector<Note> notes;
  std::vector<Tempo> tempos;
  std::vector<Meter> meters;
  std::vector<Section> sections;
  std::vector<Lane> lanes;
  std::vector<Track> tracks;
  std::array<float, kMasterParams> master{0.5f, 0.5f, 0.75f, 0.35f, 0.0f, 0.0f};
};

struct Score {
  static constexpr int32_t kDrop = 6;  // SectionKind.DROP

  struct Note { int32_t tick, end; int16_t track, pitch; float velocity; };
  // Trecho de andamento fixo. `at` conta amostras desde o começo, em velocidade normal.
  struct Span { double tick, at, perTick, bpm; };
  struct Bar { int32_t tick, pulse, beats, unit; };  // pulse: tiques do tempo que o pé bate (semínima pontuada em 6/8)
  struct Section { int32_t tick, kind; };
  struct Lane { int32_t track; Control target; std::vector<ScoreSource::Point> points; };
  struct Track { std::array<float, kControls> fixed; bool drums, legato; uint32_t automated; };

  // Ordena, corta o que passa do fim e ignora o que aponta para faixa que não existe. Nulo quando não há música.
  static std::unique_ptr<const Score> build(const ScoreSource& source);

  double samplesAt(double tick) const;
  double tickAt(double samples) const;
  const Span& spanAt(double tick) const;
  int barAt(double tick) const;      // último compasso que começa até `tick`
  int sectionAt(double tick) const;  // -1 antes da primeira
  int32_t barEnd(int bar) const;
  int32_t dropFrom(int32_t tick) const;  // o próximo drop a partir daqui; se não houver, o primeiro; -1 sem nenhum

  int32_t length = 0;
  int32_t longest = 0;  // a nota mais comprida: até onde procurar as que atravessam um ponto
  std::vector<Note> notes;
  std::vector<Span> spans;
  std::vector<Bar> bars;
  std::vector<Section> sections;
  std::vector<Lane> lanes;
  std::vector<Track> tracks;
  std::array<float, kMasterParams> master{};
};

}  // namespace ressoa
