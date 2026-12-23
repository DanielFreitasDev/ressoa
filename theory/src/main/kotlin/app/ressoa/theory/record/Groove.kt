package app.ressoa.theory.record

import app.ressoa.theory.Song
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Andamento de uma gravação. [grid] é a menor divisão usada, em tiques (240 colcheia, 120 semicolcheia, 160 tercina);
 * [downbeat], o segundo em que cai o primeiro tempo forte; [confidence], de 0 a 1, o quanto as notas se encaixam.
 */
data class Groove(val bpm: Double, val grid: Int, val downbeat: Double, val confidence: Float, private val firstStep: Int? = null) {
    /**
     * A mesma gravação contada no dobro ou na metade do andamento. Só pelos ataques, 70 em semicolcheias e 140 em colcheias são
     * a mesma coisa; quem tocou é que sabe qual dos dois pensou.
     */
    fun doubled(): Groove = copy(bpm = bpm * 2, grid = grid * 2)
    fun halved(): Groove = copy(bpm = bpm / 2, grid = grid / 2)

    private val stepSeconds: Double get() = 60 / bpm * grid / Song.PPQ

    /** Em que passo da grade cada nota cai, contado do primeiro tempo forte. */
    internal fun steps(take: Take): IntArray {
        // Com metrônomo a grade é fixa. Sem ele, ela acompanha a pessoa, que acelera e segura sem perceber.
        val first = firstStep ?: return IntArray(take.notes.size) { ((take.notes[it].start - downbeat) / stepSeconds).roundToInt() }
        val attacks = attacks(take)
        val tracked = follow(attacks, stepSeconds)
        val out = IntArray(take.notes.size)
        var a = 0
        take.notes.forEachIndexed { i, n ->
            while (a < attacks.lastIndex && n.start >= attacks[a + 1].time) a++
            out[i] = first + tracked.steps[a]
        }
        return out
    }

    companion object {
        /** Para quem gravou com metrônomo ou por cima de uma música: o andamento é conhecido, e não adivinhado. */
        fun click(bpm: Double, downbeat: Double = 0.0, grid: Int = Song.PPQ / 4): Groove = Groove(bpm, grid, downbeat, 1f)
    }
}

/** Um ataque: notas quase juntas são um acorde, e contam uma vez. */
internal class Attack(val time: Double, val weight: Double)

internal fun attacks(take: Take): List<Attack> {
    val groups = mutableListOf<MutableList<PlayedNote>>()
    take.notes.forEach { n ->
        if (groups.isEmpty() || n.start - groups.last().first().start > 0.045) groups += mutableListOf(n) else groups.last() += n
    }
    return groups.map { g -> Attack(g.first().start, g.maxOf { it.velocity } / 100.0 + 0.15 * (g.size - 1)) }
}

internal class Followed(val steps: IntArray, val fit: Double)

/** Anda pelas notas de passo em passo, corrigindo aos poucos a fase e a velocidade, como quem bate o pé junto. */
internal fun follow(attacks: List<Attack>, step: Double): Followed {
    val steps = IntArray(attacks.size)
    var at = attacks[0].time
    var pace = step
    var good = 0.0
    var total = 0.0
    for (i in 1 until attacks.size) {
        val moved = round((attacks[i].time - at) / pace)
        val error = attacks[i].time - at - moved * pace
        steps[i] = steps[i - 1] + moved.toInt()
        good += attacks[i].weight * cos(2 * PI * error / pace)
        total += attacks[i].weight
        at += moved * pace + 0.35 * error
        if (moved > 0) pace = (pace + 0.08 * error / moved).coerceIn(step * 0.9, step * 1.1)
    }
    return Followed(steps, if (total == 0.0) 0.0 else good / total)
}

internal object GrooveFinder {
    private const val SLOWEST = 50.0
    private const val FASTEST = 200.0

    /** Divisões do tempo e quanto cada uma precisa provar a mais: grade fina encaixa qualquer coisa. */
    private val divisions = listOf(2 to 0.0, 4 to 0.08, 3 to 0.1)

    private class Candidate(val bpm: Double, val division: Int, val followed: Followed, val phase: Int, val score: Double)

    fun find(take: Take): Groove {
        val attacks = attacks(take)
        if (attacks.size < 2) return Groove(100.0, Song.PPQ / 4, attacks.firstOrNull()?.time ?: 0.0, 0f)
        val span = log2(FASTEST / SLOWEST)
        val best = (0..280).map { SLOWEST * 2.0.pow(span * it / 280) }
            .flatMap { bpm -> divisions.map { (division, cost) -> judge(attacks, bpm, division, cost) } }.maxBy { it.score }
        val steps = best.followed.steps
        val (origin, step) = line(attacks, steps) ?: (attacks[0].time to 60 / best.bpm / best.division)
        val bpm = tidy(60 / (step * best.division))
        // O primeiro ataque que cai num tempo é o primeiro tempo forte; o que vier antes é anacruse.
        val downStep = steps.firstOrNull { (it - best.phase).mod(best.division) == 0 } ?: 0
        val confidence = (best.followed.fit * minOf(1.0, attacks.size / 8.0)).coerceIn(0.0, 1.0)
        return Groove(bpm, Song.PPQ / best.division, origin + step * downStep, confidence.toFloat(), firstStep = -downStep)
    }

    private fun judge(attacks: List<Attack>, bpm: Double, division: Int, cost: Double): Candidate {
        val followed = follow(attacks, 60 / bpm / division)
        val onPhase = DoubleArray(division)
        attacks.forEachIndexed { i, a ->
            // Nota longa e nota forte costumam cair no tempo.
            val room = (attacks.getOrNull(i + 1)?.time ?: (a.time + 60 / bpm)) - a.time
            onPhase[followed.steps[i].mod(division)] += a.weight * (0.4 + minOf(room * bpm / 60, 1.5))
        }
        // No empate, a primeira nota fica no tempo.
        val phase = onPhase.indices.maxBy { onPhase[it] * if (it == 0) 1.1 else 1.0 }
        val usual = log2(bpm / 108).pow(2)
        val score = followed.fit + 0.4 * onPhase[phase] / onPhase.sum() - cost - 0.16 * usual
        return Candidate(bpm, division, followed, phase, score)
    }

    /** Reta que melhor passa por (passo, segundo): o andamento médio da gravação inteira. */
    private fun line(attacks: List<Attack>, steps: IntArray): Pair<Double, Double>? {
        val meanStep = steps.average()
        val meanTime = attacks.map { it.time }.average()
        val spread = steps.sumOf { (it - meanStep).pow(2) }
        if (spread == 0.0) return null
        val slope = attacks.indices.sumOf { (steps[it] - meanStep) * (attacks[it].time - meanTime) } / spread
        return if (slope <= 0) null else (meanTime - slope * meanStep) to slope
    }

    /** Ninguém toca a 119,94: perto de um número inteiro, é ele. */
    private fun tidy(bpm: Double): Double = round(bpm).takeIf { abs(it - bpm) < 0.0025 * bpm } ?: (round(bpm * 100) / 100)
}
