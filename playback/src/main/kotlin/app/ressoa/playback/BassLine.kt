package app.ressoa.playback

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.BeatDetector
import app.ressoa.engine.Biquad
import kotlin.math.abs
import kotlin.math.exp

/**
 * O grave do que o motor toca: a força, a frequência e as batidas dele, a cada 5 ms.
 *
 * Lê o som assim que o motor o calcula, um pouco antes de ele ser ouvido. É esse adiantamento que deixa o motor de vibração, que
 * demora para embalar, bater junto com o ouvido.
 */
internal class BassLine(private val engine: AudioEngine) {
    private val left = FloatArray(CHUNK)
    private val right = FloatArray(CHUNK)
    private val level = FloatArray(SIZE)
    private val hz = FloatArray(SIZE)
    private val struck = BooleanArray(SIZE)

    /** Um Lá de violão (110 Hz) passa, a voz não. */
    private val filters = arrayOf(Biquad(130.0, high = false, q = 0.54), Biquad(130.0, high = false, q = 1.31))
    private val beats = BeatDetector.kick()
    private var now = 0.0
    private var before = 0.0
    private var sinceCross = 0
    private var pitch = 60f

    /** O grave mais forte dos últimos segundos. */
    var top = 0f
        private set

    /** Até onde o som já foi lido, em amostras do motor. */
    var end = engine.frames / HOP * HOP
        private set

    /** Lê o que o motor calculou desde a última vez. */
    fun update() {
        val frames = engine.frames
        // Depois de uma pausa, só o fim interessa.
        if (frames - end > AudioEngine.SAMPLE_RATE / 2) end = (frames - AudioEngine.SAMPLE_RATE / 2) / HOP * HOP
        while (end + CHUNK <= frames) {
            engine.history(end + CHUNK, left, right, CHUNK)
            for (start in 0 until CHUNK step HOP) {
                var beat = false
                for (i in start until start + HOP) {
                    val x = (left[i] + right[i]) * 0.5
                    follow(x)
                    if (beats.next(x) > 0f) beat = true
                }
                val slot = slot(end + start)
                top = maxOf(now.toFloat(), top * FORGET)
                level[slot] = now.toFloat()
                hz[slot] = pitch
                struck[slot] = beat
            }
            end += CHUNK
        }
    }

    /** Força do grave na amostra [frame], de 0 a cerca de 1. */
    fun levelAt(frame: Long): Float = level[slot(frame.coerceIn(0, last()))]

    /** Frequência do grave na amostra [frame]. */
    fun hzAt(frame: Long): Float = hz[slot(frame.coerceIn(0, last()))]

    /**
     * Força da batida que começa depois de [from] e até [to], ou 0. Mede o auge, que vem alguns milissegundos depois do começo: por isso
     * [to] precisa ficar um pouco atrás de [end].
     */
    fun beatBetween(from: Long, to: Long): Float {
        var top = 0f
        for (at in from.floorDiv(HOP) + 1..to / HOP) {
            if (struck[(at % SIZE).toInt()]) for (k in at..minOf(at + 3, last() / HOP)) top = maxOf(top, level[(k % SIZE).toInt()])
        }
        return top
    }

    private fun last() = maxOf(0, end - 1)

    private fun slot(frame: Long): Int = (frame / HOP % SIZE).toInt()

    private fun follow(x: Double) {
        val y = filters.fold(x) { signal, filter -> filter.next(signal) }
        val size = abs(y)
        now += (size - now) * if (size > now) ATTACK else RELEASE
        sinceCross++
        if (before < 0 && y >= 0) {
            val found = AudioEngine.SAMPLE_RATE.toFloat() / sinceCross
            if (found in 20f..250f) pitch += (found - pitch) * 0.5f
            sinceCross = 0
        }
        before = y
    }

    private companion object {
        const val HOP = 240
        const val CHUNK = HOP * 2
        const val SIZE = 256
        val ATTACK = 1 - exp(-1.0 / (0.002 * AudioEngine.SAMPLE_RATE))
        val RELEASE = 1 - exp(-1.0 / (0.040 * AudioEngine.SAMPLE_RATE))

        /** Por trecho de 5 ms: esquece pela metade em uns 4 s. */
        const val FORGET = 0.9991f
    }
}
