package app.ressoa.engine.toys

import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

/** O que sobra em um alto-falante de celular, que quase não toca abaixo de 300 Hz (corte de 24 dB por oitava). */
fun onPhoneSpeaker(sound: FloatArray): FloatArray {
    val out = sound.copyOf()
    for (side in 0..1) {
        listOf(0.5412, 1.3066).forEach { q ->
            val w = 2 * Math.PI * 300 / 48_000
            val alpha = sin(w) / (2 * q)
            val a0 = 1 + alpha
            val b = (1 + cos(w)) / 2 / a0
            val filter = Loudness.Biquad(b, -2 * b, b, -2 * cos(w) / a0, (1 - alpha) / a0)
            for (i in side until out.size step 2) out[i] = filter.tick(out[i].toDouble()).toFloat()
        }
    }
    return out
}

/** Volume percebido em LUFS (ITU-R BS.1770-4) de um som estéreo intercalado a 48 kHz. */
class Loudness(sound: FloatArray) {
    /** Energia ponderada de cada pedaço de 100 ms, somada nos dois lados. */
    private val slices: DoubleArray

    init {
        val total = DoubleArray(sound.size / 2 / SLICE)
        for (side in 0..1) {
            // Ponderação K: um realce dos agudos, como a cabeça faz, e um corte dos graves que quase não se ouvem.
            val shelf = Biquad(1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585)
            val cut = Biquad(1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621)
            for (i in total.indices) {
                var sum = 0.0
                for (k in 0 until SLICE) {
                    val y = cut.tick(shelf.tick(sound[(i * SLICE + k) * 2 + side].toDouble()))
                    sum += y * y
                }
                total[i] += sum / SLICE
            }
        }
        slices = total
    }

    private fun blocks(length: Int): List<Double> =
        (0..slices.size - length).map { at -> (at until at + length).sumOf { slices[it] } / length }

    /** O maior volume em 400 ms. */
    val momentaryMax: Double get() = lufs(blocks(4).max())

    /** Média de todo o som, sem contar os silêncios. */
    val integrated: Double
        get() {
            val loud = blocks(4).filter { lufs(it) > -70 }
            if (loud.isEmpty()) return SILENCE
            val gate = lufs(loud.average()) - 10
            return lufs(loud.filter { lufs(it) > gate }.average())
        }

    /** O menor volume em qualquer janela de [seconds]. */
    fun quietest(seconds: Double): Double = lufs(blocks((seconds * 10).toInt()).min())

    class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        private var z1 = 0.0
        private var z2 = 0.0
        fun tick(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    companion object {
        private const val SLICE = 4_800
        const val SILENCE = -120.0
        fun lufs(energy: Double): Double = max(SILENCE, -0.691 + 10 * log10(max(energy, 1e-12)))
    }
}
