package app.ressoa.feature.editor

import app.ressoa.theory.MeterMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.midi.Swing

/** De quanto em quanto as notas se encaixam. */
enum class Grid(val ticks: Int) {
    QUARTER(Song.PPQ),
    EIGHTH(Song.PPQ / 2),
    SIXTEENTH(Song.PPQ / 4),
    THIRTY_SECOND(Song.PPQ / 8),
    TRIPLET(Song.PPQ / 3),
}

/** Os compassos da música e mais alguns depois do fim, onde ainda dá para escrever. A grade conta sempre do começo de cada um. */
internal class Bars(private val meters: List<MeterMark>, val length: Int, starts: List<Int>, map: TempoMap) {
    constructor(song: Song, map: TempoMap = TempoMap(song)) : this(
        // Música sem compasso nenhum, ou com o primeiro só mais adiante, ganha um no começo: a placa sempre tem o que mostrar.
        song.meters, song.lengthTicks, map.barStarts(song.lengthTicks).let { if (it.firstOrNull() == 0) it else listOf(0) + it }, map,
    )

    /** Quantos compassos a música tem de verdade. */
    val count = starts.size
    val starts: IntArray
    private val beats: IntArray

    init {
        val last = map.meter(length)
        val end = if (length > 0) length else last.barTicks
        val all = starts + List(SPARE) { end + it * last.barTicks }
        this.starts = all.toIntArray()
        beats = IntArray(all.size) { map.meter(all[it]).let { meter -> meter.barTicks / meter.beats } }
    }

    fun index(tick: Int): Int = starts.binarySearch(tick).let { if (it >= 0) it else -it - 2 }.coerceIn(0, starts.lastIndex)

    /** Tiques de um tempo do compasso [bar]. */
    fun beat(bar: Int): Int = beats[bar]

    fun end(bar: Int): Int = starts.getOrNull(bar + 1) ?: (starts[bar] + (starts[bar] - starts[bar - 1]))

    fun ticks(bar: Int): Int = end(bar) - starts[bar]

    /** O risco da grade em que [tick] está ou que acabou de passar. */
    fun floor(tick: Int, grid: Grid): Int = starts[index(tick)].let { it + (tick - it).coerceAtLeast(0) / grid.ticks * grid.ticks }

    /** O risco seguinte. O começo do próximo compasso também vale, mesmo que a grade não feche nele. */
    fun after(tick: Int, grid: Grid): Int = minOf(floor(tick, grid) + grid.ticks, end(index(tick)))

    /** O risco da grade mais perto de [tick]. */
    fun snap(tick: Int, grid: Grid): Int {
        val before = floor(tick, grid)
        val after = after(tick, grid)
        return if (tick - before < after - tick) before else after
    }

    fun fits(song: Song): Boolean = song.lengthTicks == length && song.meters == meters

    companion object {
        /** Compassos vazios à mostra depois do fim. */
        const val SPARE = 9
    }
}

/** Traz o tique que o motor toca, com suingue, de volta para o lugar em que ele está escrito, que é onde os blocos são desenhados. */
internal class Straight(song: Song, private val bars: Bars) {
    private val swing = Swing(song)
    private val grid = song.swingGrid
    private val amount = song.swing.coerceIn(0f, 1f)

    fun written(heard: Double): Double {
        if (amount == 0f || grid <= 0) return heard
        val bar = bars.index(heard.toInt())
        val pair = grid * 2
        val inBar = heard - bars.starts[bar]
        val start = inBar - inBar % pair
        if (start + pair > bars.ticks(bar)) return heard
        val inside = inBar - start
        val middle = grid * (1 + amount / 3.0)
        val back = if (inside <= middle) inside * grid / middle else grid + (inside - middle) * grid / (pair - middle)
        return bars.starts[bar] + start + back
    }

    fun heard(written: Int): Int = swing.apply(written)
}
