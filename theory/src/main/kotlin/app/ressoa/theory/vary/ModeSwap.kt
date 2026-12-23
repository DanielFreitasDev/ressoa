package app.ressoa.theory.vary

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Key
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.suggest.isDiatonic
import kotlin.math.abs

/** Troca maior por menor, e de volta, com a mesma tônica. Os graus 3, 6 e 7 andam meio tom, e os acordes vão junto. */
internal object ModeSwap {
    private val toMinor = mapOf(4 to 3, 9 to 8, 11 to 10)
    private val toMajor = mapOf(3 to 4, 8 to 9, 10 to 11)

    private class Change(val tick: Int, val from: Chord, val to: Chord)

    fun apply(song: Song, mode: ModeChange): Song {
        val minor = when (mode) {
            ModeChange.KEEP -> return song
            ModeChange.MAJOR -> false
            ModeChange.MINOR -> true
            ModeChange.OPPOSITE -> !song.key.minor
        }
        // Trecho que já está no modo pedido (o meio em maior de uma peça em menor) fica como está.
        fun keyAt(tick: Int) = song.keys.lastOrNull { it.tick <= tick }?.key ?: song.key
        val changes = song.chords.mapIndexed { i, mark ->
            val key = keyAt(mark.tick)
            val to = if (key.minor == minor) mark.chord else chord(mark.chord, song.chords.getOrNull(i + 1)?.chord, key)
            Change(mark.tick, mark.chord, to)
        }
        val tracks = song.tracks.map { track ->
            if (track.role == Role.DRUMS) return@map track
            track.copy(notes = track.notes.mapIndexed { i, n ->
                val key = keyAt(n.start)
                if (key.minor == minor) return@mapIndexed n
                val change = changes.lastOrNull { it.tick <= n.start }
                n.copy(pitch = pitch(n, following(track.notes, i), change, key).coerceIn(0, 127))
            })
        }
        return song.copy(
            tracks = tracks,
            chords = changes.map { ChordMark(it.tick, it.to) },
            keys = song.keys.map { it.copy(key = Key(it.key.tonic, minor)) },
        )
    }

    private fun following(notes: List<Note>, i: Int): Note? {
        for (j in i + 1 until notes.size) if (notes[j].start > notes[i].start) return notes[j]
        return null
    }

    private fun shift(step: Int, key: Key): Int = (if (key.minor) toMajor else toMinor)[step] ?: step

    private fun pitch(note: Note, next: Note?, change: Change?, key: Key): Int {
        val pc = note.pitch.mod(12)
        if (change != null) {
            val index = change.from.pitchClasses.indexOf(pc)
            val target = change.to.pitchClasses
            if (index >= 0 && target.size == change.from.pitchClasses.size) return nearest(note.pitch, target[index])
        }
        val step = (pc - key.tonic).mod(12)
        val dominant = change != null && (key.tonic + 11).mod(12) in change.to.pitchClasses
        if (!key.minor && dominant) {
            // Sobre a dominante a sensível continua, e o sexto grau que sobe até ela também, para não abrir um salto exótico.
            if (step == 11) return note.pitch
            if (step == 9 && next != null && next.pitch - note.pitch == 2) return note.pitch
        }
        return note.pitch + shift(step, key) - step
    }

    private fun nearest(pitch: Int, pitchClass: Int): Int = (pitch - 5..pitch + 6).first { it.mod(12) == pitchClass }

    private fun chord(chord: Chord, next: Chord?, key: Key): Chord {
        val step = (chord.root - key.tonic).mod(12)
        val dominantType = 4 in chord.quality.intervals && chord.quality.tension >= ChordQuality.DOMINANT7.tension
        if (!chord.isDiatonic(key) && dominantType && next != null && next.root == (chord.root + 5).mod(12)) {
            // Dominante emprestada prepara o acorde seguinte; se ele andou, ela anda junto e continua inteira.
            val moved = shift((next.root - key.tonic).mod(12), key) - (next.root - key.tonic).mod(12)
            return chord.transpose(moved)
        }
        // O sétimo grau maior do menor não existe no modo maior. Quem faz esse papel lá é a dominante, com a sensível no baixo.
        if (key.minor && step == 10 && 4 in chord.quality.intervals) {
            return Chord((key.tonic + 7).mod(12), ChordQuality.DOMINANT7, (key.tonic + 11).mod(12))
        }
        val keepsLeading = step == 7 || step == 11
        fun moved(pitchClass: Int): Int {
            val s = (pitchClass - key.tonic).mod(12)
            return if (!key.minor && keepsLeading && s == 11) s else shift(s, key)
        }
        val root = moved(chord.root)
        val intervals = chord.pitchClasses.map { (moved(it) - root).mod(12) }
        val quality = ChordQuality.entries.filter { it.intervals.size == intervals.size }
            .minBy { q -> q.intervals.zip(intervals).sumOf { (a, b) -> abs(a.mod(12) - b) } }
        val bass = chord.pitchClasses.indexOf(chord.bass.mod(12))
        val newRoot = (key.tonic + root).mod(12)
        return Chord(newRoot, quality, if (bass > 0) (newRoot + quality.intervals[bass]).mod(12) else newRoot)
    }
}
