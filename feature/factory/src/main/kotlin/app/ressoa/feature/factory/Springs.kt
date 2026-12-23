package app.ressoa.feature.factory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import app.ressoa.design.Ressoa
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Muitos números que correm juntos até o alvo, cada um na sua mola: os pontos da onda, as barras, os pontos das curvas. Um `Animatable`
 * por número custaria uma corrotina para cada um.
 */
@Stable
internal class Springs(private val target: FloatArray) {
    private val values = target.copyOf()
    private val speeds = FloatArray(values.size)
    private var frame by mutableIntStateOf(0)

    /** Quem lê durante o desenho é redesenhado a cada passo. */
    val now: FloatArray get() = values.also { frame }

    fun jump(to: FloatArray) {
        to.copyInto(target)
        to.copyInto(values)
        speeds.fill(0f)
        frame++
    }

    suspend fun run(to: FloatArray) {
        to.copyInto(target)
        var last = withFrameNanos { it }
        do {
            val moving = withFrameNanos { nanos ->
                // Um quadro perdido não pode fazer a mola estourar.
                val seconds = ((nanos - last) / 1e9f).coerceAtMost(0.032f)
                last = nanos
                (0 until SLICES).fold(false) { _, _ -> step(seconds / SLICES) }.also { frame++ }
            }
        } while (moving)
    }

    private fun step(seconds: Float): Boolean {
        var moving = false
        for (i in values.indices) {
            val away = target[i] - values[i]
            speeds[i] += (STIFFNESS * away - FRICTION * speeds[i]) * seconds
            values[i] += speeds[i] * seconds
            if (abs(away) > 5e-4f || abs(speeds[i]) > 5e-3f) moving = true
        }
        if (!moving) {
            target.copyInto(values)
            speeds.fill(0f)
        }
        return moving
    }

    private companion object {
        const val STIFFNESS = 480f
        const val SLICES = 4
        val FRICTION = 2 * 0.8f * sqrt(STIFFNESS)
    }
}

/** Com [follow], os números vão direto ao alvo: é o dedo que os leva. */
@Composable
internal fun rememberSprings(target: FloatArray, follow: Boolean = false): Springs {
    val springs = remember(target.size) { Springs(target.copyOf()) }
    val jump = follow || Ressoa.reduced
    LaunchedEffect(springs, target) { if (jump) springs.jump(target) else springs.run(target) }
    return springs
}
