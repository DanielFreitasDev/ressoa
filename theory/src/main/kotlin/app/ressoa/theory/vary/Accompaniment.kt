package app.ressoa.theory.vary

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.suggest.Degrees
import app.ressoa.theory.suggest.Voicing

/** Escreve baixo, acordes e bateria de uma levada sobre a cifra. A melodia e os contracantos ficam como chegaram. */
internal class Accompaniment(private val song: Song, private val rhythm: RhythmChange) {
    private val q = Song.PPQ
    private val barTicks = song.meters.first().barTicks
    // Na anacruse o acompanhamento espera: ele entra junto com o primeiro tempo forte.
    private val entrance = song.tracks.flatMap { it.notes }.minOfOrNull { it.start } ?: 0
    private val bars = (0 until song.lengthTicks step barTicks).filter { entrance < it + barTicks / 2 }
    private val melodyFloor = song.track(Role.MELODY)?.notes?.takeIf { it.isNotEmpty() }?.map { it.pitch }?.average() ?: 72.0
    // Melodia grave empurra os acordes para baixo, para não ficarem na mesma região.
    private val range = if (melodyFloor < 67) 50..69 else 55..74
    private val voicings: Map<Int, List<Int>> = buildMap {
        var previous = emptyList<Int>()
        song.chords.forEach { mark ->
            previous = Voicing.upper(mark.chord, previous, range)
            put(mark.tick, previous)
        }
    }

    fun rewrite(): Song {
        val kept = song.tracks.filter { it.role == Role.MELODY || it.role == Role.COUNTER || it.role == Role.EFFECTS }
        val chordTracks = song.tracks.filter { it.role == Role.HARMONY || it.role == Role.ARPEGGIO }
        val comp = chordTracks.firstOrNull()
            ?: Track(Role.HARMONY, if (rhythm == RhythmChange.SAMBA) "guitar" else "piano", emptyList(), "Acordes")
        val bed = song.track(Role.PAD) ?: chordTracks.getOrNull(1)
        val bass = song.track(Role.BASS) ?: song.track(Role.SUB) ?: Track(Role.BASS, "double-bass", emptyList(), "Baixo")
        val drums = song.track(Role.DRUMS)
        val brazil = rhythm == RhythmChange.SAMBA
        return song.copy(
            tracks = buildList {
                addAll(kept)
                add(comp.copy(role = Role.HARMONY, notes = comp(), automation = emptyList()))
                if (bed != null) add(bed.copy(role = Role.PAD, notes = bed(), automation = emptyList()))
                add(bass.copy(role = Role.BASS, notes = bass(), automation = emptyList()))
                if (brazil) add(Track(Role.DRUMS, "kit-brazil", samba(), "Percussão", TrackSound(gainDb = -5f)))
                if (!brazil && drums != null) add(drums.copy(notes = kit(), automation = emptyList()))
            },
        )
    }

    private fun chordAt(tick: Int): Chord = song.chords.lastOrNull { it.tick <= tick }?.chord ?: Degrees.chord(song.key, 0)

    private fun voicesAt(tick: Int): List<Int> = song.chords.lastOrNull { it.tick <= tick }?.let { voicings[it.tick] }
        ?: Voicing.upper(chordAt(tick), emptyList(), range)

    private fun strum(tick: Int, length: Int, velocity: Int) = voicesAt(tick).map { Note(tick, length, it, velocity) }

    private fun root(chord: Chord): Int = 36 + (chord.bass - 36).mod(12)

    private fun fifth(chord: Chord): Int {
        val dimFifth = chord.quality in setOf(ChordQuality.DIMINISHED, ChordQuality.HALF_DIMINISHED, ChordQuality.DIMINISHED7)
        val p = 36 + (chord.root - 36).mod(12) + if (dimFifth) 6 else 7
        return if (p > 47) p - 12 else p
    }

    private fun comp(): List<Note> = bars.flatMapIndexed { i, bar ->
        if (i == bars.lastIndex) return@flatMapIndexed strum(bar, barTicks, 66)
        when (rhythm) {
            RhythmChange.WALTZ -> listOf(1, 2).flatMap { strum(bar + it * q, q * 2 / 3, if (it == 1) 60 else 54) }
            RhythmChange.SAMBA -> (if (i % 2 == 0) listOf(0, 2, 5, 7) else listOf(1, 4, 6)).flatMap { s ->
                // A última batida antes da barra já é do acorde que vem: a antecipação é o balanço do samba.
                val tick = bar + s * q / 4
                val harmony = if (s == 7) minOf(bar + barTicks, song.lengthTicks - 1) else tick
                voicesAt(harmony).map { Note(tick, q * 3 / 8, it, if (s == 5 || s == 4) 70 else 60) }
            }
            RhythmChange.BALLAD -> (0 until 8).map { s ->
                val tick = bar + s * q / 2
                val v = voicesAt(tick)
                // Sobe e desce pelas vozes; cada nota soa por cima da seguinte, como no piano com pedal.
                val order = v.indices.toList() + (v.size - 2 downTo 1)
                Note(tick, q, v[order[s % order.size]], if (s % 4 == 0) 62 else 52)
            }
            else -> listOf(1, 3).flatMap { strum(bar + it * q, q / 2, 62) }
        }
    }

    /** Acordes parados por baixo, um por cifra, que se renovam a cada compasso. */
    private fun bed(): List<Note> = bars.flatMap { bar ->
        val cuts = (listOf(bar) + song.chords.map { it.tick }.filter { it in bar + 1 until bar + barTicks } + (bar + barTicks)).distinct()
        cuts.zipWithNext { a, b -> strum(a, b - a, 48) }.flatten()
    }

    private fun bass(): List<Note> = bars.flatMapIndexed { i, bar ->
        val chord = chordAt(bar)
        if (i == bars.lastIndex) return@flatMapIndexed listOf(Note(bar, barTicks, root(chord), 88))
        when (rhythm) {
            RhythmChange.WALTZ -> {
                // Acorde que dura mais de um compasso alterna fundamental e quinta, começando pela fundamental.
                val same = bars.subList(0, i).asReversed().takeWhile { chordAt(it) == chord }.size
                listOf(Note(bar, q, if (same % 2 == 1) fifth(chord) else root(chord), 88))
            }
            RhythmChange.SAMBA -> {
                val second = chordAt(bar + q)
                val low = if (second == chord) fifth(chord) else root(second)
                val next = chordAt(minOf(bar + barTicks, song.lengthTicks - 1))
                listOf(
                    Note(bar, q * 3 / 4, root(chord), 82), Note(bar + q * 3 / 4, q / 4, low, 70),
                    Note(bar + q, q * 3 / 4, low, 98), Note(bar + q * 7 / 4, q / 4, root(next), 72),
                )
            }
            RhythmChange.BALLAD -> {
                val half = chordAt(bar + 2 * q)
                if (half == chord) listOf(Note(bar, 3 * q, root(chord), 80), Note(bar + 3 * q, q, fifth(chord), 68))
                else listOf(Note(bar, 2 * q, root(chord), 80), Note(bar + 2 * q, 2 * q, root(half), 76))
            }
            else -> {
                val half = chordAt(bar + 2 * q)
                listOf(Note(bar, q, root(chord), 90), Note(bar + 2 * q, q, if (half == chord) fifth(chord) else root(half), 84))
            }
        }
    }

    private fun hit(tick: Int, drum: Drum, velocity: Int) = Note(tick, q / 8, drum.midi, velocity)

    private fun kit(): List<Note> = bars.flatMapIndexed { i, bar ->
        if (i == bars.lastIndex) return@flatMapIndexed listOf(hit(bar, Drum.KICK, 92), hit(bar, Drum.CRASH, 72))
        fun at(beat: Double, drum: Drum, velocity: Int) = hit(bar + (beat * q).toInt(), drum, velocity)
        fun hats(loud: Int, soft: Int) = (0 until 8).map { at(it / 2.0, Drum.HAT_CLOSED, if (it % 2 == 0) loud else soft) }
        when (rhythm) {
            RhythmChange.WALTZ -> listOf(at(0.0, Drum.KICK, 88), at(1.0, Drum.HAT_CLOSED, 58), at(2.0, Drum.HAT_CLOSED, 50)) +
                if (i % 2 == 1) listOf(at(2.0, Drum.SNARE, 56)) else emptyList()
            RhythmChange.BALLAD -> hats(48, 36) +
                listOf(at(0.0, Drum.KICK, 82), at(1.0, Drum.RIM, 58), at(2.5, Drum.KICK, 66), at(3.0, Drum.RIM, 62))
            else -> hats(62, 48) + listOf(at(0.0, Drum.KICK, 94), at(1.0, Drum.SNARE, 86), at(2.0, Drum.KICK, 90), at(3.0, Drum.SNARE, 88))
        }
    }

    /** Surdo marcando o segundo tempo, tamborim no teleco-teco de dois compassos e ganzá em semicolcheias. */
    private fun samba(): List<Note> = bars.flatMapIndexed { i, bar ->
        if (i == bars.lastIndex) return@flatMapIndexed listOf(hit(bar, Drum.SURDO, 104), hit(bar, Drum.TAMBORIM, 92))
        val sixteenth = q / 4
        val tamborim = if (i % 2 == 0) listOf(0, 2, 4, 5, 7) else listOf(1, 3, 4, 6)
        listOf(hit(bar, Drum.SURDO_MUTE, 72), hit(bar + q, Drum.SURDO, 106)) +
            tamborim.map { hit(bar + it * sixteenth, Drum.TAMBORIM, if (it == 5 || it == 4) 88 else 74) } +
            (0 until 8).map { hit(bar + it * sixteenth, Drum.SHAKER, listOf(66, 42, 46, 60)[it % 4]) }
    }
}
