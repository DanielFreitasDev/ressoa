package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageSettings
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Músicas minúsculas, que ninguém compõe mas qualquer pessoa grava em Notas sem querer. Uma já fechou o app: um efeito que procura "a
 * primeira nota" ou "a última cena" precisa funcionar quando ela não existe.
 */
class ShortSongTest {
    private fun song(name: String, ticks: Int, vararg tracks: Track) =
        Song(id = name, title = name, lengthTicks = ticks, tracks = tracks.toList())

    private fun melody(vararg notes: Note) = Track(Role.MELODY, "sine", notes.toList())

    private val songs = listOf(
        song("sem nota", 480, melody()),
        song("uma nota", 60, melody(Note(0, 60, 69, 100))),
        song("duas notas juntas", 120, melody(Note(0, 120, 60, 80), Note(0, 120, 67, 80))),
        song("a mesma nota duas vezes", 480, melody(Note(0, 100, 60, 80), Note(240, 100, 60, 80))),
        song("quatro batidas", 960, Track(Role.DRUMS, "kit-909", listOf(36, 38, 36, 38).mapIndexed { i, p -> Note(i * 240, 60, p, 100) })),
        song("só um acorde", 480, Track(Role.HARMONY, "fm-keys", listOf(60, 64, 67).map { Note(0, 400, it, 80) })),
    )

    @Test
    fun `nenhum efeito cai com uma musica minuscula`() {
        val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        for (song in songs) for (id in EffectId.entries) {
            val stage = LabStage(gl, id, WIDTH, HEIGHT)
            SongSource(song, SoundBank({ error("$it: estas músicas não usam gravações") })).use { source ->
                val settings = StageSettings().apply { density = WIDTH / 411f }
                // Um segundo e meio: a mais longa toca inteira e ainda sobra o silêncio do fim.
                repeat(90) { i ->
                    stage.draw(source.next(AudioEngine.SAMPLE_RATE / 60), settings, (i + 1) * 1_000_000_000L / 60, target.framebuffer)
                }
                assertEquals(Gl.NO_ERROR, gl.getError(), "$id com ${song.id}")
            }
            stage.destroy()
        }
        target.delete()
    }

    @Test
    fun `no automatico, a musica minuscula tambem tem quem a desenhe`() {
        val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        for (song in songs) {
            val stage = LabStage(gl, EffectId.PLATE, WIDTH, HEIGHT)
            SongSource(song, SoundBank({ error("$it: estas músicas não usam gravações") })).use { source ->
                val settings = StageSettings().apply { density = WIDTH / 411f }
                repeat(90) { i ->
                    val nanos = (i + 1) * 1_000_000_000L / 60
                    val frame = source.next(AudioEngine.SAMPLE_RATE / 60)
                    assertNotNull(stage.direct(frame, nanos), "${song.id}, quadro $i")
                    stage.draw(frame, settings, nanos, target.framebuffer)
                }
            }
            stage.destroy()
        }
        target.delete()
    }

    companion object {
        private const val WIDTH = 270
        private const val HEIGHT = 585
        private lateinit var context: LabContext
        private lateinit var gl: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            context.needsCard()
            gl = LabGl()
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
