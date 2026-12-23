package app.ressoa.feature.editor

import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.Song
import app.ressoa.theory.edit.SongEditor
import app.ressoa.theory.midi.Swing
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** As contas por baixo do desenho, conferidas nas músicas do catálogo. */
class BoardMathTest {
    private val catalog = SongCatalog { File("../../songs/src/main/assets", it).inputStream() }
    private fun song(id: String): Song = runBlocking { catalog.load(id) }
    private val everySong by lazy { runBlocking { catalog.songs().map { catalog.load(it.id) } } }

    @Test
    fun `grade conta do comeco de cada compasso, mesmo com entrada incompleta`() {
        val bars = Bars(song(ELISE))
        assertEquals(listOf(0, 240, 960), bars.starts.take(3))
        assertEquals(1, bars.index(959))
        assertEquals(240, bars.floor(300, Grid.QUARTER))
        assertEquals(720, bars.floor(959, Grid.QUARTER))
        // A semínima não fecha em um compasso de três colcheias: o começo do seguinte vale como risco.
        assertEquals(960, bars.snap(940, Grid.QUARTER))
        assertEquals(960, bars.snap(960, Grid.QUARTER))
    }

    @Test
    fun `tique ouvido volta ao tique escrito em toda musica com suingue`() {
        for (song in everySong) {
            val straight = Straight(song, Bars(song))
            val swing = Swing(song)
            for (tick in 0 until song.lengthTicks step 40) assertEquals(
                tick.toDouble(), straight.written(swing.apply(tick).toDouble()), 1.0, song.id
            )
        }
    }

    @Test
    fun `toda musica do catalogo cabe em oito faixas sem perder funcao nem batida`() {
        for (song in everySong) {
            val fitted = fitTracks(song)
            assertTrue(fitted.song.tracks.size <= SongEditor.MAX_TRACKS, song.id)
            assertEquals(song.tracks.size, fitted.place.size)
            assertTrue(fitted.place.all { it in fitted.song.tracks.indices })
            if (song.tracks.size <= SongEditor.MAX_TRACKS) assertEquals(song, fitted.song)
            // Duas faixas que dobram a mesma nota viram uma nota só; nenhuma altura pode deixar de soar quando soava.
            song.tracks.forEachIndexed { i, track ->
                val joined = fitted.song.tracks[fitted.place[i]].notes.groupBy { it.pitch }
                val lost = track.notes.filter { note -> joined[note.pitch].orEmpty().none { note.start in it.start until it.end } }
                assertTrue(lost.isEmpty(), "${song.id}, faixa $i, perdeu ${lost.size} de ${track.notes.size} notas: ${lost.take(3)}")
            }
        }
    }

    @Test
    fun `busca das notas a vista acha as mesmas que a conta simples`() {
        val notes = song(FIRST_LIGHT).tracks.maxBy { it.notes.size }.notes
        val marks = Marks(notes)
        val random = Random(7)
        repeat(300) {
            val from = random.nextInt(0, notes.last().end).toDouble()
            val to = from + random.nextInt(1, 6_000)
            val found = buildList { marks.between(from, to) { add(marks.notes[it]) } }
            assertEquals(notes.filter { it.start < to && it.end > from }.toSet(), found.toSet())
        }
    }

    @Test
    fun `altura sob o dedo e a da fileira desenhada`() {
        val view = BoardView()
        view.resize(600f, 900f, 2f, 1_440)
        view.bound(80_000, 0)
        for (pitch in 90..105) {
            assertEquals(pitch, view.pitchAt(view.y(pitch) + 1))
            assertEquals(pitch, view.pitchAt(view.y(pitch) + view.row - 1))
        }
        view.moveTo(5_000.0)
        val tick = view.tickAt(300f)
        view.zoomTime(1.7f, 300f)
        assertEquals(tick, view.tickAt(300f), 1.0)
        val held = view.pitchAt(450f)
        view.zoomPitch(1.4f, 450f)
        assertEquals(held, view.pitchAt(450f))
    }
}
