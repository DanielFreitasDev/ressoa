package app.ressoa.visual.lab

import org.lwjgl.PointerBuffer
import org.lwjgl.egl.EGL
import org.lwjgl.egl.EGL10.EGL_BLUE_SIZE
import org.lwjgl.egl.EGL10.EGL_GREEN_SIZE
import org.lwjgl.egl.EGL10.EGL_NONE
import org.lwjgl.egl.EGL10.EGL_NO_SURFACE
import org.lwjgl.egl.EGL10.EGL_PBUFFER_BIT
import org.lwjgl.egl.EGL10.EGL_RED_SIZE
import org.lwjgl.egl.EGL10.EGL_SURFACE_TYPE
import org.lwjgl.egl.EGL10.eglChooseConfig
import org.lwjgl.egl.EGL10.eglCreateContext
import org.lwjgl.egl.EGL10.eglDestroyContext
import org.lwjgl.egl.EGL10.eglGetError
import org.lwjgl.egl.EGL10.eglInitialize
import org.lwjgl.egl.EGL10.eglMakeCurrent
import org.lwjgl.egl.EGL10.eglTerminate
import org.lwjgl.egl.EGL12.EGL_OPENGL_ES_API
import org.lwjgl.egl.EGL12.EGL_RENDERABLE_TYPE
import org.lwjgl.egl.EGL12.eglBindAPI
import org.lwjgl.egl.EGL12.eglReleaseThread
import org.lwjgl.egl.EGL15.EGL_CONTEXT_MAJOR_VERSION
import org.lwjgl.egl.EGL15.EGL_CONTEXT_MINOR_VERSION
import org.lwjgl.egl.EGL15.EGL_OPENGL_ES3_BIT
import org.lwjgl.egl.EGL15.eglGetPlatformDisplay
import org.lwjgl.egl.EXTDeviceEnumeration.eglQueryDevicesEXT
import org.lwjgl.egl.EXTPlatformDevice.EGL_PLATFORM_DEVICE_EXT
import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20
import org.lwjgl.system.MemoryStack

/** Contexto OpenGL ES sem janela, direto na placa de vídeo. */
class LabContext : AutoCloseable {
    private val display: Long
    private val context: Long

    /** Falso onde não há placa de vídeo e o processador faz o desenho, como nas máquinas do GitHub. */
    val onCard: Boolean

    init {
        MemoryStack.stackPush().use { stack ->
            val count = stack.mallocInt(1)
            check(eglQueryDevicesEXT(null as PointerBuffer?, count)) { "o EGL não lista placas de vídeo" }
            val devices = stack.mallocPointer(count[0])
            eglQueryDevicesEXT(devices, count)
            display = eglGetPlatformDisplay(EGL_PLATFORM_DEVICE_EXT, devices[CARD.coerceIn(0, count[0] - 1)], null as PointerBuffer?)
            val major = stack.mallocInt(1)
            val minor = stack.mallocInt(1)
            check(eglInitialize(display, major, minor)) { "o EGL não iniciou: ${eglGetError()}" }
            EGL.createDisplayCapabilities(display, major[0], minor[0])
            eglBindAPI(EGL_OPENGL_ES_API)
            val configs = stack.mallocPointer(1)
            val wanted = stack.ints(
                EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_NONE,
            )
            check(eglChooseConfig(display, wanted, configs, count) && count[0] > 0) { "nenhuma configuração serve" }
            val version = stack.ints(EGL_CONTEXT_MAJOR_VERSION, 3, EGL_CONTEXT_MINOR_VERSION, 1, EGL_NONE)
            context = eglCreateContext(display, configs[0], 0L, version)
            check(context != 0L) { "não criou o contexto: ${eglGetError()}" }
            check(eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, context)) { "não ativou o contexto: ${eglGetError()}" }
        }
        GLES.createCapabilities()
        onCard = !GLES20.glGetString(GLES20.GL_RENDERER).orEmpty().startsWith("llvmpipe")
    }

    override fun close() {
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, 0L)
        eglDestroyContext(display, context)
        eglTerminate(display)
        // Sem isto o driver da NVIDIA derruba o processo quando a thread termina.
        eglReleaseThread()
    }

    private companion object {
        /** Qual placa desenha, na ordem do EGL. Ver o mesmo quadro em duas marcas mostra o que só uma delas perdoa. */
        val CARD = System.getenv("RESSOA_PLACA")?.toInt() ?: 0
    }
}
