package app.ressoa.theory.record

import app.ressoa.theory.MeterMark
import app.ressoa.theory.Song
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Andamento de uma gravação. [grid] é a menor divisão usada, em tiques (240 colcheia, 120 semicolcheia, 160 tercina);
 * [downbeat], o segundo em que cai o primeiro tempo forte; [beats], quantas semínimas tem o compasso; [confidence], de 0 a 1, o quanto
 * as notas se encaixam. [lead] é a distância, em tiques, do tempo forte até o primeiro ataque: negativa quando há anacruse.
 */
@Serializable
data class Groove(
    val bpm: Double, val grid: Int, val downbeat: Double, val confidence: Float, val beats: Int = 4, private val lead: Int? = null,
) {
    val meter: MeterMark get() = MeterMark(0, beats, 4)

    /**
     * A mesma gravação contada no dobro ou na metade do andamento. Só pelos ataques, 70 em semicolcheias e 140 em colcheias são
     * a mesma coisa; quem tocou é que sabe qual dos dois pensou.
     */
    fun doubled(): Groove = copy(bpm = bpm * 2, grid = grid * 2, lead = lead?.times(2)).withinBar()
    fun halved(): Groove = copy(bpm = bpm / 2, grid = grid / 2, lead = lead?.div(2)).withinBar()

    /** O mesmo andamento contado de três em três ou de quatro em quatro. */
    fun counted(beats: Int): Groove = copy(beats = beats).withinBar()

    /** O compasso começa [steps] casas da grade depois; com número negativo, antes. */
    fun shifted(steps: Int): Groove = moved(steps * minOf(grid, Song.PPQ))

    /** Este andamento com a conta e o começo de compasso que a pessoa já tinha escolhido em [before]. */
    fun startedLike(before: Groove): Groove {
        val now = counted(before.beats)
        val from = now.lead ?: return now
        val wanted = (before.lead ?: return now) * bpm / before.bpm
        return now.moved(from - (wanted / grid).roundToInt() * grid)
    }

    /** Nem compasso vazio no começo nem anacruse de mais de um compasso: os dois são o mesmo lugar, contado de outra barra. */
    private fun withinBar(): Groove = moved(0)

    private fun moved(ticks: Int): Groove {
        val from = lead ?: return copy(downbeat = downbeat + ticks * 60 / bpm / Song.PPQ)
        val to = (from - ticks).mod(meter.barTicks)
        return copy(downbeat = downbeat + (from - to) * 60 / bpm / Song.PPQ, lead = to)
    }

    private val stepSeconds: Double get() = 60 / bpm * grid / Song.PPQ

    /** Em que tique da grade cada nota cai, contado do primeiro tempo forte. */
    internal fun ticks(take: Take): IntArray {
        // Com metrônomo a grade é fixa. Sem ele, ela acompanha a pessoa, que acelera e segura sem perceber.
        val first = lead ?: return IntArray(take.notes.size) { ((take.notes[it].start - downbeat) / stepSeconds).roundToInt() * grid }
        val attacks = attacks(take)
        val tracked = follow(attacks, stepSeconds)
        val out = IntArray(take.notes.size)
        var a = 0
        take.notes.forEachIndexed { i, n ->
            while (a < attacks.lastIndex && n.start >= attacks[a + 1].time) a++
            out[i] = first + tracked.steps[a] * grid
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
        val span = log2(FASTEST / SLOWEST)
        return search(take, (0..280).map { SLOWEST * 2.0.pow(span * it / 280) }) ?: single(take, 100.0)
    }

    /** O andamento de quem bateu o tempo com o dedo: a batida diz a região, e a gravação, o número certo dentro dela. */
    fun near(take: Take, bpm: Double): Groove = search(take, (-12..12).map { bpm * (1 + it * 0.005) }) ?: single(take, bpm)

    /** O andamento dito em número, sem procurar em volta. */
    fun at(take: Take, bpm: Double): Groove = search(take, listOf(bpm), exact = true) ?: single(take, bpm)

    private fun single(take: Take, bpm: Double) =
        Groove(bpm, Song.PPQ / 4, take.notes.firstOrNull()?.start ?: 0.0, 0f, lead = 0)

    private fun search(take: Take, tempos: List<Double>, exact: Boolean = false): Groove? {
        val attacks = attacks(take)
        if (attacks.size < 2) return null
        val best = tempos.flatMap { bpm -> divisions.map { (division, cost) -> judge(attacks, bpm, division, cost) } }.maxBy { it.score }
        val steps = best.followed.steps
        val asked = 60 / best.bpm / best.division
        val step = if (exact) asked else pace(attacks, steps) ?: asked
        val origin = attacks.map { it.time }.average() - step * steps.average()
        val bpm = if (exact) best.bpm else tidy(60 / (step * best.division))
        // O primeiro ataque que cai num tempo é o primeiro tempo forte; o que vier antes é anacruse.
        val downStep = steps.firstOrNull { (it - best.phase).mod(best.division) == 0 } ?: 0
        val confidence = (best.followed.fit * minOf(1.0, attacks.size / 8.0)).coerceIn(0.0, 1.0)
        val grid = Song.PPQ / best.division
        val beats = beatsPerBar(steps.map { it - downStep }, best.division)
        return Groove(bpm, grid, origin + step * downStep, confidence.toFloat(), beats, lead = -downStep * grid)
    }

    /**
     * Três ou quatro tempos por compasso. Duas pistas: nota longa costuma cair no primeiro tempo, e o ritmo costuma voltar um compasso
     * depois. Medido nas melodias do catálogo, o quatro é muito mais comum, e por isso o três precisa ganhar com folga.
     */
    private fun beatsPerBar(steps: List<Int>, division: Int): Int {
        val last = steps.last() / division
        if (last < 5) return 4
        val accent = DoubleArray(last + 1)
        steps.forEachIndexed { i, s ->
            val room = steps.getOrNull(i + 1)?.let { (it - s).toDouble() / division } ?: 2.0
            if (s >= 0 && s % division == 0) accent[s / division] = 0.4 + minOf(room, 2.0)
        }
        fun strength(beats: Int): Double {
            val (first, others) = accent.indices.partition { it % beats == 0 }
            return first.map { accent[it] }.average() - others.map { accent[it] }.average()
        }
        val attacked = steps.toSet()
        fun echo(beats: Int): Double {
            val lag = beats * division
            fun hit(step: Int) = if (step in attacked) 1.0 else 0.0
            val pairs = (steps.first()..steps.last() - lag).map { hit(it) to hit(it + lag) }
            if (pairs.size < 2 * division) return 0.0
            val a = pairs.map { it.first }.average()
            val b = pairs.map { it.second }.average()
            val spread = sqrt(pairs.sumOf { (it.first - a).pow(2) } * pairs.sumOf { (it.second - b).pow(2) })
            return if (spread == 0.0) 1.0 else pairs.sumOf { (it.first - a) * (it.second - b) } / spread
        }
        val three = strength(3) - maxOf(strength(4), strength(2)) + echo(3) - maxOf(echo(4), echo(2))
        return if (three > 0.2) 3 else 4
    }

    private fun judge(attacks: List<Attack>, bpm: Double, division: Int, cost: Double): Candidate {
        val followed = follow(attacks, 60 / bpm / division)
        val onPhase = DoubleArray(division)
        attacks.forEachIndexed { i, a ->
            // Nota longa e nota forte costumam cair no tempo.
            val room = (attacks.getOrNull(i + 1)?.time ?: (a.time + 60 / bpm)) - a.time
            onPhase[followed.steps[i].mod(division)] += a.weight * (0.4 + minOf(room * bpm / 60, 1.5))
        }
        // Quem toca começa quase sempre no tempo: só um peso bem maior em outro lugar faz da primeira nota uma anacruse.
        val phase = onPhase.indices.maxBy { onPhase[it] * if (it == 0) 2.5 else 1.0 }
        val usual = log2(bpm / 108).pow(2)
        val score = followed.fit + 0.4 * onPhase[phase] / onPhase.sum() - cost - 0.16 * usual
        return Candidate(bpm, division, followed, phase, score)
    }

    /** Segundos por passo na reta que melhor passa por (passo, segundo): o andamento médio da gravação inteira. */
    private fun pace(attacks: List<Attack>, steps: IntArray): Double? {
        val meanStep = steps.average()
        val meanTime = attacks.map { it.time }.average()
        val spread = steps.sumOf { (it - meanStep).pow(2) }
        if (spread == 0.0) return null
        return (attacks.indices.sumOf { (steps[it] - meanStep) * (attacks[it].time - meanTime) } / spread).takeIf { it > 0 }
    }

    /** Ninguém toca a 119,94: perto de um número inteiro, é ele. */
    private fun tidy(bpm: Double): Double = round(bpm).takeIf { abs(it - bpm) < 0.0025 * bpm } ?: (round(bpm * 100) / 100)
}
