package app.ressoa.feature.notes

import app.ressoa.engine.ChannelControl
import app.ressoa.engine.LiveNotes
import app.ressoa.playback.SoundHub
import app.ressoa.theory.Scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.roundToInt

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
 * As vozes do teremim. Cada dedo tem um canal só dele, porque o brilho e o volume são do canal: com a aba aberta, ele usa todos os canais
 * ao vivo, e [voiced] põe o timbre em um deles antes da nota. A altura, o brilho e o volume vão por controles que o motor alisa: entre
 * dois avisos da tela não há degrau.
 */
internal class Theremin(
    private val hub: SoundHub, private val scope: CoroutineScope, private val voiced: (channel: Int) -> Unit,
    private val onStart: (midi: Int, force: Float, seconds: Double) -> Unit,
    private val onEnd: (midi: Int, seconds: Double) -> Unit,
) {
    private class Voice(val channel: Int, val id: Int, var midi: Int, val force: Float) {
        /** A nota para onde a mão parece ir, e desde quando. */
        var going = midi
        var since = 0.0
        var level = 0f

        /** O que desfaz a mudança de volume do brilho. */
        var even = 0f
        var levelAt = 0.0

        /** Leva o volume até a última medida, se a caneta parar de mandar. */
        var rest: Job? = null
    }

    private val voices = LinkedHashMap<Long, Voice>()

    /** Os canais soltos, do que está quieto há mais tempo ao que acabou de soar: o fim de uma nota não é cortado por outra. */
    private val free = ArrayDeque(CHANNELS)

    /** O volume que cada brilho muda no timbre de agora, ou nulo enquanto não foi medido. */
    var evenness: Evenness? = null

    val busy: Boolean get() = voices.isNotEmpty()

    /** O dedo tem voz. Com mais dedos do que canais, os últimos não têm. */
    fun sounds(finger: Long): Boolean = finger in voices

    /** [level] é o volume de 0 a 1, já com o que a caneta mediu. */
    fun press(finger: Long, pitch: Float, bright: Float, level: Float, seconds: Double) {
        lift(finger, seconds)
        val channel = free.removeFirstOrNull() ?: return
        voiced(channel)
        // Antes da nota: um canal calado vai direto ao valor, sem varredura no ataque.
        val even = shine(channel, bright, pitch)
        hub.engine.live.setChannel(ChannelControl.GAIN_DB, decibels(level, even), channel)
        val voice = Voice(channel, hub.note(pitch, FORCE, channel), pitch.roundToInt(), FORCE)
        voice.even = even
        voice.since = seconds
        voice.level = level
        voice.levelAt = seconds
        voices[finger] = voice
        onStart(voice.midi, voice.force, seconds)
    }

    fun move(finger: Long, pitch: Float, bright: Float, seconds: Double) {
        val voice = voices[finger] ?: return
        hub.engine.live.slide(voice.id, pitch, SLIDE_SECONDS)
        voice.even = shine(voice.channel, bright, pitch)
        hub.engine.live.setChannel(ChannelControl.GAIN_DB, decibels(voice.level, voice.even), voice.channel)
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
        hub.engine.live.setChannel(ChannelControl.GAIN_DB, decibels(voice.level, voice.even), voice.channel)
        voice.rest?.cancel()
        voice.rest = scope.launch {
            delay(REST_MILLIS)
            voice.level = level
            hub.engine.live.setChannel(ChannelControl.GAIN_DB, decibels(level, voice.even), voice.channel)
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
        CHANNELS.forEach(hub.engine.live::releaseAll)
    }

    /** Devolve os canais como estavam: outras áreas também tocam neles. */
    fun reset(channels: List<Int> = CHANNELS) = channels.forEach {
        hub.engine.live.setChannel(ChannelControl.GAIN_DB, 0f, it)
        hub.engine.live.setChannel(ChannelControl.LOW_PASS_HZ, 0f, it)
        hub.engine.live.setChannel(ChannelControl.DRIVE, 0f, it)
    }

    /**
     * Embaixo o som é abafado; em cima ele se abre e ganha harmônicos, que é o que se ouve de brilho em um timbre quase puro. Devolve os
     * decibéis que mantêm o volume.
     */
    private fun shine(channel: Int, bright: Float, pitch: Float): Float {
        val shine = evenness?.shine(pitch, bright) ?: Shine.of(pitch, bright)
        hub.engine.live.setChannel(ChannelControl.LOW_PASS_HZ, shine.cutHz, channel)
        hub.engine.live.setChannel(ChannelControl.DRIVE, shine.drive, channel)
        return shine.gainDb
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
        /** Primeiro os que as outras abas não usam: o fim de uma nota do teclado não é cortado por quem passa para cá. */
        val CHANNELS = (3 until LiveNotes.CHANNELS).map { LiveNotes.FIRST_CHANNEL + it } + (0..2).map { LiveNotes.FIRST_CHANNEL + it }
        const val FORCE = 0.85f
        const val SLIDE_SECONDS = 0.03f
        const val STAY_SECONDS = 0.07
        const val PRESSURE_SECONDS = 0.012
        const val REST_MILLIS = 40L

        /** O ouvido sente o volume em proporção. No zero a caneta mal encosta, e o som quase some. */
        fun decibels(level: Float, even: Float = 0f): Float =
            if (level < 0.001f) -60f else ((30 * log10(level)).coerceAtMost(0f) + even).coerceAtLeast(-60f)
    }
}
