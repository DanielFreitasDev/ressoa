package app.ressoa.songs.tones

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import kotlin.math.abs
import kotlin.math.ln

/** Uma melodia pelo que o ouvido guarda dela: os saltos entre as notas e a proporção entre os tempos, em qualquer tom e andamento. */
class Shape(val steps: List<Int>, private val times: List<Double>) {
    /**
     * Maior trecho em que as duas dão os mesmos saltos com o mesmo ritmo, em número de saltos. O ritmo aceita um quarto de diferença,
     * que é o que separa uma execução livre de outra figura.
     */
    fun shares(other: Shape): Int {
        var best = 0
        for (i in steps.indices) for (j in other.steps.indices) {
            var n = 0
            while (i + n < steps.size && j + n < other.steps.size && steps[i + n] == other.steps[j + n]) {
                val scale = ln(times[i + n] / times[i]) - ln(other.times[j + n] / other.times[j])
                if (abs(scale) > RHYTHM) break
                n++
            }
            if (n > best) best = n
        }
        return best
    }

    companion object {
        private val RHYTHM = ln(1.25)

        fun of(song: Song): Shape = of(song.track(Role.MELODY)!!.notes)

        fun of(notes: List<Note>): Shape {
            // De um acorde, vale a nota de cima.
            val line = notes.groupBy { it.start }.toSortedMap().values.map { chord -> chord.maxBy { it.pitch } }
            return Shape(line.zipWithNext { a, b -> b.pitch - a.pitch }, line.zipWithNext { a, b -> (b.start - a.start).toDouble() })
        }
    }
}
