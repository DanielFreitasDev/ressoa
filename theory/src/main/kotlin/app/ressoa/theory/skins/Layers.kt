package app.ressoa.theory.skins

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.Key
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import app.ressoa.theory.suggest.Bar
import app.ressoa.theory.suggest.Degrees
import app.ressoa.theory.suggest.Harmony
import app.ressoa.theory.suggest.bars
import app.ressoa.theory.suggest.topLine
import kotlin.math.abs

/** A música separada por função, que é o que as roupagens rearranjam. */
internal class Layers(original: Song) {
    val song: Song = original.copy(chords = Harmony.of(original))
    val tempo = TempoMap(song)
    val bars: List<Bar> = song.bars()
    val chords: List<ChordMark> = song.chords

    private val melodyTrack: Track = song.track(Role.MELODY)
        ?: song.tracks.filter { it.role != Role.DRUMS && it.notes.isNotEmpty() }.maxByOrNull { t -> t.notes.map { it.pitch }.average() }
        ?: Track(Role.MELODY, "piano", emptyList())

    /** O tema, uma nota por vez. */
    val melody: List<Note> = topLine(melodyTrack.notes)

    /** Notas que a faixa da melodia toca por baixo do tema: terças da mão direita, acordes do piano. */
    val underMelody: List<Note> = melody.map { it.start to it.pitch }.toSet()
        .let { line -> melodyTrack.notes.filter { (it.start to it.pitch) !in line } }

    val melodyTimbre: String = melodyTrack.timbre
    val counters: List<Track> = song.tracks.filter { it.role == Role.COUNTER && it.notes.isNotEmpty() }
    val harmony: List<Track> = song.tracks.filter {
        it !== melodyTrack && it.role in setOf(Role.HARMONY, Role.PAD, Role.ARPEGGIO) && it.notes.isNotEmpty()
    }
    val drums: List<Track> = song.tracks.filter { it.role == Role.DRUMS && it.notes.isNotEmpty() }
    val effects: List<Track> = song.tracks.filter { it.role == Role.EFFECTS && it.notes.isNotEmpty() }

    /** O baixo, uma nota por vez: o que está escrito ou, na falta, o baixo de cada acorde. */
    val bass: List<Note> = song.tracks.filter { it.role == Role.BASS || it.role == Role.SUB }.flatMap { it.notes }
        .let { if (it.isEmpty()) chordBass() else bottomLine(it) }

    fun chordAt(tick: Int): Chord = (chords.lastOrNull { it.tick <= tick } ?: chords.firstOrNull())?.chord ?: Degrees.chord(song.key, 0)

    fun keyAt(tick: Int): Key = song.keys.lastOrNull { it.tick <= tick }?.key ?: song.key

    fun ticksOf(seconds: Double, at: Int): Int = (seconds * tempo.bpm(at) / 60 * Song.PPQ).toInt()

    /** Trechos de harmonia parada, cortados também nas barras: cada compasso ataca o acorde de novo. */
    fun chordSpans(): List<Span> {
        val marks = chords.map { it.tick } + bars.map { it.start } + 0 + song.lengthTicks
        val cuts = marks.filter { it in 0..song.lengthTicks }.distinct().sorted()
        return cuts.zipWithNext { a, b -> Span(a, b, chordAt(a)) }
    }

    class Span(val start: Int, val end: Int, val chord: Chord)

    private fun chordBass(): List<Note> = chordSpans().map { Note(it.start, it.end - it.start, 36 + it.chord.bass.mod(12), 84) }
}

/** A nota mais grave de cada ataque, cortada quando a próxima começa. */
internal fun bottomLine(notes: List<Note>): List<Note> {
    val lowest = notes.groupBy { it.start }.toSortedMap().values.map { group -> group.minBy { it.pitch } }
    return lowest.mapIndexed { i, n ->
        val next = lowest.getOrNull(i + 1)?.start ?: Int.MAX_VALUE
        n.copy(length = minOf(n.length, next - n.start))
    }
}

/**
 * Muda a melodia de oitava para caber em [range]. O melhor é mover a linha inteira junta, o que não altera desenho nenhum. Só
 * quando ela é larga demais procura, dentro de [limit], onde trocar de oitava no caminho: o menor número de vezes possível e,
 * de preferência, depois de uma pausa ou de uma nota longa, que é onde a troca menos se nota.
 */
internal fun fitLine(notes: List<Note>, range: IntRange, limit: IntRange = range): List<Note> {
    if (notes.isEmpty()) return notes
    val lowest = notes.minOf { it.pitch }
    val highest = notes.maxOf { it.pitch }
    for (allowed in listOf(range, limit)) {
        val together = OCTAVES.filter { lowest + 12 * it in allowed && highest + 12 * it in allowed }.minByOrNull(::abs)
        if (together != null) return notes.map { it.up(together) }
    }
    val from = Array(notes.size) { IntArray(OCTAVES.size) }
    var best = DoubleArray(OCTAVES.size)
    notes.forEachIndexed { i, n ->
        val before = notes.getOrNull(i - 1)
        val rested = before != null && (n.start - before.end >= Song.PPQ || before.length >= Song.PPQ * 2)
        val top = best.indices.minBy { best[it] }
        best = DoubleArray(OCTAVES.size) { o ->
            val change = best[top] + if (rested) 3.0 else 10.0
            val stay = i == 0 || best[o] <= change
            from[i][o] = if (stay) o else top
            val outside = if (n.pitch + 12 * OCTAVES[o] in limit) 0.0 else 1e6
            (if (stay) best[o] else change) + outside + 0.01 * abs(OCTAVES[o])
        }
    }
    val path = IntArray(notes.size)
    path[notes.lastIndex] = best.indices.minBy { best[it] }
    for (i in notes.lastIndex downTo 1) path[i - 1] = from[i][path[i]]
    return notes.mapIndexed { i, n -> n.up(OCTAVES[path[i]]).fold(limit) }
}

private val OCTAVES = (-6..6).toList()

private fun Note.up(octaves: Int) = if (octaves == 0) this else copy(pitch = pitch + 12 * octaves)

internal fun Note.fold(range: IntRange): Note {
    var p = pitch
    while (p < range.first) p += 12
    while (p > range.last) p -= 12
    return if (p == pitch) this else copy(pitch = p)
}

internal fun rangeOf(timbre: String): IntRange = Timbres[timbre]?.let { it.low..it.high } ?: 0..127

/** Acordes e faixas com várias vozes: move tudo junto quando dá, e traz de volta só o que sobrar. */
internal fun fitTrack(notes: List<Note>, timbre: String): List<Note> {
    val range = rangeOf(timbre)
    val octave = (-6..6).minBy { o -> notes.count { it.pitch + 12 * o !in range } * 100 + abs(o) }
    // Duas vozes podem cair na mesma nota depois de dobradas; uma basta.
    return notes.map { it.up(octave).fold(range) }.distinctBy { it.start to it.pitch }
}

internal fun lane(target: AutomationTarget, points: List<Pair<Int, Float>>) =
    AutomationLane(target, points.sortedBy { it.first }.distinctBy { it.first }.map { (t, v) -> AutomationPoint(t, v) })

/** Muda o ganho da faixa, e junto a curva de volume, que vale no lugar dele. */
internal fun Track.withGain(gainDb: Float): Track {
    val change = gainDb - sound.gainDb
    return copy(
        sound = sound.copy(gainDb = gainDb),
        automation = automation.map { lane ->
            if (lane.target != AutomationTarget.GAIN_DB) return@map lane
            lane.copy(points = lane.points.map { it.copy(value = it.value + change) })
        },
    )
}

/** Vai e vem entre dois valores a cada [barsEach] compassos: um filtro ou volume que respira. */
internal fun Layers.breathe(target: AutomationTarget, low: Float, high: Float, barsEach: Int = 4): AutomationLane {
    val turns = bars.filter { it.index % barsEach == 0 }.map { it.start } + song.lengthTicks
    return lane(target, turns.mapIndexed { i, tick -> tick to if (i % 2 == 0) low else high })
}
