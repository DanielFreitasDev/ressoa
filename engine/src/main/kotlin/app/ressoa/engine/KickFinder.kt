package app.ressoa.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max

/**
 * Acha os bumbos de uma gravação em dois tempos: um ataque no grave levanta a suspeita, e a forma do som logo depois a confirma.
 *
 * No instante do ataque, uma nota de baixo é igual a um bumbo. Passados 50 ms, não: o tom do bumbo despenca, e o da nota fica onde
 * estava. A régua é a própria música, porque o bumbo dela se repete: passa quem se parece com as últimas batidas aceitas.
 *
 * Quem não pode esperar usa o [BeatDetector], que confunde bem mais.
 */
class KickFinder {
    private val rises = arrayOf(Rise(80.0, 130.0, fall = 0.060), Rise(100.0, 200.0, fall = 0.030))
    private val bands = arrayOf(Energy(60.0, 90.0), Energy(90.0, 130.0), Energy(130.0, 200.0))

    /** Amostras já ouvidas. */
    private var clock = 0L

    /** O ataque à espera de confirmação e a faixa em que ele apareceu. */
    private var suspect = NONE
    private var source = rises[0]

    /** Nota das últimas batidas aceitas, a da mais recente e quando ela foi. */
    private var usual = 0.0
    private var judged = 0L
    private var lastScore = 0.0
    private var lastHit = -GAP

    /** Ouve mais uma amostra. Devolve a força, de 0 a 1, do bumbo que começou [DELAY] amostras atrás, ou 0. */
    fun next(sample: Double): Float {
        for (band in bands) band.next(sample)
        var struck: Rise? = null
        for (rise in rises) if (rise.next(sample) && struck == null) struck = rise
        clock++
        var hit = 0f
        if (suspect != NONE && clock - suspect == WAIT) {
            if (accepts(suspect)) hit = (source.crest / source.top).toFloat().coerceIn(0f, 1f)
            suspect = NONE
        }
        if (struck != null && suspect == NONE) {
            suspect = clock - 1
            source = struck
        }
        return hit
    }

    private fun accepts(at: Long): Boolean {
        val score = score(at)
        // Uma pausa longa ou uma parte com outro bumbo não pode ficar presa à régua antiga.
        usual *= exp(-(at - judged) / (20.0 * AudioEngine.SAMPLE_RATE))
        judged = at
        if (score < max(LEAST, usual - MARGIN)) return false
        if (at - lastHit < GAP && score < lastScore + CLEARLY) return false
        usual += (score - usual) * 0.2
        lastScore = score
        lastHit = at
        return true
    }

    /** Quanto o ataque em [at] tem jeito de bumbo. As forças são medidas contra a do próprio ataque: o volume da gravação não conta. */
    private fun score(at: Long): Double {
        val (deep, middle, high) = bands
        val whole = log10(deep.during(at) + middle.during(at) + high.during(at))
        // Sem um limite, o ataque que nasce do silêncio levaria uma nota altíssima e puxaria a régua.
        fun share(power: Double) = max(-1.5, log10(power) - whole)
        // Os pesos saíram de uma regressão logística com 22 mil ataques de 16 eletrônicas, 6 músicas com bumbo gravado e 60 misturas
        // sorteadas, com a hora de cada bumbo como gabarito.
        return -4.53 - 4.55 * share(deep.before(at)) + 1.72 * share(deep.after(at)) +
            2.81 * share(middle.during(at)) + 2.78 * share(middle.after(at)) -
            1.97 * share(high.before(at)) - 2.74 * share(high.after(at))
    }

    /** Percebe quando o som de uma faixa cresce de repente e chega perto da maior força dos últimos segundos. */
    private class Rise(low: Double, high: Double, fall: Double) {
        private val cutLow = Biquad(low, high = true)
        private val cutHigh = Biquad(high, high = false)
        private val release = pace(fall)
        private var now = 0.0
        private var before = 0.0
        private var armed = true
        var top = 1e-9
            private set
        var crest = 0.0
            private set

        fun next(sample: Double): Boolean {
            val size = abs(cutHigh.next(cutLow.next(sample)))
            now += (size - now) * if (size > now) ATTACK else release
            top = max(now, top * FORGET)
            crest = max(crest, now)
            val hit = armed && now > before * 1.4 + HISS && now > top * 0.6
            if (hit) {
                armed = false
                crest = now
            }
            before += (now - before) * if (now < before) SINK else CLIMB
            if (now < crest * 0.8) armed = true
            return hit
        }
    }

    /** A força média de uma faixa em qualquer trecho dos últimos instantes. */
    private class Energy(low: Double, high: Double) {
        private val cutLow = Biquad(low, high = true)
        private val cutHigh = Biquad(high, high = false)

        /** Soma de tudo o que já passou, depois de cada amostra: um trecho é a diferença entre duas delas. */
        private val sums = DoubleArray(SIZE)
        private var count = 0L

        fun next(sample: Double) {
            val y = cutHigh.next(cutLow.next(sample))
            val sum = sums[(count and MASK).toInt()] + y * y
            sums[(++count and MASK).toInt()] = sum
        }

        fun before(at: Long) = mean(at - QUARTER, at)
        fun during(at: Long) = mean(at, at + QUARTER)
        fun after(at: Long) = mean(at + 2 * QUARTER, at + WAIT)

        private fun mean(from: Long, to: Long): Double {
            val start = max(0, from)
            return (sums[(to and MASK).toInt()] - sums[(start and MASK).toInt()]) / max(1, to - start) + 1e-10
        }

        private companion object {
            const val SIZE = 4096
            const val MASK = SIZE - 1L
        }
    }

    companion object {
        /** Quanto se espera para confirmar um ataque: 50 ms. */
        private const val WAIT = AudioEngine.SAMPLE_RATE / 20L

        /** O bumbo começou esta quantidade de amostras antes do aviso: a espera e mais uns 10 ms até o ataque ser notado. */
        const val DELAY = WAIT + AudioEngine.SAMPLE_RATE / 100

        /** Os trechos medidos em volta do ataque têm 15 ms. */
        private const val QUARTER = AudioEngine.SAMPLE_RATE * 15L / 1000
        private const val NONE = -1L

        /** Quanto a nota pode ficar abaixo da das últimas batidas, e a menor que serve quando ainda não houve nenhuma. */
        private const val MARGIN = 3.0
        private const val LEAST = -4.0

        /** Dois bumbos não vêm mais perto que isto, a não ser que o segundo seja [CLEARLY] melhor: o primeiro era uma nota de baixo. */
        private const val GAP = AudioEngine.SAMPLE_RATE * 11L / 100
        private const val CLEARLY = 2.0

        /** Abaixo disso é chiado de gravação. */
        private const val HISS = 0.004
        private val ATTACK = pace(0.002)
        private val CLIMB = pace(0.12)
        private val SINK = pace(0.010)
        private val FORGET = 1 - pace(4.0)

        private fun pace(seconds: Double) = 1 - exp(-1 / (seconds * AudioEngine.SAMPLE_RATE))
    }
}
