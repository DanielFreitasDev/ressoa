package app.ressoa.feature.play

import app.ressoa.visual.StageTheme

/** Sorteio sem alocar. A mesma semente dá sempre a mesma cena, o que deixa as capturas comparáveis. */
internal class Dice(seed: Int) {
    private var state = seed * 0x9E3779B1.toInt() or 1

    fun next(): Float {
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        return (state ushr 8) * (1f / (1 shl 24))
    }

    fun signed(): Float = next() * 2 - 1
    fun between(low: Float, high: Float): Float = low + (high - low) * next()

    /** Perto de uma curva normal com desvio 1: junta os grãos no traço e deixa alguns fora dele. */
    fun bell(): Float = (next() + next() + next() + next() - 2f) * 1.73f
}

/** As cores do material em uso, prontas para os grãos: inteiros 0xAARRGGBB, sem criar objetos durante o desenho. */
internal class Ink(val theme: StageTheme) {
    val dark = theme.isDark
    val plate = theme.plate
    val panel = theme.panel
    val outline = theme.outline
    val grain = theme.grain
    val resting = theme.grainResting
    private val notes = IntArray(128) { theme.note(it.toDouble()).toArgb() }

    fun note(midi: Int): Int = notes[midi.coerceIn(0, 127)]
}

/** De [a] para [b], com [t] de 0 a 1. As duas são opacas. */
internal fun mix(a: Int, b: Int, t: Float): Int {
    val k = (t.coerceIn(0f, 1f) * 256f).toInt()
    val red = blend(a shr 16 and 0xFF, b shr 16 and 0xFF, k)
    val green = blend(a shr 8 and 0xFF, b shr 8 and 0xFF, k)
    return 0xFF shl 24 or (red shl 16) or (green shl 8) or blend(a and 0xFF, b and 0xFF, k)
}

private fun blend(a: Int, b: Int, k: Int) = a + ((b - a) * k shr 8)

/** A cor [argb] com a opacidade [alpha]. */
internal fun fade(argb: Int, alpha: Float): Int = argb and 0xFFFFFF or ((alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24)

internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** De 0 a 1 entre [from] e [to], com entrada e saída suaves. */
internal fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Quanto falta andar em um quadro para chegar perto de um valor em [seconds], qualquer que seja a taxa da tela. */
internal fun ease(dt: Float, seconds: Float): Float = 1f - kotlin.math.exp(-dt / seconds)
