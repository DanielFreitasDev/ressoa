package app.ressoa.theory.edit

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Drum
import app.ressoa.theory.Key
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.ToolSongs
import app.ressoa.theory.Track
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SongEditorTest {
    private val song = ToolSongs.march()
    private val editor = SongEditor(song)
    private val drums = 3

    private fun SongEditor.notes(track: Int = 0) = song.tracks[track].notes

    @Test
    fun `cada operação desfaz para a música exata de antes e refaz para a de depois`() {
        val clip = assertNotNull(editor.selectArea(0, 0..959, 0..127).copy())
        val operations: Map<String, (SongEditor) -> SongEditor> = mapOf(
            "incluir" to { it.add(0, Note(100, 200, 80, 90)) },
            "apagar" to { it.selectAll(0).deleteSelection() },
            "mover" to { it.selectAll(0).move(120, 3) },
            "esticar" to { it.selectAll(0).stretch(-60) },
            "força" to { it.selectAll(0).setVelocity(40) },
            "colar" to { it.paste(clip, 1, 960) },
            "duplicar compasso" to { it.duplicateBar(2) },
            "quantizar" to { it.quantize(0, 960) },
            "transpor" to { it.transpose(5) },
            "tom" to { it.setKey(Key(9, true)) },
            "andamento" to { it.setTempo(90.0) },
            "suingue" to { it.setSwing(0.6f) },
            "volume" to { it.setGain(0, -6f) },
            "lado" to { it.setPan(0, 0.5f) },
            "faixa nova" to { it.addTrack(Role.PAD, "pad-warm") },
            "apagar faixa" to { it.removeTrack(1) },
            "timbre" to { it.setTimbre(0, "oboe") },
            "nome" to { it.rename(0, "Flauta doce") },
            "passo" to { it.setStep(drums, Drum.COWBELL, 1, 3) },
        )
        operations.forEach { (name, change) ->
            val after = change(editor)
            assertTrue(after.song != song, name)
            assertEquals(song, editor.song, "$name mudou o editor de origem")
            assertEquals(song, after.undo().song, name)
            assertEquals(after.song, after.undo().redo().song, name)
            assertFalse(after.undo().canUndo, "$name criou mais de um passo")
        }
    }

    @Test
    fun `sequência aleatória de operações desfeita inteira volta ao começo`() {
        val random = Random(11)
        for (round in 0 until 20) {
            var e = editor
            val states = mutableListOf(e.song)
            repeat(60) {
                val track = random.nextInt(e.song.tracks.size + 1)
                val before = e.song
                e = when (random.nextInt(14)) {
                    0 -> e.add(track, Note(random.nextInt(20_000), 1 + random.nextInt(900), random.nextInt(128), 1 + random.nextInt(127)))
                    1 -> e.selectArea(track, 0..random.nextInt(15_000), 0..127).move(random.nextInt(4000) - 2000, random.nextInt(60) - 30)
                    2 -> e.selectAll(track).stretch(random.nextInt(800) - 400)
                    3 -> e.selectArea(track, 0..2000, 40..70).deleteSelection()
                    4 -> e.selectAll(track).copy()?.let { c -> e.paste(c, random.nextInt(4), random.nextInt(9000)) } ?: e
                    5 -> e.duplicateBar(random.nextInt(10))
                    6 -> e.quantize(track, 120 * (1 + random.nextInt(4)), random.nextFloat())
                    7 -> e.transpose(random.nextInt(25) - 12)
                    8 -> e.setSwing(random.nextFloat())
                    9 -> e.addTrack(Role.HARMONY, "piano")
                    10 -> if (e.song.tracks.size > 2) e.removeTrack(track) else e
                    11 -> e.setKey(Key(random.nextInt(12), random.nextBoolean()))
                    12 -> e.toggleStep(track, Drum.CLAP, random.nextInt(8), random.nextInt(16))
                    else -> e.beginDrag().setGain(track, -3f).setGain(track, random.nextFloat() * -20).endDrag()
                }
                if (e.song != before) states += e.song
                val notes = e.song.tracks.flatMap { it.notes }
                assertTrue(notes.all { it.start >= 0 && it.length > 0 && it.pitch in 0..127 && it.velocity in 1..127 })
                assertTrue(notes.all { it.end <= e.song.lengthTicks })
                assertTrue(e.song.tracks.size <= SongEditor.MAX_TRACKS)
            }
            val last = e.song
            for (state in states.reversed()) {
                assertEquals(state, e.song, "rodada $round")
                e = e.undo()
            }
            assertFalse(e.canUndo)
            while (e.canRedo) e = e.redo()
            assertEquals(last, e.song)
        }
    }

    @Test
    fun `guarda 200 passos e descarta os mais antigos`() {
        var e = editor
        for (i in 1..250) e = e.setTempo(100.0 + i)
        var undone = 0
        while (e.canUndo) {
            e = e.undo()
            undone++
        }
        assertEquals(200, undone)
        assertEquals(150.0, e.song.tempos[0].bpm)
    }

    @Test
    fun `faixas que a operação não tocou são o mesmo objeto, e não cópias`() {
        val after = editor.add(0, Note(0, 100, 90, 90))
        for (i in 1..3) assertSame(song.tracks[i], after.song.tracks[i])
    }

    @Test
    fun `arrasto vira um passo só e mede o deslocamento desde o começo`() {
        var e = editor.selectArea(0, 0..200, 0..127).beginDrag()
        // O dedo vai até bater na borda e volta: sem medir do começo, a nota terminaria fora do lugar.
        for (dx in listOf(60, 240, 480, -900, -2000, 120)) e = e.move(dx, 0)
        e = e.endDrag()
        assertEquals(120, e.notes().first { it.pitch == 60 }.start)
        assertEquals(song, e.undo().song)
        assertFalse(e.undo().canUndo)
    }

    @Test
    fun `arrasto que volta ao ponto de partida não deixa passo e preserva o refazer`() {
        val undone = editor.setTempo(80.0).undo()
        val e = undone.selectAll(0).beginDrag().move(240, 2).move(0, 0).endDrag()
        assertEquals(song, e.song)
        assertFalse(e.canUndo)
        assertTrue(e.canRedo)
        assertEquals(song, undone.selectAll(0).beginDrag().move(240, 2).cancelDrag().song)
    }

    @Test
    fun `desenhar uma nota e esticá-la no mesmo gesto é um passo só`() {
        val e = editor.beginDrag().add(0, Note(0, 120, 84, 100)).stretch(100).stretch(360).endDrag()
        assertTrue(Note(0, 480, 84, 100) in e.notes())
        assertEquals(song, e.undo().song)
    }

    @Test
    fun `pintar vários passos num arrasto acumula`() {
        val e = (0..3).fold(editor.beginDrag()) { acc, c -> acc.setStep(drums, Drum.COWBELL, 0, c * 4 + 2) }.endDrag()
        assertEquals(listOf(240, 720, 1200, 1680), e.notes(drums).filter { it.pitch == Drum.COWBELL.midi }.map { it.start })
        assertEquals(song, e.undo().song)
    }

    @Test
    fun `o grupo para junto na borda e mantém o desenho`() {
        val e = editor.selectAll(0).move(-5000, -100)
        val steps = { notes: List<Note> -> notes.zipWithNext { a, b -> (b.start - a.start) to (b.pitch - a.pitch) } }
        assertEquals(0, e.notes().minOf { it.pitch })
        assertEquals(steps(song.tracks[0].notes), steps(e.notes()))
        assertEquals(e.notes().toSet(), e.selection.notes)
    }

    @Test
    fun `nota além do fim aumenta a música em compassos inteiros`() {
        val e = editor.add(0, Note(8 * 1920 + 100, 480, 60, 90))
        assertEquals(9 * 1920, e.song.lengthTicks)
        assertEquals(8 * 1920, e.undo().song.lengthTicks)
    }

    @Test
    fun `quantizar com meia intensidade anda metade do caminho e só nas escolhidas`() {
        val loose = Song("s", "s", listOf(Track(Role.MELODY, "piano", listOf(Note(40, 200, 60, 90), Note(440, 200, 62, 90)))), 1920)
        assertEquals(listOf(20, 460), SongEditor(loose).quantize(0, 480, 0.5f).notes().map { it.start })
        assertEquals(listOf(0, 480), SongEditor(loose).quantize(0, 480).notes().map { it.start })
        val one = SongEditor(loose).select(0, listOf(Note(440, 200, 62, 90))).quantize(0, 480)
        assertEquals(listOf(40, 480), one.notes().map { it.start })
    }

    @Test
    fun `duplicar compasso repete todas as faixas e empurra o resto`() {
        val e = editor.duplicateBar(1)
        assertEquals(9 * 1920, e.song.lengthTicks)
        fun bar(s: Song, track: Int, b: Int) =
            s.tracks[track].notes.filter { it.start in b * 1920 until (b + 1) * 1920 }.map { it.copy(start = it.start - b * 1920) }.toSet()
        for (t in 0..3) {
            assertEquals(bar(song, t, 1), bar(e.song, t, 1))
            assertEquals(bar(song, t, 1), bar(e.song, t, 2))
            for (b in 2..7) assertEquals(bar(song, t, b), bar(e.song, t, b + 1))
        }
        assertEquals(song.chords.map { it.chord }.let { it.take(2) + it.drop(1) }, e.song.chords.map { it.chord })
    }

    @Test
    fun `duplicar compasso repõe o que valia antes e segura a nota que atravessa`() {
        val c = ChordQuality.MAJOR
        val held = Note(0, 5760, 48, 70)
        val tied = Note(2880, 1920, 60, 70)
        val base = Song(
            "s", "s", listOf(Track(Role.PAD, "pad-warm", listOf(held, tied))), 5760,
            tempos = listOf(TempoMark(0, 100.0), TempoMark(2880, 80.0)),
            chords = listOf(ChordMark(0, Chord(0, c)), ChordMark(2880, Chord(5, c)), ChordMark(3840, Chord(7, c))),
        )
        val out = SongEditor(base).duplicateBar(1).song
        assertEquals(listOf(0 to 100.0, 2880 to 80.0, 3840 to 100.0, 4800 to 80.0), out.tempos.map { it.tick to it.bpm })
        assertEquals(listOf(0 to 0, 2880 to 5, 3840 to 0, 4800 to 5, 5760 to 7), out.chords.map { it.tick to it.chord.root })
        assertEquals(listOf(Note(0, 7680, 48, 70), Note(2880, 960, 60, 70), Note(4800, 1920, 60, 70)), out.tracks[0].notes)
    }

    @Test
    fun `transpor leva cifra e tom, e deixa a bateria em paz`() {
        val e = editor.transpose(2)
        assertEquals(song.tracks[0].notes.map { it.pitch + 2 }, e.notes().map { it.pitch })
        assertEquals(song.tracks[drums], e.song.tracks[drums])
        assertEquals(Key(2, false), e.song.key)
        assertEquals(song.chords.map { it.chord.transpose(2) }, e.song.chords.map { it.chord })
    }

    @Test
    fun `transpor no limite do teclado troca de oitava em vez de perder a nota`() {
        val high = Song("s", "s", listOf(Track(Role.MELODY, "piano", listOf(Note(0, 480, 125, 90), Note(480, 480, 2, 90)))), 1920)
        assertEquals(listOf(118, 7), SongEditor(high).transpose(5).notes().map { it.pitch })
        assertEquals(listOf(120, 9), SongEditor(high).transpose(-5).notes().map { it.pitch })
    }

    @Test
    fun `trocar o tom anda pelo caminho mais curto e troca o modo`() {
        val e = editor.setKey(Key(9, true))
        assertEquals(Key(9, true), e.song.key)
        assertEquals(listOf(57, 59, 60, 62, 64), e.notes().take(5).map { it.pitch })
        assertEquals(Chord(9, ChordQuality.MINOR), e.song.chords.first().chord)
        assertTrue(SongEditor(ToolSongs.minorTune()).setKey(Key(0, false)).song.chords.isEmpty())
    }

    @Test
    fun `andamento muda na mesma proporção nas mudanças do meio`() {
        val e = SongEditor(ToolSongs.minorTune()).setTempo(36.0)
        assertEquals(listOf(36.0, 66.0), e.song.tempos.map { it.bpm })
    }

    @Test
    fun `no máximo oito faixas, e timbre só do tipo certo`() {
        var e = editor
        repeat(10) { e = e.addTrack(Role.HARMONY, "piano") }
        assertEquals(8, e.song.tracks.size)
        assertFalse(e.canAddTrack)
        assertSame(editor, editor.addTrack(Role.DRUMS, "piano"))
        assertSame(editor, editor.addTrack(Role.MELODY, "não existe"))
        assertSame(editor, editor.setTimbre(0, "kit-808"))
        assertSame(editor, editor.removeTrack(99))
    }

    @Test
    fun `uma faixa aceita o timbre de uma pessoa, menos a bateria`() {
        val e = editor.setTimbre(0, "user:sino")
        assertEquals("user:sino", e.song.tracks[0].timbre)
        assertEquals(song.tracks[0].notes, e.song.tracks[0].notes)
        assertEquals(song, e.undo().song)
        assertEquals("user:sino", editor.addTrack(Role.PAD, "user:sino").song.tracks.last().timbre)
        assertSame(editor, editor.setTimbre(drums, "user:sino"))
    }

    @Test
    fun `colar respeita bateria e substitui o que estava no lugar`() {
        val clip = assertNotNull(editor.selectArea(0, 0..479, 0..127).copy())
        assertSame(editor, editor.paste(clip, drums, 0))
        val e = editor.paste(clip, 0, 1920)
        assertEquals(2, e.selection.notes.size)
        assertEquals(e.notes().size, e.notes().distinctBy { it.start to it.pitch }.size)
        assertEquals(null, editor.copy())
    }

    @Test
    fun `grade de passos mostra e troca as batidas`() {
        val grid = editor.stepGrid(drums, 0)
        assertEquals(16, grid.first { it.drum == Drum.KICK }.steps.size)
        assertEquals(listOf(0, 8), grid.first { it.drum == Drum.KICK }.steps.withIndex().filter { it.value > 0 }.map { it.index })
        val off = editor.toggleStep(drums, Drum.KICK, 0, 0)
        assertEquals(0, off.stepGrid(drums, 0).first { it.drum == Drum.KICK }.steps[0])
        // O compasso seguinte não muda, e ligar de novo devolve a batida.
        assertEquals(editor.stepGrid(drums, 1), off.stepGrid(drums, 1))
        assertEquals(100, off.toggleStep(drums, Drum.KICK, 0, 0).stepGrid(drums, 0).first { it.drum == Drum.KICK }.steps[0])
        assertEquals(12, SongEditor(ToolSongs.waltz()).addTrack(Role.DRUMS, "kit-808").stepGrid(3, 0).first().steps.size)
        assertSame(editor, editor.setStep(drums, Drum.KICK, 0, 16))
        assertSame(editor, editor.setStep(0, Drum.KICK, 0, 0))
    }

    @Test
    fun `selecionar não cria passo de desfazer`() {
        assertFalse(editor.selectAll(0).clearSelection().selectArea(0, 0..100, 0..127).canUndo)
        assertTrue(editor.select(0, listOf(Note(1, 2, 3, 4))).selection.isEmpty)
    }
}
