package app.ressoa.theory.mix

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Track
import kotlin.math.PI
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * Quanto de cada nota passa pelo corte de graves e pelo de agudos da faixa, com as curvas da mesa do motor (`core/channel.cpp`). Um
 * baixo de pista vive atrás de um corte que abre e fecha: sem esta conta ele pareceria mais alto do que soa, e a mistura o abaixaria à
 * toa.
 */
internal class ChannelFilter private constructor(
    private val level: TimbreLevel,
    /** Os cortes em cada passo de tempo, em doze avos de oitava. Zero é sem corte. */
    private val low: IntArray,
    private val high: IntArray,
    private val resonance: IntArray,
) {
    /** A mesma nota passa muitas vezes pelo mesmo corte. */
    private val known = HashMap<Long, Double>()

    fun passes(pitch: Int, step: Int): Double {
        val key = ((pitch * 512L + low[step]) * 512 + high[step]) * 128 + resonance[step]
        return known.getOrPut(key) { level.passes(pitch) { hz -> response(hz, low[step], high[step], resonance[step] / FINE_KNOB) } }
    }

    private fun response(hz: Double, low: Int, high: Int, resonance: Double): Double {
        var left = 1.0
        if (low > 0) {
            val x = warp(hz) / warp(cutoff(low))
            left *= x.pow(8) / (stage(x, FLAT_Q) * stage(x, PEAK_Q))
        }
        if (high > 0) {
            val x = warp(hz) / warp(cutoff(high))
            left *= (1 - 0.3 * resonance).pow(2) / (stage(x, FLAT_Q) * stage(x, PEAK_Q * 2.0.pow(2.6 * resonance)))
        }
        return left
    }

    /** Um filtro de segunda ordem, visto pela energia. Cada corte da mesa usa dois. */
    private fun stage(x: Double, q: Double) = (1 - x * x).pow(2) + (x / q).pow(2)

    private fun cutoff(twelfths: Int) = 2.0.pow(twelfths / 12.0)

    private fun warp(hz: Double) = tan(PI * hz.coerceIn(10.0, 22_000.0) / 48_000)

    companion object {
        /** Nulo quando a faixa não corta nada. */
        fun of(track: Track, level: TimbreLevel, map: TempoMap, steps: Int): ChannelFilter? {
            fun knob(target: AutomationTarget, still: Float): (Double) -> Double {
                val lane = track.automation.firstOrNull { it.target == target && it.points.isNotEmpty() } ?: return { still.toDouble() }
                return { tick -> lane.at(tick) }
            }

            fun cut(target: AutomationTarget, still: Float, used: ClosedFloatingPointRange<Double>): IntArray {
                val hz = knob(target, still)
                return IntArray(steps) { step ->
                    hz(map.tick(step * LoudnessModel.STEP)).let { if (it in used) (log2(it) * 12).roundToInt() else 0 }
                }
            }
            val low = cut(AutomationTarget.HIGH_PASS_HZ, track.sound.lowCutHz, 16.0..22_000.0)
            val high = cut(AutomationTarget.LOW_PASS_HZ, track.sound.highCutHz, 10.0..19_800.0)
            if (low.all { it == 0 } && high.all { it == 0 }) return null
            val turn = knob(AutomationTarget.RESONANCE, 0f)
            val resonance = IntArray(steps) { (turn(map.tick(it * LoudnessModel.STEP)) * FINE_KNOB).roundToInt().coerceIn(0, 127) }
            return ChannelFilter(level, low, high, resonance)
        }

        private const val FLAT_Q = 0.5412
        private const val PEAK_Q = 1.3066

        /** Partes de um giro inteiro da ressonância. */
        private const val FINE_KNOB = 100.0
    }
}
