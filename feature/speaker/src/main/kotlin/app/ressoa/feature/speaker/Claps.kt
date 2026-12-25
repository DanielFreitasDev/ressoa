package app.ressoa.feature.speaker

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EventKind
import app.ressoa.engine.EventReader
import app.ressoa.engine.LiveNotes
import app.ressoa.playback.SoundHub
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Uma palma por segundo, contado em amostras, e o instante exato em que cada uma saiu do motor. */
internal class Claps(private val hub: SoundHub, private val scope: CoroutineScope) {
    private val events = EventReader()

    /** Amostras do motor em que as últimas palmas saíram, da mais velha para a mais nova. */
    private val frames = LongArray(32)
    private var count = 0
    private var newest = LiveNotes.NONE
    private var beating: Job? = null

    fun start() {
        if (beating != null) return
        hub.current.value?.let { if (it.playing.value) hub.pause(it) }
        hub.bank.assign(hub.engine, CHANNEL, Role.DRUMS, Kit.TR909.id)
        // O que outras telas tocaram antes não interessa.
        while (hub.engine.events(events) > 0) Unit
        count = 0
        hub.warmUp()
        beating = scope.launch {
            delay(500)
            var clap = LiveNotes.NONE
            var next = LiveNotes.NOW
            while (true) {
                val before = clap
                clap = hub.note(Drum.CLAP.midi.toFloat(), 0.9f, CHANNEL, next)
                // Cada uma marca a seguinte. Se ela não sai, outro som tomou a vez, e a contagem recomeça.
                val out = withTimeoutOrNull(PERIOD_MILLIS * 2) { cameOut(clap) }
                if (out == null) hub.engine.live.releaseAll(CHANNEL) else hub.engine.live.release(before)
                next = if (out == null) LiveNotes.NOW else out + PERIOD_MILLIS * AudioEngine.SAMPLE_RATE / 1000
            }
        }
    }

    fun stop() {
        beating?.cancel() ?: return
        beating = null
        hub.engine.live.releaseAll(CHANNEL)
        hub.coolDown()
    }

    /** Espera a palma [id] sair e devolve a amostra dela. */
    private suspend fun cameOut(id: Int): Long {
        while (id == LiveNotes.NONE || newest != id) {
            delay(20)
            refresh()
        }
        return frames[count - 1]
    }

    /** Lê do motor as palmas novas. */
    fun refresh() {
        while (hub.engine.events(events) > 0) {
            for (i in 0 until events.count) {
                if (events.type(i) != EventKind.NOTE_ON || events.channel(i) != CHANNEL) continue
                if (count == frames.size) frames.copyInto(frames, 0, 1) else count++
                frames[count - 1] = events.frames[i]
                newest = events.id(i)
            }
        }
    }

    /** Segundos entre a última palma e a amostra [frame]; infinito antes da primeira. */
    fun since(frame: Long): Float {
        for (i in count - 1 downTo 0) if (frames[i] <= frame) return (frame - frames[i]) / RATE
        return Float.POSITIVE_INFINITY
    }

    /** Segundos entre a palma e o toque dado em [frame]. Um toque responde mais à palma que passou do que à que vem: atraso é o comum. */
    fun delayOf(frame: Long): Double? {
        for (i in 0 until count) {
            val late = (frame - frames[i]) / RATE.toDouble()
            if (late >= -EARLY && late < PERIOD_MILLIS / 1000.0 - EARLY) return late
        }
        // Quem se adianta muito toca antes de o motor contar a palma seguinte; ela vem um segundo depois da última.
        val late = if (count == 0) return null else (frame - frames[count - 1]) / RATE.toDouble() - PERIOD_MILLIS / 1000.0
        return late.takeIf { it >= -EARLY && it < PERIOD_MILLIS / 1000.0 - EARLY }
    }

    companion object {
        /** Uma por segundo: metade do limite de dois clarões, e larga o bastante para não confundir uma palma com a vizinha. */
        const val PERIOD_MILLIS = 1_000L
        const val CHANNEL = LiveNotes.FIRST_CHANNEL + LiveNotes.CHANNELS - 1
        private const val EARLY = 0.35
        private const val RATE = AudioEngine.SAMPLE_RATE.toFloat()
    }
}

/**
 * O atraso, em segundos, a partir de quanto cada toque veio depois da sua palma. Nulo quando os toques estão espalhados demais.
 *
 * Em um ritmo constante as pessoas batem junto com o som, e não em reação a ele: adiantam uns 30 ms, que é mais ou menos o que a tela
 * demora para contar um toque. Por isso a mediana dos toques já é o atraso, sem desconto.
 */
internal fun delayFrom(taps: List<Double>): Double? {
    if (taps.size < 5) return null
    val middle = taps.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
    val near = taps.filter { abs(it - middle) <= SCATTER }
    return if (near.size < taps.size * 0.7) null else near.average()
}

/** Quanto um toque pode se afastar dos outros, em segundos. */
private const val SCATTER = 0.07
