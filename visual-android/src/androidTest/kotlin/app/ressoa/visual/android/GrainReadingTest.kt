package app.ressoa.visual.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.GrainSpy
import app.ressoa.visual.gl.Gl
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

/** O laboratório desenha com o driver do computador; aqui quem lê os grãos é o do aparelho, no tamanho de uma tela de verdade. */
@RunWith(AndroidJUnit4::class)
class GrainReadingTest {
    @Test
    fun everyGrainHasAPlace() = OffscreenStage().use { stage ->
        val lost = EffectId.entries.filterNot(Effects::isShader)
            .flatMap { id -> GrainSpy.watch(id, stage.gl, 1440, 3120).map { "$id, $it" } }
        assertEquals(Gl.NO_ERROR, stage.gl.getError())
        assertEquals(emptyList(), lost)
    }
}
