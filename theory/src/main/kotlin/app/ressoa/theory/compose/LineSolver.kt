package app.ressoa.theory.compose

import app.ressoa.theory.Chord
import kotlin.math.abs
import kotlin.math.sign

/** Lugar de uma nota na melodia, já com ritmo e harmonia decididos; falta a altura. */
class Slot(
    val start: Int,
    val length: Int,
    /** Acorde no ataque. */
    val chord: Chord,
    /** Acordes nos tempos fortes que a nota atravessa; vazio quando ela não toca nenhum. */
    val strongChords: List<Chord>,
    /** Notas disponíveis sobre o acorde. */
    val scale: Set<Int>,
    /** Altura sugerida pelo motivo ou pela volta anterior. */
    val ref: Int?,
    val refWeight: Double,
    val fixed: Boolean,
    /** Fim de frase que esta nota realiza. */
    val goal: Cadence?,
    /** Altura para onde a linha deve tender neste ponto. */
    val curve: Double,
    /** Primeira nota depois de uma respiração longa. */
    val afterBreath: Boolean,
) {
    val end: Int get() = start + length
}

class Line(val pitches: IntArray, val cost: Double)

/**
 * Escolhe as alturas de uma melodia inteira de uma vez, por programação dinâmica: em vez de decidir nota a nota, acha a
 * linha de menor custo entre todas as possíveis. É o que permite preparar o ápice e a cadência com antecedência.
 *
 * As regras duras (nota do acorde no tempo forte ou apojatura que resolve, salto grande compensado, ápice único) são
 * proibições; o gosto (graus conjuntos, contorno do motivo, notas de passagem) entra como custo.
 */
class LineSolver(
    private val tonic: Int,
    private val minorish: Boolean,
    private val leapTaste: Double,
    private val finalOnTonic: Boolean,
) {
    fun solve(slots: List<Slot>, low: Int, cap: Int, peakSlot: Int?, peakPitch: Int, rng: Rng): Line? {
        val n = slots.size
        val pitches = Array(n) { i -> candidates(slots[i], low, if (i == peakSlot) peakPitch else cap, i == peakSlot, peakPitch) }
        if (pitches.any { it.isEmpty() }) return null
        val must = Array(n) { i -> BooleanArray(pitches[i].size) { misfits(slots[i], pitches[i][it]) } }
        val inside = Array(n) { i -> BooleanArray(pitches[i].size) { pitches[i][it] in slots[i].chord } }
        val solo = Array(n) { i ->
            DoubleArray(pitches[i].size) { unary(slots[i], pitches[i][it], must[i][it], inside[i][it]) + rng.nextDouble() * NOISE }
        }
        if (n == 1) return pitches[0].indices.minByOrNull { solo[0][it] }?.let { Line(intArrayOf(pitches[0][it]), solo[0][it]) }

        // cost[a][b]: melhor custo com a nota i-1 em `a` e a nota i em `b`.
        var cost = Array(pitches[0].size) { a ->
            DoubleArray(pitches[1].size) { b -> solo[0][a] + solo[1][b] + pair(slots, pitches, must, inside, 1, a, b) }
        }
        val back = arrayOfNulls<Array<IntArray>>(n)
        for (i in 2 until n) {
            val next = Array(pitches[i - 1].size) { DoubleArray(pitches[i].size) { INFINITE } }
            val from = Array(pitches[i - 1].size) { IntArray(pitches[i].size) { -1 } }
            for (b in pitches[i - 1].indices) for (c in pitches[i].indices) {
                val step = pair(slots, pitches, must, inside, i, b, c)
                if (step >= INFINITE) continue
                for (a in pitches[i - 2].indices) {
                    val before = cost[a][b]
                    if (before >= INFINITE) continue
                    val total = before + step + triple(pitches[i - 2][a], pitches[i - 1][b], pitches[i][c]) + solo[i][c]
                    if (total < next[b][c]) {
                        next[b][c] = total
                        from[b][c] = a
                    }
                }
            }
            back[i] = from
            cost = next
        }
        var bestB = -1
        var bestC = -1
        var best = INFINITE
        for (b in cost.indices) for (c in cost[b].indices) {
            val dangling = abs(pitches[n - 1][c] - pitches[n - 2][b]) >= BIG_LEAP || must[n - 1][c]
            if (!dangling && cost[b][c] < best) {
                best = cost[b][c]
                bestB = b
                bestC = c
            }
        }
        if (bestB < 0) return null
        val out = IntArray(n)
        out[n - 1] = pitches[n - 1][bestC]
        out[n - 2] = pitches[n - 2][bestB]
        for (i in n - 1 downTo 2) {
            val a = back[i]!![bestB][bestC]
            out[i - 2] = pitches[i - 2][a]
            bestC = bestB
            bestB = a
        }
        return Line(out, best / n)
    }

    private fun candidates(slot: Slot, low: Int, high: Int, isPeak: Boolean, peakPitch: Int): IntArray {
        if (slot.fixed) return intArrayOf(slot.ref!!)
        if (isPeak) return if (peakPitch.mod(12) in slot.scale && !misfits(slot, peakPitch)) intArrayOf(peakPitch) else IntArray(0)
        val top = minOf(high, peakPitch - 1)
        val all = (low..top).filter { it.mod(12) in slot.scale }
        val allowed = when (slot.goal) {
            null -> all
            Cadence.HALF -> all.filter { it in slot.chord }
            Cadence.FULL -> all.filter { if (finalOnTonic) it.mod(12) == tonic else (it - tonic).mod(12) in RESTING && it in slot.chord }
        }
        return allowed.toIntArray()
    }

    private fun misfits(slot: Slot, pitch: Int): Boolean = slot.strongChords.any { pitch !in it }

    private fun unary(slot: Slot, pitch: Int, misfit: Boolean, inside: Boolean): Double {
        var cost = 0.0
        val degree = (pitch - tonic).mod(12)
        if (misfit) cost += 2.2
        if (!inside && slot.strongChords.isEmpty()) {
            cost += 0.25 + if (slot.length >= LONG) 1.4 else 0.0
            if (slot.chord.pitchClasses.any { (pitch - it).mod(12) == 1 }) cost += 0.35
        }
        cost += if (degree in (if (minorish) DARK_COLOR else BRIGHT_COLOR)) 0.2 else 0.0
        cost += 0.07 * maxOf(0.0, abs(pitch - slot.curve) - 2.0)
        slot.ref?.let { cost += slot.refWeight * minOf(abs(pitch - it), 6) }
        if (slot.goal == Cadence.HALF && degree == 0) cost += 1.5
        if (slot.goal == Cadence.FULL) cost += when (degree) { 0 -> 0.0; 3, 4 -> 1.6; else -> 3.0 }
        return cost
    }

    private fun pair(
        slots: List<Slot>, pitches: Array<IntArray>, must: Array<BooleanArray>, inside: Array<BooleanArray>, i: Int, a: Int, b: Int,
    ): Double {
        val p = pitches[i - 1][a]
        val q = pitches[i][b]
        val jump = abs(q - p)
        val slot = slots[i]
        val before = slots[i - 1]
        if (must[i - 1][a] && (jump !in 1..2 || !inside[i][b])) return INFINITE
        if (jump > 12) return INFINITE
        val breath = if (slot.afterBreath) 0.4 else 1.0
        var cost = INTERVAL_COST[jump] * breath * (if (jump in 3..9) 1.35 - 0.7 * leapTaste else 1.0)
        // Nota estranha ao acorde só soa natural como passagem ou bordadura: chega e sai por grau vizinho.
        if (!inside[i][b] && jump > 2) cost += if (slot.strongChords.isEmpty()) 1.2 else 0.5
        if (!inside[i - 1][a] && !must[i - 1][a] && jump > 2) cost += 2.4
        if (before.length < LONG && jump > 4) cost += 0.4
        if (slot.goal != null && jump > 2) cost += 0.9
        // A sensível quer subir para a tônica.
        if ((p - tonic).mod(12) == 11 && (q - tonic).mod(12) != 0 && jump > 2) cost += 0.8
        val r0 = before.ref
        val r1 = slot.ref
        // Nota de enfeite existe para se mover.
        if (r0 != null && r1 == null && jump == 0) cost += 1.5
        if (r0 != null && r1 != null && (r1 - r0).sign != (q - p).sign) cost += 2.2
        return cost
    }

    private fun triple(p: Int, q: Int, r: Int): Double {
        val first = q - p
        val second = r - q
        if (abs(first) >= BIG_LEAP && (second == 0 || first.sign == second.sign)) return INFINITE
        var cost = 0.0
        if (abs(first) >= 5) {
            if (second == 0 || first.sign == second.sign) cost += 1.0
            if (abs(second) in 1..2 && first.sign != second.sign) cost -= 0.4
        }
        if (first.sign == second.sign && abs(first) >= 3 && abs(second) >= 3 && abs(first) + abs(second) > 9) cost += 1.5
        if (first == 0 && second == 0) cost += 0.7
        if (p == r && first != 0) cost += 0.35
        // Três passos seguidos na mesma direção dão rumo à linha.
        if (first.sign == second.sign && abs(first) in 1..2 && abs(second) in 1..2) cost -= 0.25
        return cost
    }

    companion object {
        /** Sexta menor: a partir daqui o salto precisa de compensação. */
        const val BIG_LEAP = 8
        private const val INFINITE = 1e9
        private const val NOISE = 0.45
        private const val LONG = 480
        private val INTERVAL_COST = doubleArrayOf(0.75, 0.0, 0.0, 0.45, 0.5, 0.8, 4.5, 1.0, 2.0, 1.8, 6.0, 7.0, 2.7)
        private val RESTING = setOf(0, 3, 4, 7)
        private val BRIGHT_COLOR = setOf(5, 11)
        private val DARK_COLOR = setOf(1, 2, 8)
    }
}
