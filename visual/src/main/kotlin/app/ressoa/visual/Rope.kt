package app.ressoa.visual

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.pow

/** Uma corda presa nas duas pontas, com a tensão levando o tranco para os dois lados. */
internal class Rope {
    /** A altura de cada ponto. */
    val shape = FloatArray(POINTS)

    /** O que empurra cada ponto neste quadro. */
    val push = FloatArray(POINTS)
    private val speed = FloatArray(POINTS)

    /** Anda [delta] segundos. O dedo, com força [grip] de 0 a 1, segura na altura [to] a parte da corda em volta do ponto [at]. */
    fun swing(delta: Float, at: Float = 0f, to: Float = 0f, grip: Float = 0f) {
        // O passo não pode crescer com o atraso do quadro: acima de 6 ms a conta desta corda vai ao infinito.
        val steps = ceil(delta / STEP).toInt()
        val h = delta / steps
        repeat(steps) {
            for (k in 1 until POINTS - 1) {
                var force = (shape[k - 1] - 2f * shape[k] + shape[k + 1]) * TENSION - shape[k] * 260f - speed[k] * 7.5f + push[k]
                // O dedo segura a corda onde está, em vez de empurrá-la até o limite.
                if (grip > 0f) force += (to - shape[k]) * exp(-((k - at) / 5f).pow(2)) * grip * 4000f
                speed[k] += force * h
            }
            for (k in 1 until POINTS - 1) shape[k] += speed[k] * h
        }
        for (k in 0 until POINTS) shape[k] = shape[k].coerceIn(-0.3f, 0.3f)
    }

    companion object {
        const val POINTS = 128
        private const val TENSION = 26_000f
        private const val STEP = 1f / 360f
    }
}
