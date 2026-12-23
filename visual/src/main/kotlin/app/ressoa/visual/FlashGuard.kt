package app.ressoa.visual

import kotlin.math.max
import kotlin.math.min

/**
 * Limita aumentos fortes de luz a três por segundo: acima disso, um clarão pode provocar crise em quem tem epilepsia fotossensível.
 * Todo efeito que clareia com a batida passa a intensidade por aqui, uma instância por fonte de luz.
 *
 * Clarão é uma subida de [STEP] ou mais a partir do ponto mais baixo desde a subida anterior (as normas de acessibilidade usam 10% da
 * luz da tela). Quando o limite é atingido, a luz fica logo abaixo do degrau até a janela de um segundo andar.
 */
class FlashGuard {
    private val starts = DoubleArray(LIMIT) { Double.NEGATIVE_INFINITY }
    private var next = 0
    private var clock = 0.0
    private var low = 0f
    private var high = 0f
    private var rising = false
    private var out = 0f

    /** Devolve a intensidade permitida para a [wanted], de 0 a 1. Com [reduced], ela só cresce devagar e nunca vira clarão. */
    fun limit(wanted: Float, delta: Float, reduced: Boolean): Float {
        clock += delta
        var v = wanted.coerceIn(0f, 1f)
        if (reduced) v = min(v, out + REDUCED_RISE * delta)
        if (rising) {
            high = max(high, v)
            if (v <= high - STEP) {
                rising = false
                low = v
            }
        } else {
            low = min(low, v)
            if (v >= low + STEP) {
                if (clock - starts[next] > 1.0) {
                    starts[next] = clock
                    next = (next + 1) % LIMIT
                    rising = true
                    high = v
                } else {
                    v = low + STEP * 0.95f
                }
            }
        }
        out = v
        return v
    }

    companion object {
        const val LIMIT = 3
        const val STEP = 0.1f
        private const val REDUCED_RISE = 0.12f
    }
}
