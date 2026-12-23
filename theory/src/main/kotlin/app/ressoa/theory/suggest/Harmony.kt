package app.ressoa.theory.suggest

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Key
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song

/** Descobre a cifra a partir das notas. As roupagens e as variações precisam dela, e partitura importada quase nunca traz. */
object Harmony {
    private val qualities = listOf(
        ChordQuality.MAJOR, ChordQuality.MINOR, ChordQuality.DOMINANT7, ChordQuality.MINOR7, ChordQuality.MAJOR7,
        ChordQuality.DIMINISHED, ChordQuality.HALF_DIMINISHED, ChordQuality.DIMINISHED7,
    )
    internal val candidates = (0..11).flatMap { root -> qualities.map { Chord(root, it) } }

    // Falta de cada nota do acorde: sem a fundamental ou a terça ele quase não se define; a quinta pode faltar.
    private val missing = floatArrayOf(0.3f, 0.2f, 0.05f, 0.3f)

    /** A cifra que a música já traz ou, na falta, a deduzida. */
    fun of(song: Song): List<ChordMark> = song.chords.ifEmpty { infer(song) }

    /** Um acorde por trecho, medido tempo a tempo. Trocar de acorde custa menos no começo do compasso, como na música escrita. */
    fun infer(song: Song): List<ChordMark> {
        val notes = song.tracks.filter { it.role != Role.DRUMS && it.role != Role.EFFECTS }.flatMap { it.notes }.sortedBy { it.start }
        if (notes.isEmpty()) return emptyList()
        val beats = song.bars().flatMap { bar ->
            val p = bar.pulse
            (0 until (bar.length + p.ticks - 1) / p.ticks).map { i ->
                val start = bar.start + i * p.ticks
                Beat(start, minOf(start + p.ticks, bar.end), changeCost(p.strength(i)))
            }
        }
        fill(beats, notes)
        val path = bestPath(beats) { tick -> song.keys.lastOrNull { it.tick <= tick }?.key ?: song.key }
        val changes = beats.indices.filter { it == 0 || path[it] != path[it - 1] }
        return changes.mapIndexed { i, at ->
            ChordMark(beats[at].start, withBass(path[at], beats.subList(at, changes.getOrNull(i + 1) ?: beats.size)))
        }
    }

    /** O acorde de [among] que um punhado de notas sugere, com mais peso para as mais novas. */
    fun implied(notes: List<Note>, key: Key, among: List<Chord> = candidates): Chord? {
        if (notes.isEmpty()) return null
        val end = notes.maxOf { it.end }
        val recent = notes.filter { it.end > end - Song.PPQ * 4 }
        val beat = Beat(end - Song.PPQ * 4, end, 0f)
        recent.forEach { beat.add(it, it.length * (1f - 0.6f * (end - it.end) / (Song.PPQ * 4))) }
        // Poucas notas cabem em muitos acordes: aqui o tom pesa mais do que numa música inteira.
        return among.maxBy { score(it, beat, key) + if (it.isDiatonic(key)) 0.3f else 0f }
    }

    private fun changeCost(strength: Int) = when (strength) {
        2 -> 0.3f
        1 -> 0.5f
        else -> 0.95f
    }

    private class Beat(val start: Int, val end: Int, val changeCost: Float) {
        val weight = FloatArray(12)
        private val attacks = mutableListOf<Pair<Int, Int>>()

        /**
         * A primeira nota realmente grave. Só olhar o começo confundiria a anacruse da melodia com o baixo, e só olhar a mais
         * grave trocaria a fundamental pela quinta de um baixo alternado.
         */
        val bass: Int by lazy {
            val lowest = attacks.minOfOrNull { it.second } ?: Int.MAX_VALUE
            attacks.filter { it.second <= lowest + 7 }.minWithOrNull(compareBy({ it.first }, { it.second }))?.second ?: Int.MAX_VALUE
        }

        fun add(note: Note, sounding: Float) {
            // Nota que ataca no tempo define o acorde; a que passa no meio costuma ser enfeite.
            weight[note.pitch.mod(12)] += sounding * if (note.start <= start) 1.5f else 1f
            attacks += maxOf(note.start, start) to note.pitch
        }
    }

    private fun fill(beats: List<Beat>, notes: List<Note>) {
        var first = 0
        notes.forEach { n ->
            while (first < beats.size - 1 && beats[first].end <= n.start) first++
            var i = first
            while (i < beats.size && beats[i].start < n.end) {
                val sounding = minOf(n.end, beats[i].end) - maxOf(n.start, beats[i].start)
                if (sounding > 0) beats[i].add(n, sounding.toFloat())
                i++
            }
        }
    }

    private fun score(chord: Chord, beat: Beat, key: Key): Float {
        val total = beat.weight.sum()
        if (total <= 0f) return 0f
        val tones = chord.pitchClasses
        val inside = tones.sumOf { beat.weight[it].toDouble() }.toFloat() / total
        var s = 2 * inside - 1
        tones.forEachIndexed { i, pc -> if (beat.weight[pc] < total * 0.03f) s -= missing[i] }
        val bass = beat.bass.mod(12)
        s += when (bass) {
            chord.root -> 0.2f
            in tones -> 0.05f
            else -> -0.1f
        }
        if (chord.isDiatonic(key)) s += 0.15f
        return s
    }

    private fun bestPath(beats: List<Beat>, keyAt: (Int) -> Key): List<Chord> {
        val from = Array(beats.size) { IntArray(candidates.size) }
        var best = FloatArray(candidates.size)
        beats.forEachIndexed { b, beat ->
            val top = best.indices.maxBy { best[it] }
            val key = keyAt(beat.start)
            best = FloatArray(candidates.size) { c ->
                val change = best[top] - beat.changeCost
                val stay = b == 0 || best[c] >= change
                from[b][c] = if (stay) c else top
                (if (stay) best[c] else change) + score(candidates[c], beat, key)
            }
        }
        val path = IntArray(beats.size)
        path[beats.lastIndex] = best.indices.maxBy { best[it] }
        for (b in beats.lastIndex downTo 1) path[b - 1] = from[b][path[b]]
        return path.map { candidates[it] }
    }

    private fun withBass(chord: Chord, beats: List<Beat>): Chord {
        val lowest = beats.minOf { it.bass }
        if (lowest == Int.MAX_VALUE) return chord
        val bass = beats.first { it.bass <= lowest + 7 }.bass.mod(12)
        return if (bass in chord.pitchClasses) chord.copy(bass = bass) else chord
    }
}

/** Notas que o tom usa de verdade: no menor, também a sensível, que faz o quinto grau pedir a volta para casa. */
internal val Key.pitchClasses: Set<Int> get() = if (minor) scale.pitchClasses.toSet() + (tonic + 11).mod(12) else scale.pitchClasses.toSet()

internal fun Chord.isDiatonic(key: Key): Boolean = pitchClasses.all { it in key.pitchClasses } &&
    // Com a sensível na conta, o menor aceitaria acordes que misturam os dois sétimos graus.
    !(key.minor && (key.tonic + 11).mod(12) in pitchClasses && root !in setOf((key.tonic + 7).mod(12), (key.tonic + 11).mod(12)))

/** O acorde de cada grau do tom, com ou sem sétima. No menor, o quinto grau é maior: é ele que resolve. */
internal object Degrees {
    private val major = listOf(ChordQuality.MAJOR, ChordQuality.MINOR, ChordQuality.MINOR, ChordQuality.MAJOR, ChordQuality.MAJOR,
        ChordQuality.MINOR, ChordQuality.DIMINISHED)
    private val major7 = listOf(ChordQuality.MAJOR7, ChordQuality.MINOR7, ChordQuality.MINOR7, ChordQuality.MAJOR7, ChordQuality.DOMINANT7,
        ChordQuality.MINOR7, ChordQuality.HALF_DIMINISHED)
    private val minor = listOf(ChordQuality.MINOR, ChordQuality.DIMINISHED, ChordQuality.MAJOR, ChordQuality.MINOR, ChordQuality.MAJOR,
        ChordQuality.MAJOR, ChordQuality.MAJOR)
    private val minor7 = listOf(ChordQuality.MINOR7, ChordQuality.HALF_DIMINISHED, ChordQuality.MAJOR7, ChordQuality.MINOR7,
        ChordQuality.DOMINANT7, ChordQuality.MAJOR7, ChordQuality.DOMINANT7)

    /** [degree] conta de zero: 0 é a tônica, 4 é a dominante. */
    fun chord(key: Key, degree: Int, seventh: Boolean = false): Chord {
        val table = if (key.minor) (if (seventh) minor7 else minor) else (if (seventh) major7 else major)
        return Chord((key.tonic + key.scale.kind.steps[degree]).mod(12), table[degree])
    }

    fun degree(key: Key, chord: Chord): Int? =
        key.scale.kind.steps.indexOf((chord.root - key.tonic).mod(12)).takeIf { it >= 0 && chord.isDiatonic(key) }
}
