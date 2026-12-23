package app.ressoa.engine.factory

import app.ressoa.theory.compose.Rng
import kotlin.math.pow

/**
 * Os quatro caminhos de um parente. Cada um leva o desenho para um lado e sacode de leve o resto; a força diz quanto. O que faz a
 * família do som (o jeito do filtro, se a nota se sustenta) não muda.
 */
internal enum class Kinship {
    BRIGHTER {
        override fun turn(d: TimbreDesign, strength: Float, rng: Rng) =
            tilt(d, 0.45f * strength).shift(Knob.CUT, 0.12f * strength).shift(Knob.SWEEP_TIME, rng.between(-0.1, 0.1) * strength)
    },
    DARKER {
        override fun turn(d: TimbreDesign, strength: Float, rng: Rng) =
            tilt(d, -0.45f * strength).shift(Knob.CUT, -0.12f * strength)
                .shift(Knob.DIRT, -0.1f * strength).shift(Knob.ROOM, 0.1f * strength)
    },
    OTHER_SHAPE {
        override fun turn(d: TimbreDesign, strength: Float, rng: Rng): TimbreDesign {
            val longer = if (rng.chance(0.5)) 1 else -1
            return d.shift(Knob.DECAY, 0.17f * longer * strength).shift(Knob.RELEASE, 0.14f * longer * strength)
                .shift(Knob.ATTACK, 0.06f * longer * strength).shift(Knob.SWEEP, 0.12f * strength * longer)
                .shift(Knob.SWAY_SPEED, rng.between(-0.2, 0.2) * strength)
        }
    },
    OTHER_BODY {
        override fun turn(d: TimbreDesign, strength: Float, rng: Rng): TimbreDesign {
            val body = d.withBars(d.bars.mapIndexed { i, bar -> if (i == 0) bar else bar * 2f.pow(rng.between(-2.2, 1.4) * strength) })
            return if (d[Knob.METAL] > 0) body.shift(Knob.METAL, rng.between(-0.2, 0.2) * strength) else body
        }
    }, ;

    protected abstract fun turn(d: TimbreDesign, strength: Float, rng: Rng): TimbreDesign

    fun vary(d: TimbreDesign, strength: Float, rng: Rng): TimbreDesign =
        SHAKEN.fold(turn(d, strength, rng)) { now, knob ->
            // Um efeito que o original não usa continua fora: um piano seco não ganha vibrato por acaso.
            if (d[knob] == knob.low) now else now.shift(knob, rng.between(-0.04, 0.04) * strength)
        }

    protected fun tilt(d: TimbreDesign, amount: Float): TimbreDesign {
        val tilted = d.bars.mapIndexed { i, bar -> bar * (i + 1f).pow(amount) }
        val top = tilted.max().coerceAtLeast(1f)
        return d.withBars(tilted.map { it / top })
    }

    protected fun TimbreDesign.shift(knob: Knob, by: Float) = with(knob, knob.at(knob.position(this[knob]) + by))

    private companion object {
        val SHAKEN = listOf(
            Knob.DECAY, Knob.RELEASE, Knob.CUT, Knob.RESONANCE, Knob.SWEEP_TIME, Knob.VIBRATO, Knob.VIBRATO_SPEED, Knob.SWAY_VOLUME,
            Knob.SWAY_BRIGHT, Knob.SWAY_SPEED, Knob.SPREAD, Knob.DIRT, Knob.METAL, Knob.BREATH, Knob.ROOM, Knob.ECHO, Knob.CHORUS,
        )
    }
}
