package app.ressoa.visual.lab

import app.ressoa.visual.EffectDirector
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.GlEffect
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTransition
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlDissolve

/** O palco do celular, com as mesmas duas camadas e as mesmas trocas: OpenGL embaixo, AGSL por cima. */
class LabStage(private val gl: Gl, first: EffectId, private val width: Int, private val height: Int) {
    private val transition = StageTransition(Effects.shown(first))
    private val director = EffectDirector()
    private val glEffects = HashMap<EffectId, GlEffect>()
    private val shaders = HashMap<EffectId, ShaderRunner>()
    private val dissolve by lazy { GlDissolve(gl) }

    var resting = false
        private set

    fun show(effect: EffectId) = transition.request(Effects.shown(effect))

    /** No automático, a música escolhe. Devolve o efeito pedido agora, ou nulo se ela ainda não pediu nenhum. */
    fun direct(frame: SoundFrame, nanos: Long): EffectId? {
        val effect = director.direct(frame) ?: return null
        transition.request(Effects.shown(effect), nanos + (director.inSeconds * 1e9).toLong(), director.cut)
        return effect
    }

    fun draw(frame: SoundFrame, settings: StageSettings, nanos: Long, framebuffer: Int) {
        val scene = transition.at(nanos)
        val amount = transition.progress(scene, nanos)
        val from = scene.from
        val toShader = Effects.isShader(scene.to)
        val fromShader = from != null && Effects.isShader(from)
        when {
            !toShader && from != null && !fromShader ->
                dissolve.draw(glEffect(from), glEffect(scene.to), amount, frame, settings, width, height, framebuffer)
            !toShader -> glEffect(scene.to).draw(frame, settings, framebuffer)
            from != null && !fromShader -> glEffect(from).draw(frame, settings, framebuffer)
        }
        if (from != null && fromShader) {
            shader(from).draw(frame, settings, width, height, 1f, if (toShader) 1f else 1f - amount, framebuffer)
        }
        if (toShader) shader(scene.to).draw(frame, settings, width, height, 1f, amount, framebuffer)
        resting = !scene.changing && if (toShader) shader(scene.to).effect.resting else glEffect(scene.to).resting
        transition.ready(scene.to, nanos)
    }

    private fun glEffect(id: EffectId) = glEffects.getOrPut(id) {
        Effects.createGl(id).also {
            it.create(gl)
            it.resize(width, height)
        }
    }

    private fun shader(id: EffectId) = shaders.getOrPut(id) { ShaderRunner(gl, Effects.createShader(id)) }

    fun destroy() {
        glEffects.values.forEach { it.destroy() }
        shaders.values.forEach { it.delete() }
        dissolve.delete()
    }
}
