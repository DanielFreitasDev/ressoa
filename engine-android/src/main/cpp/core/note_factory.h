// Quem faz o som das notas quando ninguém pede outro.
#pragma once

#include <memory>

#include "notes.h"

namespace ressoa {

std::unique_ptr<NoteRenderer> makeNoteRenderer();

}  // namespace ressoa
