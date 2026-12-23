package app.ressoa.feature.play

import app.ressoa.engine.ChannelControl
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.FilterKind
import app.ressoa.engine.Instrument
import app.ressoa.engine.Patch
import app.ressoa.engine.ToneParam
import app.ressoa.engine.toys.Toy
import app.ressoa.engine.toys.Toys
import app.ressoa.playback.SoundHub
import app.ressoa.theory.Pitch
import app.ressoa.theory.Scale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10

/** Um som da área da criança, com o volume que ele tem sozinho. */
internal class Voice(val patch: Patch, val gain: Float = 0f, val delay: Float = 0f, val reverb: Float = 0f, val lowPass: Float = 5_200f) {
    val instrument: Instrument by lazy { Instrument.synth(patch) }
}

/** Os sons de uma cena, um por canal, e a escala em que ela toca. */
internal class VoiceSet(val scale: Scale, vararg val voices: Voice)

/**
 * Tudo o que soa em Brincar passa por aqui. Usa os últimos canais ao vivo, para não trocar os timbres das outras telas, e segura
 * o volume: quanto mais dedos ao mesmo tempo, mais baixo fica cada um.
 */
internal class KidSound(private val hub: SoundHub) {
    private val engine = hub.engine
    private val held = HashSet<Int>()
    private var set: VoiceSet? = null

    /** Soma dos volumes do que ainda soa, com a queda natural de cada nota. */
    private var crowd = 0f

    /** Um bicho falando pela área Frequência do motor. Só um fala por vez. */
    private var speaking = -TAIL

    /** A última nota e quanto ela ainda brilha, para a figura acesa do arco. */
    var glowNote = 60
        private set
    var glow = 0f
        private set

    /** Volume geral, de 0 a 1: só cai quando a área fecha. */
    private var master = 1f

    /** O último volume mandado ao motor. */
    private var sent = -1f

    fun tune(next: VoiceSet) {
        silence()
        set = next
        sent = -1f
        next.voices.forEachIndexed { i, voice ->
            val channel = FIRST + i
            engine.setInstrument(channel, voice.instrument.handle)
            engine.live.setChannel(ChannelControl.DELAY, voice.delay, channel)
            engine.live.setChannel(ChannelControl.REVERB, voice.reverb, channel)
            // O corte do modo infantil começa em 7,6 kHz; este vem antes, para não sobrar nada acima de 8 kHz.
            engine.live.setChannel(ChannelControl.LOW_PASS_HZ, voice.lowPass, channel)
        }
        level()
    }

    /** Bate uma nota que termina sozinha. Só serve a sons que morrem sem ninguém soltar. */
    fun strike(voice: Int, midi: Int, force: Float = 0.8f): Int {
        crowd += force
        shine(midi)
        level()
        return hub.note(midi.toFloat(), force, FIRST + voice)
    }

    /** Começa uma nota que soa até [release]. O número devolvido serve também a [slide]. */
    fun hold(voice: Int, midi: Int, force: Float = 0.8f): Int = strike(voice, midi, force).also { held += it }

    fun release(note: Int) {
        if (held.remove(note)) engine.live.release(note)
    }

    fun slide(note: Int, midi: Int, seconds: Float) {
        if (note in held) engine.live.slide(note, midi.toFloat(), seconds)
    }

    /** O bicho [toy] fala uma vez, com a voz levada para a nota [midi]. */
    fun speak(toy: Toy, midi: Int, seconds: Float) {
        if (!hub.ready()) return
        // Sem o sorteio de altura: aqui a voz repete sempre afinada com a escala.
        engine.loadScene(toy.layersAt(Pitch.midiToHz(midi)).map { gentle(it) + (ToneParam.PITCH_RANDOM to 0f) })
        engine.setToneRamp(Toys.RAMP_SECONDS)
        engine.playTone(true)
        speaking = seconds
        shine(midi)
        level()
    }

    /**
     * A mesma camada do bicho sem o que ela põe acima de 8 kHz, onde o ouvido da criança sofre mais: a distorção fica leve, e as
     * ressonâncias altas e os chiados passam por um corte bem mais íngreme.
     */
    private fun gentle(layer: Map<Int, Float>): Map<Int, Float> {
        val drive = layer[ToneParam.DRIVE] ?: 0f
        val softer = drive * 0.2f
        val sharp = layer[ToneParam.FILTER_TYPE] == FilterKind.BAND_PASS.ordinal.toFloat() && (layer[ToneParam.FILTER_HZ] ?: 0f) > 800f
        val gain = (layer[ToneParam.GAIN] ?: 1f) * loudness(drive) / loudness(softer) * if (sharp) 0.6f else 1f
        val calm = layer + mapOf(ToneParam.DRIVE to softer, ToneParam.GAIN to gain)
        if (!sharp) return calm
        return calm + mapOf(ToneParam.FILTER_TYPE to FilterKind.LOW_PASS_24.ordinal.toFloat(), ToneParam.FILTER_Q to 1.1f)
    }

    /** Quanto a distorção do motor aumenta um som fraco. */
    private fun loudness(drive: Float) = (1 + 8 * drive) / (1 + 1.2f * drive)

    private fun shine(midi: Int) {
        glowNote = midi
        glow = 1f
    }

    /** Avança o relógio do volume. Falso quando não há mais nada para ajustar. */
    fun step(dt: Float): Boolean {
        crowd *= exp(-dt / FADE)
        glow *= exp(-dt / FADE)
        if (speaking > -TAIL) {
            val before = speaking
            speaking -= dt
            if (before > 0f && speaking <= 0f) engine.playTone(false)
            if (speaking <= -TAIL) engine.restoreTone()
        }
        level()
        return crowd > 0.01f || speaking > -TAIL
    }

    /** Solta todas as notas. As caudas seguem sozinhas. */
    fun silence() {
        held.clear()
        for (i in 0 until CHANNELS) engine.live.releaseAll(FIRST + i)
        if (speaking > 0f) {
            engine.playTone(false)
            speaking = 0f
        }
    }

    /** Volume geral da área, para o som sumir devagar na saída. */
    fun fadeTo(level: Float) {
        master = level
        level()
    }

    /** Devolve ao motor tudo o que esta área mudou. */
    fun restore() {
        if (speaking > -TAIL) {
            engine.restoreTone()
            speaking = -TAIL
        }
        crowd = 0f
        master = 1f
        engine.setToneLevel(1f)
        for (i in 0 until CHANNELS) {
            val channel = FIRST + i
            engine.live.setChannel(ChannelControl.GAIN_DB, 0f, channel)
            engine.live.setChannel(ChannelControl.DELAY, 0f, channel)
            engine.live.setChannel(ChannelControl.REVERB, 0f, channel)
            engine.live.setChannel(ChannelControl.LOW_PASS_HZ, 0f, channel)
        }
    }

    private fun level() {
        val voices = set?.voices ?: return
        val company = maxOf(crowd, held.size * HELD)
        val room = master / (1f + CROWDING * company)
        if (abs(room - sent) < 0.002f && room > 0f) return
        sent = room
        voices.forEachIndexed { i, voice ->
            engine.live.setChannel(ChannelControl.GAIN_DB, if (room < 1e-4f) -80f else voice.gain + 20 * log10(room), FIRST + i)
        }
        engine.setToneLevel(master * TOY_LEVEL / (1f + CROWDING * company * 0.3f))
    }

    companion object {
        /** De 19 a 23: os primeiros canais ao vivo são de Notas e de Músicas. */
        const val CHANNELS = 5
        const val FIRST = LiveNotes.FIRST_CHANNEL + LiveNotes.CHANNELS - CHANNELS

        /** Segundos até uma nota deixar de contar na soma. */
        private const val FADE = 0.7f

        /**
         * Com 1, dez notas iguais batendo em fase somam no máximo o dobro de uma. Quem garante o teto é o limitador do motor; esta
         * conta evita que ele trabalhe o tempo todo e o som fique bombeando.
         */
        private const val CROWDING = 1f

        /** Quanto uma nota presa ocupa, depois que o ataque passou. */
        private const val HELD = 0.7f
        private const val TOY_LEVEL = 0.8f

        /** Quanto dura o fim da fala, depois que o motor começa a calar o bicho. */
        private const val TAIL = 0.4f
    }
}
