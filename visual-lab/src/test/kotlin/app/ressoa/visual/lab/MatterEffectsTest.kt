package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.FlashGuard
import app.ressoa.visual.LinearColor
import app.ressoa.visual.Oklch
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
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Placa, Osciloscópio, Água e Alto-falante na placa de vídeo, com o motor de verdade. */
class MatterEffectsTest {
    private val effects = listOf(EffectId.PLATE, EffectId.SCOPE, EffectId.WATER, EffectId.SPEAKER)

    private fun play(song: Song) = SongSource(song, SoundBank({ error("$it: as músicas de teste não usam gravações") }))

    private inner class Scene(id: EffectId, theme: StageTheme, width: Int = 270, height: Int = 585) : AutoCloseable {
        val settings = StageSettings().apply {
            this.theme = theme
            density = width / 411f
        }
        private val target = RenderTexture(gl, width, height, Gl.RGBA8)
        private val grabber = FrameGrabber(gl, target)
        private val stage = LabStage(gl, id, width, height)
        private var nanos = 0L
        val resting get() = stage.resting

        fun draw(frame: SoundFrame) {
            nanos += 1_000_000_000L / FPS
            stage.draw(frame, settings, nanos, target.framebuffer)
            assertEquals(Gl.NO_ERROR, gl.getError())
        }

        fun run(source: SoundSource, seconds: Double, each: () -> Unit = {}) = repeat((seconds * FPS).toInt()) {
            draw(source.next(STEP))
            each()
        }

        fun image() = grabber.image()

        override fun close() {
            stage.destroy()
            target.delete()
        }
    }

    private fun light(image: BufferedImage): Float {
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        return pixels.sumOf { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) } / (pixels.size * 765f)
    }

    /** Parte da tela em que as duas imagens são claramente diferentes. */
    private fun different(a: BufferedImage, b: BufferedImage): Float {
        val p = a.getRGB(0, 0, a.width, a.height, null, 0, a.width)
        val q = b.getRGB(0, 0, b.width, b.height, null, 0, b.width)
        return p.indices.count { i -> (0..16 step 8).any { abs((p[i] shr it and 255) - (q[i] shr it and 255)) > 24 } } / p.size.toFloat()
    }

    @Test
    fun `assenta e fica parado quando o som acaba`() {
        for (id in effects) for (theme in StageTheme.entries) play(TestSongs.electronic()).use { source ->
            Scene(id, theme).use { scene ->
                source.act("seek", "18")
                scene.run(source, 3.0)
                assertTrue(!scene.resting, "$id dorme com a música tocando")
                source.act("pause", null)
                scene.run(source, 14.0)
                assertTrue(scene.resting, "$id em $theme não assenta depois da pausa")
                val before = scene.image()
                scene.run(source, 1.0)
                assertTrue(different(before, scene.image()) < 0.002f, "$id em $theme se mexe em silêncio")
            }
        }
    }

    /** Parte de cada linha da tela com areia por cima: onde ela difere da placa vazia. */
    private fun sand(image: BufferedImage, empty: BufferedImage) = List(image.height) { y ->
        (0 until image.width).count { x ->
            val p = image.getRGB(x, y)
            val q = empty.getRGB(x, y)
            abs((p shr 8 and 255) - (q shr 8 and 255)) > 12
        } / image.width.toFloat()
    }

    @Test
    fun `um painel que abre em silencio nao amontoa a areia na borda e fechar devolve a figura`() {
        for (theme in StageTheme.entries) for (hz in listOf(60.0, 220.0, 1500.0)) Scene(EffectId.PLATE, theme).use { scene ->
            fun panel(top: Int) = scene.settings.run {
                floatArrayOf(0f, 0f, 270f, top.toFloat()).copyInto(focus)
                floatArrayOf(0f, top.toFloat(), 270f, 585f).copyInto(covered[0])
                coveredCount = 1
            }
            fun wait(idle: Double): BufferedImage {
                repeat(FPS) { scene.draw(SoundFrame().apply { delta = 1f / FPS; idleHz = idle }) }
                return scene.image()
            }
            panel(top = 190)
            val empty = wait(idle = 0.0)
            panel(top = 330)
            val before = wait(hz)
            panel(top = 190)
            val rows = sand(wait(hz), empty)
            val stage = rows.subList(20, 140).average()
            // A areia pode parar um pouco para dentro do painel, e era ali que ela se amontoava.
            val edge = (140..225 step 5).maxOf { rows.subList(it, it + 10).average() }
            val under = rows.subList(240, 585).average()
            println("$theme, $hz Hz: areia em %.3f do palco, %.3f na borda, %.4f sob o painel".format(stage, edge, under))
            assertTrue(stage in 0.05..0.85, "o palco ficou sem areia, ou ela o cobriu inteiro: $stage")
            assertTrue(edge < stage * 2, "a areia varrida virou uma prateleira na borda do painel: $edge contra $stage")
            assertTrue(under < 0.001, "sobrou areia sob o texto")

            panel(top = 330)
            assertTrue(different(before, wait(hz)) < 0.001f, "fechar o painel não devolve a figura")
        }
    }

    @Test
    fun `nem o drop passa de tres claroes por segundo`() {
        for (id in effects) for (theme in StageTheme.entries) play(TestSongs.electronic()).use { source ->
            Scene(id, theme).use { scene ->
                source.act("seek", "15")
                val level = ArrayList<Float>()
                scene.run(source, 6.5) { level += light(scene.image()) }
                val found = flashes(level)
                val worst = found.maxOfOrNull { a -> found.count { it - a in 0 until FPS } } ?: 0
                assertTrue(worst <= FlashGuard.LIMIT, "$id em $theme: $worst clarões em um segundo")
            }
        }
    }

    /** Subidas de 10% ou mais da luz da tela inteira. */
    private fun flashes(light: List<Float>): List<Int> {
        val out = ArrayList<Int>()
        var low = light.first()
        var high = low
        var rising = false
        light.forEachIndexed { i, v ->
            if (rising) {
                high = max(high, v)
                if (v <= high - 0.1f) { rising = false; low = v }
            } else {
                low = minOf(low, v)
                if (v >= low + 0.1f) { rising = true; high = v; out += i }
            }
        }
        return out
    }

    /** Saturação e matiz. Dividida pela luz, a saturação não muda com a sombra. */
    private class Hue(color: LinearColor) {
        val saturation: Double
        val turn: Double

        init {
            val (light, chroma, hue) = Oklch.fromLinear(color)
            saturation = chroma / max(light, 0.15)
            turn = hue
        }

        fun near(other: Hue, degrees: Double) = abs(((turn - other.turn) % 360 + 540) % 360 - 180) < degrees
    }

    private fun hues(image: BufferedImage): List<Hue> {
        fun linear(v: Int) = (v / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
        return image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
            .map { Hue(LinearColor(linear(it shr 16 and 255), linear(it shr 8 and 255), linear(it and 255))) }
    }

    @Test
    fun `de Si para Mi a areia so mostra as duas cores`() {
        for (id in effects - EffectId.WATER) for (theme in StageTheme.entries) ToneSource().use { tone ->
            Scene(id, theme, 540, 1170).use { scene ->
                // Um ponto da tela cobre mais de um grão: ali ele pode ter a mistura direta das duas cores, e nada mais vivo.
                // A areia guarda um pouco da cor dela mesma.
                val path = List(21) { Hue(theme.frequency(SI).mix(theme.frequency(MI), it / 20f).mix(theme.grainColor, 0.1f)) }
                val (from, to) = path.first() to path.last()
                tone.act("hz", "$SI")
                tone.act("play", null)
                scene.run(tone, 1.5)
                tone.act("hz", "$MI")
                var third = 0.0
                var together = 0.0
                var last = 0.0
                repeat(30) {
                    scene.draw(tone.next(STEP))
                    val strong = hues(scene.image()).filter { it.saturation > 0.5 * min(from.saturation, to.saturation) }
                    fun part(test: (Hue) -> Boolean) = strong.count(test) / strong.size.toDouble()
                    val old = part { it.near(from, SAME) }
                    last = part { it.near(to, SAME) }
                    together = max(together, min(old, last))
                    third = max(third, part { p ->
                        !p.near(from, SAME) && !p.near(to, SAME) && path.none { p.near(it, 8.0) && p.saturation < it.saturation * 1.2 }
                    })
                }
                println(
                    "$id em $theme: no máximo %.3f de uma terceira cor, as duas juntas em %.2f, a nova no fim em %.2f"
                        .format(third, together, last),
                )
                assertTrue(third < 0.02, "$id em $theme mostra uma cor que não é de nenhuma das notas: $third")
                assertTrue(together > 0.15, "$id em $theme troca tudo de uma vez, ou passa pelo cinza: $together")
                assertTrue(last > 0.97, "$id em $theme não chegou à cor nova: $last")
            }
        }
    }

    /** Um acorde grave que dura oito segundos, sem nenhuma batida. */
    private val chord = Song(
        id = "teste-sustentado",
        title = "Sustentado",
        lengthTicks = 16 * Song.PPQ,
        tempos = listOf(TempoMark(0, 120.0)),
        tracks = listOf(Track(Role.PAD, "organ", listOf(33, 45, 52, 57).map { Note(0, 16 * Song.PPQ, it, 110) })),
    )

    @Test
    fun `o cone nao para em um acorde sustentado`() {
        play(chord).use { source ->
            Scene(EffectId.SPEAKER, StageTheme.LIGHT).use { scene ->
                scene.run(source, 3.0)
                var before = scene.image()
                val moved = List(8) {
                    scene.run(source, 0.3)
                    val now = scene.image()
                    different(before, now).also { before = now }
                }
                println("o cone mudou ${moved.map { "%.3f".format(it) }} da tela a cada 0,3 s")
                assertTrue(moved.average() > 0.02, "o cone quase não se mexe: $moved")
            }
        }
    }

    @Test
    fun `cada quadro cabe no tempo e a qualidade menor custa menos`() {
        for (id in effects) {
            // As duas desenham o mesmo quadro, uma atrás da outra: outro programa na placa atrasa as duas igual.
            val scenes = listOf(1f, 0.3f).map { quality ->
                // Um efeito em AGSL alivia por fora: o celular o desenha em uma tela menor e estica (`ShaderLayer`).
                val scale = if (Effects.isShader(id)) 0.4f + 0.6f * quality else 1f
                val scene = Scene(id, StageTheme.LIGHT, (1440 * scale).toInt(), (3120 * scale).toInt())
                scene.apply { settings.quality = quality } to GpuClock()
            }
            play(TestSongs.electronic()).use { source ->
                source.act("seek", "18")
                repeat(180) {
                    val frame = source.next(STEP)
                    for ((scene, clock) in scenes) clock.measure { scene.draw(frame) }
                }
            }
            val spent = scenes.map { (scene, clock) -> clock.median.also { clock.close(); scene.close() } }
            println("$id: %.2f ms inteiro, %.2f ms no mínimo".format(spent[0], spent[1]))
            assertTrue(spent[0] < 4.0, "$id leva ${spent[0]} ms por quadro")
            assertTrue(spent[1] < spent[0] * 0.92, "$id não alivia com a qualidade menor: $spent")
        }
    }

    companion object {
        private const val FPS = 60
        private const val STEP = AudioEngine.SAMPLE_RATE / FPS

        /** Até quantos graus do círculo a luz e a sombra desviam a cor de um grão. */
        private const val SAME = 25.0
        private const val SI = 493.88
        private const val MI = 659.26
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
