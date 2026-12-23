package app.ressoa.visual.android

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.view.Surface
import app.ressoa.visual.gl.Gl

/**
 * Um OpenGL que desenha sem passar pela tela: em [surface], como a entrada de um codificador de vídeo, ou, sem ela, só em texturas. Todas
 * as chamadas vêm da thread que o criou.
 */
class OffscreenStage(surface: Surface? = null) : AutoCloseable {
    val gl: Gl = AndroidGl()
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val context: EGLContext
    private val window: EGLSurface

    init {
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "o EGL não iniciou" }
        val kind = if (surface == null) {
            intArrayOf(EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT)
        } else {
            intArrayOf(EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGLExt.EGL_RECORDABLE_ANDROID, 1)
        }
        val wanted = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, *kind, EGL14.EGL_NONE,
        )
        val found = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val chosen = EGL14.eglChooseConfig(display, wanted, 0, found, 0, 1, count, 0)
        check(chosen && count[0] > 0) { "nenhuma configuração do EGL serve" }
        val asked = intArrayOf(EGLExt.EGL_CONTEXT_MAJOR_VERSION_KHR, 3, EGLExt.EGL_CONTEXT_MINOR_VERSION_KHR, 1, EGL14.EGL_NONE)
        context = EGL14.eglCreateContext(display, found[0], EGL14.EGL_NO_CONTEXT, asked, 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "o aparelho não tem OpenGL ES 3.1: ${error()}" }
        window = if (surface == null) {
            // Quem só desenha em texturas não usa este ponto, mas o EGL pede uma superfície para abrir.
            EGL14.eglCreatePbufferSurface(display, found[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        } else {
            EGL14.eglCreateWindowSurface(display, found[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        }
        if (window == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, window, window, context)) {
            val why = error()
            close()
            error("a superfície do OpenGL não abriu: $why")
        }
    }

    /** Entrega o quadro desenhado, com o instante dele. */
    fun present(nanos: Long) {
        EGLExt.eglPresentationTimeANDROID(display, window, nanos)
        check(EGL14.eglSwapBuffers(display, window)) { "quadro de vídeo perdido: ${error()}" }
    }

    override fun close() {
        // O palco da tela usa o mesmo EGL em outra thread: solta só o que é daqui, sem encerrar o display.
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
    }

    private fun error() = "0x${EGL14.eglGetError().toString(16)}"
}
