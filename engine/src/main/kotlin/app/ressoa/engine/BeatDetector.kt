package app.ressoa.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ouve batidas no som, amostra por amostra. Batida é som que cresce de repente e chega a [share] da maior força dos últimos segundos.
 *
 * Pelo espectro não dá: a janela dele tem dezenas de milissegundos, borra o ataque e, com um baixo sustentado, o bumbo some no meio.
 */
class BeatDetector private constructor(low: Double, high: Double, release: Double, private val share: Double, private val click: Double) {
    private val cutLow = Biquad(low, high = true)
    private val cutHigh = Biquad(high, high = false)
    private val aboveLow = Biquad(high, high = true)
    private val aboveHigh = Biquad(CLICK_HZ, high = false)
    private val attack = pace(0.002)
    private val release = pace(release)
    private val rise = pace(0.12)
    private val sink = pace(0.010)
    private val forget = 1 - pace(4.0)

    /** Força de agora, a que vinha soando e a maior dos últimos segundos. */
    private var now = 0.0
    private var usual = 0.0
    private var top = 0.0

    /** Força da última batida, a maior desde ela e quantas amostras faz. */
    private var last = 0.0
    private var crest = 0.0
    private var since = GAP
    private var armed = true

    /** Ouve mais uma amostra e devolve a força da batida que nasceu nela, de 0 a 1, ou 0. */
    fun next(sample: Double): Float {
        var size = abs(cutHigh.next(cutLow.next(sample)))
        if (click > 0) size += click * abs(aboveHigh.next(aboveLow.next(sample)))
        now += (size - now) * if (size > now) attack else release
        top = max(now, top * forget)
        crest = max(crest, now)
        since++
        val struck = now > usual * 1.4 + FLOOR && now > top * share
        // Um bumbo logo depois de uma nota de baixo que passou por batida: vale o bumbo, bem mais forte.
        val stronger = since in ATTACK..<GAP && now > last * 1.4
        val hit = struck && (armed && since >= GAP || stronger)
        if (hit) {
            since = 0
            armed = false
            crest = now
            last = now
        }
        if (since < ATTACK) last = max(last, now)
        usual += (now - usual) * if (now < usual) sink else rise
        if (now < crest * 0.8) armed = true
        return if (hit) (now / top).toFloat() else 0f
    }

    companion object {
        /** Abaixo disso é chiado de gravação, e não batida. */
        private const val FLOOR = 0.004

        private const val CLICK_HZ = 400.0

        /** Uma batida leva isto para chegar ao auge, e a seguinte não vem mais perto que [GAP]. */
        private const val ATTACK = AudioEngine.SAMPLE_RATE * 5 / 100
        private const val GAP = AudioEngine.SAMPLE_RATE * 11 / 100

        /**
         * O bumbo. O tom dele cai e passa com força de 150 a 70 Hz, acima da maior parte do baixo e abaixo da voz. Um pouco do que vem
         * antes disso, até 400 Hz, ajuda quando o baixo está nessa mesma faixa. Os números saíram de uma medida com as eletrônicas do
         * app, com os bumbos da partitura como gabarito, e com misturas sorteadas de baixo, bumbo e voz.
         */
        fun kick() = BeatDetector(70.0, 150.0, release = 0.045, share = 0.75, click = 0.25)

        /** Pratos e chocalhos. */
        fun cymbal() = BeatDetector(6000.0, 14_000.0, release = 0.015, share = 0.35, click = 0.0)

        private fun pace(seconds: Double) = 1 - exp(-1 / (seconds * AudioEngine.SAMPLE_RATE))
    }
}

/** Filtro de segunda ordem que corta de um lado de [hz]. O [q] padrão não realça nada (Butterworth). */
class Biquad(hz: Double, high: Boolean, q: Double = sqrt(0.5)) {
    private val b0: Double
    private val b1: Double
    private val a1: Double
    private val a2: Double
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    init {
        val w = 2 * PI * hz / AudioEngine.SAMPLE_RATE
        val alpha = sin(w) / (2 * q)
        val a0 = 1 + alpha
        b0 = (if (high) 1 + cos(w) else 1 - cos(w)) / 2 / a0
        b1 = if (high) -2 * b0 else 2 * b0
        a1 = -2 * cos(w) / a0
        a2 = (1 - alpha) / a0
    }

    fun next(x: Double): Double {
        val y = b0 * (x + x2) + b1 * x1 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y
    }
}
