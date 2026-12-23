package app.ressoa.feature.create

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song

/** Acha na melodia as notas que a pessoa escolheu. */
internal object SeedMarks {
    /**
     * O índice, na melodia em ordem de tempo, da primeira das [notes], que vêm em seguida. O compositor troca as notas de oitava para
     * caberem no instrumento, então o que vale é o nome delas. Nulo se a melodia não passa por elas.
     */
    fun find(song: Song, notes: List<Int>): Int? {
        val melody = melody(song)
        return (0..melody.size - notes.size).firstOrNull { from ->
            notes.indices.all { (melody[from + it].pitch - notes[it]).mod(12) == 0 }
        }
    }

    fun melody(song: Song): List<Note> = song.track(Role.MELODY)?.notes.orEmpty().sortedBy { it.start }
}
