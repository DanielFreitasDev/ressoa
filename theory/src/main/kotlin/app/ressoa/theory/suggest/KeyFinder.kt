package app.ressoa.theory.suggest

import app.ressoa.theory.Key
import app.ressoa.theory.Note

/**
 * Tom de uma frase curta. [Key.detect] compara perfis e precisa de bastante música; com meia dúzia de notas, conta mais
 * nenhuma delas ficar de fora do tom e a frase começar e descansar no acorde da tônica.
 */
internal object KeyFinder {
    fun find(notes: List<Note>): Key {
        if (notes.isEmpty()) return Key(0, false)
        val line = topLine(notes)
        val total = notes.sumOf { it.length }.toDouble()
        val statistical = Key.detect(notes)
        fun share(pitchClasses: Collection<Int>) = notes.filter { it.pitch.mod(12) in pitchClasses }.sumOf { it.length } / total
        return (0..11).flatMap { listOf(Key(it, false), Key(it, true)) }.maxBy { key ->
            val home = Degrees.chord(key, 0)
            fun rest(note: Note, tonic: Double, triad: Double) =
                if (note.pitch.mod(12) == key.tonic) tonic else if (note.pitch in home) triad else 0.0
            2 * share(key.pitchClasses) + 0.6 * share(home.pitchClasses) + rest(line.first(), 0.15, 0.05) + rest(line.last(), 0.15, 0.1) +
                (if (key == statistical) 0.15 else 0.0)
        }
    }
}
