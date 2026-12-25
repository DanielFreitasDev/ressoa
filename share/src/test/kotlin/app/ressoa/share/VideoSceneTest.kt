package app.ressoa.share

import app.ressoa.engine.AudioEngine
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.Song
import app.ressoa.visual.EffectId
import app.ressoa.visual.GlEffect
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.SoundProbe
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageSpace
import app.ressoa.visual.gl.Gl
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Quem aparece no vídeo e quando, sem placa de vídeo: os efeitos daqui só anotam que nasceram, desenharam e morreram. */
@RunWith(RobolectricTestRunner::class)
class VideoSceneTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val born = mutableListOf<EffectId>()
    private val alive = mutableSetOf<EffectId>()

    /** Os que a placa de vídeo recusa, e quantas vezes cada um tentou nascer. */
    private val refused = mutableSetOf<EffectId>()
    private val tries = mutableListOf<EffectId>()
    private var most = 0

    /** Quanto do efeito novo a mistura mostra no quadro, e quantos quadros durou cada troca. */
    private var amount = 0f
    private val changes = mutableListOf<Int>()

    private inner class Note(override val id: EffectId) : GlEffect {
        override val resting = false
        override fun create(gl: Gl) {
            tries += id
            check(id !in refused) { "o programa não compila" }
            born += id
            alive += id
            most = maxOf(most, alive.size)
        }

        override fun resize(width: Int, height: Int) = Unit
        override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) = Unit
        override fun destroy() {
            alive -= id
        }
    }

    private val gl = Proxy.newProxyInstance(Gl::class.java.classLoader, arrayOf(Gl::class.java)) { _, method, args ->
        if (method.name == "uniform1f" && args[0] == AMOUNT) amount = args[1] as Float
        when (method.returnType) {
            Boolean::class.java -> true
            Int::class.java -> if (method.name == "uniformLocation" && args[1] == "uAmount") AMOUNT else 1
            String::class.java -> ""
            else -> null
        }
    } as Gl

    private fun film(song: Song, look: VideoLook = VideoLook(), clip: Boolean = false) {
        changes.clear()
        changes += 0
        val codecs = object : Codecs by SlowCodecs() {
            override fun video(engine: AudioEngine, song: Song, look: VideoLook) = object : VideoCodec {
                private val probe = SoundProbe(engine)
                private val settings = StageSettings()

                private val scene = VideoScene(gl, look.effect, 90, 160) { Note(it) }
                override val config = byteArrayOf(0, 0, 1, 0x67, 0x42, 1, 0x1F, 0, 0, 1, 0x68, 1)

                override fun draw(index: Int, heard: Long, out: (ByteArray, Boolean) -> Unit) {
                    amount = 0f
                    scene.draw(probe.update(heard, 1f / Mp4Writer.FPS), settings, index * 1_000_000_000L / Mp4Writer.FPS, 0)
                    if (amount > 0f && amount < 1f) changes[changes.lastIndex]++ else if (changes.last() > 0) changes += 0
                    out(ByteArray(8), index == 0)
                }

                override fun finish(out: (ByteArray, Boolean) -> Unit) = Unit
                override fun close() = scene.destroy()
            }
        }
        runBlocking { exporter(codecs).write(song, ShareFormat.VIDEO, look, folder.newFile(), clip) {} }
        changes.removeIf { it == 0 }
    }

    @Test
    fun `a figura acaba acima do letreiro`() {
        val caption = Caption(x = 72, y = 1596, width = 350, height = 104, alpha = ByteBuffer.allocate(0))
        val space = StageSpace()
        space.fit(videoStage(VideoLook(), VIDEO_WIDTH, caption), VIDEO_WIDTH, VIDEO_HEIGHT, bleeds = false)
        assertTrue(space.bottom < caption.y, "a figura desce até ${space.bottom}, e o letreiro começa em ${caption.y}")
        assertEquals(VIDEO_WIDTH.toFloat(), space.right - space.left)
    }

    @Test
    fun `no automatico, o video troca de efeito com a musica e termina na Constelacao`() {
        film(runBlocking { SongCatalog(context.assets).load("ea16-motor-a-mil") })
        assertTrue(born.toSet().size > 2, "só apareceram $born")
        assertEquals(EffectId.CONSTELLATION, born.last())
        born.zipWithNext { a, b -> assertTrue(a != b, "$born") }
        assertEquals(born.size - 1, changes.size)
        assertEquals(2, most, "fora das trocas, só o que está em cena ocupa memória")
        assertEquals(emptySet(), alive)
        // A passagem suave dura 0,8 s; o corte no drop, um quarto disso.
        assertTrue(changes.any { it in 46..50 } && changes.any { it in 10..14 }, "as trocas duraram $changes quadros")
    }

    @Test
    fun `um trecho comeca ja com o efeito da parte dele`() {
        val song = runBlocking { SongCatalog(context.assets).load("ea16-motor-a-mil") }
        film(song, clip = true)
        val first = born.first()
        assertTrue(changes.isEmpty() || changes.size == born.size - 1)
        born.clear()
        film(song)
        assertTrue(first in born && first != born.first(), "o trecho abriu com o efeito do começo da música, $first")
    }

    @Test
    fun `efeito travado fica do comeco ao fim`() {
        film(tune(30), VideoLook(effect = EffectId.WATER))
        assertEquals(listOf(EffectId.WATER), born)
        assertEquals(emptyList(), changes)
    }

    /** O palco já trocava o efeito recusado por outro. O vídeo, não: ele falhava, e tentar de novo dava no mesmo. */
    @Test
    fun `efeito que o aparelho recusa da lugar a outro, e o video sai`() {
        refused += listOf(EffectId.PLATE, EffectId.WATER)
        film(tune(30), VideoLook(effect = EffectId.WATER))
        assertEquals(listOf(EffectId.SCOPE), born, "entra o primeiro da lista que ele desenha")
        assertEquals(emptyList(), changes)
        assertEquals(emptySet(), alive)
    }

    @Test
    fun `no automatico, o efeito recusado e tentado uma vez so`() {
        val song = runBlocking { SongCatalog(context.assets).load("ea16-motor-a-mil") }
        film(song)
        val usual = born.toList()
        refused += listOf(usual[1], EffectId.CONSTELLATION)
        born.clear()
        tries.clear()
        film(song)
        for (id in refused) assertEquals(1, tries.count { it == id }, "$id em $tries")
        assertTrue(born.isNotEmpty() && born.none { it in refused })
        assertEquals(emptySet(), alive)
    }

    @Test
    fun `se nenhum efeito serve, a exportacao falha em vez de esperar para sempre`() {
        refused += EffectId.entries
        assertFailsWith<IllegalStateException> { film(tune(30), VideoLook(effect = EffectId.WATER)) }
    }

    private companion object {
        const val AMOUNT = 77
    }
}
