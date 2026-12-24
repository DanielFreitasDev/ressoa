package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.theory.Song
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import java.awt.image.BufferedImage
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Um celular quente ou ocupado entrega menos quadros. A 20 por segundo o fio do Rio já sumiu de vez, com todos os grãos, e o cone do
 * alto-falante já parou de bater: as duas contas só davam certo com passos curtos. A 60, nada disso aparecia.
 */
class SlowFramesTest {
    private val song = Song.decode(File(System.getProperty("ressoa.root"), "songs/src/main/assets/songs/ea16-motor-a-mil.json").readText())

    /** Quanto desenho há em cada faixa da tela, em média, durante três segundos do drop: a diferença de cada ponto para os vizinhos. */
    private fun detail(effect: EffectId, theme: StageTheme, fps: Int): DoubleArray {
        val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        val grabber = FrameGrabber(gl, target)
        val stage = LabStage(gl, effect, WIDTH, HEIGHT)
        val settings = StageSettings().apply { this.theme = theme; density = WIDTH / 411f }
        val sum = DoubleArray(BANDS)
        var seen = 0
        SongSource(song).use { source ->
            source.act("seek", "$DROP")
            repeat(4 * fps) { i ->
                stage.draw(source.next(AudioEngine.SAMPLE_RATE / fps), settings, (i + 1) * 1_000_000_000L / fps, target.framebuffer)
                if (i >= fps && i % (fps / 10) == 0) {
                    detail(grabber.image()).forEachIndexed { band, it -> sum[band] += it }
                    seen++
                }
            }
        }
        assertEquals(Gl.NO_ERROR, gl.getError(), "$effect em $theme")
        stage.destroy()
        target.delete()
        return DoubleArray(BANDS) { sum[it] / seen }
    }

    private fun detail(image: BufferedImage): DoubleArray {
        fun light(x: Int, y: Int) = image.getRGB(x, y).let { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) } / 3.0
        val sum = DoubleArray(BANDS)
        val points = IntArray(BANDS)
        for (y in 0 until HEIGHT - 1 step 2) for (x in 0 until WIDTH - 1 step 2) {
            val band = y * BANDS / HEIGHT
            sum[band] += abs(light(x, y) - light(x + 1, y)) + abs(light(x, y) - light(x, y + 1))
            points[band]++
        }
        return DoubleArray(BANDS) { sum[it] / points[it] }
    }

    @Test
    fun `com quadros atrasados cada efeito desenha o mesmo tanto`() {
        val seen = EffectId.entries.flatMap { id ->
            StageTheme.entries.map { theme -> Triple("$id em $theme", detail(id, theme, 60), detail(id, theme, 20)) }
        }
        fun DoubleArray.told() = joinToString(" ") { "%5.1f".format(it) }
        println(seen.joinToString("\n") { (scene, fast, slow) -> "$scene\n  a 60: ${fast.told()}\n  a 20: ${slow.told()}" })
        // Cada faixa responde por si: a chapa vazia, que não muda, esconderia na média da tela o que sumiu. As figuras de duas notas
        // diferentes ocupam alturas diferentes, e por isso só o total diz se um efeito desenha demais.
        val faded = seen.filter { (_, fast, slow) -> fast.indices.any { fast[it] > CROWDED && slow[it] < fast[it] * 0.7 } }
        val wild = seen.filter { (_, fast, slow) -> slow.sum() > fast.sum() * 1.4 }
        assertEquals(emptyList(), (faded + wild).map { it.first })
    }

    companion object {
        private const val WIDTH = 360
        private const val HEIGHT = 780
        private const val BANDS = 12

        /** Daqui para cima, a faixa tem mais do que a chapa escovada. */
        private const val CROWDED = 8.0

        /** O trecho mais batido do app: 175 batidas por minuto, com o bumbo e a caixa puxando os efeitos o tempo todo. */
        private const val DROP = 54.9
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
