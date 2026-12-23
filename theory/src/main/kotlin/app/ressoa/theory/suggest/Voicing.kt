package app.ressoa.theory.suggest

import app.ressoa.theory.Chord
import kotlin.math.abs

/** Distribui um acorde pelas alturas: baixo na região grave e três ou quatro vozes que se mexem o mínimo possível. */
internal object Voicing {
    private val bassRange = 40..52
    private val upperRange = 55..77

    fun lead(chord: Chord, previous: List<Int> = emptyList()): List<Int> {
        val bass = bassRange.filter { it.mod(12) == chord.bass.mod(12) }
            .minBy { abs(it - (previous.firstOrNull() ?: 45)) }
        // Com quatro notas ou mais, a fundamental já está no baixo e repeti-la em cima só engrossa.
        val tones = chord.pitchClasses.let { if (it.size > 3 && chord.bass == chord.root) it.drop(1) else it }
        return listOf(bass) + spread(tones, previous.drop(1), upperRange)
    }

    /** Só as vozes de cima, dentro de [range]. Sem acorde anterior, fica perto do meio. */
    fun upper(chord: Chord, previous: List<Int>, range: IntRange): List<Int> =
        spread(chord.pitchClasses.let { if (it.size > 4) it.drop(1) else it }, previous, range)

    private fun spread(tones: List<Int>, previous: List<Int>, range: IntRange): List<Int> {
        val shapes = range.filter { it.mod(12) in tones }.map { low ->
            tones.map { pc -> low + (pc - low).mod(12) }.sorted()
        }
        val fitting = shapes.filter { it.last() <= range.last }.ifEmpty { shapes }
        val target = previous.ifEmpty { listOf((range.first + range.last) / 2) }
        fun distance(from: List<Int>, to: List<Int>) = from.sumOf { v -> to.minOf { abs(it - v) } }
        return fitting.minBy { distance(it, target) + distance(target, it) }
    }
}
