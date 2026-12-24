package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.theory.Song
import app.ressoa.visual.EffectId
import app.ressoa.visual.FlashGuard
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import java.awt.image.BufferedImage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Nenhuma cena passa de três clarões por segundo no trecho mais batido do app: a 175 batidas por minuto, a faixa tem até 16 golpes de
 * bumbo e caixa por segundo no rufo da subida, e em seguida vem o drop.
 */
class FlashTest {
    private val song = Song.decode(File(System.getProperty("ressoa.root"), "songs/src/main/assets/songs/ea16-motor-a-mil.json").readText())

    /** Os clarões de [SECONDS] segundos do palco, a partir do rufo. [each] roda antes de cada quadro. */
    private fun watch(first: EffectId, theme: StageTheme, each: (LabStage, SoundFrame, Long) -> Unit = { _, _, _ -> }): Int {
        val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        val grabber = FrameGrabber(gl, target)
        val stage = LabStage(gl, first, WIDTH, HEIGHT)
        val settings = StageSettings().apply { this.theme = theme; density = WIDTH / 411f }
        val light = LightWatch()
        SongSource(song).use { source ->
            source.act("seek", "$ROLL")
            repeat(SECONDS * FPS) { i ->
                val frame = source.next(AudioEngine.SAMPLE_RATE / FPS)
                val nanos = (i + 1) * 1_000_000_000L / FPS
                each(stage, frame, nanos)
                stage.draw(frame, settings, nanos, target.framebuffer)
                // No primeiro segundo o efeito ainda nasce, com a música já andando.
                if (i > FPS) light.see(grabber.image(), i.toDouble() / FPS)
            }
        }
        assertEquals(Gl.NO_ERROR, gl.getError(), "$first em $theme")
        stage.destroy()
        target.delete()
        return light.worst
    }

    @Test
    fun `nenhum efeito passa de tres claroes por segundo no rufo e no drop`() {
        val worst = EffectId.entries.flatMap { id -> StageTheme.entries.map { theme -> "$id em $theme" to watch(id, theme) } }
        println(worst.joinToString("\n") { (scene, count) -> "$scene: no máximo $count clarões em um segundo" })
        assertEquals(emptyList(), worst.filter { it.second > FlashGuard.LIMIT })
    }

    @Test
    fun `a troca de cena no drop tambem nao passa`() {
        for (theme in StageTheme.entries) {
            val scenes = LinkedHashSet<EffectId>()
            val worst = watch(EffectId.PLATE, theme) { stage, frame, nanos -> stage.direct(frame, nanos)?.let(scenes::add) }
            println("$theme: $scenes, no máximo $worst clarões em um segundo")
            assertTrue(scenes.size > 1, "nenhuma troca aconteceu: $scenes")
            assertTrue(worst <= FlashGuard.LIMIT, "$theme, com $scenes: $worst clarões em um segundo")
        }
    }

    /** Sem esta prova, um contador que nunca conta aprovaria qualquer efeito. */
    @Test
    fun `o contador de claroes enxerga uma tela que pisca`() {
        val light = LightWatch()
        val image = BufferedImage(64, 128, BufferedImage.TYPE_INT_RGB)
        repeat(2 * FPS) {
            val on = it / 6 % 2 == 1
            for (y in 0 until image.height) for (x in 0 until image.width) image.setRGB(x, y, if (on) 0xC0C0C0 else 0x101010)
            light.see(image, it.toDouble() / FPS)
        }
        assertEquals(5, light.worst, "cinco piscadas por segundo")
    }

    companion object {
        private const val WIDTH = 360
        private const val HEIGHT = 780
        private const val FPS = 60

        /** O rufo começa aos 52 s, e o drop, aos 54,9 s. */
        private const val ROLL = 52
        private const val SECONDS = 8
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
        fun close() {
            if (::context.isInitialized) context.close()
        }
    }
}
