package app.ressoa.feature.notes

import app.ressoa.engine.LiveNotes
import app.ressoa.playback.SoundHub
import app.ressoa.theory.TimbreInfo
import kotlin.math.abs

/** Até quantos semitons, a partir da nota em que o dedo pousou, o som escorrega em vez de recomeçar. */
internal fun glideReach(timbre: TimbreInfo?): Int = when {
    // Piano ou harpa: sem um ataque novo, a segunda nota mal se ouve.
    timbre?.sustains == false -> 0
    // Esticada para longe, uma gravação perde o corpo do instrumento.
    timbre?.sampled == true -> 4
    else -> 127
}

/**
 * Os dedos sobre um teclado: cada um segura uma nota e solta só a dele. As funções são chamadas da thread principal.
 *
 * [onStart] e [onEnd] contam as teclas, e não os dedos: dois dedos na mesma tecla são uma nota só, que acaba com o último.
 */
internal class Hand(
    private val hub: SoundHub, private val channel: Int,
    private val onStart: (midi: Int, force: Float) -> Unit, private val onEnd: (midi: Int) -> Unit,
) {
    /** [anchor] é a nota em que o som atacou. */
    private class Held(var id: Int, var anchor: Int, var midi: Int)

    private val fingers = HashMap<Long, Held>()

    /** Veja [glideReach]. */
    var reach = 0

    val busy: Boolean get() = fingers.isNotEmpty()

    fun press(finger: Long, midi: Int, force: Float) {
        lift(finger)
        fingers[finger] = Held(hub.note(midi.toFloat(), force, channel), midi, midi)
        onStart(midi, force)
    }

    /** Um dedo que não está segurando nada, porque a tela saiu de vista no meio do gesto, não recomeça sozinho. */
    fun slide(finger: Long, to: Int, force: Float) {
        val held = fingers[finger] ?: return
        val from = held.midi
        if (from == to) return
        if (abs(to - held.anchor) <= reach) {
            hub.engine.live.slide(held.id, to.toFloat(), GLIDE_SECONDS)
        } else {
            val old = held.id
            held.id = hub.note(to.toFloat(), force, channel)
            held.anchor = to
            hub.engine.live.release(old)
        }
        held.midi = to
        ended(from)
        onStart(to, force)
    }

    fun lift(finger: Long) {
        val held = fingers.remove(finger) ?: return
        hub.engine.live.release(held.id)
        ended(held.midi)
    }

    fun liftAll() {
        fingers.keys.toList().forEach(::lift)
        hub.engine.live.releaseAll(channel)
    }

    private fun ended(midi: Int) {
        if (fingers.values.none { it.midi == midi }) onEnd(midi)
    }

    companion object {
        const val GLIDE_SECONDS = 0.045f
        const val CHANNEL = LiveNotes.FIRST_CHANNEL
    }
}
