package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals

/** Na troca de cena só a matéria se desfaz e se refaz. A chapa vazia, por baixo dos botões e do texto, não pode se mexer. */
class TransitionTest {
    /** O quanto cada ponto da chapa vazia difere dos vizinhos, em níveis de 0 a 255. A escovação do metal já dá um pouco disso. */
    private fun roughness(image: BufferedImage): Double {
        fun light(x: Int, y: Int) = image.getRGB(x, y).let { (it shr 16 and 255) * 0.3 + (it shr 8 and 255) * 0.59 + (it and 255) * 0.11 }
        var sum = 0.0
        var points = 0
        for (y in BARE until HEIGHT - 2 step 2) for (x in 2 until WIDTH - 2 step 2) {
            sum += abs(light(x, y) - (light(x - 1, y) + light(x + 1, y) + light(x, y - 1) + light(x, y + 1)) / 4)
            points++
        }
        return sum / points
    }

    /** A aspereza da chapa parada e a maior durante a troca de [from] por [to]. */
    private fun change(from: EffectId, to: EffectId, theme: StageTheme): Pair<Double, Double> {
        val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        val grabber = FrameGrabber(gl, target)
        val stage = LabStage(gl, from, WIDTH, HEIGHT)
        val settings = StageSettings().apply {
            this.theme = theme
            density = WIDTH / 384f
            floatArrayOf(0f, 142f, WIDTH.toFloat(), PANEL.toFloat()).copyInto(focus)
            floatArrayOf(0f, PANEL.toFloat(), WIDTH.toFloat(), HEIGHT.toFloat()).copyInto(covered[0])
            coveredCount = 1
        }
        var still = 0.0
        var moving = 0.0
        SongSource(TestSongs.electronic()).use { source ->
            repeat(3 * FPS) { i ->
                if (i == FPS) stage.show(to)
                stage.draw(source.next(AudioEngine.SAMPLE_RATE / FPS), settings, (i + 1) * 1_000_000_000L / FPS, target.framebuffer)
                when (i) {
                    FPS - 1, 3 * FPS - 1 -> still = max(still, roughness(grabber.image()))
                    in FPS..<2 * FPS -> moving = max(moving, roughness(grabber.image()))
                }
            }
        }
        assertEquals(Gl.NO_ERROR, gl.getError(), "$from para $to em $theme")
        stage.destroy()
        target.delete()
        return still to moving
    }

    @Test
    fun `a chapa vazia fica quieta enquanto uma cena vira outra`() {
        // As três combinações das duas camadas do palco: OpenGL com OpenGL, AGSL saindo e AGSL chegando.
        val scenes = listOf(EffectId.PLATE to EffectId.SCOPE, EffectId.WATER to EffectId.STRINGS, EffectId.SCOPE to EffectId.WATER)
        val seen = scenes.flatMap { (from, to) -> StageTheme.entries.map { "$from para $to em $it" to change(from, to, it) } }
        println(seen.joinToString("\n") { (scene, it) -> "$scene: chapa parada %.2f, na troca %.2f".format(it.first, it.second) })
        assertEquals(emptyList(), seen.filter { (_, it) -> it.second > it.first * 1.15 })
    }

    companion object {
        private const val WIDTH = 720
        private const val HEIGHT = 1560

        /** Onde os controles começam. A onda da Água ainda entra um pouco por baixo deles. */
        private const val PANEL = 770

        /** Daqui para baixo nenhum efeito chega. */
        private const val BARE = 1300
        private const val FPS = 30
        private lateinit var context: LabContext
        private lateinit var gl: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            gl = LabGl()
            context.needsCard()
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
