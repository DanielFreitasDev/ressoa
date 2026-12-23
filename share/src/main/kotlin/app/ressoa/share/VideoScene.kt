package app.ressoa.share

import app.ressoa.visual.EffectDirector
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.GlEffect
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTransition
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlDissolve

/**
 * O palco do vídeo: o efeito [locked] do começo ao fim ou, nulo, os que a música pede, com as mesmas trocas da tela. Só os que estão em
 * cena existem: cada um guarda texturas do tamanho do vídeo, e o celular já está ocupado codificando.
 */
internal class VideoScene(
    private val gl: Gl,
    private val locked: EffectId?,
    private val width: Int,
    private val height: Int,
    private val shown: (EffectId) -> EffectId = Effects::shown,
    private val create: (EffectId) -> GlEffect = ::videoEffect,
) {
    private val director = EffectDirector()
    private var transition = locked?.let { StageTransition(shown(it)) }
    private val live = LinkedHashMap<EffectId, GlEffect>()
    private val dissolve = lazy { GlDissolve(gl) }
    private var waited = 0

    /** Desenha o quadro do instante [nanos] do vídeo. */
    fun draw(frame: SoundFrame, settings: StageSettings, nanos: Long, framebuffer: Int) {
        val transition = stage(frame, nanos) ?: return blank(settings, framebuffer)
        val scene = transition.at(nanos)
        val from = scene.from
        if (from == null) {
            effect(scene.to).draw(frame, settings, framebuffer)
        } else {
            val amount = transition.progress(scene, nanos)
            dissolve.value.draw(effect(from), effect(scene.to), amount, frame, settings, width, height, framebuffer)
        }
        transition.ready(scene.to, nanos)
        val gone = live.keys.filter { it != scene.to && it != from }
        for (id in gone) live.remove(id)?.destroy()
        if (from == null && dissolve.isInitialized()) dissolve.value.release()
    }

    private fun stage(frame: SoundFrame, nanos: Long): StageTransition? {
        if (locked != null) return transition
        // Nos primeiros quadros o som ainda não começou, e a música não disse em que ponto está: em um trecho do meio, o efeito seria o
        // do começo dela.
        if (transition == null && !frame.phase.sounds && waited++ < LONGEST_WAIT) return null
        val wanted = shown(director.direct(frame) ?: EffectId.PLATE)
        return transition?.also { it.request(wanted, nanos + (director.inSeconds * 1e9).toLong(), director.cut) }
            ?: StageTransition(wanted).also { transition = it }
    }

    private fun blank(settings: StageSettings, framebuffer: Int) {
        val c = settings.theme.plate
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.clearColor((c shr 16 and 0xFF) / 255f, (c shr 8 and 0xFF) / 255f, (c and 0xFF) / 255f, 1f)
        gl.clear(Gl.COLOR_BUFFER_BIT)
    }

    private fun effect(id: EffectId) = live.getOrPut(id) {
        create(id).also {
            it.create(gl)
            it.resize(width, height)
        }
    }

    fun destroy() {
        live.values.forEach { it.destroy() }
        live.clear()
        if (dissolve.isInitialized()) dissolve.value.delete()
    }

    private companion object {
        /** Meio segundo, em quadros. */
        const val LONGEST_WAIT = 30
    }
}
