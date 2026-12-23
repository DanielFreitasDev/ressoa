package app.ressoa.theory.compose

import app.ressoa.theory.Drum
import app.ressoa.theory.Note

/** Escreve a levada. O tempo é exato: o balanço vem da força de cada golpe e do suingue da música, nunca de erro sorteado. */
object DrumWriter {
    fun write(lines: List<Pair<Drum, String>>, start: Int, cell: Int, velocity: Int, index: Int = 0): List<Note> =
        lines.flatMap { (drum, text) ->
            Grid.parse(Grid.cell(text, index), cell).map { hit ->
                val force = when (hit.symbol) { 'X' -> 12; 'o' -> -24; ',' -> -40; else -> 0 }
                Note(start + hit.start, minOf(hit.length, HIT), drum.midi, (velocity + force).coerceIn(12, 127))
            }
        }

    /** Rufo que acelera e cresce: prepara a chegada do drop. */
    fun roll(drum: Drum, start: Int, cell: Int, velocity: Int): List<Note> {
        val quarter = cell / 4
        return (0 until 4).flatMap { q ->
            val hits = when (q) { 0 -> 2; 1 -> 2; 2 -> 4; else -> 4 }
            List(hits) { i -> Note(start + q * quarter + i * quarter / hits, quarter / hits, drum.midi, 0) }
        }.let { notes -> notes.mapIndexed { i, n -> n.copy(velocity = (velocity - 34 + 34 * i / notes.lastIndex).coerceIn(12, 127)) } }
    }

    private const val HIT = 120
    val KICKS = setOf(Drum.KICK.midi, Drum.KICK_SOFT.midi, Drum.SURDO.midi, Drum.SURDO_MUTE.midi)
}
