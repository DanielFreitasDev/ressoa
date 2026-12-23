package app.ressoa.visual

import java.util.EnumMap
import kotlin.math.max
import kotlin.math.min

/**
 * Baixa a qualidade de um efeito quando os quadros atrasam e a devolve aos poucos quando sobra tempo.
 *
 * Descer é rápido e subir é lento. O nível que já atrasou só volta a ser tentado minutos depois: sem essa lembrança, cada tentativa
 * de melhorar faria a imagem engasgar por um instante. Cada efeito tem a sua conta, porque uns custam bem mais que outros.
 */
class QualityGovernor {
    private class Level {
        var quality = 1f
        var ceiling = 1f

        /** Segundos seguidos sem atraso, e quantos faltam para tentar passar do teto. */
        var calm = 0f
        var closed = 0f
        var patience = PATIENCE
    }

    private val levels = EnumMap<EffectId, Level>(EffectId::class.java)
    private var current: EffectId? = null
    private var frames = 0
    private var late = 0
    private var elapsed = 0L

    /**
     * Conta um quadro de [effect] que chegou [interval] depois do anterior, em uma tela que troca de imagem a cada [period], em
     * nanossegundos. Devolve a qualidade do próximo.
     */
    fun frame(effect: EffectId, interval: Long, period: Long): Float {
        val level = levels.getOrPut(effect) { Level() }
        if (effect != current) {
            current = effect
            restart()
        }
        // Um tropeço, como o de abrir um efeito novo, não diz nada sobre o custo de desenhar.
        if (interval > HICCUP) return level.quality
        frames++
        elapsed += interval
        if (interval > period * 3 / 2) late++
        if (elapsed >= WINDOW) {
            judge(level, late.toFloat() / frames, elapsed / 1e9f)
            restart()
        }
        return level.quality
    }

    private fun judge(level: Level, share: Float, seconds: Float) {
        level.closed -= seconds
        if (level.closed <= 0f) level.ceiling = 1f
        if (share > MANY_LATE) {
            val best = level.quality - STEP_UP
            level.quality = max(MINIMUM, level.quality - if (share > MOST_LATE) 2 * STEP_DOWN else STEP_DOWN)
            level.ceiling = max(best, level.quality)
            level.closed = level.patience
            level.patience = min(level.patience * 2, LONGEST_PATIENCE)
            level.calm = 0f
        } else if (share < FEW_LATE) {
            level.calm += seconds
            if (level.calm >= CALM && level.quality < level.ceiling) {
                level.quality = min(level.ceiling, level.quality + STEP_UP)
                level.calm -= CALM / 2
            }
        } else {
            level.calm = 0f
        }
    }

    private fun restart() {
        frames = 0
        late = 0
        elapsed = 0L
    }

    private companion object {
        const val MINIMUM = 0.3f
        const val STEP_DOWN = 0.15f
        const val STEP_UP = 0.05f
        const val MANY_LATE = 0.10f
        const val MOST_LATE = 0.40f
        const val FEW_LATE = 0.02f

        const val WINDOW = 500_000_000L
        const val HICCUP = 250_000_000L

        /** Segundos. */
        const val CALM = 8f
        const val PATIENCE = 60f
        const val LONGEST_PATIENCE = 600f
    }
}
