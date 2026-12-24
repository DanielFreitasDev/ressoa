package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.theory.Song
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A tela guarda 256 tons de cada cor, e tudo o que se desenha por cima é arredondado. Uma sombra que escurece menos de um tom some, mesmo
 * que milhares delas caiam no mesmo lugar. O mesmo quadro em uma imagem de alta precisão mostra o que deveria estar ali.
 */
class PrecisionTest {
    private val song = Song.decode(File(System.getProperty("ressoa.root"), SONG).readText())
    private val bytes = ByteBuffer.allocateDirect(WIDTH * HEIGHT * 4)
    private val floats = ByteBuffer.allocateDirect(WIDTH * HEIGHT * 16).order(ByteOrder.nativeOrder())

    /**
     * A maior diferença entre as duas imagens, em tons de 0 a 255, na média de um quadrado de [SIDE] pontos. O miolo quase preto de uma
     * sombra fica de fora: ali a tela para de escurecer um pouco antes, e ninguém separa um preto do outro.
     */
    private fun difference(screen: RenderTexture, precise: RenderTexture): Double {
        bytes.clear()
        gl.bindFramebuffer(Gl.FRAMEBUFFER, screen.framebuffer)
        gl.readPixels(0, 0, WIDTH, HEIGHT, Gl.RGBA, Gl.UNSIGNED_BYTE, bytes)
        floats.clear()
        gl.bindFramebuffer(Gl.FRAMEBUFFER, precise.framebuffer)
        gl.readPixels(0, 0, WIDTH, HEIGHT, Gl.RGBA, Gl.FLOAT, floats)
        val squares = (0..HEIGHT - SIDE step SIDE).flatMap { top ->
            (0..WIDTH - SIDE step SIDE).map { left ->
                var shown = 0.0
                var right = 0.0
                for (y in top until top + SIDE) for (x in left until left + SIDE) for (c in 0 until 3) {
                    val at = (y * WIDTH + x) * 4 + c
                    shown += bytes[at].toInt() and 255
                    right += floats.getFloat(at * 4).coerceIn(0f, 1f) * 255.0
                }
                shown / (SIDE * SIDE * 3) to right / (SIDE * SIDE * 3)
            }
        }
        val plate = squares.map { it.first }.sorted()[squares.size / 2]
        return squares.filter { (shown, _) -> shown > plate * 0.12 }.maxOf { (shown, right) -> abs(shown - right) }
    }

    private fun worst(id: EffectId, theme: StageTheme): Double {
        val screen = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        val precise = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA16F)
        val twins = listOf(screen, precise).map { target ->
            target to Effects.createGl(id).also {
                it.create(gl)
                it.resize(WIDTH, HEIGHT)
            }
        }
        val settings = StageSettings().apply { this.theme = theme; density = WIDTH / 384f }
        var worst = 0.0
        SongSource(song).use { source ->
            source.act("seek", "40")
            repeat(SECONDS * FPS) { i ->
                val frame = source.next(AudioEngine.SAMPLE_RATE / FPS)
                for ((target, effect) in twins) effect.draw(frame, settings, target.framebuffer)
                if ((i + 1) % (2 * FPS) == 0) worst = max(worst, difference(screen, precise))
            }
        }
        assertEquals(Gl.NO_ERROR, gl.getError(), "$id em $theme")
        for ((target, effect) in twins) {
            effect.destroy()
            target.delete()
        }
        return worst
    }

    @Test
    fun `nada some por arredondamento nas cores da tela`() {
        val seen = EffectId.entries.filterNot(Effects::isShader).flatMap { id ->
            StageTheme.entries.map { theme -> "$id em $theme" to worst(id, theme) }
        }
        println(seen.joinToString("\n") { (scene, it) -> "$scene: até %.1f tons de diferença".format(it) })
        assertEquals(emptyList(), seen.filter { it.second > 12 })
    }

    companion object {
        private const val SONG = "songs/src/main/assets/songs/ea07-grao-de-areia.json"
        private const val WIDTH = 480
        private const val HEIGHT = 800
        private const val SIDE = 16
        private const val FPS = 30
        private const val SECONDS = 30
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
