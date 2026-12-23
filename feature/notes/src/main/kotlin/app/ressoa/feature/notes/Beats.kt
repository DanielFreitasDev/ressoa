package app.ressoa.feature.notes

import android.os.SystemClock
import app.ressoa.engine.LiveNotes
import app.ressoa.playback.SoundHub
import app.ressoa.theory.Drum
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Os dedos sobre as peças da bateria. Um dedo que fica repete a batida no andamento. */
internal class Beats(
    private val hub: SoundHub, private val scope: CoroutineScope,
    private val onHit: (Drum, Float) -> Unit, private val onEnd: (Drum) -> Unit,
) {
    private class Held(val drum: Drum, var id: Int, var roll: Job? = null)

    private val fingers = HashMap<Long, Held>()

    val busy: Boolean get() = fingers.isNotEmpty()

    /** [step] é o tempo entre duas batidas da rajada, em milissegundos. Ele é lido de novo a cada uma, para o andamento mudar no meio. */
    fun press(finger: Long, drum: Drum, force: Float, accent: () -> Int, step: () -> Double) {
        lift(finger)
        val held = Held(drum, hub.note(drum.midi.toFloat(), force, CHANNEL))
        fingers[finger] = held
        onHit(drum, force)
        held.roll = scope.launch {
            val start = SystemClock.uptimeMillis()
            // Quem só bateu e tirou o dedo sem pressa não queria rajada: ela começa na primeira batida depois disso.
            var at = 0.0
            var count = 0
            do { at += step(); count++ } while (at < HOLD_MILLIS)
            while (true) {
                delay((start + at - SystemClock.uptimeMillis()).toLong().coerceAtLeast(1))
                val strong = count % accent() == 0
                val push = if (strong) force else force * 0.72f
                val hit = hub.note(drum.midi.toFloat(), push, CHANNEL)
                if (hit == LiveNotes.NONE) break
                hub.engine.live.release(held.id)
                held.id = hit
                onHit(drum, push)
                at += step()
                count++
            }
        }
    }

    fun lift(finger: Long) {
        val held = fingers.remove(finger) ?: return
        held.roll?.cancel()
        hub.engine.live.release(held.id)
        if (fingers.values.none { it.drum == held.drum }) onEnd(held.drum)
    }

    fun liftAll() {
        fingers.keys.toList().forEach(::lift)
        hub.engine.live.releaseAll(CHANNEL)
    }

    companion object {
        const val CHANNEL = LiveNotes.FIRST_CHANNEL + 1
        const val HOLD_MILLIS = 230.0
    }
}
