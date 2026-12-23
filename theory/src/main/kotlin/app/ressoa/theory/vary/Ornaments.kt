package app.ressoa.theory.vary

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.suggest.Degrees
import app.ressoa.theory.suggest.Pulse
import app.ressoa.theory.suggest.Voicing
import app.ressoa.theory.suggest.scaleOver
import app.ressoa.theory.suggest.topLine
import kotlin.math.abs
import kotlin.random.Random

/** Enfeites que só acrescentam: toda nota da melodia continua começando onde começava, na mesma altura. */
internal object Ornaments {
    private const val SHORTEST_SECONDS = 0.055
    private const val CALM_SECONDS = 0.1

    fun apply(song: Song, ornaments: Set<Ornament>, random: Random): Song {
        if (ornaments.isEmpty()) return song
        val melodic = ornaments - Ornament.ARPEGGIO
        val decorated = if (melodic.isEmpty()) song else {
            val decorator = Decorator(song, melodic, random)
            song.copy(tracks = song.tracks.map { if (it.role == Role.MELODY) it.copy(notes = decorator.decorate(it.notes)) else it })
        }
        return if (Ornament.ARPEGGIO in ornaments) arpeggiate(decorated) else decorated
    }

    private class Decorator(private val song: Song, private val ornaments: Set<Ornament>, private val random: Random) {
        private val tempo = TempoMap(song)

        fun decorate(notes: List<Note>): List<Note> {
            val line = topLine(notes)
            val originals = notes.toSet()
            val replaced = HashMap<Note, List<Note>>()
            var last = 0
            line.forEachIndexed { i, n ->
                // A primeira nota apresenta o tema limpo, e dois enfeites seguidos o esconderiam.
                if (i == 0 || i - last < 2 || n !in originals || random.nextFloat() > 0.7f) return@forEachIndexed
                val options = ornaments.sorted().mapNotNull { shape(it, n, line.getOrNull(i + 1)) }
                if (options.isEmpty()) return@forEachIndexed
                replaced[n] = options[random.nextInt(options.size)]
                last = i
            }
            return notes.flatMap { replaced[it] ?: listOf(it) }.sortedWith(compareBy({ it.start }, { it.pitch }))
        }

        private fun seconds(ticks: Int, at: Int) = ticks * 60.0 / Song.PPQ / tempo.bpm(at)

        private fun shape(kind: Ornament, n: Note, next: Note?): List<Note>? {
            val key = song.keys.lastOrNull { it.tick <= n.start }?.key ?: song.key
            val chord = song.chords.lastOrNull { it.tick <= n.start }?.chord ?: Degrees.chord(key, 0)
            val scale = key.scaleOver(chord)
            val degree = scale.degree(n.pitch) ?: return null
            fun cut(vararg parts: Pair<Int, Int>): List<Note> {
                var at = n.start
                return parts.mapIndexed { i, (pitch, length) ->
                    Note(at, length, pitch, if (i == 0) n.velocity else (n.velocity * 0.88f).toInt().coerceAtLeast(1)).also { at += length }
                }
            }
            return when (kind) {
                Ornament.MORDENT -> {
                    val at = tempo.bar(n.start)
                    val quick = listOf(30, 60, 120).firstOrNull { seconds(it, n.start) >= SHORTEST_SECONDS } ?: return null
                    if (at.tickInBar % Pulse.of(at.meter).ticks != 0 || n.length < quick * 5) return null
                    cut(n.pitch to quick, scale.pitch(degree + 1) to quick, n.pitch to n.length - 2 * quick)
                }
                Ornament.PASSING -> {
                    val goal = next?.takeIf { it.start - n.end in 0..60 }?.let { scale.degree(it.pitch) } ?: return null
                    val way = (goal - degree).compareTo(0)
                    val half = n.length / 2
                    when {
                        abs(goal - degree) == 2 && half % 60 == 0 && seconds(half, n.start) >= CALM_SECONDS ->
                            cut(n.pitch to half, scale.pitch(degree + way) to n.length - half)
                        abs(goal - degree) == 3 && half % 120 == 0 && seconds(half / 2, n.start) >= CALM_SECONDS ->
                            cut(
                                n.pitch to half, scale.pitch(degree + way) to half / 2,
                                scale.pitch(degree + 2 * way) to n.length - half - half / 2,
                            )
                        else -> null
                    }
                }
                Ornament.NEIGHBOR -> {
                    val quarter = n.length / 4
                    if (n.length < Song.PPQ || quarter % 60 != 0 || seconds(quarter, n.start) < CALM_SECONDS) return null
                    // Nota muito longa enfeita só o final, para o repouso continuar sendo repouso.
                    val turn = minOf(quarter, Song.PPQ / 2)
                    val side = if (random.nextBoolean()) 1 else -1
                    cut(n.pitch to n.length - 2 * turn, scale.pitch(degree + side) to turn, n.pitch to turn)
                }
                Ornament.ARPEGGIO -> null
            }
        }
    }

    private fun arpeggiate(song: Song): Song {
        val blocks = song.tracks.map { t ->
            if (t.role != Role.HARMONY && t.role != Role.PAD) return@map null
            val groups = t.notes.groupBy { it.start }.values
            groups.filter { g -> g.size >= 3 && g.minOf { it.length } >= Song.PPQ }.takeIf { it.isNotEmpty() }
        }
        if (blocks.all { it == null }) return song.copy(tracks = song.tracks + harp(song))
        return song.copy(tracks = song.tracks.mapIndexed { i, t ->
            val groups = blocks[i] ?: return@mapIndexed t
            val broken = groups.flatten().toSet()
            t.copy(notes = (t.notes.filter { it !in broken } + groups.flatMap(::roll)).sortedWith(compareBy({ it.start }, { it.pitch })))
        })
    }

    /** Sobe e desce pelas notas do acorde em colcheias; cada uma soa até a segunda depois dela. */
    private fun roll(chord: List<Note>): List<Note> {
        val voices = chord.sortedBy { it.pitch }
        val end = voices.minOf { it.end }
        val order = voices.indices.toList() + (voices.size - 2 downTo 1)
        val step = Song.PPQ / 2
        return (voices.first().start until end step step).mapIndexed { i, tick ->
            val v = voices[order[i % order.size]]
            v.copy(start = tick, length = minOf(step * 2, end - tick))
        }
    }

    /** Sem acorde em bloco para desmanchar, uma harpa faz o dedilhado sobre a cifra. */
    private fun harp(song: Song): Track {
        var previous = emptyList<Int>()
        val notes = song.chords.flatMapIndexed { i, mark ->
            val end = song.chords.getOrNull(i + 1)?.tick ?: song.lengthTicks
            previous = Voicing.upper(mark.chord, previous, 55..76)
            if (end - mark.tick < Song.PPQ / 2) emptyList() else roll(previous.map { Note(mark.tick, end - mark.tick, it, 50) })
        }
        return Track(Role.ARPEGGIO, "harp", notes, "Dedilhado", TrackSound(gainDb = -4f, reverb = 0.3f))
    }
}
