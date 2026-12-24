package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.visual.EffectId
import app.ressoa.visual.SoundFrame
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
import kotlin.test.assertTrue

/**
 * O palco em silêncio: antes do primeiro som e com a música em pausa. É o que se vê ao abrir o app, e três efeitos já ficaram vazios
 * ou bagunçados justo aí, porque ninguém olha um efeito parado. As áreas cobertas são as da tela Frequência no celular.
 */
class RestTest {
    private inner class Scene(id: EffectId, theme: StageTheme) : AutoCloseable {
        private val settings = StageSettings().apply {
            this.theme = theme
            density = WIDTH / 411f
            floatArrayOf(0f, TOP, WIDTH.toFloat(), PANEL).copyInto(focus)
            covers.forEachIndexed { i, it -> it.copyInto(covered[i]) }
            coveredCount = covers.size
        }
        private val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        private val grabber = FrameGrabber(gl, target)
        private val stage = LabStage(gl, id, WIDTH, HEIGHT)
        private var nanos = 0L

        private fun draw(frame: SoundFrame) {
            nanos += 1_000_000_000L / FPS
            stage.draw(frame, settings, nanos, target.framebuffer)
            assertEquals(Gl.NO_ERROR, gl.getError())
        }

        /** [seconds] em silêncio, com o número [hz] na tela. */
        fun wait(seconds: Int, hz: Double = 60.0): BufferedImage {
            repeat(seconds * FPS) {
                draw(SoundFrame().apply {
                    delta = 1f / FPS
                    idleHz = hz
                })
            }
            return grabber.image()
        }

        fun play(source: SoundSource, seconds: Int): BufferedImage {
            repeat(seconds * FPS) { draw(source.next(AudioEngine.SAMPLE_RATE / FPS)) }
            return grabber.image()
        }

        /** Um painel que sobe até [top], ou volta. */
        fun panel(top: Float) {
            settings.focus[3] = top
            settings.covered[covers.lastIndex][1] = top
        }

        override fun close() {
            stage.destroy()
            target.delete()
        }
    }

    /** Parte de um retângulo com matéria por cima da placa: pontos bem mais claros ou mais escuros do que os vizinhos. */
    private fun matter(image: BufferedImage, area: FloatArray): Float {
        var found = 0
        var all = 0
        for (y in area[1].toInt() + NEAR until area[3].toInt() - NEAR) for (x in area[0].toInt() + NEAR until area[2].toInt() - NEAR) {
            val around = light(image, x - NEAR, y) + light(image, x + NEAR, y) + light(image, x, y - NEAR) + light(image, x, y + NEAR)
            if (abs(light(image, x, y) * 4 - around) > CONTRAST * 4) found++
            all++
        }
        return found / all.toFloat()
    }

    /** Onde estão as letras de uma área coberta: a tela pede [MARGIN] a mais em volta delas, menos do lado que encosta na borda. */
    private fun text(cover: FloatArray) = floatArrayOf(
        if (cover[0] > 0) cover[0] + MARGIN else 0f, if (cover[1] > 0) cover[1] + MARGIN else 0f,
        if (cover[2] < WIDTH) cover[2] - MARGIN else cover[2], if (cover[3] < HEIGHT) cover[3] - MARGIN else cover[3],
    )

    private fun light(image: BufferedImage, x: Int, y: Int): Int {
        val p = image.getRGB(x, y)
        return ((p shr 16 and 255) + 2 * (p shr 8 and 255) + (p and 255)) / 4
    }

    @Test
    fun `nenhum efeito deixa o palco vazio, antes do primeiro som ou em pausa`() {
        val stage = floatArrayOf(0f, TOP, WIDTH.toFloat(), PANEL)
        val empty = ArrayList<String>()
        for (id in EffectId.entries) for (theme in StageTheme.entries) Scene(id, theme).use { scene ->
            val before = matter(scene.wait(4), stage)
            val after = SongSource(TestSongs.calm(), SoundBank({ error("$it: as músicas de teste não usam gravações") })).use { song ->
                scene.play(song, 4)
                song.act("pause", null)
                matter(scene.play(song, 10), stage)
            }
            println("$id $theme: matéria em %.2f%% do palco antes do som e em %.2f%% na pausa".format(before * 100, after * 100))
            if (before < SOME) empty += "$id $theme antes do som: $before"
            if (after < SOME) empty += "$id $theme na pausa: $after"
        }
        assertEquals(emptyList(), empty)
    }

    @Test
    fun `em silencio nada passa por tras do titulo, dos icones e do painel`() {
        val dirty = ArrayList<String>()
        for (id in EffectId.entries) for (theme in StageTheme.entries) for (hz in listOf(60.0, 220.0, 1500.0)) {
            Scene(id, theme).use { scene ->
                val image = scene.wait(3, hz)
                val worst = covers.maxOf { matter(image, text(it)) }
                println("$id $theme, $hz Hz: no máximo %.3f%% de matéria sob o texto".format(worst * 100))
                if (worst > CLEAN) dirty += "$id $theme, $hz Hz: $worst"
            }
        }
        assertEquals(emptyList(), dirty)
    }

    @Test
    fun `depois da musica, a areia de Formas volta para o gabarito`() {
        for (theme in StageTheme.entries) Scene(EffectId.SHAPES, theme).use { scene ->
            val fresh = blocks(scene.wait(4))
            SongSource(TestSongs.electronic(), SoundBank({ error("$it: as músicas de teste não usam gravações") })).use { song ->
                song.act("seek", "18")
                val playing = blocks(scene.play(song, 4))
                song.act("pause", null)
                val rested = blocks(scene.play(song, 10))
                val (moved, left) = apart(fresh, playing) to apart(fresh, rested)
                println("$theme: longe do gabarito %.2f com a música e %.2f na pausa".format(moved, left))
                assertTrue(left < moved * 0.35f, "$theme: a areia não volta para o gabarito: $left na pausa, $moved com a música")
            }
        }
    }

    @Test
    fun `um segundo depois do som, o Osciloscopio e so a linha`() {
        for (theme in StageTheme.entries) for (hz in listOf(110, 440, 1500)) Scene(EffectId.SCOPE, theme).use { scene ->
            // Fora da faixa da linha, em cima e embaixo.
            fun away(image: BufferedImage, panel: Float) = ((TOP + panel) / 2).let { line ->
                max(
                    matter(image, floatArrayOf(0f, TOP, WIDTH.toFloat(), line - AROUND)),
                    matter(image, floatArrayOf(0f, line + AROUND, WIDTH.toFloat(), panel)),
                )
            }
            ToneSource().use { tone ->
                tone.act("hz", "$hz")
                tone.act("play", null)
                val playing = away(scene.play(tone, 3), PANEL)
                tone.act("stop", null)
                val after = away(scene.play(tone, 1), PANEL)
                scene.panel(OPEN)
                val opened = away(scene.play(tone, 1), OPEN)
                scene.panel(PANEL)
                val closed = away(scene.play(tone, 1), PANEL)
                println("$theme, $hz Hz: fora da linha %.4f tocando, %.4f um segundo depois, %.4f com o painel aberto e %.4f fechado"
                    .format(playing, after, opened, closed))
                assertTrue(playing > 0.01f, "a onda não saiu da linha: $playing")
                for (left in listOf(after, opened, closed)) assertTrue(left < CLEAN, "$theme, $hz Hz: a onda antiga ficou na placa: $left")
            }
        }
    }

    @Test
    fun `o Alto-falante comeca no mesmo repouso que tem depois do som`() {
        for (theme in StageTheme.entries) Scene(EffectId.SPEAKER, theme).use { scene ->
            val stage = floatArrayOf(0f, TOP, WIDTH.toFloat(), PANEL)
            val before = matter(scene.wait(2), stage)
            ToneSource().use { tone ->
                tone.act("hz", "440")
                tone.act("play", null)
                scene.play(tone, 3)
                tone.act("stop", null)
                val after = matter(scene.play(tone, 8), stage)
                println("$theme: matéria em %.3f do palco antes do som e em %.3f depois".format(before, after))
                assertTrue(before < after * 1.3f, "$theme: antes do som a areia está mais espalhada do que depois: $before contra $after")
            }
        }
    }

    @Test
    fun `dois segundos depois do som a areia esta tao limpa quanto antes dele`() {
        val dirty = ArrayList<String>()
        for (id in listOf(EffectId.PLATE, EffectId.SPEAKER)) for (theme in StageTheme.entries) for (hz in listOf(55, 220, 440)) {
            Scene(id, theme).use { scene ->
                val stage = floatArrayOf(0f, TOP, WIDTH.toFloat(), PANEL)
                val before = matter(scene.wait(2, hz.toDouble()), stage)
                ToneSource().use { tone ->
                    tone.act("hz", "$hz")
                    tone.act("play", null)
                    scene.play(tone, 3)
                    tone.act("stop", null)
                    val after = matter(scene.play(tone, 2), stage)
                    println("$id $theme, $hz Hz: matéria em %.4f antes do som e em %.4f dois segundos depois".format(before, after))
                    if (after > before * 1.1f) dirty += "$id $theme, $hz Hz: $before antes, $after depois"
                }
            }
        }
        assertEquals(emptyList(), dirty)
    }

    /** Brilho médio em quadrados de 9 pontos: os grãos trocam de lugar entre si, e o desenho é o mesmo. */
    private fun blocks(image: BufferedImage) = List((PANEL / BLOCK).toInt()) { row ->
        List(WIDTH / BLOCK) { column ->
            val points = BLOCK * BLOCK
            (0 until points).sumOf { light(image, column * BLOCK + it % BLOCK, row * BLOCK + it / BLOCK) } / points.toFloat()
        }
    }.flatten()

    private fun apart(a: List<Float>, b: List<Float>) = a.indices.sumOf { abs(a[it] - b[it]).toDouble() }.toFloat() / a.size

    companion object {
        private const val FPS = 60
        private const val WIDTH = 540
        private const val HEIGHT = 1170

        /** Onde acabam os ícones e onde começa o painel. */
        private const val TOP = 115f
        private const val PANEL = 578f

        /** Onde o painel começa quando está aberto. */
        private const val OPEN = 330f

        /** Meia altura da faixa em volta da linha em que a areia do Osciloscópio pode descansar. */
        private const val AROUND = 60f
        private val covers = listOf(
            floatArrayOf(0f, 0f, 150f, 102f), floatArrayOf(248f, 0f, WIDTH.toFloat(), TOP),
            floatArrayOf(0f, PANEL, WIDTH.toFloat(), HEIGHT.toFloat()),
        )

        /** Os 8 dp de `Modifier.stageClear`, em um celular de 384 dp. */
        private const val MARGIN = 8 * WIDTH / 384f
        private const val NEAR = 2
        private const val CONTRAST = 14
        private const val BLOCK = 9
        private const val SOME = 0.004f
        private const val CLEAN = 0.002f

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
