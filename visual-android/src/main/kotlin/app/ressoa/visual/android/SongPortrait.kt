package app.ressoa.visual.android

import android.graphics.Bitmap
import android.graphics.Matrix
import android.opengl.GLES31
import app.ressoa.engine.SongScore
import app.ressoa.visual.ConstellationEffect
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import java.nio.ByteBuffer

/** O retrato de uma música: a constelação inteira que a melodia dela desenha no palco. */
object SongPortrait {
    /** A mesma música dá sempre a mesma imagem. Leva alguns décimos de segundo: fora da thread da interface. */
    fun of(score: SongScore, theme: StageTheme, width: Int, height: Int): Bitmap = OffscreenStage().use { stage ->
        val gl = stage.gl
        val target = RenderTexture(gl, width, height, Gl.RGBA8)
        // O grão da imagem fica do tamanho do grão do palco.
        ConstellationEffect.portrait(gl, score, theme, width, height, minOf(width, height) / PHONE_WIDTH, target.framebuffer)
        val pixels = ByteBuffer.allocateDirect(width * height * 4)
        gl.bindFramebuffer(Gl.FRAMEBUFFER, target.framebuffer)
        GLES31.glReadPixels(0, 0, width, height, GLES31.GL_RGBA, GLES31.GL_UNSIGNED_BYTE, pixels)
        val failure = GLES31.glGetError()
        target.delete()
        check(failure == GLES31.GL_NO_ERROR) { "o retrato não saiu do OpenGL: 0x${failure.toString(16)}" }
        val upsideDown = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        upsideDown.setHasAlpha(false)
        upsideDown.copyPixelsFromBuffer(pixels)
        // A linha zero do OpenGL é a de baixo.
        Bitmap.createBitmap(upsideDown, 0, 0, width, height, Matrix().apply { setScale(1f, -1f) }, false).also { upsideDown.recycle() }
    }

    /** Largura de um celular comum, em dp. */
    private const val PHONE_WIDTH = 384f
}
