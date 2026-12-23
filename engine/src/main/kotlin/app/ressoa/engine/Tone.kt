package app.ressoa.engine

import kotlinx.serialization.Serializable

/** Uma das até 4 ondas simultâneas da área Frequência. */
@Serializable
data class ToneVoice(
    val on: Boolean = true,
    val wave: WaveKind = WaveKind.SINE,
    val hz: Double = 60.0,
    /** Volume de 0 a 1. */
    val gain: Float = 1f,
    /** De -1 (esquerda) a 1 (direita). */
    val pan: Float = 0f,
    /** Largura do pulso, de 0,02 a 0,98. */
    val width: Float = 0.25f,
    /** Um ciclo desenhado à mão, quando [wave] é [WaveKind.DRAWN]. */
    val drawing: List<Float>? = null,
)

@Serializable
enum class SweepMode { ONCE, LOOP, PING_PONG }

/** Movimento aplicado a todas as ondas. Nulo é parado. */
@Serializable
data class Motion(
    val sweep: Sweep? = null,
    val pulse: Pulse? = null,
    val vibrato: Vibrato? = null,
    val swing: Swing? = null,
) {
    @Serializable
    data class Sweep(val fromHz: Double, val toHz: Double, val seconds: Float, val mode: SweepMode = SweepMode.PING_PONG)

    /** Volume que sobe e desce, [rate] vezes por segundo. */
    @Serializable
    data class Pulse(val rate: Float, val depth: Float = 1f)

    @Serializable
    data class Vibrato(val rate: Float, val semitones: Float)

    /** Sobe-e-desce lento em volta da frequência escolhida. */
    @Serializable
    data class Swing(val seconds: Float, val semitones: Float)
}

@Serializable
data class ToneSettings(
    val voices: List<ToneVoice> = listOf(ToneVoice()),
    val motion: Motion = Motion(),
) {
    val main: ToneVoice get() = voices.first()

    companion object {
        const val MAX_VOICES = 4
        const val MIN_HZ = 1.0
        const val MAX_HZ = 22_000.0
    }
}

/** Números de cada parâmetro de camada, iguais aos de `LayerParam` em `tone.h`. */
object ToneParam {
    const val ON = 0
    const val WAVE = 1
    const val FREQ = 2
    const val GAIN = 3
    const val PAN = 4
    const val WIDTH = 5
    const val PHASE = 6
    const val VIB_RATE = 7
    const val VIB_DEPTH = 8
    const val VIB_SHAPE = 9
    const val VIB2_RATE = 10
    const val VIB2_DEPTH = 11
    const val VIB2_SHAPE = 12
    const val SWEEP_FROM = 13
    const val SWEEP_TO = 14
    const val SWEEP_TIME = 15
    const val SWEEP_MODE = 16
    const val PITCH_ENV = 17
    const val PITCH_ENV_TIME = 18
    const val PITCH_RANDOM = 19
    const val TREM_RATE = 20
    const val TREM_DEPTH = 21
    const val TREM_SHAPE = 22
    const val TREM2_RATE = 23
    const val TREM2_DEPTH = 24
    const val TREM2_SHAPE = 25
    const val RING_HZ = 26
    const val RING_DEPTH = 27
    const val FM_RATIO = 28
    const val FM_INDEX = 29
    const val STEP_COUNT = 30
    const val STEP_RATE = 31
    const val STEP_RATE_END = 32
    const val STEP_RATE_TIME = 33
    const val STEP_JITTER = 34
    const val STEP_CHANCE = 35
    const val ENV_ATTACK = 36
    const val ENV_HOLD = 37
    const val ENV_DECAY = 38
    const val FILTER_TYPE = 39
    const val FILTER_HZ = 40
    const val FILTER_Q = 41
    const val FILTER_LFO_RATE = 42
    const val FILTER_LFO_DEPTH = 43
    const val FILTER_LFO_SHAPE = 44
    const val FILTER_ENV = 45
    const val FILTER_ENV_TIME = 46
    const val DRIVE = 47
    const val SEND_REVERB = 48
    const val SEND_DELAY = 49
    const val STEP_DELAY = 50
    const val STEP_WARP = 51
    const val STEP_GAIN_RANDOM = 52
    const val STEP_SEED = 53
    const val LFO_RESTART = 54
    const val TRANSPOSE = 55
    const val MAKEUP = 56
    const val STEP_GLIDE = 57
    const val STEP_REST = 58
    const val LFO_SEED = 59
    const val STEP_VELOCITY = 64
    const val STEP_PITCH = 80
    const val COUNT = 96

    const val LAYERS = 8
}

enum class LfoShape { SINE, TRIANGLE, SQUARE, RAMP_UP, RAMP_DOWN, STEPS, DRIFT }
enum class FilterKind { OFF, LOW_PASS, HIGH_PASS, BAND_PASS, NOTCH, LOW_PASS_24 }
