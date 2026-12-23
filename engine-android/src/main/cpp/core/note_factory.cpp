#include "note_factory.h"

#include "simple_notes.h"

namespace ressoa {

// PONTO ÚNICO DE TROCA. Quando as vozes de verdade chegarem: inclua voice_pool.h e instrument.h, devolva aqui um
// VoicePool, apague em dropInstrument com `delete static_cast<Instrument*>(instrument)` e tire simple_notes.* do projeto.
std::unique_ptr<NoteRenderer> makeNoteRenderer() { return std::make_unique<SimpleNotes>(); }
void dropInstrument(void*) {}  // o gerador provisório não tem instrumentos

}  // namespace ressoa
