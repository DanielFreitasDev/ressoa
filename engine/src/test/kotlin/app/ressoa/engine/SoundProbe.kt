package app.ressoa.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Medidas de um som curto em estéreo intercalado a 48 kHz, para conferir timbres e peças sem ouvir. */
internal class SoundProbe(val sound: FloatArray) {
    val seconds: Double get() = sound.size / 2.0 / RATE
    val peak: Float by lazy { sound.maxOf { abs(it) } }
    val peakDb: Double get() = 20 * log10(peak.toDouble())

    val rms: Double get() = sqrt(sound.sumOf { it.toDouble() * it } / sound.size)

    /** O maior volume em 0,4 s, em LUFS. Um som mais curto conta como se viesse seguido de silêncio. */
    val momentary: Float by lazy {
        LoudnessMeter().use { meter ->
            val padded = sound.copyOf(maxOf(sound.size, RATE))
            (0 until padded.size / 2 / HOP).maxOf { hop ->
                meter.add(padded, hop * HOP, HOP)
                if (hop >= 3) meter.read().momentary else SILENCE
            }
        }
    }

    /** Energia em cada faixa de [step] Hz, com os dois lados somados. */
    private val power: FloatArray by lazy {
        var size = 1 shl 16
        while (size < sound.size / 2) size *= 2
        val total = DoubleArray(size / 2)
        for (side in 0..1) {
            val re = DoubleArray(size) { if (it * 2 < sound.size) sound[it * 2 + side].toDouble() else 0.0 }
            val im = DoubleArray(size)
            fft(re, im)
            for (i in total.indices) total[i] += re[i] * re[i] + im[i] * im[i]
        }
        FloatArray(total.size) { total[it].toFloat() }
    }
    private val energy: Double by lazy { power.sumOf { it.toDouble() } }
    private val step: Double get() = RATE / 2.0 / power.size

    /** Parte da energia entre [low] e [high] Hz, de 0 a 1. */
    fun share(low: Double, high: Double): Double =
        (index(low) until index(high)).sumOf { power[it].toDouble() } / energy

    /** Frequência com mais energia. */
    val strongestHz: Double by lazy { power.indices.maxBy { power[it] } * step }

    /** Centro do espectro: a média das frequências, cada uma com o peso da sua energia. */
    val centroidHz: Double by lazy { power.indices.sumOf { it * step * power[it] } / energy }

    /** A maior parte da energia que cabe em um sexto de oitava entre [low] e [high]: é alta quando há um apito ali. */
    fun narrowest(low: Double, high: Double): Double = generateSequence(low) { it * 2.0.pow(1 / 24.0) }.takeWhile { it <= high }
        .maxOf { share(it * 2.0.pow(-1 / 12.0), it * 2.0.pow(1 / 12.0)) }

    /** Segundos até o primeiro pico que chega a metade do maior. */
    fun firstPeak(): Double {
        val left = FloatArray(sound.size / 2) { sound[it * 2] }
        val half = left.maxOf { abs(it) } / 2
        val height = FloatArray(left.size) { abs(left[it]) }
        val at = (1 until left.size - 1).first { height[it] >= half && height[it] >= height[it + 1] && height[it] > height[it - 1] }
        return at / RATE.toDouble()
    }

    /** Segundos até o som ficar de vez [db] abaixo do seu trecho mais forte, em janelas de 20 ms. */
    fun fallsBy(db: Double): Double {
        val window = RATE / 50 * 2
        val levels = (0 until sound.size / window).map { w ->
            sqrt((0 until window).sumOf { val v = sound[w * window + it].toDouble(); v * v } / window)
        }
        val floor = levels.max() * 10.0.pow(-db / 20)
        return (levels.indexOfLast { it > floor } + 1) / 50.0
    }

    fun part(from: Double, to: Double): SoundProbe =
        SoundProbe(sound.copyOfRange((from * RATE).toInt() * 2, minOf((to * RATE).toInt() * 2, sound.size)))

    private fun index(hz: Double) = (hz / step).toInt().coerceIn(0, power.size)

    companion object {
        const val RATE = AudioEngine.SAMPLE_RATE
        private const val HOP = RATE / 10
        private const val SILENCE = -70f

        /** Transformada rápida de Fourier no lugar; o tamanho é uma potência de dois. */
        private fun fft(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                j = j or bit
                if (i < j) {
                    re[i] = re[j].also { re[j] = re[i] }
                    im[i] = im[j].also { im[j] = im[i] }
                }
            }
            val turnRe = DoubleArray(n / 2) { cos(2 * PI * it / n) }
            val turnIm = DoubleArray(n / 2) { -sin(2 * PI * it / n) }
            var length = 2
            while (length <= n) {
                val half = length / 2
                val stride = n / length
                for (start in 0 until n step length) for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val wr = turnRe[k * stride]
                    val wi = turnIm[k * stride]
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                }
                length *= 2
            }
        }
    }
}
