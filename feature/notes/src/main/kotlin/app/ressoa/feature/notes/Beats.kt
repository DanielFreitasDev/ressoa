package app.ressoa.feature.notes

import android.os.SystemClock
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EventKind
import app.ressoa.engine.EventReader
import app.ressoa.engine.LiveNotes
import app.ressoa.playback.SoundHub
import app.ressoa.theory.Drum
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

/**
 * Os dedos sobre as peças da bateria. Um dedo que fica repete a batida no andamento.
 *
 * A rajada anda pelo relógio do motor: cada batida é pedida um pouco antes, já com a amostra em que deve sair. Pelo relógio da tela, os
 * intervalos variariam com cada quadro atrasado e com o tamanho dos pedidos da saída, que em uma caixinha Bluetooth se ouve.
 */
internal class Beats(
    private val hub: SoundHub, private val scope: CoroutineScope,
    /** Uma batida saiu, com a força e a hora dela em segundos, no relógio dos toques. */
    private val onHit: (Drum, Float, Double) -> Unit, private val onEnd: (Drum) -> Unit,
) {
    private class Hit(val id: Int, val force: Float, val at: Double)

    private class Held(val drum: Drum, val first: Int) {
        /** A amostra em que a primeira batida saiu do motor. */
        var from: Long? = null
        var sounding = first
        var roll: Job? = null

        /** As batidas marcadas que ainda não saíram. */
        val ahead = ArrayDeque<Hit>()
    }

    private val fingers = HashMap<Long, Held>()
    private val events = EventReader()

    val busy: Boolean get() = fingers.isNotEmpty()

    /** [step] é o tempo entre duas batidas da rajada, em milissegundos. Ele é lido de novo a cada uma, para o andamento mudar no meio. */
    fun press(finger: Long, drum: Drum, force: Float, accent: () -> Int, step: () -> Double) {
        lift(finger)
        val pressed = SystemClock.uptimeMillis() / 1000.0
        val held = Held(drum, hub.note(drum.midi.toFloat(), force, CHANNEL))
        fingers[finger] = held
        onHit(drum, force, pressed)
        held.roll = scope.launch {
            val from = startOf(held)
            // Quem só bateu e tirou o dedo sem pressa não queria rajada: ela começa na primeira batida depois disso.
            var at = 0.0
            var count = 0
            do { at += step(); count++ } while (at < HOLD_MILLIS)
            var last = held.first
            fun next() = from + (at * AudioEngine.SAMPLE_RATE / 1000).roundToLong()
            while (true) {
                while (next() < hub.engine.frames + AHEAD) {
                    val frame = next()
                    // Depois de um engasgo longo, as que já passaram soariam todas juntas.
                    if (frame > hub.engine.frames) {
                        val push = if (count % accent() == 0) force else force * 0.72f
                        val id = hub.note(drum.midi.toFloat(), push, CHANNEL, frame)
                        if (id == LiveNotes.NONE) return@launch
                        hub.engine.live.release(last, frame)
                        last = id
                        held.ahead += Hit(id, push, pressed + at / 1000)
                    }
                    at += step()
                    count++
                }
                listen()
                delay(TICK_MILLIS)
            }
        }
    }

    /** Espera a primeira batida de [held] sair do motor: com a saída fechada, ela só sai depois de a saída abrir. */
    private suspend fun startOf(held: Held): Long {
        while (true) {
            listen()
            held.from?.let { return it }
            delay(TICK_MILLIS)
        }
    }

    /** Conta à tela e à gravação as batidas que o motor diz que saíram. Pela hora, contariam também as que uma ligação calou. */
    private fun listen() {
        while (hub.engine.events(events) > 0) {
            for (i in 0 until events.count) {
                if (events.type(i) != EventKind.NOTE_ON || events.channel(i) != CHANNEL) continue
                val id = events.id(i)
                for (held in fingers.values) {
                    if (held.first == id) held.from = events.frames[i]
                    val hit = held.ahead.find { it.id == id } ?: continue
                    held.ahead -= hit
                    held.sounding = id
                    onHit(held.drum, hit.force, hit.at)
                }
            }
        }
    }

    fun lift(finger: Long) {
        listen()
        val held = fingers.remove(finger) ?: return
        held.roll?.cancel()
        held.ahead.forEach { hub.engine.live.release(it.id) }
        hub.engine.live.release(held.sounding)
        if (fingers.values.none { it.drum == held.drum }) onEnd(held.drum)
    }

    fun liftAll() {
        fingers.keys.toList().forEach(::lift)
        hub.engine.live.releaseAll(CHANNEL)
    }

    companion object {
        const val CHANNEL = LiveNotes.FIRST_CHANNEL + 1
        const val HOLD_MILLIS = 230.0

        /** Com quantas amostras de folga uma batida é pedida: 0,3 s. Um celular ocupado chega a parar a tela por mais de 0,15 s. */
        private const val AHEAD = AudioEngine.SAMPLE_RATE * 3 / 10
        private const val TICK_MILLIS = 10L
    }
}
