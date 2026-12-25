package app.ressoa.visual.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RecordingCanvas
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.view.Choreographer
import android.view.View
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.QualityGovernor
import app.ressoa.visual.ShaderEffect
import app.ressoa.visual.ShaderSource
import app.ressoa.visual.ShaderStage
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.SoundProbe
import app.ressoa.visual.StageGlide
import app.ressoa.visual.StageRest
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTransition
import app.ressoa.visual.Uniforms
import kotlin.math.ceil

/**
 * Os efeitos em AGSL, desenhados por cima da superfície do OpenGL. Quando nenhum está em cena, esta camada fica transparente e parada.
 *
 * Usa a mesma régua do [StageRenderer]: pergunta ao relógio da tela quando o quadro vai aparecer e desenha o som que o ouvido estará
 * escutando naquele instante.
 */
internal class ShaderLayer(context: Context, private val controller: StageController) : View(context) {
    private class Loaded(val effect: ShaderEffect) {
        val shader = RuntimeShader(ShaderSource.agsl(effect))
        val stage = ShaderStage()
        val paint = Paint().also { it.shader = shader }
        val node = RenderNode("efeito").also { it.setUseCompositingLayer(true, null) }
        val uniforms = object : Uniforms {
            override fun set(name: String, x: Float) = shader.setFloatUniform(name, x)
            override fun set(name: String, x: Float, y: Float) = shader.setFloatUniform(name, x, y)
            override fun set(name: String, x: Float, y: Float, z: Float) = shader.setFloatUniform(name, x, y, z)
            override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = shader.setFloatUniform(name, x, y, z, w)
            override fun set(name: String, size: Int, values: FloatArray) = shader.setFloatUniform(name, values)
        }
    }

    private val transition: StageTransition get() = controller.transition
    private val choreographer = Choreographer.getInstance()
    private val probe = SoundProbe(controller.engine)
    private val settings = StageSettings()
    private val governor = QualityGovernor()
    private val loaded = HashMap<EffectId, Loaded>()
    private val rest = StageRest()
    private val glide = StageGlide()
    private var sound: SoundFrame = probe.frame
    private var scene: StageTransition.Scene? = null
    private var present = 0L
    private var lastPresent = 0L
    private var scheduled = false
    private var announced: EffectId? = null

    private val wake: () -> Unit = { post { schedule() } }
    private val watch = Runnable { if (windowVisibility == VISIBLE && asleep()) watchLater() else schedule() }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        controller.listeners += wake
        schedule()
    }

    override fun onDetachedFromWindow() {
        controller.listeners -= wake
        choreographer.removeVsyncCallback(onVsync)
        removeCallbacks(watch)
        scheduled = false
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        glide.forget()
        schedule()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) schedule()
    }

    private fun schedule() {
        if (scheduled || !isAttachedToWindow || windowVisibility != VISIBLE || width == 0) return
        if (controller.request.paused) {
            // Sem isto, a volta contaria a pausa inteira como um quadro lento e baixaria a qualidade.
            lastPresent = 0L
            glide.forget()
            return
        }
        scheduled = true
        removeCallbacks(watch)
        choreographer.postVsyncCallback(onVsync)
    }

    private val onVsync = Choreographer.VsyncCallback { data ->
        scheduled = false
        present = data.preferredFrameTimeline.expectedPresentationTimeNanos
        val now = transition.at(present)
        scene = now
        // O pedido de desenho sai aqui e é atendido neste mesmo quadro, logo depois das animações.
        invalidate()
        if (!usesShader(now)) {
            // Saiu de cena: o último quadro fica vazio e a camada dorme até alguém trocar de efeito.
            lastPresent = 0L
            announced = null
            glide.forget()
            return@VsyncCallback
        }
        val interval = if (lastPresent == 0L) 0L else present - lastPresent
        val delta = if (interval == 0L) 1f / 60f else (interval / 1e9f).coerceIn(0.001f, 0.05f)
        lastPresent = present
        if (interval > 0 && !now.changing && !glide.changing) settings.quality = governor.frame(now.to, interval, data.period())
        val request = controller.request
        if (rest.takes(request, delta)) request.applyTo(settings, glide)
        glide.follow(settings, request.place, delta, width, height)
        probe.still = request.still
        sound = probe.update(controller.audibleFrame(present), delta)
        sound.idleHz = request.idleHz
        if (Effects.isShader(now.to)) controller.direct(sound, present)
        if (asleep()) {
            lastPresent = 0L
            watchLater()
        } else {
            schedule()
        }
    }

    private fun usesShader(s: StageTransition.Scene): Boolean {
        val from = s.from
        return Effects.isShader(s.to) || (from != null && Effects.isShader(from))
    }

    /** Em silêncio, com a matéria assentada, dá só uma olhada de vez em quando em vez de acordar 120 vezes por segundo. */
    private fun asleep(): Boolean {
        val s = scene ?: return false
        return !s.changing && loaded[s.to]?.effect?.resting == true && controller.engine.idle && rest.settled(controller.request)
    }

    private fun watchLater() {
        postDelayed(watch, 60)
    }

    override fun onDraw(canvas: Canvas) {
        val s = scene ?: return
        val amount = transition.progress(s, present)
        val from = s.from
        val toShader = Effects.isShader(s.to)
        if (from != null && Effects.isShader(from)) draw(canvas, from, if (toShader) 1f else 1f - amount)
        if (!toShader) return
        draw(canvas, s.to, amount)
        if (s.changing && s.startNanos == 0L && announced != s.to) {
            announced = s.to
            // O primeiro desenho compila o shader na placa de vídeo e pode demorar: a troca só começa a contar depois dele.
            viewTreeObserver.registerFrameCommitCallback {
                transition.ready(s.to, System.nanoTime())
                controller.wake()
            }
        }
    }

    /** O efeito pronto para desenhar, ou nulo se este aparelho o recusa. */
    private fun load(id: EffectId): Loaded? {
        loaded[id]?.let { return it }
        if (id in controller.refused) return null
        return try {
            Loaded(Effects.createShader(id)).also { loaded[id] = it }
        } catch (e: IllegalArgumentException) {
            controller.refuse(id, e)
            null
        }
    }

    private fun draw(canvas: Canvas, id: EffectId, dissolve: Float) {
        val e = load(id) ?: return
        // Com menos qualidade o shader roda em menos pontos e o Android amplia o resultado.
        val scale = MIN_SCALE + (1f - MIN_SCALE) * settings.quality
        e.stage.update(e.effect, sound, settings, width, height, 1f / scale, dissolve, e.uniforms)
        if (scale > 0.99f) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), e.paint)
            return
        }
        val w = ceil(width * scale).toInt()
        val h = ceil(height * scale).toInt()
        e.node.setPosition(0, 0, w, h)
        val small: RecordingCanvas = e.node.beginRecording(w, h)
        try {
            small.scale(scale, scale)
            small.drawRect(0f, 0f, w / scale, h / scale, e.paint)
        } finally {
            e.node.endRecording()
        }
        canvas.save()
        canvas.scale(1f / scale, 1f / scale)
        canvas.drawRenderNode(e.node)
        canvas.restore()
    }

    private companion object {
        const val MIN_SCALE = 0.4f
    }
}
