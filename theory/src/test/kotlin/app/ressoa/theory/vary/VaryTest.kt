package app.ressoa.theory.vary

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Drum
import app.ressoa.theory.Key
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.TempoMark
import app.ressoa.theory.ToolSongs
import app.ressoa.theory.suggest.bars
import kotlin.math.abs
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VaryTest {
    private val meterChanges = listOf(RhythmChange.COMMON_TIME, RhythmChange.WALTZ, RhythmChange.SAMBA, RhythmChange.BALLAD)

    private fun Song.melody() = track(Role.MELODY)!!.notes.sortedBy { it.start }

    /** Parte do tempo em que a melodia, nos tempos fortes, está numa nota do acorde. */
    private fun Song.strongInHarmony(): Double {
        val strong = bars().flatMap { b ->
            (0 until b.pulse.count).filter { b.pulse.strength(it) > 0 }.map { b.start + it * b.pulse.ticks }
        }.toSet()
        val notes = melody().filter { it.start in strong }
        val chorded = notes.mapNotNull { n -> chords.lastOrNull { it.tick <= n.start }?.let { n.pitch in it.chord } }
        return chorded.count { it }.toDouble() / chorded.size
    }

    @Test
    fun `sem mudança pedida, só a cifra é preenchida`() {
        ToolSongs.all.forEach { song ->
            val same = song.vary(Variation())
            assertEquals(song, same.copy(chords = song.chords))
            assertTrue(same.chords.isNotEmpty())
        }
    }

    @Test
    fun `trocar o ritmo mantém todas as notas do tema, na ordem`() {
        for (song in ToolSongs.all) for (rhythm in RhythmChange.entries) {
            val out = song.vary(Variation(rhythm = rhythm, seed = 3))
            assertEquals(song.melody().map { it.pitch }, out.melody().map { it.pitch }, "${song.title} $rhythm")
        }
    }

    @Test
    fun `os compassos fecham e nenhuma nota passa do fim`() {
        for (song in ToolSongs.all) for (rhythm in meterChanges) {
            val out = song.vary(Variation(rhythm = rhythm))
            assertEquals(1, out.meters.size)
            assertEquals(0, out.lengthTicks % out.meters[0].barTicks)
            for (t in out.tracks) for (n in t.notes) {
                assertTrue(n.start >= 0 && n.length > 0 && n.end <= out.lengthTicks, "${song.title} $rhythm ${t.role} $n")
            }
            assertTrue(out.chords.zipWithNext().all { (a, b) -> a.tick < b.tick })
            assertTrue(out.tempos.all { it.bpm in 40.0..260.0 }, "${out.tempos}")
        }
    }

    @Test
    fun `valsa calma vira quatro por quatro com o primeiro tempo dobrado`() {
        val out = ToolSongs.waltz().copy(tempos = listOf(TempoMark(0, 92.0))).vary(Variation(rhythm = RhythmChange.COMMON_TIME))
        assertEquals(MeterMark(0, 4, 4), out.meters.single())
        assertEquals(16 * 1920, out.lengthTicks)
        assertEquals(listOf(0 to 1440, 1440 to 480), out.melody().take(2).map { it.start to it.length })
        assertEquals(ToolSongs.waltz().chords.map { it.chord }, out.chords.map { it.chord })
        assertEquals((0 until 16).map { it * 1920 }, out.chords.map { it.tick })
    }

    @Test
    fun `valsa rápida junta dois compassos em um, e a frase dura o mesmo`() {
        val out = ToolSongs.waltz().vary(Variation(rhythm = RhythmChange.COMMON_TIME))
        assertEquals(8 * 1920, out.lengthTicks)
        assertEquals((0 until 16).map { it * 960 }, out.chords.map { it.tick })
        assertEquals(19.2, TempoMap(out).seconds(out.lengthTicks), 0.01)
    }

    @Test
    fun `a música dura quase o mesmo depois de trocar o compasso, e a balada um pouco mais`() {
        for (song in ToolSongs.all) for (rhythm in meterChanges) {
            val out = song.vary(Variation(rhythm = rhythm))
            val ratio = TempoMap(out).seconds(out.lengthTicks) / TempoMap(song).seconds(song.lengthTicks)
            assertTrue(abs(ln(ratio)) < ln(2.0), "${song.title} $rhythm: $ratio")
        }
    }

    @Test
    fun `mudança de andamento no meio continua lá, na mesma proporção`() {
        val out = ToolSongs.minorTune().vary(Variation(rhythm = RhythmChange.WALTZ))
        assertEquals(2, out.tempos.size)
        assertEquals(132.0 / 72.0, out.tempos[1].bpm / out.tempos[0].bpm, 1e-6)
    }

    @Test
    fun `anacruse continua encostada no primeiro tempo forte`() {
        val song = ToolSongs.jig()
        for (rhythm in meterChanges) {
            val out = song.vary(Variation(rhythm = rhythm))
            val bar = out.meters.single().barTicks
            assertEquals(bar, out.melody().first().end, "$rhythm")
            assertEquals(bar, out.melody()[1].start, "$rhythm")
            assertTrue(out.tracks.filter { it.role != Role.MELODY }.all { t -> t.notes.all { it.start >= bar } }, "$rhythm")
        }
    }

    @Test
    fun `samba traz surdo no segundo tempo, tamborim e melodia sincopada`() {
        val out = ToolSongs.march().vary(Variation(rhythm = RhythmChange.SAMBA))
        assertEquals(MeterMark(0, 2, 4), out.meters.single())
        val drums = out.tracks.single { it.role == Role.DRUMS }
        assertEquals("kit-brazil", drums.timbre)
        assertTrue(drums.notes.filter { it.pitch == Drum.SURDO.midi && it.start < out.lengthTicks - 960 }.all { it.start % 960 == 480 })
        assertTrue(out.melody().count { it.start % 240 == 120 } > 4)
    }

    @Test
    fun `síncope adianta notas dos tempos fracos sem tirar as do primeiro tempo nem sobrepor a melodia`() {
        val song = ToolSongs.march()
        val out = song.vary(Variation(rhythm = RhythmChange.SYNCOPATED))
        val before = song.melody()
        val after = out.melody()
        assertTrue(before.zip(after).count { (a, b) -> b.start < a.start } > before.size / 5)
        before.zip(after).filter { (a, _) -> a.start % 1920 == 0 }.forEach { (a, b) -> assertEquals(a.start, b.start) }
        after.zipWithNext { a, b -> assertTrue(a.end <= b.start && a.length >= 60) }
        assertEquals(song.tracks.filter { it.role != Role.MELODY }, out.tracks.filter { it.role != Role.MELODY })
    }

    @Test
    fun `maior vira menor nos graus certos, com os acordes junto`() {
        val out = ToolSongs.march().vary(Variation(mode = ModeChange.MINOR))
        assertEquals(Key(0, true), out.key)
        assertEquals(listOf(60, 62, 63, 65, 67, 63, 68, 67, 65, 63, 65), out.melody().take(11).map { it.pitch })
        assertEquals(Chord(0, ChordQuality.MINOR), out.chords[0].chord)
        assertEquals(Chord(5, ChordQuality.MINOR), out.chords[1].chord)
        assertEquals(Chord(7, ChordQuality.DOMINANT7), out.chords[3].chord)
        // Compasso 4, sobre a dominante: a sensível fica, para ainda pedir a volta.
        assertEquals(71, out.melody().first { it.start == 3 * 1920 }.pitch)
    }

    @Test
    fun `ir para o menor e voltar devolve a música original`() {
        listOf(ToolSongs.march(), ToolSongs.waltz(), ToolSongs.jig()).forEach { song ->
            assertEquals(song, song.vary(Variation(mode = ModeChange.MINOR)).vary(Variation(mode = ModeChange.MAJOR)))
        }
    }

    @Test
    fun `menor vira maior, e pedir o modo que já é não muda nada`() {
        val song = ToolSongs.minorTune()
        val out = song.vary(Variation(mode = ModeChange.OPPOSITE))
        assertEquals(Key(9, false), out.key)
        assertEquals(listOf(69, 73, 76, 74, 73, 71, 69), out.melody().take(7).map { it.pitch })
        assertEquals(song.tracks, song.vary(Variation(mode = ModeChange.MINOR)).tracks)
    }

    @Test
    fun `acordes de cada grau trocam pelo grau correspondente`() {
        val qualities = listOf(
            ChordQuality.MAJOR7, ChordQuality.MINOR7, ChordQuality.MINOR7, ChordQuality.MAJOR7, ChordQuality.DOMINANT7,
            ChordQuality.MINOR7, ChordQuality.HALF_DIMINISHED,
        )
        val roots = listOf(0, 2, 4, 5, 7, 9, 11)
        val base = ToolSongs.march()
        val song = base.copy(chords = roots.mapIndexed { i, r -> base.chords[i].copy(chord = Chord(r, qualities[i])) })
        val expected = listOf(
            Chord(0, ChordQuality.MINOR7), Chord(2, ChordQuality.HALF_DIMINISHED), Chord(3, ChordQuality.MAJOR7),
            Chord(5, ChordQuality.MINOR7), Chord(7, ChordQuality.DOMINANT7), Chord(8, ChordQuality.MAJOR7),
            Chord(11, ChordQuality.DIMINISHED7),
        )
        assertEquals(expected, song.vary(Variation(mode = ModeChange.MINOR)).chords.map { it.chord })
    }

    @Test
    fun `dominante emprestada anda junto com o acorde que ela prepara`() {
        val base = ToolSongs.march()
        val chords = listOf(Chord(0, ChordQuality.MAJOR), Chord(4, ChordQuality.DOMINANT7), Chord(9, ChordQuality.MINOR))
        val song = base.copy(chords = chords.mapIndexed { i, c -> base.chords[i].copy(chord = c) })
        val expected = listOf(Chord(0, ChordQuality.MINOR), Chord(3, ChordQuality.DOMINANT7), Chord(8, ChordQuality.MAJOR))
        assertEquals(expected, song.vary(Variation(mode = ModeChange.MINOR)).chords.map { it.chord })
    }

    @Test
    fun `enfeites acrescentam notas e guardam todas as do tema no lugar`() {
        for (song in ToolSongs.all) for (seed in 0L..4L) {
            val out = song.vary(Variation(ornaments = setOf(Ornament.MORDENT, Ornament.PASSING, Ornament.NEIGHBOR), seed = seed))
            val places = out.melody().map { it.start to it.pitch }.toSet()
            assertTrue(song.melody().all { it.start to it.pitch in places }, song.title)
            assertTrue(out.melody().size > song.melody().size, "${song.title} $seed")
            out.melody().zipWithNext { a, b -> assertTrue(a.end <= b.start) }
            assertEquals(song.lengthTicks, out.lengthTicks)
            assertEquals(song.tracks.drop(1), out.tracks.drop(1))
        }
    }

    @Test
    fun `arpejo desmancha os blocos sem trocar as notas do acorde`() {
        val song = ToolSongs.march()
        val pad = song.vary(Variation(ornaments = setOf(Ornament.ARPEGGIO))).track(Role.PAD)!!.notes
        assertTrue(pad.groupBy { it.start }.values.all { it.size == 1 })
        val blocks = song.track(Role.PAD)!!.notes
        assertEquals(blocks.map { it.start / 1920 to it.pitch }.toSet(), pad.map { it.start / 1920 to it.pitch }.toSet())
    }

    @Test
    fun `nos tempos fortes a melodia não fica menos afinada com a harmonia`() {
        for (song in ToolSongs.all) {
            val before = song.vary(Variation()).strongInHarmony()
            val variations = RhythmChange.entries.map { Variation(rhythm = it) } + Variation(mode = ModeChange.OPPOSITE) +
                Variation(ornaments = Ornament.entries.toSet()) +
                Variation(RhythmChange.SAMBA, ModeChange.OPPOSITE, Ornament.entries.toSet(), 9)
            variations.forEach { v ->
                val after = song.vary(v).strongInHarmony()
                assertTrue(after >= before - 0.07, "${song.title} $v: $before para $after")
            }
        }
    }

    @Test
    fun `mesma semente, mesma variação`() {
        val v = Variation(RhythmChange.SAMBA, ModeChange.MINOR, Ornament.entries.toSet(), seed = 42)
        assertEquals(ToolSongs.waltz().vary(v), ToolSongs.waltz().vary(v))
        val seeds = (0L..5L).map { ToolSongs.waltz().vary(v.copy(seed = it)) }.toSet()
        assertTrue(seeds.size > 1)
    }

    @Test
    fun `divisão dos tempos só usa metades e dobros`() {
        assertEquals(listOf(2.0, 1.0, 1.0), shareBeats(3, 4))
        assertEquals(listOf(1.0, 0.5, 0.5), shareBeats(3, 2))
        assertEquals(listOf(2.0, 1.0), shareBeats(2, 3))
        assertEquals(listOf(1.0, 0.5, 1.0, 0.5), shareBeats(4, 3))
        assertEquals(listOf(2.0, 1.0, 2.0, 1.0), shareBeats(4, 6))
        for (a in 1..12) for (b in 1..16) assertEquals(b.toDouble(), shareBeats(a, b).sum(), 1e-9)
    }
}
