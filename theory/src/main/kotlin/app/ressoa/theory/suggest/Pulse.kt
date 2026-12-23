package app.ressoa.theory.suggest

import app.ressoa.theory.MeterMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap

/**
 * O tempo que o pé bate, que nem sempre é a unidade da fórmula: 6/8 são dois tempos de semínima pontuada, e não seis.
 */
internal data class Pulse(val ticks: Int, val count: Int, val ternary: Boolean) {
    val bar: Int get() = ticks * count

    /** Força métrica do tempo [beat]: 2 no primeiro, 1 no meio do compasso, 0 nos outros. */
    fun strength(beat: Int): Int = when {
        beat == 0 -> 2
        count % 2 == 0 && count > 2 && beat == count / 2 -> 1
        else -> 0
    }

    companion object {
        fun of(meter: MeterMark): Pulse = when {
            meter.unit == 8 && meter.beats >= 6 && meter.beats % 3 == 0 -> Pulse(Song.PPQ * 3 / 2, meter.beats / 3, ternary = true)
            // 2/2 anda em mínimas, mas o acompanhamento se escreve em semínimas.
            meter.unit <= 2 -> Pulse(Song.PPQ, meter.barTicks / Song.PPQ, ternary = false)
            else -> Pulse(Song.PPQ * 4 / meter.unit, meter.beats, ternary = false)
        }
    }
}

internal class Bar(val index: Int, val start: Int, val end: Int, val meter: MeterMark) {
    val pulse = Pulse.of(meter)
    val length: Int get() = end - start

    /** Anacruse ou compasso cortado: menor do que a fórmula, ou um compasso só, menor que o seguinte. */
    val whole: Boolean get() = length == meter.barTicks
}

internal fun Song.bars(): List<Bar> {
    val map = TempoMap(this)
    val starts = map.barStarts(lengthTicks)
    return starts.mapIndexed { i, s -> Bar(i, s, starts.getOrNull(i + 1) ?: lengthTicks, map.meter(s)) }
}

/** A música começa antes do primeiro tempo forte: um primeiro compasso, sozinho, menor que os outros. */
internal fun List<Bar>.hasPickup(): Boolean = size > 1 && this[0].length < this[1].length && this[0].meter.tick != this[1].meter.tick
