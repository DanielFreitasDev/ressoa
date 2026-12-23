package app.ressoa.engine

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Medidas de um som, para conferir sem ouvir. O áudio é sempre estéreo intercalado a 48 kHz. */
internal object Listening {
    const val RATE = 48_000
    private const val HOP = RATE / 10

    fun hz(note: Int): Double = 440.0 * 2.0.pow((note - 69) / 12.0)
    fun db(amplitude: Double): Double = 20 * log10(max(amplitude, 1e-10))
    fun peak(sound: FloatArray): Double = db(sound.maxOf { abs(it) }.toDouble())
    fun offset(sound: FloatArray): Double = (0..1).maxOf { side -> db(abs(lane(sound) { l, r -> if (side == 0) l else r }.average())) }

    inline fun lane(sound: FloatArray, mix: (Double, Double) -> Double) =
        DoubleArray(sound.size / 2) { mix(sound[it * 2].toDouble(), sound[it * 2 + 1].toDouble()) }

    fun mono(sound: FloatArray) = lane(sound) { l, r -> (l + r) / 2 }

    /** Volume integrado e o maior momentâneo, de 400 ms, em LUFS. */
    fun loudness(sound: FloatArray): Pair<Double, Double> = LoudnessMeter().use { meter ->
        var loudest = -70f
        for (hop in 0 until sound.size / 2 / HOP) {
            meter.add(sound, hop * HOP, HOP)
            if (hop >= 3) loudest = max(loudest, meter.read().momentary)
        }
        meter.read().integrated.toDouble() to loudest.toDouble()
    }

    /** Quanto o filtro da norma tira de um seno grave, em dB: o corta-graves de 38,1 Hz da BS.1770. */
    fun meterLoss(hz: Double): Double = (hz / 38.135).pow(2).let { -db(it / (1 + it)) }

    /**
     * Quanto a fundamental foge de [hz], em cents: a frequência instantânea média, pesada pela energia. Serve a um tom só, ao centro
     * de um vibrato e ao de um uníssono. A janela, de [periods] períodos, apaga os outros harmônicos.
     */
    fun centsOff(sound: DoubleArray, hz: Double, from: Int, to: Int, periods: Int): Double {
        val width = (periods * RATE / hz).roundToInt()
        val window = DoubleArray(width) { 0.5 - 0.5 * cos(2 * PI * it / width) }
        val turn = 2 * PI * hz / RATE
        // O som multiplicado por um giro na altura pedida: o que estiver afinado fica parado.
        val stillRe = DoubleArray(to - from) { sound[from + it] * cos(turn * it) }
        val stillIm = DoubleArray(to - from) { -sound[from + it] * sin(turn * it) }
        // Um valor a cada quarto de período basta: depois da janela a banda é estreita.
        val hop = max(1, (RATE / hz / 4).toInt())
        var re = 0.0
        var im = 0.0
        var beforeRe = 0.0
        var beforeIm = 0.0
        for (at in 0..to - from - width step hop) {
            var a = 0.0
            var b = 0.0
            for (i in 0 until width) {
                a += stillRe[at + i] * window[i]
                b += stillIm[at + i] * window[i]
            }
            if (at > 0) {
                re += beforeRe * a + beforeIm * b
                im += beforeRe * b - beforeIm * a
            }
            beforeRe = a
            beforeIm = b
        }
        check(re != 0.0) { "trecho curto demais para medir $hz Hz" }
        return 1200 * log2(1 + atan2(im, re) * RATE / (2 * PI * hop) / hz)
    }

    /** Energia de cada faixa de frequência; [edges] em Hz, uma a mais que as faixas. */
    fun bands(sound: DoubleArray, from: Int, to: Int, edges: DoubleArray): DoubleArray {
        val n = to - from
        var size = 1
        while (size < n) size *= 2
        val re = DoubleArray(size)
        val im = DoubleArray(size)
        for (i in 0 until n) re[i] = sound[from + i] * (0.5 - 0.5 * cos(2 * PI * i / n)) * 4 / n
        fft(re, im)
        val out = DoubleArray(edges.size - 1)
        for (k in 1 until size / 2) {
            val at = edges.indexOfLast { it <= k.toDouble() * RATE / size }
            if (at in out.indices) out[at] += re[k] * re[k] + im[k] * im[k]
        }
        return out
    }

    /** Quanto do som está acima de [hz], em dB. */
    fun above(sound: DoubleArray, hz: Double): Double =
        bands(sound, 0, sound.size, doubleArrayOf(20.0, hz, 24_000.0)).let { 10 * log10(it[1] / it.sum()) }

    /** Frequência abaixo da qual está 95 % da energia, com precisão de um quarto de tom. */
    fun rolloff(sound: DoubleArray): Double {
        val edges = DoubleArray(242) { 20 * 2.0.pow(it / 24.0) }
        val bands = bands(sound, 0, sound.size, edges)
        var left = bands.sum() * 0.05
        var top = bands.size
        while (top > 1 && left > 0) left -= bands[--top]
        return edges[top + 1]
    }

    /** Diferença entre os lados abaixo de 120 Hz em relação à soma, em dB. */
    fun lowSide(sound: FloatArray): Double {
        val edges = doubleArrayOf(1.0, 120.0)
        fun energy(x: DoubleArray) = bands(x, 0, x.size, edges)[0]
        return 10 * log10((energy(lane(sound) { l, r -> l - r }) + 1e-20) / energy(lane(sound) { l, r -> l + r }))
    }

    /** O que passa de 10 kHz, em dBFS, a cada 5 ms: um estalo é um pulo aqui. */
    fun crackle(sound: DoubleArray): List<Double> {
        val x = sound.copyOf()
        for (q in doubleArrayOf(0.5412, 1.3066)) highPass(x, 10_000.0, q)
        return (0..x.size - CRACKLE step CRACKLE).map { at -> db(sqrt((at until at + CRACKLE).sumOf { x[it] * x[it] } / CRACKLE)) }
    }

    const val CRACKLE = RATE / 200

    private fun highPass(x: DoubleArray, hz: Double, q: Double) {
        val g = tan(PI * hz / RATE)
        val a1 = 1 / (1 + g * (g + 1 / q))
        var s1 = 0.0
        var s2 = 0.0
        for (i in x.indices) {
            val band = a1 * s1 + g * a1 * (x[i] - s2)
            val low = s2 + g * band
            s1 = 2 * band - s1
            s2 = 2 * low - s2
            x[i] -= band / q + low
        }
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) { re[i] = re[j].also { re[j] = re[i] }; im[i] = im[j].also { im[j] = im[i] } }
        }
        var half = 1
        while (half < n) {
            for (k in 0 until half) {
                val c = cos(PI * k / half)
                val s = -sin(PI * k / half)
                for (a in k until n step 2 * half) {
                    val b = a + half
                    val r = re[b] * c - im[b] * s
                    val i = re[b] * s + im[b] * c
                    re[b] = re[a] - r
                    im[b] = im[a] - i
                    re[a] += r
                    im[a] += i
                }
            }
            half *= 2
        }
    }

    // ---- quanto dois sons se parecem ----

    private val EDGES = DoubleArray(49) { 40 * 400.0.pow(it / 48.0) }  // 40 Hz a 16 kHz, quase seis faixas por oitava
    private val MOMENTS = doubleArrayOf(0.0, 0.06, 0.2, 0.5, 1.0, 1.5)
    private const val DEPTH = 50.0

    /** Retrato de uma nota: o espectro da soma e o da diferença entre os lados em cinco momentos, em dB abaixo do mais forte. */
    fun portrait(sound: FloatArray): DoubleArray {
        val sides = listOf(mono(sound), lane(sound) { l, r -> (l - r) / 2 }).map { x ->
            (1 until MOMENTS.size).flatMap { i ->
                bands(x, (MOMENTS[i - 1] * RATE).toInt(), (MOMENTS[i] * RATE).toInt(), EDGES).map { 10 * log10(it + 1e-12) }
            }
        }
        val top = sides[0].max()
        return sides.flatten().map { max(it - top, -DEPTH) }.toDoubleArray()
    }

    /** Distância média entre dois retratos, em dB. */
    fun distance(a: DoubleArray, b: DoubleArray): Double = sqrt(2 * a.indices.sumOf { (a[it] - b[it]).pow(2) } / a.size)

    /** WAV de 16 bits. */
    fun writeWav(sound: FloatArray, file: File) {
        val size = sound.size * 2
        val out = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2)
        out.putInt(RATE).putInt(RATE * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(size)
        sound.forEach { out.putShort((it * 32_767).roundToInt().coerceIn(-32_768, 32_767).toShort()) }
        file.parentFile.mkdirs()
        file.writeBytes(out.array())
    }

    /** Quadro em que o som já caiu 40 dB: dali em diante não há o que medir. */
    fun end(sound: FloatArray): Int = (sound.maxOf { abs(it) } * 0.01f).let { floor -> sound.indexOfLast { abs(it) > floor } / 2 }
}
