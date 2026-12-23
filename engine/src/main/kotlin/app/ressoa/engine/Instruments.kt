package app.ressoa.engine

import app.ressoa.theory.Drum
import kotlin.math.pow

/** Números dos ajustes de amostras, iguais aos de `SampleParam` em `sample_voice.h`. */
internal object SampleParam {
    const val GAIN = 0
    const val ATTACK = 1
    const val RELEASE = 2
    const val VELOCITY = 3
    const val BRIGHT = 4
    const val VIBRATO_HZ = 5
    const val VIBRATO_DEPTH = 6
    const val VIBRATO_DELAY = 7
    const val VIBRATO_RISE = 8
    const val WHEEL_GAIN = 9
    const val WHEEL_VIBRATO = 10
    const val PAN = 11
    const val MONO = 12
    const val GLIDE = 13
    const val SEND_REVERB = 14
    const val SEND_DELAY = 15
    const val SEND_CHORUS = 16
    const val PARAM_COUNT = 17
}

/** Como tocar gravações. O que ficar nulo usa o valor do arquivo ou o padrão do motor. */
data class SampleSettings(
    /** dB, somados ao do arquivo. */
    val gain: Float = 0f,
    /** Segundos. */
    val attack: Float? = null,
    val release: Float? = null,
    /** Quanto a força da nota muda o volume, de 0 a 1. */
    val velocity: Float? = null,
    /** Oitavas de brilho que a nota mais fraca perde. */
    val bright: Float? = null,
    val vibrato: SampleVibrato? = null,
    /** Quanto a modulação do canal comanda o volume, de 0 a 1. */
    val wheelGain: Float? = null,
    val pan: Float? = null,
    val mono: MonoMode = MonoMode.POLY,
    /** Segundos de uma nota até a outra, quando elas se ligam. */
    val glide: Float? = null,
    /** Envio próprio aos efeitos, de 0 a 1, somado ao do canal. */
    val reverb: Float? = null,
    val delay: Float? = null,
    val chorus: Float? = null,
) {
    internal fun values(fileGain: Float, fileRelease: Float?): FloatArray {
        val out = FloatArray(SampleParam.PARAM_COUNT) { Float.NaN }
        fun put(id: Int, value: Float?) { if (value != null) out[id] = value }
        put(SampleParam.GAIN, gain + fileGain)
        put(SampleParam.ATTACK, attack)
        put(SampleParam.RELEASE, release ?: fileRelease)
        put(SampleParam.VELOCITY, velocity)
        put(SampleParam.BRIGHT, bright)
        put(SampleParam.VIBRATO_HZ, vibrato?.hz)
        put(SampleParam.VIBRATO_DEPTH, vibrato?.semitones)
        put(SampleParam.VIBRATO_DELAY, vibrato?.delay)
        put(SampleParam.VIBRATO_RISE, vibrato?.rise)
        put(SampleParam.WHEEL_VIBRATO, vibrato?.wheel)
        put(SampleParam.WHEEL_GAIN, wheelGain)
        put(SampleParam.PAN, pan)
        put(SampleParam.MONO, mono.ordinal.toFloat())
        put(SampleParam.GLIDE, glide)
        put(SampleParam.SEND_REVERB, reverb)
        put(SampleParam.SEND_DELAY, delay)
        put(SampleParam.SEND_CHORUS, chorus)
        return out
    }
}

/** [wheel] é quanto a modulação do canal comanda a profundidade: em 1, sem ela não há vibrato. */
data class SampleVibrato(
    val semitones: Float, val hz: Float = 5.2f, val delay: Float = 0.35f, val rise: Float = 0.5f, val wheel: Float = 0f,
)

/** Peça de bateria feita de síntese. */
class SynthPiece(
    val patch: Patch,
    /** dB. */
    val gain: Float = 0f,
    val pan: Float = 0f,
    /** Peças com o mesmo número, diferente de zero, calam umas às outras. */
    val choke: Int = 0,
    /** A nota que o timbre toca. */
    val note: Float = 60f,
)

/** Uma gravação dentro de um instrumento, na ordem em que o motor a conhece. */
internal class Zone(
    val path: String, val root: Float, val cents: Float, val gain: Float,
    val low: Int, val high: Int, val velLow: Int, val velHigh: Int, val loopStart: Int, val loopEnd: Int,
    /** Memória que ocupa depois de aberta. */
    val bytes: Long,
) {
    /** Peça de bateria a que pertence, ou -1. */
    var drum = -1
    var loaded = false
    val here: Long get() = if (loaded) bytes else 0L

    /** Bytes de cópias que já saíram do instrumento, mas que uma nota ainda toca. */
    var leaving = 0L

    /** Último pedido que precisou dela; a menor sai primeiro quando falta memória. */
    var usedAt = 0L
}

/**
 * Um som pronto para um canal. Nasce aqui e é entregue ao motor por [handle]; quando ninguém precisar mais dele, [retire]
 * passa o endereço a quem vai apagá-lo, que é o motor se alguma nota puder estar usando.
 */
class Instrument internal constructor(private val address: Long, val shape: Int, internal val zones: List<Zone> = emptyList()) {
    internal var retired = false
        private set

    val handle: Long
        get() = synchronized(this) {
            check(!retired) { "o instrumento já foi aposentado" }
            address
        }

    /** Depois disto o instrumento não pode mais ser usado. Sem [drop], apaga na hora: só vale se o motor nunca o recebeu. */
    fun retire(drop: (Long) -> Unit = NativeInstruments::drop) = synchronized(this) {
        if (!retired) {
            retired = true
            drop(address)
        }
    }

    /** Faz [action] com o endereço, se o instrumento ainda vale. Aposentar espera, então [action] precisa ser breve. */
    internal fun <T> whileAlive(otherwise: T, action: (Long) -> T): T =
        synchronized(this) { if (retired) otherwise else action(address) }

    /**
     * Toca uma nota fora do tempo real e devolve [total] segundos intercalados, esquerda e direita. Serve para medir e
     * conferir timbres; solta a nota depois de [held] segundos.
     */
    fun play(pitch: Float, velocity: Float = 0.8f, held: Float = 1f, total: Float = held, bpm: Float = 120f): FloatArray {
        val out = FloatArray((total * AudioEngine.SAMPLE_RATE).toInt() * 2)
        whileAlive(Unit) { NativeInstruments.play(it, pitch, velocity, held, bpm / 60f, out) }
        return out
    }

    companion object {
        /** [shape] volta na fotografia do motor, para o visual saber que instrumento está tocando. */
        fun synth(patch: Patch, shape: Int = 0) =
            Instrument(NativeInstruments.synth(patch.values, patch.cycles, patch.harmonics, shape), shape)

        /**
         * Um som calculado na hora: [sound], em estéreo intercalado, toca até [loopEnd] e volta a [loopStart]. A tecla [root] o toca como
         * ele é.
         */
        fun recorded(
            sound: FloatArray, root: Float, loopStart: Int, loopEnd: Int, settings: SampleSettings = SampleSettings(), shape: Int = 0,
        ): Instrument {
            val address = NativeInstruments.sampled(
                settings.values(0f, null), floatArrayOf(root, 0f, 1f), intArrayOf(0, 127, 1, 127, loopStart, loopEnd), shape,
            )
            check(NativeInstruments.putZone(address, 0, NativeInstruments.recording(sound, 2))) { "o laço passa do fim do som" }
            return Instrument(address, shape)
        }

        fun kit(pieces: Map<Drum, SynthPiece>, shape: Int = 0): Instrument {
            val address = NativeInstruments.kit(FloatArray(0), FloatArray(0), IntArray(0), shape)
            addPieces(address, pieces)
            return Instrument(address, shape)
        }

        internal fun addPieces(kit: Long, pieces: Map<Drum, SynthPiece>) = pieces.forEach { (drum, p) ->
            NativeInstruments.synthPiece(
                kit, drum.midi, p.choke, decibels(p.gain), p.pan, p.note, p.patch.values, p.patch.cycles, p.patch.harmonics,
            )
        }

        internal fun decibels(db: Float): Float = 10f.pow(db / 20f)
    }
}
