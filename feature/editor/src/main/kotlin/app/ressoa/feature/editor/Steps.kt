package app.ressoa.feature.editor

import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.Song

/**
 * As batidas de uma faixa na grade. Quem toca à mão chega um tiquinho antes da linha: a batida continua na hora em que foi tocada, mas já é
 * da casa que a linha abre. O pino vai até o fim da casa ou até a próxima batida da mesma peça.
 */
internal class Steps(val marks: Marks, val bars: Bars, val grid: Grid) {
    /** O começo da casa de cada batida. */
    private val home = IntArray(marks.size)

    /** Onde acaba o pino de cada uma. */
    val end = IntArray(marks.size)

    init {
        // De trás para a frente, a batida seguinte da mesma peça já é conhecida. Duas no mesmo tique dividem a mesma seguinte.
        val next = IntArray(PITCHES) { Int.MAX_VALUE }
        val last = IntArray(PITCHES) { Int.MAX_VALUE }
        for (i in home.indices.reversed()) {
            val start = marks.start[i]
            val pitch = marks.pitch[i]
            if (start < last[pitch]) {
                next[pitch] = last[pitch]
                last[pitch] = start
            }
            val line = bars.after(start, grid)
            home[i] = if (line - start < EARLY) line else bars.floor(start, grid)
            end[i] = minOf(bars.after(home[i], grid), next[pitch])
        }
    }

    /** As batidas de [drum] na casa que começa em [from]. */
    fun of(drum: Drum, from: Int): List<Note> = buildList {
        marks.between(from - EARLY.toDouble(), bars.after(from, grid).toDouble()) { i ->
            if (home[i] == from && marks.pitch[i] == drum.midi) add(marks.notes[i])
        }
    }

    /** Onde começa a casa que o dedo toca em [tick]: a da batida desenhada ali ou, se não há nenhuma, a casa vazia. */
    fun at(drum: Drum, tick: Int): Int {
        marks.between(tick - grid.ticks.toDouble(), tick + 1.0) { i ->
            if (marks.pitch[i] == drum.midi && tick in marks.start[i] until end[i]) return home[i]
        }
        return bars.floor(tick, grid)
    }

    private companion object {
        const val PITCHES = 128

        /** Menos que isto antes da linha é a mão que se adiantou, e não outra nota: é metade do passo mais fino da grade. */
        const val EARLY = Song.PPQ / 16
    }
}
