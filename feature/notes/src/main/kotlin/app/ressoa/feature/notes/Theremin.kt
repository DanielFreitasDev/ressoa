package app.ressoa.feature.notes

import app.ressoa.engine.ChannelControl
import app.ressoa.engine.LiveNotes
import app.ressoa.playback.SoundHub
import app.ressoa.theory.Pitch
import app.ressoa.theory.Scale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** As notas em volta de um ponto do teremim. */
internal object Snap {
    /**
     * Leva [pitch] na direção da nota mais próxima da escala. [strength] vai de 0, livre, a 1, colado. No meio do caminho a nota ganha
     * um trecho parado em volta dela, do tamanho da força, e o que sobra entre dois trechos passa mais depressa: a altura nunca salta.
     */
    fun pull(pitch: Float, scale: Scale, strength: Float): Float {
        if (strength <= 0f) return pitch
        val near = nearest(pitch, scale)
        if (strength >= 1f) return near.toFloat()
        val away = pitch - near
        val edge = (if (away >= 0) next(near, scale, 1) - near else near - next(near, scale, -1)) / 2f
        val u = (abs(away) / edge).coerceAtMost(1f)
        val pulled = if (u <= strength) 0f else (u - strength) / (1 - strength)
        return near + (if (away < 0) -pulled else pulled) * edge
    }

    fun nearest(pitch: Float, scale: Scale): Int {
        val middle = pitch.roundToInt()
        return (middle - 7..middle + 7).filter { it in scale }.minBy { abs(it - pitch) }
    }

    private fun next(midi: Int, scale: Scale, step: Int): Int {
        var at = midi + step
        while (at !in scale) at += step
        return at
    }
}

/**
 * As vozes do teremim. Cada dedo tem um canal só dele, porque o brilho e o volume são do canal. A altura, o brilho e o volume vão por
 * controles que o motor alisa: entre dois avisos da tela não há degrau.
 */
internal class Theremin(
    private val hub: SoundHub, private val scope: CoroutineScope, private val onStart: (midi: Int, force: Float, seconds: Double) -> Unit,
    private val onEnd: (midi: Int, seconds: Double) -> Unit,
) {
    private class Voice(val channel: Int, val id: Int, var midi: Int, val force: Float) {
        /** A nota para onde a mão parece ir, e desde quando. */
        var going = midi
        var since = 0.0
        var level = 0f
        var levelAt = 0.0

        /** Leva o volume até a última medida, se a caneta parar de mandar. */
        var rest: Job? = null
    }

    private val voices = LinkedHashMap<Long, Voice>()

    /** Os canais soltos, do que está quieto há mais tempo ao que acabou de soar: o fim de uma nota não é cortado por outra. */
    private val free = ArrayDeque((0 until VOICES).map { FIRST_CHANNEL + it })

    val busy: Boolean get() = voices.isNotEmpty()

    /** [level] é o volume de 0 a 1, já com o que a caneta mediu. */
    fun press(finger: Long, pitch: Float, bright: Float, level: Float, seconds: Double) {
        lift(finger, seconds)
        val channel = free.removeFirstOrNull() ?: return
        // Antes da nota: um canal calado vai direto ao valor, sem varredura no ataque.
        shine(channel, bright, pitch)
        hub.engine.live.setChannel(ChannelControl.GAIN_DB, decibels(level), channel)
        val voice = Voice(channel, hub.note(pitch, FORCE, channel), pitch.roundToInt(), FORCE)
        voice.since = seconds
        voice.level = level
        voice.levelAt = seconds
        voices[finger] = voice
        onStart(voice.midi, voice.force, seconds)
    }

    fun move(finger: Long, pitch: Float, bright: Float, seconds: Double) {
        val voice = voices[finger] ?: return
        hub.engine.live.slide(voice.id, pitch, SLIDE_SECONDS)
        shine(voice.channel, bright, pitch)
        follow(voice, pitch, seconds)
    }

    /**
     * Uma amostra da pressão. Todas passam por aqui, também as que a tela juntou em um aviso só, e o filtro as pesa pelo tempo de cada
     * uma: um pico curto da caneta não vira um estalo, e um aperto de verdade chega inteiro. [last] manda o resultado ao motor.
     */
    fun press(finger: Long, level: Float, seconds: Double, last: Boolean) {
        val voice = voices[finger] ?: return
        val passed = (seconds - voice.levelAt).coerceIn(0.0, 0.1)
        voice.levelAt = maxOf(seconds, voice.levelAt)
        voice.level += (level - voice.level) * (1 - exp(-passed / PRESSURE_SECONDS)).toFloat()
        if (!last) return
        hub.engine.live.setChannel(ChannelControl.GAIN_DB, decibels(voice.level), voice.channel)
        voice.rest?.cancel()
        voice.rest = scope.launch {
            delay(REST_MILLIS)
            voice.level = level
            hub.engine.live.setChannel(ChannelControl.GAIN_DB, decibels(level), voice.channel)
        }
    }

    fun lift(finger: Long, seconds: Double) {
        val voice = voices.remove(finger) ?: return
        settle(voice, seconds)
        voice.rest?.cancel()
        hub.engine.live.release(voice.id)
        free.addLast(voice.channel)
        onEnd(voice.midi, seconds)
    }

    fun liftAll(seconds: Double) {
        voices.keys.toList().forEach { lift(it, seconds) }
        repeat(VOICES) { hub.engine.live.releaseAll(FIRST_CHANNEL + it) }
    }

    /** Devolve os canais como estavam: outras áreas também tocam neles. */
    fun reset() = repeat(VOICES) {
        hub.engine.live.setChannel(ChannelControl.GAIN_DB, 0f, FIRST_CHANNEL + it)
        hub.engine.live.setChannel(ChannelControl.LOW_PASS_HZ, 0f, FIRST_CHANNEL + it)
        hub.engine.live.setChannel(ChannelControl.DRIVE, 0f, FIRST_CHANNEL + it)
    }

    /**
     * Embaixo o som é abafado; em cima ele se abre e ganha harmônicos, que é o que se ouve de brilho em um timbre quase puro. O corte
     * acompanha a nota: no mesmo ponto do palco, uma aguda não fica mais fraca que uma grave.
     */
    private fun shine(channel: Int, bright: Float, pitch: Float) {
        val b = bright.coerceIn(0f, 1f)
        val cut = Pitch.midiToHz(pitch.toDouble()).toFloat() * 1.25f * 2f.pow(b * 5f)
        hub.engine.live.setChannel(ChannelControl.LOW_PASS_HZ, cut.coerceAtMost(18_000f), channel)
        hub.engine.live.setChannel(ChannelControl.DRIVE, ((b - 0.3f) / 0.7f).coerceAtLeast(0f) * 0.75f, channel)
    }

    /** Escreve em notas o que a mão faz: só vale a altura em que ela se demora, e não as que ela atravessa. */
    private fun follow(voice: Voice, pitch: Float, seconds: Double) {
        settle(voice, seconds)
        // Meio semitom e mais um pouco: na divisa entre duas notas, o tremor da mão não escreve um trinado.
        if (abs(pitch - voice.going) < 0.6f) return
        voice.going = pitch.roundToInt()
        voice.since = seconds
    }

    private fun settle(voice: Voice, seconds: Double) {
        if (voice.going == voice.midi || seconds - voice.since < STAY_SECONDS) return
        onEnd(voice.midi, voice.since)
        voice.midi = voice.going
        onStart(voice.midi, voice.force, voice.since)
    }

    companion object {
        const val FIRST_CHANNEL = LiveNotes.FIRST_CHANNEL + 3
        const val VOICES = 5
        const val FORCE = 0.85f
        const val SLIDE_SECONDS = 0.03f
        const val STAY_SECONDS = 0.07
        const val PRESSURE_SECONDS = 0.012
        const val REST_MILLIS = 40L

        /** O ouvido sente o volume em proporção. No zero a caneta mal encosta, e o som quase some. */
        fun decibels(level: Float): Float = if (level < 0.001f) -60f else (30 * log10(level)).coerceIn(-60f, 0f)
    }
}
