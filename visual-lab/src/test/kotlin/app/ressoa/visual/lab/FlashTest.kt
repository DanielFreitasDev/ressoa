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

    /** O que se viu: os clarões, e quanto a luz de cada pedaço do palco muda em um décimo de segundo. */
    private class Seen(val light: LightWatch, val motion: Float)

    /** Olha [SECONDS] segundos do palco, a partir do rufo. [each] roda antes de cada quadro. */
    private fun watch(
        first: EffectId, theme: StageTheme, reduced: Boolean = false, each: (LabStage, SoundFrame, Long) -> Unit = { _, _, _ -> },
    ): Seen {
        val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        val grabber = FrameGrabber(gl, target)
        val stage = LabStage(gl, first, WIDTH, HEIGHT)
        val settings = StageSettings().apply { this.theme = theme; density = WIDTH / 411f; this.reduced = reduced }
        val light = LightWatch()
        val moves = ArrayList<Float>()
        var before = emptyList<Float>()
        SongSource(song).use { source ->
            source.act("seek", "$ROLL")
            repeat(SECONDS * FPS) { i ->
                val frame = source.next(AudioEngine.SAMPLE_RATE / FPS)
                val nanos = (i + 1) * 1_000_000_000L / FPS
                each(stage, frame, nanos)
                stage.draw(frame, settings, nanos, target.framebuffer)
                // No primeiro segundo o efeito ainda nasce, com a música já andando.
                if (i <= FPS) return@repeat
                val image = grabber.image()
                light.see(image, i.toDouble() / FPS)
                if (i % (FPS / 10) != 0) return@repeat
                val now = squares(image)
                if (before.isNotEmpty()) moves += apart(now, before)
                before = now
            }
        }
        assertEquals(Gl.NO_ERROR, gl.getError(), "$first em $theme")
        stage.destroy()
        target.delete()
        return Seen(light, moves.average().toFloat())
    }

    /** Brilho médio em quadrados de 12 pontos: um grão que troca de lugar com o vizinho não conta como movimento. */
    private fun squares(image: BufferedImage) = List(HEIGHT / SQUARE * (WIDTH / SQUARE)) { n ->
        val left = n % (WIDTH / SQUARE) * SQUARE
        val top = n / (WIDTH / SQUARE) * SQUARE
        (0 until SQUARE * SQUARE).sumOf { image.getRGB(left + it % SQUARE, top + it / SQUARE) shr 8 and 255 } / (SQUARE * SQUARE).toFloat()
    }

    @Test
    fun `nenhum efeito passa de tres claroes por segundo no rufo e no drop`() {
        val worst = EffectId.entries.flatMap { id -> StageTheme.entries.map { theme -> "$id em $theme" to watch(id, theme).light.worst } }
        println(worst.joinToString("\n") { (scene, count) -> "$scene: no máximo $count clarões em um segundo" })
        assertEquals(emptyList(), worst.filter { it.second > FlashGuard.LIMIT })
    }

    @Test
    fun `a troca de cena no drop tambem nao passa`() {
        for (theme in StageTheme.entries) {
            val scenes = LinkedHashSet<EffectId>()
            val worst = watch(EffectId.PLATE, theme) { stage, frame, nanos -> stage.direct(frame, nanos)?.let(scenes::add) }.light.worst
            println("$theme: $scenes, no máximo $worst clarões em um segundo")
            assertTrue(scenes.size > 1, "nenhuma troca aconteceu: $scenes")
            assertTrue(worst <= FlashGuard.LIMIT, "$theme, com $scenes: $worst clarões em um segundo")
        }
    }

    /** É o que os Ajustes prometem: "Menos movimento e nenhum clarão". */
    @Test
    fun `com efeitos reduzidos o palco se mexe menos e nao tem clarao`() {
        val wrong = ArrayList<String>()
        for (id in EffectId.entries) for (theme in StageTheme.entries) {
            val full = watch(id, theme)
            val calm = watch(id, theme, reduced = true)
            println(
                "$id em $theme: movimento de %.2f para %.2f, de até %d clarões por segundo para %d"
                    .format(full.motion, calm.motion, full.light.worst, calm.light.worst),
            )
            if (calm.light.worst > 0) wrong += "$id em $theme ainda tem clarão, aos ${calm.light.flashes} s"
            if (calm.motion > full.motion * 0.85f) wrong += "$id em $theme se mexe quase igual: ${full.motion} e ${calm.motion}"
        }
        assertEquals(emptyList(), wrong)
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
        private const val SQUARE = 12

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
