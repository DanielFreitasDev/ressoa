package app.ressoa.theory.vary

import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.suggest.Bar
import app.ressoa.theory.suggest.Pulse
import app.ressoa.theory.suggest.bars
import app.ressoa.theory.suggest.hasPickup
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.random.Random

/** Muda o compasso e a levada. A melodia é esticada tempo a tempo, e o acompanhamento é escrito de novo a partir da cifra. */
internal object RhythmSwap {
    /** Compasso e andamento em que cada levada soa como ela mesma. [stretch] deixa a frase durar mais do que na original. */
    private class Style(val beats: Int, val slowest: Double, val fastest: Double, val stretch: Double = 1.0)

    private val styles = mapOf(
        RhythmChange.COMMON_TIME to Style(4, 84.0, 132.0),
        RhythmChange.WALTZ to Style(3, 120.0, 184.0),
        RhythmChange.SAMBA to Style(2, 86.0, 104.0),
        RhythmChange.BALLAD to Style(4, 60.0, 76.0, stretch = 1.3),
    )

    fun apply(song: Song, rhythm: RhythmChange, random: Random): Song {
        if (rhythm == RhythmChange.KEEP || song.lengthTicks <= 0) return song
        if (rhythm == RhythmChange.SYNCOPATED) return song.syncopated(random)
        val style = styles.getValue(rhythm)
        val warped = remeter(song, style)
        val grooved = Accompaniment(warped, rhythm).rewrite()
        return if (rhythm == RhythmChange.SAMBA) grooved.syncopated(random) else grooved
    }

    /** Quantos tempos novos recebe cada compasso antigo. [bars] antigos cabem juntos num compasso novo. */
    private class Fit(val bars: Int, val beatsPerBar: Int, val bpm: Double)

    private fun remeter(song: Song, style: Style): Song {
        val bars = song.bars()
        val mainMeter = bars.groupBy { it.meter.barTicks to it.pulse }.maxBy { (_, list) -> list.sumOf { it.length } }.value.first().meter
        val bpm = mainBpm(song)
        val main = fit(mainMeter, bpm, style)
        val fits = bars.map { it.meter }.distinctBy { it.beats to it.unit }.associate { m ->
            (m.beats to m.unit) to if (m.barTicks == mainMeter.barTicks) main else fit(m, bpm, style)
        }
        val barTicks = style.beats * Song.PPQ
        val melody = song.track(Role.MELODY)?.notes.orEmpty().groupBy { it.start }
        val pieces = mutableListOf<TimeWarp.Piece>()
        var at = 0
        var i = 0
        if (bars.hasPickup()) {
            val pickup = bars[0]
            val pulse = bars[1].pulse
            val lastBeat = shareBeats(pulse.count, fits.getValue(bars[1].meter.key()).beatsPerBar).last() * Song.PPQ
            val length = (pickup.length * lastBeat / pulse.ticks).roundToInt().coerceAtMost(barTicks)
            pieces += TimeWarp.Piece(pickup.start, pickup.end, barTicks - length, barTicks)
            at = barTicks
            i = 1
        }
        while (i < bars.size) {
            val fit = fits.getValue(bars[i].meter.key())
            val group = bars.drop(i).take(fit.bars).takeWhile { it.meter == bars[i].meter && (it === bars[i] || it.whole) }
            val groupEnd = at + fit.bars * fit.beatsPerBar * Song.PPQ
            group.forEachIndexed { k, bar ->
                // Grupo incompleto, no fim da música ou antes de outra fórmula: o último compasso se alarga, como uma parada.
                val alone = k == group.lastIndex && group.size < fit.bars
                val beats = if (alone) fit.beatsPerBar * 2 else fit.beatsPerBar
                pieces += bestStretch(bar, beats, at, barTicks, song, melody)
                at += beats * Song.PPQ
            }
            at = groupEnd
            i += group.size
        }
        val warp = TimeWarp(pieces)
        val ratio = main.bpm / bpm
        val natural = main.beatsPerBar * Song.PPQ.toDouble() / mainMeter.barTicks
        return song.copy(
            lengthTicks = at,
            meters = listOf(MeterMark(0, style.beats, 4)),
            tempos = song.tempos.sortedBy { it.tick }.map { mark ->
                // A anacruse tem fórmula própria, só para caber; o pulso dela é o do compasso seguinte.
                val meter = if (bars.hasPickup() && mark.tick < bars[1].start) bars[1].meter else bars.last { it.start <= mark.tick }.meter
                // Compassos de fórmulas diferentes esticam diferente; o andamento compensa para o pulso não dar tranco.
                val local = fits.getValue(meter.key()).beatsPerBar * Song.PPQ.toDouble() / meter.barTicks
                TempoMark(if (mark.tick == 0) 0 else warp.map(mark.tick), mark.bpm * ratio * local / natural)
            },
            keys = song.keys.map { it.copy(tick = if (it.tick == 0) 0 else warp.map(it.tick)) },
            sections = song.sections.map { it.copy(tick = if (it.tick == 0) 0 else warp.map(it.tick)) },
            chords = song.chords.map { it.copy(tick = if (it.tick == 0) 0 else warp.map(it.tick)) },
            tracks = song.tracks.map { t -> t.copy(notes = t.notes.map(warp::map), automation = t.automation.map(warp::map)) },
            swing = 0f,
        )
    }

    private fun MeterMark.key() = beats to unit

    private fun mainBpm(song: Song): Double {
        val marks = song.tempos.sortedBy { it.tick }
        val span = marks.indices.maxByOrNull { (marks.getOrNull(it + 1)?.tick ?: song.lengthTicks) - marks[it].tick } ?: return 120.0
        return marks[span].bpm
    }

    /** Escolhe a divisão em que a frase dura quase o mesmo que durava e a levada fica no andamento dela. */
    private fun fit(meter: MeterMark, bpm: Double, style: Style): Fit {
        val pulse = Pulse.of(meter)
        val seconds = meter.barTicks * 60.0 / Song.PPQ / bpm * style.stretch
        val options = listOf(1, 2, 4).flatMap { bars -> listOf(1, 2, 4).map { bars to style.beats * it } }
            .filter { (bars, beats) -> beats % bars == 0 && (bars == 1 || bars * pulse.count <= 12) }
        return options.map { (bars, beats) ->
            val ideal = beats * 60.0 / (seconds * bars)
            val real = ideal.coerceIn(style.slowest, style.fastest)
            val even = shareBeats(pulse.count, beats / bars).distinct().size == 1
            // Entre andamentos parecidos, ganha a divisão que menos mexe no desenho das notas.
            val scaled = abs(log2(beats.toDouble() / bars / pulse.count)) * 0.3
            Fit(bars, beats / bars, real) to abs(ln(ideal / real)) * 4 + scaled + (if (even) 0.0 else 0.3) + 0.15 * log2(bars.toDouble())
        }.minBy { it.second }.first
    }

    /**
     * Quando a divisão é desigual (3 em 4), há mais de um lugar para o tempo comprido. O preferido é o primeiro; se isso puser
     * uma nota de passagem num tempo forte do compasso novo, vale a divisão que deixa lá uma nota do acorde.
     */
    private fun bestStretch(
        bar: Bar, beats: Int, at: Int, barTicks: Int, song: Song, melody: Map<Int, List<Note>>,
    ): List<TimeWarp.Piece> {
        val shares = shareBeats(bar.pulse.count, beats)
        return shares.indices.map { shares.drop(it) + shares.take(it) }.distinct().map { stretch(bar, it, at) }.minBy { pieces ->
            pieces.count { piece ->
                val chord = song.chords.lastOrNull { it.tick <= piece.from }?.chord
                val strong = piece.to % barTicks == 0 || (barTicks == 4 * Song.PPQ && piece.to % barTicks == barTicks / 2)
                val notes = melody[piece.from].orEmpty()
                strong && chord != null && notes.isNotEmpty() && notes.none { it.pitch in chord }
            }
        }
    }

    private fun stretch(bar: Bar, shares: List<Double>, at: Int): List<TimeWarp.Piece> {
        val pulse = bar.pulse
        val pieces = mutableListOf<TimeWarp.Piece>()
        var from = bar.start
        var to = at
        shares.forEach { weight ->
            val target = (weight * Song.PPQ).roundToInt()
            // Tempo de três colcheias dentro de um tempo de duas: longa, curta, curta. Em três tempos cabe igual.
            val parts = if (pulse.ternary && weight % 3 != 0.0) listOf(0.5, 0.25, 0.25) else listOf(1.0)
            parts.forEach { share ->
                val length = pulse.ticks / parts.size
                val stretched = (target * share).roundToInt()
                if (from < bar.end) pieces += TimeWarp.Piece(from, from + length, to, to + stretched)
                from += length
                to += stretched
            }
        }
        return pieces
    }
}

/** Adianta as notas dos tempos fracos. A nota começa antes e termina onde terminava; a anterior dá lugar. */
internal fun Song.syncopated(random: Random): Song {
    val bars = bars()
    return copy(tracks = tracks.map { t ->
        if (t.role != Role.MELODY && t.role != Role.COUNTER) t else t.copy(notes = syncopate(t.notes, bars, random))
    })
}

private fun syncopate(notes: List<Note>, bars: List<Bar>, random: Random): List<Note> {
    val byStart = notes.groupBy { it.start }.toSortedMap()
    val starts = byStart.keys.toList()
    val straight = bars.filter { it.index == bars.lastIndex || random.nextFloat() < 0.12f }.map { it.index }.toSet()
    val moved = HashMap<Int, Int>()
    var b = 0
    starts.forEachIndexed { i, start ->
        while (b < bars.lastIndex && bars[b].end <= start) b++
        val pulse = bars[b].pulse
        val inside = start - bars[b].start
        val previous = if (i == 0) return@forEachIndexed else moved[starts[i - 1]] ?: starts[i - 1]
        val weak = inside / pulse.ticks % 2 == 1
        val half = if (pulse.ternary) pulse.ticks / 3 else pulse.ticks / 2
        if (b in straight || !weak || inside % half != 0 || (pulse.ternary && inside % pulse.ticks != 0)) return@forEachIndexed
        val room = start - previous
        val onBeat = inside % pulse.ticks == 0
        val push = listOf(half, half / 2).firstOrNull { it * 2 <= room && (onBeat || it < half) }
        if (push != null) moved[start] = start - push
    }
    val newStarts = starts.map { moved[it] ?: it }
    return starts.flatMapIndexed { i, start ->
        val at = newStarts[i]
        val nextOld = starts.getOrNull(i + 1)
        byStart.getValue(start).map { n ->
            // Só encurta quem ia até a próxima nota; voz que já soava por baixo dela continua soando.
            val end = if (nextOld != null && n.end <= nextOld) minOf(n.end, newStarts[i + 1]) else n.end
            n.copy(start = at, length = (end - at).coerceAtLeast(1))
        }
    }
}
