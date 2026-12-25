package app.ressoa.visual.android

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.os.PerformanceHintManager
import android.os.Process
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.GlEffect
import app.ressoa.visual.QualityGovernor
import app.ressoa.visual.SoundProbe
import app.ressoa.visual.StageGlide
import app.ressoa.visual.StageRest
import app.ressoa.visual.StageSettings
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlDissolve
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Desenha o palco em uma thread própria, para a interface nunca esperar por ele.
 *
 * Cada quadro pergunta ao relógio da tela em que instante vai aparecer e desenha o som que o ouvido estará escutando
 * naquele instante. Em silêncio, com a areia assentada, para de desenhar e só acorda quando algo muda.
 */
internal class StageRenderer(private val controller: StageController, hints: PerformanceHintManager?) {
    private val thread = HandlerThread("palco", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)
    private val wake: () -> Unit = { handler.post { schedule() } }
    private lateinit var choreographer: Choreographer
    private val probe = SoundProbe(controller.engine)
    private val settings = StageSettings()
    private val governor = QualityGovernor()

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var surface: Surface? = null
    private val gl: Gl = AndroidGl()
    private var width = 0
    private var height = 0

    /** Os últimos usados ficam prontos para voltar na hora; os outros devolvem a memória. */
    private val effects = LinkedHashMap<EffectId, GlEffect>(8, 0.75f, true)
    private var dissolve: GlDissolve? = null
    private val rest = StageRest()
    private val glide = StageGlide()
    private var scheduled = false
    private var lastPresent = 0L

    /** A interface já está na tela. Antes disso o palco só pinta a placa: montar os efeitos atrasaria o primeiro quadro dela. */
    private var shown = false

    /** Escondida pela camada em AGSL e já com a cor da placa por baixo. */
    private var hidden = false

    /** A placa de vídeo reiniciou e levou tudo o que o app tinha nela. */
    private var lost = false

    /** O efeito que falhou ao ser montado neste quadro, e por quê. */
    private var failed: Pair<EffectId, Exception>? = null
    private var hintSession: PerformanceHintManager.Session? = null

    init {
        handler.post {
            choreographer = Choreographer.getInstance()
            hintSession = runCatching { hints?.createHintSession(intArrayOf(Process.myTid()), 1_000_000_000L / 120) }.getOrNull()
        }
        controller.listeners += wake
    }

    fun attach(surface: Surface) = handler.post {
        this.surface = surface
        open(surface)
    }

    private fun open(surface: Surface) {
        if (context == EGL14.EGL_NO_CONTEXT) createContext()
        window = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        if (window == EGL14.EGL_NO_SURFACE) {
            Log.w(TAG, "a superfície não abriu: 0x${EGL14.eglGetError().toString(16)}")
            return
        }
        EGL14.eglMakeCurrent(display, window, window, context)
        EGL14.eglSwapInterval(display, 1)
        lastPresent = 0L
    }

    private fun closeContext() {
        effects.values.forEach { it.destroy() }
        effects.clear()
        dissolve?.delete()
        dissolve = null
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
        window = EGL14.EGL_NO_SURFACE
        EGL14.eglDestroyContext(display, context)
        context = EGL14.EGL_NO_CONTEXT
    }

    /** Monta tudo de novo na mesma superfície: sem isto o palco ficaria parado até o app reabrir. */
    private fun recover() {
        lost = false
        closeContext()
        surface?.let(::open)
        rest.forget()
        hidden = false
        schedule()
    }

    fun resize(width: Int, height: Int) = handler.post {
        this.width = width
        this.height = height
        effects.values.forEach { it.resize(width, height) }
        rest.forget()
        glide.forget()
        hidden = false
        drawAtOnce()
        schedule()
    }

    /** O primeiro quadro sai já, sem esperar a tela: assim o app nunca abre em preto. */
    private fun drawAtOnce() {
        if (window == EGL14.EGL_NO_SURFACE || width == 0) return
        val soon = System.nanoTime() + 16_000_000L
        if (shown) {
            render(soon)
        } else {
            clearToPlate()
            swap(soon)
        }
    }

    /** A interface apareceu: a cena começa. */
    fun start() = handler.post {
        shown = true
        schedule()
    }

    /** Volta só depois que ninguém mais usa a superfície: o Android a destrói logo em seguida. */
    fun detach() {
        val done = CountDownLatch(1)
        handler.post {
            if (window != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context)
                EGL14.eglDestroySurface(display, window)
                window = EGL14.EGL_NO_SURFACE
            }
            surface = null
            done.countDown()
        }
        done.await(1, TimeUnit.SECONDS)
    }

    /** Desenha um quadro e avisa quando ele estiver na tela. */
    fun drawNow(finished: () -> Unit) = handler.post {
        drawAtOnce()
        finished()
    }

    fun release() {
        controller.listeners -= wake
        handler.post {
            if (context != EGL14.EGL_NO_CONTEXT) {
                closeContext()
                EGL14.eglReleaseThread()
            }
            hintSession?.close()
            thread.quitSafely()
        }
    }

    private fun createContext() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "o EGL não iniciou" }
        val wanted = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 0, EGL14.EGL_NONE,
        )
        val found = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(display, wanted, 0, found, 0, 1, count, 0) && count[0] > 0) { "nenhuma configuração do EGL serve" }
        config = found[0]
        val asked = intArrayOf(EGLExt.EGL_CONTEXT_MAJOR_VERSION_KHR, 3, EGLExt.EGL_CONTEXT_MINOR_VERSION_KHR, 1, EGL14.EGL_NONE)
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, asked, 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "o aparelho não tem OpenGL ES 3.1: 0x${EGL14.eglGetError().toString(16)}" }
    }

    private fun schedule() {
        if (scheduled || !shown || window == EGL14.EGL_NO_SURFACE || width == 0) return
        if (controller.request.paused) {
            // Sem isto, a volta contaria a pausa inteira como um quadro lento e baixaria a qualidade.
            lastPresent = 0L
            glide.forget()
            handler.removeCallbacks(watch)
            handler.postDelayed(watch, 60)
            return
        }
        scheduled = true
        handler.removeCallbacks(watch)
        choreographer.postVsyncCallback(::onVsync)
    }

    private fun onVsync(data: Choreographer.FrameData) {
        scheduled = false
        if (window == EGL14.EGL_NO_SURFACE) return
        val timeline = data.preferredFrameTimeline
        val present = timeline.expectedPresentationTimeNanos
        val interval = if (lastPresent == 0L) 0L else present - lastPresent
        val start = System.nanoTime()
        val effect = render(present)
        if (lost) return recover()
        hintSession?.reportActualWorkDuration((System.nanoTime() - start).coerceAtLeast(1L))
        // Durante a troca dois efeitos são desenhados, e o atraso não diz quanto custa um só. Na troca de tela, a cena é refeita.
        if (interval > 0 && effect != null && !controller.transition.at(present).changing && !glide.changing) {
            settings.quality = governor.frame(effect.id, interval, data.period())
        }
        when {
            // Uma camada em AGSL cobre tudo: desenhar embaixo dela só gastaria bateria. Quem a tirar de cena acorda esta thread.
            effect == null -> lastPresent = 0L
            canSleep(effect) -> {
                // Nada se move: dá uma olhada de vez em quando em vez de acordar 120 vezes por segundo.
                lastPresent = 0L
                handler.postDelayed(watch, 60)
            }
            else -> schedule()
        }
    }

    private fun canSleep(effect: GlEffect) = effect.resting && isStill()

    private fun isStill(): Boolean {
        val now = System.nanoTime()
        return controller.engine.idle && rest.settled(controller.request) && !controller.transition.at(now).changing
    }

    private val watch = object : Runnable {
        override fun run() {
            // Sem superfície o app está fora da tela. Quem a devolver acorda esta thread.
            if (window == EGL14.EGL_NO_SURFACE) return
            if (controller.request.paused) listen()
            if (isStill()) handler.postDelayed(this, 60) else schedule()
        }
    }

    /** Parado, o palco ainda ouve o arquivo do celular: os controles, que continuam na tela, têm a cor da nota. */
    private fun listen() {
        val engine = controller.engine
        controller.hear(if (engine.idle) null else probe.update(controller.audibleFrame(System.nanoTime()), 0.05f))
    }

    /** Desenha a parte da cena que é em OpenGL. Devolve o efeito principal, ou nulo se não há o que mover: só a placa fica pintada. */
    private fun render(present: Long): GlEffect? {
        val request = controller.request
        val delta = if (lastPresent == 0L) 1f / 60f else ((present - lastPresent) / 1e9f).coerceIn(0.001f, 0.05f)
        if (rest.takes(request, delta)) request.applyTo(settings, glide)
        glide.follow(settings, request.place, delta, width, height)
        val transition = controller.transition
        val scene = transition.at(present)
        val to = scene.to.takeUnless(Effects::isShader)
        val from = scene.from?.takeUnless(Effects::isShader)
        val main = to ?: from
        if (main == null) {
            glide.forget()
            if (hidden) return null
            hidden = true
            clearToPlate()
            swap(present)
            return null
        }
        hidden = false
        lastPresent = present
        probe.still = request.still
        val sound = probe.update(controller.audibleFrame(present), delta)
        sound.idleHz = request.idleHz
        if (to != null) controller.direct(sound, present)
        val effect = effect(main)
        if (effect == null) {
            // [swap] pede outro efeito, que entra no próximo quadro.
            clearToPlate()
            swap(present)
            return null
        }
        val leaving = from?.takeIf { to != null }?.let(::effect)
        if (leaving != null) {
            val pass = dissolve ?: GlDissolve(gl).also { dissolve = it }
            pass.draw(leaving, effect, transition.progress(scene, present), sound, settings, width, height, 0)
        } else {
            effect.draw(sound, settings, 0)
            dissolve?.release()
        }
        swap(present)
        if (to != null && scene.changing && scene.startNanos == 0L) {
            transition.ready(to, System.nanoTime())
            controller.wake()
        }
        return effect
    }

    /** A superfície precisa de algum conteúdo mesmo escondida: sem ele, o Android mostraria preto na abertura e na rotação. */
    private fun clearToPlate() {
        val c = controller.request.theme.plate
        gl.bindFramebuffer(Gl.FRAMEBUFFER, 0)
        gl.clearColor(((c shr 16) and 0xFF) / 255f, ((c shr 8) and 0xFF) / 255f, (c and 0xFF) / 255f, 1f)
        gl.clear(Gl.COLOR_BUFFER_BIT)
    }

    private fun swap(present: Long) {
        EGLExt.eglPresentationTimeANDROID(display, window, present)
        if (!EGL14.eglSwapBuffers(display, window)) {
            val error = EGL14.eglGetError()
            lost = error == EGL14.EGL_CONTEXT_LOST
            Log.w(TAG, "quadro perdido: 0x${error.toString(16)}")
        }
        // Só aqui se sabe se a placa de vídeo reiniciou no meio do caminho. Nesse caso a culpa não é do efeito, e ele é montado de novo.
        val (id, why) = failed ?: return
        failed = null
        if (!lost) controller.refuse(id, why)
    }

    /** O efeito pronto para desenhar, ou nulo se este aparelho o recusa. */
    private fun effect(id: EffectId): GlEffect? {
        effects[id]?.let { return it }
        if (id in controller.refused) return null
        if (effects.size >= KEPT) effects.remove(effects.keys.first())?.destroy()
        return try {
            Effects.createGl(id).also {
                it.create(gl)
                it.resize(width, height)
                effects[id] = it
            }
        } catch (e: IllegalStateException) {
            failed = id to e
            null
        }
    }

    private companion object {
        const val TAG = "Ressoa"
        const val KEPT = 3
    }
}

/** De quanto em quanto tempo a tela troca de imagem, em nanossegundos. Muda sozinho: o celular baixa a taxa para poupar bateria. */
internal fun Choreographer.FrameData.period(): Long {
    val next = frameTimelines
    return if (next.size > 1) next[1].expectedPresentationTimeNanos - next[0].expectedPresentationTimeNanos else 1_000_000_000L / 60
}
