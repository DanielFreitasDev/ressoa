package app.ressoa.feature.editor

import app.ressoa.data.SongOrigin
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.edit.SongEditor
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class EditorStateTest {
    private val bench = Bench()
    private val state = bench.state

    /** Tudo da música, menos o que a cópia muda de propósito. */
    private fun Song.content() = copy(id = "", title = "")

    @Test
    fun `desfazer volta a um estado identico em qualquer ponto, e refazer tambem`() {
        bench.open(ELISE)
        val notes = checkNotNull(state.current).notes
        val steps: List<() -> Unit> = listOf(
            { state.addNote(960, 84) },
            { state.select(notes.take(5)); state.move(120, 3) },
            { state.stretch(240) },
            { state.setVelocity(40); state.endDrag() },
            { state.copy(); state.seekBar(4); state.paste() },
            { state.eraseSelection() },
            { state.duplicateBar() },
            { state.setKey(bench.song.key.copy(tonic = 2)) },
            { state.setTempo(96.0); state.endDrag() },
            { state.setSwing(0.4f); state.endDrag() },
            { state.addTrack(Role.DRUMS) },
            { state.setStep(Drum.KICK, 1, 0, 110) },
            { state.setTimbre(0, "flute") },
            { state.setGain(0, -9f); state.endDrag() },
            { state.setPan(0, -0.5f); state.endDrag() },
            { state.renameTrack(0, "Voz") },
            { state.removeTrack(1) },
        )
        // A primeira mudança faz nascer a cópia: a comparação começa nela.
        steps.first()()
        val seen = mutableListOf(bench.song)
        for (step in steps.drop(1)) {
            step()
            assertNotEquals(seen.last(), bench.song, "o passo ${seen.size} não mudou nada")
            seen += bench.song
        }
        for (expected in seen.dropLast(1).reversed()) {
            state.undo()
            assertEquals(expected, bench.song)
        }
        state.undo()
        assertEquals(false, state.editor?.canUndo)
        for (expected in seen) {
            state.redo()
            assertEquals(expected, bench.song)
        }
    }

    /** Dois compassos de bumbo tocados à mão: um tiquinho adiantado, outro atrasado, outro bem na linha. */
    private fun openHandPlayed(): List<Note> {
        val kicks = listOf(0, 470, 1_010, 1_910).map { Note(it, 60, Drum.KICK.midi, 90) }
        val song = Song("batuque", "Batuque", listOf(Track(Role.DRUMS, "kit-808", kicks)), lengthTicks = 3_840)
        bench.await { bench.data.songs.save(song, SongOrigin.RECORDED) }
        bench.open(song.id)
        return kicks
    }

    private val kicks: List<Note> get() = checkNotNull(state.current).notes

    @Test
    fun `batida tocada um pouco antes da linha e do passo que a linha abre`() {
        openHandPlayed()
        assertEquals(listOf(0, 4, 8), (0..15).filter { state.step(Drum.KICK, 0, it) > 0 })
        assertEquals(listOf(0), (0..15).filter { state.step(Drum.KICK, 1, it) > 0 })
        state.setStep(Drum.KICK, 0, 4, 0)
        assertEquals(listOf(0, 1_010, 1_910), kicks.map { it.start })
    }

    @Test
    fun `mudar a forca de uma batida nao muda a hora em que ela foi tocada`() {
        val before = openHandPlayed()
        state.setStep(Drum.KICK, 0, 8, 40)
        assertEquals(before.map { if (it.start == 1_010) it.copy(velocity = 40) else it }, kicks)
    }

    @Test
    fun `passo depois do fim aumenta a musica`() {
        openHandPlayed()
        state.setStep(Drum.KICK, 2, 3, 100)
        assertEquals(3_840 + 360, kicks.last().start)
        assertEquals(5_760, bench.song.lengthTicks)
    }

    @Test
    fun `musica com mais de oito faixas abre inteira e vira copia com oito ao mudar`() {
        bench.open(FIRST_LIGHT)
        val original = bench.song
        assertTrue(original.tracks.size > SongEditor.MAX_TRACKS)
        assertEquals(null, state.notice)

        state.addNote(0, 72)
        val copy = bench.song
        assertEquals(Notice.Joined(SongEditor.MAX_TRACKS), state.notice)
        assertNotEquals(original.id, copy.id)
        assertTrue(copy.tracks.size <= SongEditor.MAX_TRACKS)
        assertTrue(original.tracks.map { it.role }.toSet().contains(copy.tracks[state.track].role))
        bench.waitFor("o tocador trocar") { bench.deck.state.value.song?.tracks?.size == copy.tracks.size }
        bench.waitFor("a cópia ir para o disco") { bench.saved(copy.id) != null }
    }

    @Test
    fun `ultima mudanca esta no disco depois de sair, e reabrir continua dela`() {
        bench.open(ELISE)
        state.addNote(0, 90)
        val id = bench.song.id
        state.renameTrack(0, "Voz")
        val left = bench.song
        state.close()
        bench.waitFor("salvar") { bench.saved(id) == left }
        state.open(id) { it }
        bench.waitFor("reabrir") { state.song == left && !state.failed }
        state.undo()
        assertNotEquals("Voz", bench.song.tracks[0].name)
    }

    @Test
    fun `arrasto cancelado ou que volta ao ponto de partida nao cria copia`() {
        for (id in listOf(ELISE, FIRST_LIGHT)) {
            bench.open(id)
            state.show(1)
            state.toggleSilent(2)
            val original = bench.song
            val note = checkNotNull(state.current).notes.first()
            state.select(listOf(note))
            for (finish in listOf(state::cancelDrag, { state.move(0, 0); state.endDrag() })) {
                state.startDrag()
                state.move(240, 2)
                finish()
                assertEquals(original, bench.song)
                assertEquals(original, state.sent)
                assertEquals(original, bench.deck.state.value.original)
                assertEquals(1, state.track)
                assertEquals(setOf(2), state.silent)
                assertEquals(null, state.notice)
                assertEquals(null, state.copyId)
                assertEquals(setOf(note), state.chosen)
            }
            assertEquals(emptyList(), bench.library())

            state.startDrag()
            state.move(240, 2)
            state.endDrag()
            val copy = bench.song
            assertNotEquals(id, copy.id)
            assertEquals(copy.id, state.copyId)
            assertEquals(copy, bench.deck.state.value.original)
            bench.waitFor("a mudança ir para o disco") { bench.saved(copy.id) == copy }
            assertEquals(listOf(copy.id), bench.library())
            state.undo()
            assertEquals(false, state.editor?.canUndo, "o primeiro desfazer volta à cópia como ela nasceu")
            state.close()
            bench.forget(copy.id)
        }
    }

    @Test
    fun `arrastar logo depois de mexer em um controle nao corta o arrasto no meio`() {
        bench.open(ELISE)
        state.show(1)
        val note = checkNotNull(state.current).notes.first()
        state.select(listOf(note))
        state.setVelocity(40)
        state.startDrag()
        state.move(240, 2)
        // O controle contava o tempo de fechar o passo dele: passando agora, ele fecharia este arrasto.
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        state.move(480, 2)
        state.endDrag()
        val moved = state.chosen.single()
        assertEquals(note.start + 480 to note.pitch + 2, moved.start to moved.pitch)
        state.undo()
        assertTrue(note.copy(velocity = 40) in checkNotNull(state.current).notes, "o primeiro desfazer volta só o arrasto")
        state.undo()
        assertTrue(note in checkNotNull(state.current).notes, "o segundo volta a força")
    }

    @Test
    fun `rascunho em que a pessoa mexeu entra em minhas musicas e nao se descarta`() {
        val draft = bench.song(ELISE).copy(id = "rascunho", title = "Do app")
        bench.data.songs.autosave(draft, SongOrigin.COMPOSED)
        bench.open("rascunho")
        assertEquals(emptyList(), bench.library(), "abrir para olhar não guarda")
        state.addNote(960, 84)
        val edited = bench.song
        state.close()
        bench.waitFor("salvar") { bench.saved("rascunho") == edited }
        assertEquals(listOf("rascunho"), bench.library())
        bench.discard("rascunho")
        assertEquals(edited, bench.saved("rascunho"))
    }

    @Test
    fun `cada movimento de um arrasto cabe em um quadro mesmo na faixa mais cheia`() {
        bench.open(FIRST_LIGHT)
        state.addNote(0, 72)
        val notes = bench.song.tracks.withIndex().filter { it.value.role != Role.DRUMS }.maxBy { it.value.notes.size }
        state.show(notes.index)
        state.select(notes.value.notes.take(1))
        state.startDrag()
        val times = LongArray(200) {
            val began = System.nanoTime()
            state.move(it * 10, it % 5)
            state.marks(state.track)
            System.nanoTime() - began
        }
        state.endDrag()
        val took = times.drop(100).sorted()[50] / 1e6
        println("arrasto: %.3f ms por movimento, faixa com ${notes.value.notes.size} notas".format(took))
        assertTrue(took < 1_000 / 120.0, "levou $took ms")
    }

    @Test
    fun `musica que nao existe avisa`() {
        state.open("nao-existe") { it }
        bench.waitFor("o aviso") { state.failed }
    }

    @Test
    fun `calar uma faixa tira so ela do som`() {
        bench.open(ELISE)
        fun loudness(): Double {
            state.seek(0)
            if (!bench.deck.playing.value) bench.deck.toggle()
            bench.waitFor("tocar") { bench.deck.playing.value }
            var sum = 0.0
            repeat(40) {
                val block = bench.hub.engine.render(4_800)
                sum += block.sumOf { abs(it.toDouble()) }
                // O relógio anda junto, para a nota que se ouve ao trocar o timbre acabar.
                ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            }
            return sum
        }
        // Uma onda não depende das gravações, que no teste estão vazias.
        for (i in bench.song.tracks.indices) state.setTimbre(i, "triangle")
        bench.waitFor("os timbres") {
            val now = bench.deck.state.value
            !now.loading && now.song?.tracks?.all { it.timbre == "triangle" } == true
        }
        val all = loudness()
        assertTrue(all > 1)
        for (i in bench.song.tracks.indices) state.toggleSilent(i)
        val none = loudness()
        assertTrue(none < all * 0.05, "ainda soa: $none de $all")
        state.toggleAlone(0)
        assertTrue(loudness() > all * 0.1)
    }
}
