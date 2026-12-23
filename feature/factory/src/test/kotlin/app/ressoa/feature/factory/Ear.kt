package app.ressoa.feature.factory

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** O que os testes medem em um som de dois canais intercalados, a 48 kHz. Os tempos são em segundos. */
internal class Ear(private val sound: FloatArray) {
    private fun at(seconds: Double) = (seconds * RATE).toInt().coerceIn(0, sound.size / 2)
    private fun middle(i: Int) = (sound[i * 2] + sound[i * 2 + 1]) / 2

    /** Valor eficaz de [from] a [to]. */
    fun level(from: Double, to: Double): Double = rms(at(from), at(to)) { middle(it) }

    /** Quanto os dois lados diferem, em parte do som do meio. */
    fun width(from: Double, to: Double): Double =
        rms(at(from), at(to)) { (sound[it * 2] - sound[it * 2 + 1]) / 2 } / max(level(from, to), 1e-9)

    private inline fun rms(from: Int, to: Int, value: (Int) -> Float): Double {
        var sum = 0.0
        for (i in from until to) sum += value(i).toDouble().let { it * it }
        return sqrt(sum / max(1, to - from))
    }

    /** Amplitude em [hz], com janela. */
    fun tone(hz: Double, from: Double, to: Double): Double {
        val a = at(from)
        val n = at(to) - a
        var re = 0.0
        var im = 0.0
        for (i in 0 until n) {
            val w = 0.5 - 0.5 * cos(2 * PI * i / n)
            re += w * middle(a + i) * cos(2 * PI * hz * i / RATE)
            im += w * middle(a + i) * sin(2 * PI * hz * i / RATE)
        }
        return hypot(re, im) * 4 / n
    }

    /** Centro dos harmônicos de [hz], em oitavas acima dele. */
    fun brightness(hz: Double, from: Double, to: Double): Double {
        var sum = 0.0
        var weight = 0.0
        for (n in 1..40) {
            val power = tone(hz * n, from, to).let { it * it }
            sum += power * log2(n.toDouble())
            weight += power
        }
        return sum / weight
    }

    /** O que sobra entre os harmônicos de [hz], em parte do total. */
    fun between(hz: Double, from: Double, to: Double): Double {
        val inside = (1..40).sumOf { tone(hz * it, from, to).let { a -> a * a } }
        val outside = (1..40).sumOf { n -> listOf(0.3, 0.5, 0.7).sumOf { tone(hz * (n + it), from, to).let { a -> a * a } } }
        return outside / (inside + outside)
    }

    /** A frequência, medida de volta em volta, em trechos de 10 ms. Só vale para um som quase puro. */
    fun pitches(from: Double, to: Double): List<Double> = windows(from, to, 0.02) { a, b ->
        val crossings = (a + 1 until b).filter { middle(it - 1) < 0 && middle(it) >= 0 }
            .map { it - 1 + middle(it - 1) / (middle(it - 1) - middle(it)).toDouble() }
        if (crossings.size < 2) null else (crossings.size - 1) * RATE / (crossings.last() - crossings.first())
    }

    fun levels(from: Double, to: Double, step: Double = 0.02): List<Double> = windows(from, to, step) { a, b -> rms(a, b) { middle(it) } }

    private fun windows(from: Double, to: Double, step: Double, measure: (Int, Int) -> Double?): List<Double> =
        generateSequence(from) { it + step }.takeWhile { it + step <= to }.mapNotNull { measure(at(it), at(it + step)) }.toList()

    /** O maior salto de uma amostra para a vizinha que a curva do som não explica: um estalo aparece aqui. */
    fun jolt(): Float = (2 until sound.size / 2).maxOf { kotlin.math.abs(middle(it) - 2 * middle(it - 1) + middle(it - 2)) }

    companion object {
        const val RATE = 48_000
    }
}

/** Quantas vezes [this] sobe acima do próprio meio: conta as voltas de um movimento. */
internal fun List<Double>.turns(): Int {
    val middle = (max() + min()) / 2
    return zipWithNext().count { (a, b) -> a < middle && b >= middle }
}

internal fun List<Double>.swing(): Double = (max() - min()) / average()
