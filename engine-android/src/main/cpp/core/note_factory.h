// Quem faz o som das notas quando ninguém pede outro, e como apagar os instrumentos dele.
#pragma once

#include <memory>

#include "notes.h"

namespace ressoa {

std::unique_ptr<NoteRenderer> makeNoteRenderer();
void dropInstrument(void* instrument);  // apaga um instrumento aposentado; roda fora da thread de áudio

}  // namespace ressoa
