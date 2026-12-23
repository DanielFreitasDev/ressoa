package app.ressoa.theory.compose

import app.ressoa.theory.Chord
import kotlin.math.abs

/** Distribui as notas de cada acorde de modo que cada voz ande o mínimo possível até o acorde seguinte. */
class Voicing(private val voices: Int, private val low: Int, private val high: Int) {
    private val cache = HashMap<Chord, List<IntArray>>()

    fun lead(chords: List<Chord>): List<IntArray> {
        val middle = (low + high) / 2.0
        var previous: IntArray? = null
        return chords.map { chord ->
            val options = cache.getOrPut(chord) { spread(chord) }
            val best = options.minBy { v -> cost(v, previous, middle) }
            previous = best
            best
        }
    }

    private fun cost(v: IntArray, previous: IntArray?, middle: Double): Double {
        var cost = 0.12 * abs(v.average() - middle)
        if (previous == null) return cost
        for (i in v.indices) cost += abs(v[i] - previous[i])
        // A voz de cima é a que o ouvido segue.
        cost += abs(v.last() - previous.last()) * 0.8
        // Quintas e oitavas paralelas entre as pontas soam ocas.
        if (v[0] != previous[0] && (v.last() - v[0]) % 12 in HOLLOW && v.last() - v[0] == previous.last() - previous[0]) cost += 1.5
        return cost
    }

    private fun spread(chord: Chord): List<IntArray> {
        val tones = chord.pitchClasses
        // Terça e sétima dizem que acorde é; com poucas vozes, a fundamental fica com o baixo.
        val essential = when {
            tones.size <= voices -> tones
            voices >= 3 -> tones.filterIndexed { i, _ -> i == 1 || i == 3 || i == 4 }.ifEmpty { tones }.take(voices)
            else -> listOf(tones[1], tones.getOrElse(3) { tones[0] })
        }.toSet()
        val pool = (low..high).filter { it.mod(12) in tones }
        val out = mutableListOf<IntArray>()
        fun grow(from: Int, chosen: List<Int>) {
            if (chosen.size == voices) {
                val classes = chosen.map { it.mod(12) }.toSet()
                if (essential.all { it in classes }) out += chosen.toIntArray()
                return
            }
            for (i in from until pool.size) {
                val gap = chosen.lastOrNull()?.let { pool[i] - it }
                if (gap != null && gap > MAX_GAP) break
                if (gap != null && gap < minGap(chosen.last())) continue
                grow(i + 1, chosen + pool[i])
            }
        }
        grow(0, emptyList())
        check(out.isNotEmpty()) { "o acorde ${chord.label()} não cabe entre $low e $high com $voices vozes" }
        return out
    }

    companion object {
        /** Abaixo do Dó3, intervalo menor que uma quinta vira um borrão. */
        const val MUD_LINE = 48
        const val MUD_GAP = 7
        private const val MAX_GAP = 12
        private val HOLLOW = setOf(0, 7)

        fun minGap(lower: Int): Int = if (lower < MUD_LINE) MUD_GAP else 1
    }
}
