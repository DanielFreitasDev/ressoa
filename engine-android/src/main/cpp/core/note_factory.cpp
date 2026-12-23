#include "note_factory.h"

#include "simple_notes.h"

namespace ressoa {

// PONTO ÚNICO DE TROCA: quando as vozes de verdade chegarem, devolva aqui um VoicePool e apague simple_notes.*.
std::unique_ptr<NoteRenderer> makeNoteRenderer() { return std::make_unique<SimpleNotes>(); }

}  // namespace ressoa
