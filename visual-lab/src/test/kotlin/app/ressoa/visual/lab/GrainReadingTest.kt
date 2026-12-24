package app.ressoa.visual.lab

import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.GrainSpy
import app.ressoa.visual.gl.Gl
import org.junit.AfterClass
import org.junit.BeforeClass
import kotlin.test.Test
import kotlin.test.assertEquals

/** O irmão deste teste no `:visual-android` faz a mesma pergunta no aparelho. */
class GrainReadingTest {
    @Test
    fun `todo grao chega a placa de video com um lugar`() {
        val lost = EffectId.entries.filterNot(Effects::isShader).flatMap { id -> GrainSpy.watch(id, gl, 360, 780).map { "$id, $it" } }
        assertEquals(Gl.NO_ERROR, gl.getError())
        assertEquals(emptyList(), lost)
    }

    companion object {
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
