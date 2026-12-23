package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SongCompiler
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.visual.ConstellationEffect
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.GlEffect
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Rio de notas, Aurora, Dunas e Constelação, desenhados na placa de vídeo com o motor de verdade. */
class MusicEffectsTest {
    private val effects = listOf(EffectId.RIVER, EffectId.AURORA, EffectId.DUNES, EffectId.CONSTELLATION)

    private fun play(song: Song) = SongSource(song, SoundBank({ error("$it: as músicas de teste não usam gravações") }))

    private inner class Scene(val gl: Gl, id: EffectId, theme: StageTheme = StageTheme.DARK, val width: Int = 270, val height: Int = 585) {
        val settings = StageSettings().apply {
            this.theme = theme
            density = width / 411f
        }
        val target = RenderTexture(gl, width, height, Gl.RGBA8)
        val grabber = FrameGrabber(gl, target)
        val effect: GlEffect = Effects.createGl(id).also {
            it.create(gl)
            it.resize(width, height)
        }

        fun draw(frame: SoundFrame) {
            effect.draw(frame, settings, target.framebuffer)
            assertEquals(Gl.NO_ERROR, gl.getError())
        }

        /** Desenha [seconds] de [source] e entrega cada quadro a [each]. */
        fun run(source: SoundSource, seconds: Double, fps: Int = 60, each: (SoundFrame) -> Unit = {}) {
            repeat((seconds * fps).toInt()) {
                val frame = source.next(AudioEngine.SAMPLE_RATE / fps)
                draw(frame)
                each(frame)
            }
        }

        fun close() {
            effect.destroy()
            target.delete()
        }
    }

    private fun onGpu(body: (Gl) -> Unit) = body(gl)

    private fun light(image: BufferedImage): Float {
        var sum = 0L
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        for (p in pixels) sum += (p shr 16 and 255) + (p shr 8 and 255) + (p and 255)
        return sum / (pixels.size * 765f)
    }

    /** Parte da tela em que as duas imagens são claramente diferentes. */
    private fun different(a: BufferedImage, b: BufferedImage): Float {
        val p = a.getRGB(0, 0, a.width, a.height, null, 0, a.width)
        val q = b.getRGB(0, 0, b.width, b.height, null, 0, b.width)
        return p.indices.count { i -> (0..16 step 8).any { abs((p[i] shr it and 255) - (q[i] shr it and 255)) > 24 } } / p.size.toFloat()
    }

    @Test
    fun `assenta e fica parado quando o som acaba`() = onGpu { gl ->
        for (id in effects) play(TestSongs.calm()).use { source ->
            val scene = Scene(gl, id)
            scene.run(source, 3.0)
            assertTrue(!scene.effect.resting, "$id dorme com a música tocando")
            source.act("pause", null)
            scene.run(source, 14.0)
            assertTrue(scene.effect.resting, "$id não assenta depois da pausa")
            val before = scene.grabber.image()
            scene.run(source, 1.0)
            assertTrue(different(before, scene.grabber.image()) < 0.002f, "$id se mexe em silêncio")
            scene.close()
        }
    }

    @Test
    fun `nao passa de tres claroes por segundo`() = onGpu { gl ->
        for (id in effects) for (theme in StageTheme.entries) play(TestSongs.electronic()).use { source ->
            val scene = Scene(gl, id, theme)
            val fps = 60
            val level = ArrayList<Float>()
            // Do fim da subida ao meio do drop, onde tudo bate mais forte.
            source.act("seek", "15")
            scene.run(source, 6.5, fps) { level += light(scene.grabber.image()) }
            val found = flashes(level)
            val worst = found.maxOfOrNull { a -> found.count { it - a in 0 until fps } } ?: 0
            assertTrue(worst <= 3, "$id em $theme: $worst clarões em um segundo")
            scene.close()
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

    @Test
    fun `nota de faixa calada nao aparece no rio nem no ceu`() = onGpu { gl ->
        val song = TestSongs.calm()
        val melody = song.tracks.indexOfFirst { it.role == Role.MELODY }
        fun picture(id: EffectId, muted: List<Int>): BufferedImage = play(song).use { source ->
            muted.forEach { source.act("mute", "$it") }
            val scene = Scene(gl, id)
            scene.run(source, 6.0)
            scene.grabber.image().also { scene.close() }
        }
        val empty = picture(EffectId.RIVER, song.tracks.indices.toList())
        val full = picture(EffectId.RIVER, emptyList())
        val without = picture(EffectId.RIVER, listOf(melody))
        val onlyMelody = picture(EffectId.RIVER, song.tracks.indices - melody)
        assertTrue(different(full, empty) > 0.04f, "o rio com notas quase não difere do vazio")
        assertTrue(different(onlyMelody, empty) > 0.004f)
        assertTrue(different(without, full) > 0.004f)

        // Sem faixa nenhuma, o rio é só a placa e o fio: o mesmo de antes de a música começar.
        val still = Scene(gl, EffectId.RIVER)
        still.draw(SoundFrame())
        assertTrue(different(empty, still.grabber.image()) < 0.02f, "sobrou nota de faixa calada")
        still.close()

        // Com tudo calado o céu fica como estava antes de a música começar. Só com a melodia, as estrelas e os fios acendem.
        val dark = Scene(gl, EffectId.CONSTELLATION)
        play(song).use { source ->
            source.act("pause", null)
            dark.run(source, 1.0)
        }
        val before = dark.grabber.image()
        dark.close()
        val unlit = picture(EffectId.CONSTELLATION, song.tracks.indices.toList())
        val lit = picture(EffectId.CONSTELLATION, song.tracks.indices - melody)
        assertTrue(different(lit, before) > 0.004f, "o céu não acende com a melodia")
        assertTrue(different(unlit, before) < 0.001f, "nota de faixa calada apareceu no céu")
    }

    /** Quanto da tela muda, em média, a cada quarto de segundo. */
    private fun Scene.motion(source: SoundSource, seconds: Double): Float {
        var before = grabber.image()
        var sum = 0f
        val steps = (seconds * 4).toInt()
        repeat(steps) {
            run(source, 0.25)
            val now = grabber.image()
            sum += different(before, now)
            before = now
        }
        return sum / steps
    }

    @Test
    fun `o ceu responde a uma nota so e a musica com a melodia calada`() = onGpu { gl ->
        for (theme in StageTheme.entries) {
            val alone = Scene(gl, EffectId.CONSTELLATION, theme)
            val one = ToneSource().use { source ->
                source.act("hz", "220")
                alone.run(source, 0.5)
                val empty = alone.grabber.image()
                source.act("play", null)
                alone.run(source, 1.5)
                assertTrue(different(empty, alone.grabber.image()) > 0.015f, "$theme: uma nota quase não acende o céu")
                alone.motion(source, 2.0)
            }
            alone.close()
            val song = TestSongs.calm()
            val muted = play(song).use { source ->
                source.act("mute", "${song.tracks.indexOfFirst { it.role == Role.MELODY }}")
                val scene = Scene(gl, EffectId.CONSTELLATION, theme)
                scene.run(source, 2.0)
                scene.motion(source, 3.0).also { scene.close() }
            }
            println("céu $theme: muda %.1f%% com uma nota e %.1f%% sem a melodia".format(one * 100, muted * 100))
            assertTrue(one > 0.004f, "$theme: com uma nota o céu fica parado: $one")
            assertTrue(muted > 0.008f, "$theme: sem a melodia o céu fica parado: $muted")
        }
    }

    @Test
    fun `as dunas copiam o som no primeiro segundo`() = onGpu { gl ->
        for (theme in StageTheme.entries) play(TestSongs.calm()).use { source ->
            source.act("pause", null)
            val scene = Scene(gl, EffectId.DUNES, theme)
            scene.run(source, 0.2)
            val asleep = scene.grabber.image()
            source.act("play", null)
            scene.run(source, 1.2)
            val awake = different(asleep, scene.grabber.image())
            println("dunas $theme: %.0f%% da tela mudou em 1,2 s".format(awake * 100))
            assertTrue(awake > 0.77f, "$theme: só ${awake * 100}% da tela respondeu ao som")
            scene.close()
        }
    }

    @Test
    fun `cada musica comeca com as dobras dela na aurora`() = onGpu { gl ->
        val (one, other) = listOf("uma", "outra").map { id ->
            play(TestSongs.calm().copy(id = id)).use { source ->
                val scene = Scene(gl, EffectId.AURORA)
                scene.run(source, 2.0)
                scene.grabber.image().also { scene.close() }
            }
        }
        assertTrue(different(one, other) > 0.05f, "duas músicas começam com o mesmo véu")
    }

    @Test
    fun `nenhuma cor aparece no rio antes de a nota soar`() = onGpu { gl ->
        val beat = Song.PPQ
        val song = TestSongs.calm().let { calm ->
            val bass = calm.tracks.first { it.role == Role.BASS }
            val melody = calm.tracks.first { it.role == Role.MELODY }
            // A nota aguda já soa: no silêncio o rio inteiro perde a cor, e a gota adiantada não apareceria.
            calm.copy(
                id = "teste-espera",
                tracks = listOf(
                    melody.copy(notes = listOf(Note(0, 8 * beat, 88, 100))),
                    bass.copy(notes = listOf(Note(4 * beat, 4 * beat, 45, 110))),
                ),
            )
        }
        play(song).use { source ->
            val scene = Scene(gl, EffectId.RIVER)
            val starts = 4 * 60 / 76.0
            var early = 0
            // Do momento em que a gota encosta no fio até dois quadros antes do som.
            scene.run(source, starts - 0.4)
            repeat(21) {
                scene.run(source, 1 / 60.0)
                early = max(early, colored(scene.grabber.image(), scene.width * 2 / 5))
            }
            scene.run(source, 0.5)
            val playing = colored(scene.grabber.image(), scene.width * 2 / 5)
            println("rio: $early pontos coloridos antes da nota e $playing com ela")
            assertTrue(playing > 200, "a nota quase não tem cor: $playing pontos")
            assertTrue(early < playing * 0.02, "$early pontos já tinham cor antes da nota")
            scene.close()
        }
    }

    /** Quantos pontos têm cor nas primeiras [width] colunas, onde fica o grave. */
    private fun colored(image: BufferedImage, width: Int): Int =
        image.getRGB(0, 0, width, image.height, null, 0, width).count { p ->
            val parts = intArrayOf(p shr 16 and 255, p shr 8 and 255, p and 255)
            parts.max() - parts.min() > 40
        }

    @Test
    fun `cada quadro cabe no tempo e a qualidade menor custa menos`() = onGpu { gl ->
        for (id in effects) {
            // As duas desenham o mesmo quadro, uma atrás da outra: outro programa na placa atrasa as duas igual.
            val scenes = listOf(1f, 0.3f).map { quality ->
                Scene(gl, id, width = 1440, height = 3120).apply { settings.quality = quality } to GpuClock()
            }
            play(TestSongs.electronic()).use { source ->
                source.act("seek", "18")
                repeat(180) {
                    val frame = source.next(AudioEngine.SAMPLE_RATE / 60)
                    for ((scene, clock) in scenes) clock.measure { scene.draw(frame) }
                }
            }
            val spent = scenes.map { (scene, clock) -> clock.median.also { clock.close(); scene.close() } }
            println("$id: %.2f ms inteiro, %.2f ms no mínimo".format(spent[0], spent[1]))
            assertTrue(spent[0] < 4.0, "$id leva ${spent[0]} ms por quadro")
            assertTrue(spent[1] < spent[0] * 0.92, "$id não alivia com a qualidade menor: $spent")
        }
    }

    @Test
    fun `o retrato e sempre o mesmo para a mesma musica e diferente entre musicas`() = onGpu { gl ->
        fun portrait(song: Song, width: Int, height: Int): BufferedImage {
            val target = RenderTexture(gl, width, height, Gl.RGBA8)
            val score = SongCompiler.compile(song).score
            ConstellationEffect.portrait(gl, score, StageTheme.DARK, width, height, width / 411f, target.framebuffer)
            return FrameGrabber(gl, target).image().also { target.delete() }
        }
        val calm = portrait(TestSongs.calm(), 540, 1170)
        assertEquals(0f, different(calm, portrait(TestSongs.calm(), 540, 1170)))
        assertTrue(different(calm, portrait(TestSongs.electronic(), 540, 1170)) > 0.01f)
        // Deitado e quadrado também: o papel de parede pode ter qualquer formato.
        for ((w, h) in listOf(1170 to 540, 600 to 600)) assertTrue(light(portrait(TestSongs.calm(), w, h)) > 0.01f)
    }

    companion object {
        private val context = lazy { LabContext() }

        /** Um contexto para a classe inteira: com um segundo no mesmo processo, o driver da NVIDIA recusa os comandos. */
        private val gl: Gl by lazy {
            context.value
            LabGl()
        }

        @JvmStatic
        @AfterClass
        fun closeContext() {
            if (context.isInitialized()) context.value.close()
        }
    }
}
