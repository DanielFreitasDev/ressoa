package app.ressoa.visual.lab

import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Um grão de areia sozinho, preto sobre branco. */
class GrainTest {
    @Test
    fun `quanto menor o grao, menos tinta ele e a sombra deixam, ate sumir`() {
        val target = RenderTexture(gl, 32, 32, Gl.RGBA8)
        val grabber = FrameGrabber(gl, target)
        val program = GlProgram.draw(gl, GrainArt.PUT + VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        val vao = gl.genVertexArray()

        /** Tinta deixada, em pixels cheios. */
        fun ink(size: Float, stretch: Float, shadow: Float): Double {
            target.bind()
            gl.clearColor(1f, 1f, 1f, 1f)
            gl.clear(Gl.COLOR_BUFFER_BIT)
            gl.enable(Gl.BLEND)
            gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
            program.use()
            program.set("uGrain", size, stretch)
            program.set("uShadow", shadow)
            program.set("uDark", 0f)
            gl.bindVertexArray(vao)
            gl.drawArrays(Gl.POINTS, 0, 1)
            gl.bindVertexArray(0)
            assertEquals(Gl.NO_ERROR, gl.getError())
            val image = grabber.image()
            return (0 until 32 * 32).sumOf { 255 - (image.getRGB(it % 32, it / 32) shr 8 and 255) } / 255.0
        }

        for (shadow in listOf(0f, 1f)) for (stretch in listOf(1f, 4f)) {
            val inks = SIZES.map { ink(it, stretch, shadow) }
            val what = "${if (shadow > 0) "sombra" else "grão"} de alongamento $stretch: ${inks.map { "%.2f".format(it) }}"
            println(what)
            assertEquals(0.0, inks.first(), "sem tamanho não há o que pintar, $what")
            assertTrue(inks.zipWithNext().all { (small, big) -> small <= big + 0.02 }, "um grão menor pintou mais, $what")
            assertTrue(inks[1] < 0.5, "quase sem tamanho ainda há uma mancha, $what")
        }
        gl.deleteVertexArray(vao)
        program.delete()
        target.delete()
    }

    companion object {
        /** Raio do grão em pixels. */
        private val SIZES = listOf(0f, 0.01f, 0.05f, 0.1f, 0.2f, 0.4f, 0.8f, 1.5f, 2.5f)

        private const val VERTEX = """
uniform vec2 uGrain;
out vec3 vColor;
out float vAlpha;
void main() {
  vColor = vec3(0.0);
  vAlpha = 1.0;
  putGrain(vec2(16.3, 15.8), vec2(32.0), uGrain.x, uGrain.y, 0.4, 1.0);
}
"""
        private lateinit var context: LabContext
        private lateinit var gl: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            gl = LabGl()
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
