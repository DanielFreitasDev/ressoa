package app.ressoa.share

import android.util.Log
import app.ressoa.visual.EffectDirector
import app.ressoa.visual.EffectId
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
    private val create: (EffectId) -> GlEffect = ::videoEffect,
) {
    private val director = EffectDirector()
    private var transition = locked?.let(::StageTransition)
    private val live = LinkedHashMap<EffectId, GlEffect>()
    private val dissolve = lazy { GlDissolve(gl) }
    private var waited = 0

    /** Os que a placa de vídeo deste aparelho não desenha: outro entra no lugar, como no palco. */
    private val refused = mutableSetOf<EffectId>()

    /** Desenha o quadro do instante [nanos] do vídeo. */
    fun draw(frame: SoundFrame, settings: StageSettings, nanos: Long, framebuffer: Int) {
        val transition = stage(frame, nanos) ?: return blank(settings, framebuffer)
        var scene = transition.at(nanos)
        while (!stands(scene.to, transition)) scene = transition.at(nanos)
        val from = scene.from
        val to = live.getValue(scene.to)
        if (from == null) {
            to.draw(frame, settings, framebuffer)
        } else {
            val amount = transition.progress(scene, nanos)
            dissolve.value.draw(live.getValue(from), to, amount, frame, settings, width, height, framebuffer)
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
        val wanted = (director.direct(frame) ?: EffectId.PLATE).orAnother(refused)
        return transition?.also { it.request(wanted, nanos + (director.inSeconds * 1e9).toLong(), director.cut) }
            ?: StageTransition(wanted).also { transition = it }
    }

    private fun blank(settings: StageSettings, framebuffer: Int) {
        val c = settings.theme.plate
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.clearColor((c shr 16 and 0xFF) / 255f, (c shr 8 and 0xFF) / 255f, (c and 0xFF) / 255f, 1f)
        gl.clear(Gl.COLOR_BUFFER_BIT)
    }

    /** Monta [id], se ele ainda não está de pé. Falso se a placa de vídeo o recusa: outro já entrou no lugar dele em [transition]. */
    private fun stands(id: EffectId, transition: StageTransition): Boolean {
        if (id in live) return true
        try {
            live[id] = create(id).also {
                it.create(gl)
                it.resize(width, height)
            }
            return true
        } catch (e: IllegalStateException) {
            refused += id
            val instead = id.orAnother(refused)
            if (instead == id) throw e
            Log.w("Ressoa", "este aparelho não desenha ${id.pt} no vídeo; entra ${instead.pt}", e)
            transition.refuse(id, instead)
            return false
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
