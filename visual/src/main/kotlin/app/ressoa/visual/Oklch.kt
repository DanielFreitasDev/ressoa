package app.ressoa.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Cor em componentes lineares de luz, de 0 a 1: é assim que os shaders somam e misturam sem escurecer. */
data class LinearColor(val r: Float, val g: Float, val b: Float) {
    fun mix(other: LinearColor, t: Float) = LinearColor(r + (other.r - r) * t, g + (other.g - g) * t, b + (other.b - b) * t)
    fun scale(k: Float) = LinearColor(r * k, g * k, b * k)

    /** Cor opaca no formato 0xAARRGGBB, já com a curva sRGB da tela. */
    fun toArgb(): Int {
        fun channel(v: Float) = (encode(v.coerceIn(0f, 1f)) * 255f + 0.5f).toInt()
        return (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }

    companion object {
        fun fromArgb(argb: Int) = LinearColor(
            decode(((argb shr 16) and 0xFF) / 255f), decode(((argb shr 8) and 0xFF) / 255f), decode((argb and 0xFF) / 255f),
        )

        private fun encode(v: Float) = if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1f / 2.4f) - 0.055f
        private fun decode(v: Float) = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }
}

/**
 * OKLCH separa luminosidade, força da cor (croma) e matiz do jeito que o olho percebe. Girar o matiz não muda o
 * brilho, então as 12 notas ficam com o mesmo peso na tela.
 */
object Oklch {
    fun toLinear(lightness: Double, chroma: Double, hueDegrees: Double): LinearColor {
        // Se a cor não couber na tela, diminui só o croma: nota nenhuma muda de matiz nem de brilho.
        var low = 0.0
        var high = chroma
        if (inGamut(raw(lightness, chroma, hueDegrees))) low = chroma else repeat(18) {
            val mid = (low + high) / 2
            if (inGamut(raw(lightness, mid, hueDegrees))) low = mid else high = mid
        }
        val (r, g, b) = raw(lightness, low, hueDegrees)
        return LinearColor(r.coerceIn(0.0, 1.0).toFloat(), g.coerceIn(0.0, 1.0).toFloat(), b.coerceIn(0.0, 1.0).toFloat())
    }

    private fun inGamut(c: DoubleArray) = c.all { it > -1e-4 && it < 1.0001 }

    private fun raw(l: Double, c: Double, h: Double): DoubleArray {
        val a = c * cos(h * PI / 180)
        val b = c * sin(h * PI / 180)
        val lp = (l + 0.3963377774 * a + 0.2158037573 * b).let { it * it * it }
        val mp = (l - 0.1055613458 * a - 0.0638541728 * b).let { it * it * it }
        val sp = (l - 0.0894841775 * a - 1.2914855480 * b).let { it * it * it }
        return doubleArrayOf(
            4.0767416621 * lp - 3.3077115913 * mp + 0.2309699292 * sp,
            -1.2684380046 * lp + 2.6097574011 * mp - 0.3413193965 * sp,
            -0.0041960863 * lp - 0.7034186147 * mp + 1.7076147010 * sp,
        )
    }

    /** Matiz e luminosidade de uma cor já pronta, para os testes conferirem a paleta. */
    fun fromLinear(color: LinearColor): Triple<Double, Double, Double> {
        val l = cbrt(0.4122214708 * color.r + 0.5363325363 * color.g + 0.0514459929 * color.b)
        val m = cbrt(0.2119034982 * color.r + 0.6806995451 * color.g + 0.1073969566 * color.b)
        val s = cbrt(0.0883024619 * color.r + 0.2817188376 * color.g + 0.6299787005 * color.b)
        val lightness = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val b = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        val hue = (Math.toDegrees(kotlin.math.atan2(b, a)) + 360) % 360
        return Triple(lightness, kotlin.math.hypot(a, b), if (abs(a) + abs(b) < 1e-9) 0.0 else hue)
    }
}
