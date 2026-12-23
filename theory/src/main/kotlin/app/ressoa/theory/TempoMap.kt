package app.ressoa.theory

/** Converte tiques em segundos e de volta, seguindo as mudanças de andamento, e conta compassos. */
class TempoMap(song: Song) {
    private class Span(val tick: Int, val seconds: Double, val secondsPerTick: Double)

    private val spans: List<Span>
    private val meters = song.meters.sortedBy { it.tick }.ifEmpty { listOf(MeterMark(0, 4, 4)) }

    init {
        val marks = song.tempos.sortedBy { it.tick }.ifEmpty { listOf(TempoMark(0, 120.0)) }
        val out = mutableListOf<Span>()
        var seconds = 0.0
        marks.forEachIndexed { i, mark ->
            val perTick = 60.0 / mark.bpm / Song.PPQ
            if (i > 0) seconds += (mark.tick - marks[i - 1].tick) * out.last().secondsPerTick
            out += Span(if (i == 0) 0 else mark.tick, seconds, perTick)
        }
        spans = out
    }

    fun seconds(tick: Int): Double = seconds(tick.toDouble())

    fun seconds(tick: Double): Double {
        val s = spans.last { it.tick <= tick || it === spans.first() }
        return s.seconds + (tick - s.tick) * s.secondsPerTick
    }

    fun tick(seconds: Double): Double {
        val s = spans.last { it.seconds <= seconds || it === spans.first() }
        return s.tick + (seconds - s.seconds) / s.secondsPerTick
    }

    fun bpm(tick: Int): Double = 60.0 / spans.last { it.tick <= tick || it === spans.first() }.secondsPerTick / Song.PPQ

    fun meter(tick: Int): MeterMark = meters.last { it.tick <= tick || it === meters.first() }

    /** Compasso (a partir de zero) e tique dentro dele. */
    fun bar(tick: Int): BarPosition {
        var bars = 0
        meters.forEachIndexed { i, m ->
            val end = meters.getOrNull(i + 1)?.tick ?: Int.MAX_VALUE
            if (tick < end) return BarPosition(bars + (tick - m.tick) / m.barTicks, (tick - m.tick) % m.barTicks, m)
            bars += (end - m.tick + m.barTicks - 1) / m.barTicks
        }
        return BarPosition(0, 0, meters.first())
    }

    /** Tique em que começa cada compasso, até o fim da música. */
    fun barStarts(lengthTicks: Int): List<Int> = buildList {
        meters.forEachIndexed { i, m ->
            val end = minOf(meters.getOrNull(i + 1)?.tick ?: lengthTicks, lengthTicks)
            var at = m.tick
            while (at < end) {
                add(at)
                at += m.barTicks
            }
        }
    }
}

data class BarPosition(val bar: Int, val tickInBar: Int, val meter: MeterMark)
