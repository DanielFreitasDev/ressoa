package app.ressoa.visual.lab

import app.ressoa.engine.SoundBank
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.visual.Effects
import app.ressoa.visual.ShaderSource
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import org.jetbrains.skia.Color
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LabTest {
    private fun play(song: Song) = SongSource(song, SoundBank({ error("$it: as músicas de teste não usam gravações") }))

    private val shaders = Effects.all.filter { it.shader != null }

    /** A Skia compila a mesma linguagem do `RuntimeShader`; se passa aqui, abre no Android. */
    @Test
    fun `todo efeito em AGSL compila e desenha na Skia`() {
        assertTrue(shaders.isNotEmpty())
        for (entry in shaders) for (theme in StageTheme.entries) {
            val settings = StageSettings().apply { this.theme = theme; density = 0.5f }
            SkiaRunner(entry.shader!!()).use { runner ->
                Surface.makeRasterN32Premul(96, 208).use { surface ->
                    runner.update(SoundFrame(), settings, 96, 208, 1f)
                    runner.draw(surface.canvas, 96, 208)
                    val pixel = org.jetbrains.skia.Bitmap.makeFromImage(surface.makeImageSnapshot()).getColor(48, 104)
                    val plate = theme.plate
                    assertEquals(255, Color.getA(pixel))
                    assertTrue(abs(Color.getG(pixel) - Color.getG(plate)) < 60, "${entry.id} $theme em silêncio é $pixel, longe da placa")
                }
            }
        }
    }

    /** Aparelhos com Android 13 têm uma Skia mais antiga: fica fora do shader o que só versões novas aceitam. */
    @Test
    fun `os shaders em AGSL usam so o que o Android 13 conhece`() {
        val banned = Regex("""\b(uint|uvec\d|ivec\d|while|fwidth|dFdx|dFdy|texture|round|trunc|sinh|cosh|tanh|#define|#version|switch)\b""")
        for (entry in shaders) {
            val code = ShaderSource.agsl(entry.shader!!()).lines().joinToString("\n") { it.substringBefore("//") }
            assertEquals(null, banned.find(code)?.value, "${entry.id} usa algo que não existe no AGSL do Android 13")
        }
    }

    @Test
    fun `a musica eletronica entrega bumbo, subida e drop na hora certa`() {
        val source = play(TestSongs.electronic())
        val bar = 4 * 60.0 / 126
        var kicks = 0
        var before = 0f
        var topBuild = 0f
        var frame = source.next(400)
        while (frame.seconds < 11 * bar) {
            if (frame.beat > before + 0.2f && frame.seconds > 10 * bar) kicks++
            before = frame.beat
            topBuild = maxOf(topBuild, frame.build)
            val expected = when {
                frame.seconds < 2 * bar - 0.02 -> SectionKind.INTRO
                frame.seconds in 6 * bar + 0.02..10 * bar - 0.02 -> SectionKind.BUILD
                frame.seconds > 10 * bar + 0.02 -> SectionKind.DROP
                else -> frame.section
            }
            assertEquals(expected, frame.section, "em ${frame.seconds} s")
            frame = source.next(400)
        }
        assertEquals(4, kicks, "bumbos no primeiro compasso do drop")
        assertTrue(topBuild > 0.98f)
        assertTrue(frame.playing && frame.voiceCount > 3 && frame.level > 0.1f)
    }

    /**
     * O mesmo som, duas vezes: tocado pela partitura, que diz quando soa cada bumbo, e como arquivo, em que a batida só pode ser ouvida.
     * Onde não há bumbo, uma nota de baixo que entra sozinha também conta como batida; no meio deles, não pode.
     */
    @Test
    fun `a batida ouvida em um arquivo acerta os bumbos da partitura`() {
        for (id in listOf("ea05-subsolo", "ea09-olho-da-mata", "ea13-domingo-de-sol", "ea17-cidade-acesa")) {
            val song = Song.decode(File(System.getProperty("ressoa.root"), "songs/src/main/assets/songs/$id.json").readText())
            val sound = FloatArray(40 * 48_000 * 2)
            val kicks = SongSource(song).use { source ->
                source.act("seek", "45")
                beats(source, sound.size / STEP / 2) { i -> source.audio.copyInto(sound, i * STEP * 2) }
            }
            val heard = FileSource(sound).use { beats(it, sound.size / STEP / 2) {} }
            val found = kicks.count { kick -> heard.any { it - kick in -0.02..0.05 } }
            val between = heard.filter { at -> kicks.any { at - it in 0.0..0.5 } && kicks.any { it - at in 0.0..0.5 } }
            val extra = between.count { at -> kicks.none { at - it in -0.02..0.05 } }
            println("$id: ${kicks.size} bumbos, $found ouvidos, $extra batidas a mais")
            assertTrue(kicks.size > 30 && found > kicks.size * 0.95, "$id: só $found de ${kicks.size} bumbos")
            assertTrue(extra < kicks.size * 0.15, "$id: $extra batidas a mais entre ${kicks.size} bumbos")
        }
    }

    /** A hora de cada batida em [count] quadros, em segundos. */
    private fun beats(source: EngineSource, count: Int, each: (Int) -> Unit): List<Double> {
        val times = ArrayList<Double>()
        var before = -1
        for (i in 0 until count) {
            val now = source.next(STEP).beatCount
            if (before in 0..<now) times += i * STEP / 48_000.0
            before = now
            each(i)
        }
        return times
    }

    @Test
    fun `a musica calma tem tres camadas e termina em silencio`() {
        val song = TestSongs.calm()
        val source = play(song)
        val roles = HashSet<Any>()
        var frame = source.next(400)
        while (frame.seconds < song.seconds + 12) {
            for (i in 0 until frame.voiceCount) roles += frame.voices[i].role
            frame = source.next(400)
        }
        assertEquals(3, roles.size)
        assertEquals(0, frame.voiceCount)
        assertTrue(!frame.playing && frame.level < 0.01f)
    }

    private companion object {
        const val STEP = 400
    }
}
