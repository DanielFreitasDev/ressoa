package app.ressoa.engine

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SongScoreTest {
    private val beat = Song.PPQ

    private fun score(vararg tracks: Track, swing: Float = 0f) = SongCompiler.compile(
        Song(
            "partitura", "Partitura", lengthTicks = beat * 16, swing = swing, swingGrid = beat / 2,
            tracks = tracks.toList(),
            sections = listOf(SectionMark(beat * 8, SectionKind.DROP), SectionMark(beat * 4, SectionKind.BUILD)),
            chords = listOf(ChordMark(beat * 2, Chord(0, ChordQuality.MAJOR)), ChordMark(beat * 6, Chord(9, ChordQuality.MINOR))),
        ),
    ).score

    @Test
    fun `as notas das faixas saem juntas na ordem do tempo`() {
        val score = score(
            Track(Role.BASS, "sub", List(4) { Note(it * beat, beat * 3, 40 + it, 100) }),
            Track(Role.MELODY, "piano", List(8) { Note(it * beat / 2, 100, 70 + it, 127) }),
        )
        assertEquals(12, score.size)
        assertTrue((1 until score.size).all { score.start[it] >= score.start[it - 1] })
        assertEquals(beat * 3, score.longest)
        assertContentEquals(IntArray(8) { 70 + it }, IntArray(score.melody.size) { score.pitch[score.melody[it]] })
        assertTrue(score.melody.all { score.role(it) == Role.MELODY && score.velocity[it] == 1f })
        val from = score.firstFrom(beat * 2.0)
        assertTrue(score.start[from] == beat * 2 && score.start[from - 1] < beat * 2)
        assertEquals(score.size, score.firstFrom(beat * 100.0))
    }

    @Test
    fun `o suingue vale para quem desenha tambem`() {
        val straight = score(Track(Role.MELODY, "piano", List(4) { Note(it * beat / 2, 100, 60, 90) }))
        val swung = score(Track(Role.MELODY, "piano", List(4) { Note(it * beat / 2, 100, 60, 90) }), swing = 1f)
        assertEquals(straight.start[2], swung.start[2])
        assertTrue(swung.start[1] > straight.start[1])
    }

    @Test
    fun `secoes e acordes respondem por qualquer instante`() {
        val score = score(Track(Role.HARMONY, "piano", listOf(Note(0, beat, 60, 90))))
        assertEquals(-1, score.sectionAt(beat * 3.9))
        assertEquals(SectionKind.BUILD, score.sectionKind(score.sectionAt(beat * 4.0)))
        assertEquals(beat * 8, score.sectionEnd(0))
        assertEquals(score.lengthTicks, score.sectionEnd(1))
        assertNull(score.chordAt(beat * 1.9))
        assertEquals(ChordQuality.MAJOR, score.chordAt(beat * 5.9)?.quality)
        assertEquals(ChordQuality.MINOR, score.chordAt(beat * 15.0)?.quality)
    }

    @Test
    fun `sem melodia vale a faixa mais parecida, e o bumbo e reconhecido`() {
        val hats = score(Track(Role.DRUMS, "kit-909", listOf(Note(0, 60, 42, 90))), Track(Role.PAD, "piano", listOf(Note(0, 60, 64, 90))))
        assertFalse(hats.hasKicks)
        assertEquals(listOf(64), hats.melody.map { hats.pitch[it] })
        assertTrue(score(Track(Role.DRUMS, "kit-909", listOf(Note(0, 60, 36, 90)))).hasKicks)
    }
}
