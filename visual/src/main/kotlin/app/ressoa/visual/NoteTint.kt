package app.ressoa.visual

import kotlin.math.abs

/**
 * A cor de quem passa de uma nota a outra. Misturar duas notas opostas pela luz de cada cor passa pelo cinza, e cinza aqui quer dizer
 * silêncio; andando pelo círculo das notas, a cor continua viva no caminho.
 */
internal class NoteTint {
    var color = LinearColor(1f, 1f, 1f)
        private set
    private var wanted: LinearColor? = null
    private var lightness = 0.0
    private var chroma = 0.0
    private var hue = 0.0
    private var toLightness = 0.0
    private var toChroma = 0.0
    private var toHue = 0.0

    /** Anda a parte [amount], de 0 a 1, do que falta até [target]. A primeira cor chega inteira. */
    fun follow(target: LinearColor, amount: Float) {
        val first = wanted == null
        if (target != wanted) {
            wanted = target
            val (l, c, h) = Oklch.fromLinear(target)
            toLightness = l
            toChroma = c
            // Areia e limalha quase não têm matiz: a cor só desbota, sem girar.
            toHue = if (c < COLORLESS && !first) hue else h
            if (chroma < COLORLESS) hue = toHue
        }
        if (first || color == target) {
            lightness = toLightness
            chroma = toChroma
            hue = toHue
            color = target
            return
        }
        val turn = ((toHue - hue) % 360 + 540) % 360 - 180
        hue += turn * amount
        lightness += (toLightness - lightness) * amount
        chroma += (toChroma - chroma) * amount
        val arrived = turn * turn < 0.25 && abs(toChroma - chroma) + abs(toLightness - lightness) < 0.002
        color = if (arrived) target else Oklch.toLinear(lightness, chroma, hue)
    }

    private companion object {
        const val COLORLESS = 0.04
    }
}
