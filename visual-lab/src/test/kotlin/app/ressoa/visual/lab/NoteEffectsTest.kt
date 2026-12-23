package app.ressoa.visual.lab

import app.ressoa.engine.SoundBank
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.FlashGuard
import app.ressoa.visual.GlEffect
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Lissajous, Cordas, Formas e Fogos na placa de vídeo, com o motor de verdade: o que se mede sem olhar. */
class NoteEffectsTest {
    private val effects = listOf(EffectId.LISSAJOUS, EffectId.STRINGS, EffectId.SHAPES, EffectId.FIREWORKS)

    private fun play(song: Song) = SongSource(song, SoundBank({ error("$it: as músicas de teste não usam gravações") }))

    private inner class Stage(id: EffectId, val theme: StageTheme, val width: Int, val height: Int) : AutoCloseable {
        val settings = StageSettings().apply { theme = this@Stage.theme; density = width / 411f }
        val effect: GlEffect = Effects.createGl(id).also { it.create(gl); it.resize(width, height) }
        private val target = RenderTexture(gl, width, height, Gl.RGBA8)
        private val grabber = FrameGrabber(gl, target)

        fun step(sound: SoundSource) = effect.draw(sound.next(STEP), settings, target.framebuffer)
        fun image() = grabber.image()

        override fun close() {
            effect.destroy()
            target.delete()
        }
    }

    @Test
    fun `quando o som para, tudo assenta e a tela descansa`() {
        for (id in effects) for (theme in StageTheme.entries) Stage(id, theme, 360, 780).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "18")
                repeat(4 * FPS) { stage.step(sound) }
                assertTrue(!stage.effect.resting, "$id diz que descansa no meio da música")
                sound.act("pause", null)
                var waited = 0
                while (!stage.effect.resting && waited < 15 * FPS) {
                    stage.step(sound)
                    waited++
                }
                assertTrue(stage.effect.resting, "$id $theme ainda se mexe 15 s depois da pausa")
                // Quem descansa para de ser desenhado: o último quadro precisa ser igual aos que viriam.
                val before = stage.image()
                repeat(FPS) { stage.step(sound) }
                val moved = different(before, stage.image())
                println("$id $theme descansa em ${waited / FPS} s; depois disso mudam ${"%.2f".format(moved * 100)}% dos pontos")
                assertTrue(moved < 0.01, "$id $theme descansou com ${moved * 100}% da tela ainda mudando")
            }
        }
    }

    @Test
    fun `nem o drop passa de tres claroes por segundo`() {
        for (id in effects) for (theme in StageTheme.entries) Stage(id, theme, 360, 780).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "16")
                val light = LightWatch()
                repeat(8 * FPS) {
                    stage.step(sound)
                    if (it > FPS) light.see(stage.image(), it.toDouble() / FPS)
                }
                println("$id $theme: no máximo ${light.worst} clarões em um segundo")
                assertTrue(light.worst <= FlashGuard.LIMIT, "$id $theme: ${light.worst} clarões em um segundo")
            }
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

    @Test
    fun `nota de faixa calada nao aparece`() {
        for (id in effects) for (theme in StageTheme.entries) {
            val open = melodyInk(id, theme, muted = false)
            val muted = melodyInk(id, theme, muted = true)
            println("$id $theme: cor da melodia em $open pontos; com a faixa calada, em $muted")
            assertTrue(open > 200, "$id $theme quase não mostra a melodia: $open pontos")
            assertTrue(muted < open * 0.01, "$id $theme mostra a faixa calada em $muted pontos")
        }
    }

    /** Pontos com a cor do Mi bemol da melodia, que fica do lado oposto do círculo de cores à do Lá do baixo. */
    private fun melodyInk(id: EffectId, theme: StageTheme, muted: Boolean): Int = Stage(id, theme, 360, 780).use { stage ->
        play(duet).use { sound ->
            if (muted) sound.act("mute", "0")
            var ink = 0
            repeat(4 * FPS) {
                stage.step(sound)
                if (it % 15 == 0) ink += stage.image().count { r, g, b -> g > b + 40 && g > r - 12 }
            }
            ink
        }
    }

    /** A meta vale para a tela inteira de um celular grande, 1440x3120, em uma RTX 3060. */
    @Test
    fun `cada quadro custa menos de quatro milissegundos`() {
        for (id in effects) for (theme in StageTheme.entries) Stage(id, theme, 1440, 3120).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "18")
                GpuClock().use { clock ->
                    repeat(4 * FPS) { clock.measure { stage.step(sound) } }
                    println("$id $theme: ${clock.summary()}")
                    assertTrue(clock.median < 4.0, "$id $theme: ${clock.summary()}")
                }
            }
        }
    }

    private val duet = Song(
        id = "teste-dueto",
        title = "Dueto",
        lengthTicks = 16 * Song.PPQ,
        tempos = listOf(TempoMark(0, 120.0)),
        tracks = listOf(
            Track(Role.MELODY, "synth-flute", List(8) { Note(it * 2 * Song.PPQ, Song.PPQ * 3 / 2, 75, 100) }),
            Track(Role.BASS, "bass-round", List(8) { Note(it * 2 * Song.PPQ, Song.PPQ * 3 / 2, 45, 100) }),
        ),
    )

    private inline fun BufferedImage.count(test: (Int, Int, Int) -> Boolean): Int {
        var found = 0
        for (y in 0 until height) for (x in 0 until width) {
            val c = getRGB(x, y)
            if (test(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF)) found++
        }
        return found
    }

    private fun different(a: BufferedImage, b: BufferedImage): Double {
        var changed = 0
        for (y in 0 until a.height) for (x in 0 until a.width) {
            if (abs((a.getRGB(x, y) shr 8 and 0xFF) - (b.getRGB(x, y) shr 8 and 0xFF)) > 6) changed++
        }
        return changed.toDouble() / (a.width * a.height)
    }

    /**
     * Conta clarões como as normas de acessibilidade: um quarto da tela que sobe 10% de luz ou mais e volta. Cada pedaço da tela é
     * acompanhado sozinho, e os que sobem quase juntos contam como um clarão só.
     */
    private class LightWatch {
        private val low = DoubleArray(CELLS) { 1.0 }
        private val high = DoubleArray(CELLS)
        private val rising = BooleanArray(CELLS)
        private val rose = DoubleArray(CELLS) { -9.0 }
        private val flashes = ArrayList<Double>()
        val worst get() = flashes.maxOfOrNull { start -> flashes.count { it >= start && it < start + 1.0 } } ?: 0

        fun see(image: BufferedImage, at: Double) {
            for (cell in 0 until CELLS) {
                val v = light(image, cell % COLUMNS, cell / COLUMNS)
                if (rising[cell]) {
                    high[cell] = maxOf(high[cell], v)
                    if (v <= high[cell] - 0.1) { rising[cell] = false; low[cell] = v }
                } else {
                    low[cell] = minOf(low[cell], v)
                    if (v >= low[cell] + 0.1) { rising[cell] = true; high[cell] = v; rose[cell] = at }
                }
            }
            val together = rose.count { at - it < 0.1 }
            if (together >= CELLS / 4 && (flashes.isEmpty() || at - flashes.last() > 0.1)) flashes += at
        }

        private fun light(image: BufferedImage, column: Int, row: Int): Double {
            val w = image.width / COLUMNS
            val h = image.height / ROWS
            var sum = 0.0
            var n = 0
            for (y in row * h until (row + 1) * h step 3) for (x in column * w until (column + 1) * w step 3) {
                val c = image.getRGB(x, y)
                sum += 0.2126 * LINEAR[c shr 16 and 0xFF] + 0.7152 * LINEAR[c shr 8 and 0xFF] + 0.0722 * LINEAR[c and 0xFF]
                n++
            }
            return sum / n
        }
    }

    companion object {
        private const val FPS = 60
        private const val STEP = 800
        private const val COLUMNS = 4
        private const val ROWS = 8
        private const val CELLS = COLUMNS * ROWS
        private val LINEAR = DoubleArray(256) { (it / 255.0).let { v -> if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) } }
        private lateinit var context: LabContext
        private lateinit var gl: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            gl = LabGl()
            println("placa: ${gl.getString(Gl.RENDERER)}")
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
