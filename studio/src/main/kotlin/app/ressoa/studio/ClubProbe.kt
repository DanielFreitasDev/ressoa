package app.ressoa.studio

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.LoudnessMeter
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** O que o pedido quer das faixas de pista, medido no áudio pronto e não na partitura. */
class ClubReport(
    /** Batidas por minuto ouvidas nos ataques do som. */
    val bpm: Double,
    /** A diferença entre os lados abaixo de 120 Hz, em dB sobre a parte igual. */
    val sideDb: Double,
    /** O volume de cada pausa e de cada drop, em LUFS, na ordem da música. Trechos vizinhos de mesma função contam como um. */
    val pauses: List<Double>,
    val drops: List<Double>,
    /** O volume dos primeiros segundos, em LUFS. */
    private val start: Double,
) {
    /** Quantos LU a abertura fica abaixo do drop mais forte. Longe demais, parece que a música não começou. */
    val opening: Double get() = start - drops.max()

    /** Quantos LU cada drop fica acima da pausa mais forte. */
    val lifts: List<Double> get() = pauses.maxOrNull()?.let { loudest -> drops.map { it - loudest } }.orEmpty()
}

/** Recebe a faixa em pedaços e mede enquanto ela passa: três minutos de áudio não precisam caber na memória. */
class ClubProbe(private val song: Song) : AutoCloseable {
    private val map = TempoMap(song)
    private val sections = song.sections.sortedBy { it.tick }
    private val starts = sections.map { (map.seconds(it.tick) * AudioEngine.SAMPLE_RATE).toLong() }
    /** Para cada trecho, o medidor do grupo de drops ou pausas a que ele pertence. */
    private val meters: List<LoudnessMeter?> = buildList {
        sections.forEachIndexed { i, s ->
            add(
                when (s.kind) {
                    SectionKind.DROP, SectionKind.BREAK -> if (s.kind == sections.getOrNull(i - 1)?.kind) last() else LoudnessMeter()
                    else -> null
                },
            )
        }
    }

    private val opening = LoudnessMeter()
    private val mid = LowPass()
    private val side = LowPass()
    private var midPower = 0.0
    private var sidePower = 0.0

    private var frame = 0L
    private var section = 0
    private var lowPower = 0.0
    private var allPower = 0.0
    private val low = ArrayList<Float>()
    private val all = ArrayList<Float>()

    fun add(sound: FloatArray, offset: Int, frames: Int) {
        var from = offset
        while (from < offset + frames) {
            while (section < starts.lastIndex && frame >= starts[section + 1]) section++
            val left = if (section < starts.lastIndex) starts[section + 1] - frame else Long.MAX_VALUE
            val count = minOf(left, (offset + frames - from).toLong()).toInt()
            meters.getOrNull(section)?.add(sound, from, count)
            if (frame < OPENING) opening.add(sound, from, minOf(count.toLong(), OPENING - frame).toInt())
            for (i in from until from + count) listen(sound[i * 2].toDouble(), sound[i * 2 + 1].toDouble())
            from += count
        }
    }

    private fun listen(l: Double, r: Double) {
        val m = mid.next((l + r) / 2)
        val s = side.next((l - r) / 2)
        midPower += m * m
        sidePower += s * s
        lowPower += m * m
        allPower += l * l + r * r
        if (++frame % STEP == 0L) {
            low += sqrt(lowPower / STEP).toFloat()
            all += sqrt(allPower / STEP).toFloat()
            lowPower = 0.0
            allPower = 0.0
        }
    }

    fun report(): ClubReport {
        fun levels(kind: SectionKind) =
            sections.zip(meters).filter { it.first.kind == kind }.mapNotNull { it.second }.distinct()
                .map { it.read().integrated.toDouble() }
        return ClubReport(
            bpm(), 10 * log10(sidePower / midPower + 1e-12), levels(SectionKind.BREAK), levels(SectionKind.DROP),
            opening.read().integrated.toDouble(),
        )
    }

    /**
     * Procura o ritmo em que os ataques se repetem. O tempo é contado em batidas do mapa da música, para valer também na que acelera:
     * se o áudio seguir o declarado, a razão entre os dois é 1.
     */
    private fun bpm(): Double {
        val hits = onsets(low).zip(onsets(all)) { a, b -> a + b }
        val beats = DoubleArray(hits.size) { map.tick(it * STEP / AudioEngine.SAMPLE_RATE.toDouble()) / Song.PPQ }
        fun strength(ratio: Double) = listOf(1, 2, 4).sumOf { times ->
            var re = 0.0
            var im = 0.0
            for (i in hits.indices) {
                if (hits[i] == 0.0) continue
                val a = 2 * PI * ratio * times * beats[i]
                re += hits[i] * cos(a)
                im += hits[i] * sin(a)
            }
            hypot(re, im)
        }
        val best = (-RANGE..RANGE).map { 1 + it * 0.001 }.maxBy(::strength)
        val fine = (-20..20).map { best + it * 0.00005 }.maxBy(::strength)
        val length = map.seconds(song.lengthTicks)
        return song.lengthTicks / Song.PPQ.toDouble() / length * 60 * fine
    }

    /** O quanto o som cresce de um passo para o outro, na escala do ouvido. */
    private fun onsets(level: List<Float>): List<Double> {
        val db = level.map { 20 * log10(max(it, 1e-4f).toDouble()) }
        val rise = db.indices.map { if (it < 2) 0.0 else (db[it] - db[it - 2]).coerceAtLeast(0.0) }
        val mean = rise.average().coerceAtLeast(1e-9)
        return rise.map { it / mean }
    }

    override fun close() {
        (meters.filterNotNull().distinct() + opening).forEach { it.close() }
    }

    /** Butterworth de 8ª ordem em 120 Hz. */
    private class LowPass {
        private val stages = doubleArrayOf(0.50979558, 0.60134489, 0.89997622, 2.5629154).map(::Stage)

        fun next(x: Double): Double = stages.fold(x) { v, stage -> stage.next(v) }

        private class Stage(q: Double) {
            private val w = 2 * PI * 120 / AudioEngine.SAMPLE_RATE
            private val alpha = sin(w) / (2 * q)
            private val a0 = 1 + alpha
            private val b0 = (1 - cos(w)) / 2 / a0
            private val b1 = (1 - cos(w)) / a0
            private val a1 = -2 * cos(w) / a0
            private val a2 = (1 - alpha) / a0
            private var s1 = 0.0
            private var s2 = 0.0

            fun next(x: Double): Double {
                val y = b0 * x + s1
                s1 = b1 * x - a1 * y + s2
                s2 = b0 * x - a2 * y
                return y
            }
        }
    }

    private companion object {
        /** 5 ms. */
        const val STEP = 240

        /** Os 3 primeiros segundos: é o que alguém espera antes de achar que a música não tocou. */
        const val OPENING = 3L * AudioEngine.SAMPLE_RATE

        /** Até 6% para cada lado, em milésimos. */
        const val RANGE = 60
    }
}
