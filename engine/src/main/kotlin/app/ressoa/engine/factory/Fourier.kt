package app.ressoa.engine.factory

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Transformada rápida de Fourier, no lugar, para tamanhos que são potência de dois. */
internal class Fourier private constructor(private val size: Int) {
    private val cosines = DoubleArray(size / 2) { cos(2 * PI * it / size) }
    private val sines = DoubleArray(size / 2) { sin(2 * PI * it / size) }

    fun transform(re: DoubleArray, im: DoubleArray) {
        var j = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var length = 2
        while (length <= size) {
            val half = length / 2
            val stride = size / length
            for (start in 0 until size step length) {
                for (k in 0 until half) {
                    val c = cosines[k * stride]
                    val s = -sines[k * stride]
                    val a = start + k
                    val b = a + half
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
            }
            length *= 2
        }
    }

    companion object {
        private val made = ConcurrentHashMap<Int, Fourier>()

        fun of(size: Int): Fourier {
            require(size >= 2 && size and (size - 1) == 0) { "o tamanho $size não é potência de dois" }
            return made.getOrPut(size) { Fourier(size) }
        }
    }
}
