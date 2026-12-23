// O que o motor conta para fora: avisos com a amostra exata e fotografias do que está soando.
#pragma once

#include <array>
#include <cstdint>

#include "rings.h"

namespace ressoa {

// Os números fazem parte do contrato com o Kotlin (EventKind). O que vai em a, b e c:
//   NoteOn   canal, id, a = altura, b = força, c = segundos (-1 ao vivo)     NoteOff  canal, id, a = altura, b = força
//   Kick     canal, id, a = força                                           Section  id = índice, a = papel, b = tique
//   Bar      id = compasso, a = tempos, b = unidade, c = BPM                 Beat     id = tempo, a = compasso, c = BPM
// Na contagem de entrada, Beat vem com canal -1 e a = tempos que faltam.
enum class EventType : int32_t { ToneOn = 1, ToneOff, NoteOn, NoteOff, Kick, Section, Bar, Beat, SongEnd };

struct Event {
  int64_t frame = 0;  // amostra em que o som sai do motor
  int32_t type = 0;
  int32_t channel = 0;
  int32_t id = 0;
  float a = 0.0f, b = 0.0f, c = 0.0f;
};
using Events = Broadcast<Event, 4096>;

// Fotografia do que está soando, tirada a cada kSnapshotFrames. O visual lê a que corresponde ao que o ouvido escuta.
struct Sounding {
  int32_t id = 0;
  int16_t channel = 0;  // -1: área Frequência
  int16_t shape = 0;    // onda, para a área Frequência; índice do timbre, para notas
  float hz = 0.0f, level = 0.0f, pan = 0.0f;
  float age = 0.0f;  // segundos desde o ataque; negativo quando a nota já foi solta
};
struct Snapshot {
  static constexpr int kMax = 32;
  int64_t frame = 0;
  // A música nesta amostra e quanto ela anda por amostra até a próxima fotografia (0 quando parada).
  double tick = 0.0, seconds = 0.0, ticksPerFrame = 0.0, secondsPerFrame = 0.0;
  int64_t fileFrame = 0;  // posição no arquivo do celular, na taxa dele
  float bpm = 0.0f;       // já com a velocidade escolhida
  int32_t section = -1, bar = 0, phase = 0;
  int32_t count = 0;
  int32_t songCommands = 0;  // comandos de SongLoad a SongDrop já aplicados: quem pediu sabe se esta foto já conta com o pedido
  std::array<Sounding, kMax> items{};
};
// 8 ms: uma por quadro da tela de 120 Hz. Múltiplo do passo de controle, para o intervalo ser exato.
inline constexpr int kSnapshotFrames = 384;

}  // namespace ressoa
