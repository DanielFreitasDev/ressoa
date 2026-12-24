package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.StageSettings
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlDissolve
import app.ressoa.visual.gl.RenderTexture
import java.nio.FloatBuffer
import java.nio.IntBuffer
import org.junit.AfterClass
import org.junit.BeforeClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Quanta memória de vídeo cada efeito pede. No celular ela conta no total do app, e o emulador não a mostra: aqui os pedidos são
 * somados um a um. Ficam de fora as imagens da própria tela, que o Android reserva para qualquer app.
 */
class VideoMemoryTest {
    @Test
    fun `os tres efeitos que ficam prontos cabem em 100 MB, e quem sai devolve tudo`() {
        val used = EffectId.entries.filterNot(Effects::isShader).associateWith { id ->
            val gl = CountingGl(real)
            val effect = Effects.createGl(id)
            effect.create(gl)
            effect.resize(WIDTH, HEIGHT)
            val target = RenderTexture(real, WIDTH, HEIGHT, Gl.RGBA8)
            SongSource(TestSongs.electronic(), SoundBank({ error("$it: esta música não usa gravações") })).use { source ->
                val settings = StageSettings().apply { density = WIDTH / 384f }
                repeat(30) { effect.draw(source.next(AudioEngine.SAMPLE_RATE / 60), settings, target.framebuffer) }
            }
            val bytes = gl.bytes
            effect.destroy()
            assertEquals(0L, gl.bytes, "$id saiu e deixou memória presa")
            target.delete()
            bytes
        }
        val gl = CountingGl(real)
        val dissolve = GlDissolve(gl)
        repeat(2) { RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8) }  // o que uma troca de efeito reserva enquanto dura
        val change = gl.bytes
        dissolve.delete()
        println("memória de vídeo em $WIDTH x $HEIGHT: " + used.entries.sortedByDescending { it.value }
            .joinToString { "${it.key} %.1f MB".format(it.value / MB) } + "; durante uma troca, mais %.1f MB".format(change / MB))
        val worst = used.values.sortedDescending().take(3).sum() + change
        assertTrue(worst <= 100 * MB, "no pior caso, %.1f MB".format(worst / MB))
    }

    /** Repassa cada pedido à placa e soma o que ficou reservado. */
    private class CountingGl(private val real: Gl) : Gl by real {
        private val bound = HashMap<Int, Int>()
        private val sizes = HashMap<String, Long>()
        val bytes: Long get() = sizes.values.sum()

        private fun keep(kind: String, target: Int, size: Long) {
            sizes["$kind ${bound[target]}"] = size
        }

        override fun bindBuffer(target: Int, id: Int) {
            bound[target] = id
            real.bindBuffer(target, id)
        }

        override fun bindBufferBase(target: Int, index: Int, id: Int) {
            bound[target] = id
            real.bindBufferBase(target, index, id)
        }

        override fun bufferData(target: Int, data: FloatBuffer, usage: Int) {
            keep("buffer", target, data.remaining() * 4L)
            real.bufferData(target, data, usage)
        }

        override fun bufferData(target: Int, bytes: Int, usage: Int) {
            keep("buffer", target, bytes.toLong())
            real.bufferData(target, bytes, usage)
        }

        override fun bufferDataInt(target: Int, data: IntBuffer, usage: Int) {
            keep("buffer", target, data.remaining() * 4L)
            real.bufferDataInt(target, data, usage)
        }

        override fun deleteBuffer(id: Int) {
            sizes -= "buffer $id"
            real.deleteBuffer(id)
        }

        override fun bindTexture(target: Int, id: Int) {
            bound[target] = id
            real.bindTexture(target, id)
        }

        override fun texStorage2D(target: Int, levels: Int, format: Int, width: Int, height: Int) {
            val whole = pixel(format) * width * height
            keep("textura", target, (0 until levels).sumOf { maxOf(whole shr (2 * it), 1) })
            real.texStorage2D(target, levels, format, width, height)
        }

        override fun deleteTexture(id: Int) {
            sizes -= "textura $id"
            real.deleteTexture(id)
        }

        override fun bindRenderbuffer(target: Int, id: Int) {
            bound[target] = id
            real.bindRenderbuffer(target, id)
        }

        override fun renderbufferStorage(target: Int, format: Int, width: Int, height: Int) {
            keep("desenho", target, pixel(format) * width * height)
            real.renderbufferStorage(target, format, width, height)
        }

        override fun renderbufferStorageMultisample(target: Int, samples: Int, format: Int, width: Int, height: Int) {
            keep("desenho", target, pixel(format) * samples * width * height)
            real.renderbufferStorageMultisample(target, samples, format, width, height)
        }

        override fun deleteRenderbuffer(id: Int) {
            sizes -= "desenho $id"
            real.deleteRenderbuffer(id)
        }

        private fun pixel(format: Int): Long = when (format) {
            Gl.R8 -> 1L
            Gl.R16F -> 2L
            Gl.RGBA16F -> 8L
            Gl.RGBA32F -> 16L
            Gl.R32F, Gl.RG16F, Gl.RGBA8, Gl.SRGB8_ALPHA8, Gl.DEPTH_COMPONENT24 -> 4L
            else -> error("formato $format: some aqui quantos bytes ele ocupa")
        }
    }

    companion object {
        /** A tela inteira do S24 Ultra, na resolução mais alta. */
        private const val WIDTH = 1440
        private const val HEIGHT = 3120
        private const val MB = 1024.0 * 1024
        private lateinit var context: LabContext
        private lateinit var real: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            real = LabGl()
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
