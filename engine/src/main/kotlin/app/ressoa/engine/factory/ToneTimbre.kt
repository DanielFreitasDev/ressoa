package app.ressoa.engine.factory

import app.ressoa.engine.LfoShape
import app.ressoa.engine.ModDest
import app.ressoa.engine.ModSource
import app.ressoa.engine.Motion
import app.ressoa.engine.OscWave
import app.ressoa.engine.Patch
import app.ressoa.engine.PatchBuilder
import app.ressoa.engine.SweepMode
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.engine.patch
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow

/**
 * "Virar nota": o som da área Frequência como timbre. A nota tocada é a frequência da primeira onda ligada, e as outras guardam a
 * distância musical até ela. Tocado em [note], soa como lá.
 *
 * O volume é o de uma nota, não o da área Frequência: os dois diferem por uma constante, a mesma para todas as ondas. Entre as ondas,
 * o que vale é a proporção; uma onda sozinha dá o mesmo timbre a 30% ou a 100%.
 */
object ToneTimbre {
    /** A nota, com fração, em que o timbre soa na altura original. */
    fun note(tone: ToneSettings): Float {
        return (69 + 12 * log2(leading(sounding(tone)).hz / 440)).toFloat()
    }

    /** As ondas somadas durante um ciclo da que dá a altura, com pico 1. */
    fun wave(tone: ToneSettings, points: Int): FloatArray {
        val heard = sounding(tone)
        val main = leading(heard)
        val sum = FloatArray(points)
        for (voice in heard) {
            val cycle = cycle(voice, points)
            val ratio = voice.hz / main.hz
            for (i in sum.indices) sum[i] += voice.gain * cycle[(i * ratio).toInt().mod(points)]
        }
        val peak = sum.maxOf(::abs).coerceAtLeast(1e-6f)
        return FloatArray(points) { sum[it] / peak }
    }

    private fun cycle(voice: ToneVoice, points: Int): FloatArray =
        if (voice.wave != WaveKind.DRAWN) voice.wave.cycle(points, voice.width)
        else drawing(voice).let { d -> FloatArray(points) { d[it * d.size / points] } }

    fun toJson(tone: ToneSettings): String = JSON.encodeToString(ToneSettings.serializer(), tone)

    /** Nulo se [text] não descreve um som. Campo desconhecido é ignorado. */
    fun fromJson(text: String): ToneSettings? = try {
        JSON.decodeFromString(ToneSettings.serializer(), text)
    } catch (_: IllegalArgumentException) {  // inclui os erros do JSON
        null
    }

    fun patch(tone: ToneSettings): Patch {
        val heard = sounding(tone)
        val main = leading(heard)
        val total = heard.sumOf { it.gain.toDouble() }
        return patch {
            val shift = move(tone.motion, main, heard)
            heard.forEachIndexed { i, v ->
                osc(i) {
                    if (v.wave == WaveKind.DRAWN) cycle(drawing(v)) else wave = OscWave.entries[v.wave.ordinal]
                    width = v.width.orElse(0.25f).coerceIn(0.02f, 0.98f)
                    val semitones = (12 * log2(v.hz / main.hz) + shift).coerceIn(-FARTHEST, FARTHEST)
                    semis = semitones.coerceIn(-60.0, 60.0).toFloat()
                    cents = ((semitones - semis) * 100).toFloat()
                    // Lá o lado abaixa o ouvido oposto; aqui a potência é constante. Este ângulo dá o mesmo volume em cada ouvido.
                    val left = (1 - v.pan).coerceIn(0f, 1f)
                    val right = (1 + v.pan).coerceIn(0f, 1f)
                    pan = (atan2(right, left) * 4 / PI - 1).toFloat()
                    level = (trim(v.wave) * v.gain / total * hypot(left, right) / SQRT2).toFloat()
                    fixedPhase()
                }
            }
            amp { attack = 0.008f; decay = 0f; sustain = 1f; release = 0.12f }
        }
    }

    /** As ondas ligadas, com números que o motor aceita. Se não sobrar nenhuma, um seno. */
    private fun sounding(tone: ToneSettings): List<ToneVoice> =
        tone.voices.filter { it.on && it.gain > 0f }.take(ToneSettings.MAX_VOICES).map {
            it.copy(
                hz = if (!it.hz.isFinite()) 440.0 else it.hz.coerceIn(ToneSettings.MIN_HZ, ToneSettings.MAX_HZ),
                gain = it.gain.coerceAtMost(1f), pan = it.pan.orElse(0f).coerceIn(-1f, 1f),
            )
        }.ifEmpty { listOf(ToneVoice(hz = 440.0)) }

    /** A onda que dá a altura: a primeira que não é chiado. */
    private fun leading(heard: List<ToneVoice>): ToneVoice = heard.firstOrNull { !it.wave.isNoise } ?: heard.first()

    private fun drawing(voice: ToneVoice): FloatArray =
        voice.drawing.orEmpty().map { it.orElse(0f).coerceIn(-1f, 1f) }.toFloatArray().takeIf { it.size > 1 } ?: floatArrayOf(0f, 0f)

    private fun Float.orElse(other: Float) = if (isFinite()) this else other

    /**
     * Liga os movimentos e devolve quantos semitons somar a todas as ondas. O motor dá dois LFOs a cada timbre: a varredura e a
     * pulsação passam na frente, e o que faltar vai para a FM, se sobrar um oscilador. O sobe-e-desce é o primeiro a sair.
     */
    private fun PatchBuilder.move(motion: Motion, main: ToneVoice, heard: List<ToneVoice>): Double {
        val free = mutableListOf(0, 1)
        fun take(shape: LfoShape, hz: Double, phase: Float = 0f): ModSource? {
            val i = free.removeFirstOrNull() ?: return null
            lfo(i) { this.shape = shape; this.hz = hz.toFloat().orElse(1f).coerceIn(0f, FASTEST); this.phase = phase }
            return if (i == 0) ModSource.LFO0 else ModSource.LFO1
        }

        var shift = 0.0
        motion.sweep?.takeIf { it.fromHz > 0 && it.toHz > 0 && it.fromHz.isFinite() && it.toHz.isFinite() }?.let { sweep ->
            val from = (12 * log2(sweep.fromHz / main.hz)).coerceIn(-FARTHEST, FARTHEST)
            val to = (12 * log2(sweep.toHz / main.hz)).coerceIn(-FARTHEST, FARTHEST)
            val seconds = sweep.seconds.orElse(10f).coerceIn(0.02f, LONGEST)
            if (sweep.mode == SweepMode.ONCE) {
                env { attack = 0f; decay = seconds; sustain = 0f; curve = 0f; release = LONGEST }
                link(ModSource.ENV, ModDest.PITCH, (from - to).toFloat())
                shift = to
            } else {
                val loop = sweep.mode == SweepMode.LOOP
                val lfo = if (loop) take(LfoShape.RAMP_UP, 1.0 / seconds) else take(LfoShape.TRIANGLE, 0.5 / seconds, phase = 0.75f)
                link(lfo!!, ModDest.PITCH, ((to - from) / 2).toFloat())
                shift = (from + to) / 2
            }
        }
        motion.pulse?.takeIf { it.depth > 0 }?.let {
            link(take(LfoShape.SINE, it.rate.toDouble())!!, ModDest.GAIN, it.depth.coerceAtMost(1f))
        }

        val swing = motion.swing?.takeIf { it.semitones != 0f && it.semitones.isFinite() }
        val vibrato = motion.vibrato?.takeIf { it.semitones != 0f && it.semitones.isFinite() }
        val spare = heard.size < PatchBuilder.OSCS
        // Com um LFO só para os dois, o sobe-e-desce fica com ele: é lento e largo demais para a FM.
        val viaFm = vibrato != null && spare && free.size < (if (swing != null) 2 else 1)
        if (vibrato != null && !viaFm) {
            take(LfoShape.SINE, vibrato.rate.toDouble())?.let { link(it, ModDest.PITCH, vibrato.semitones.coerceIn(-WIDEST, WIDEST)) }
        }
        if (swing != null) {
            take(LfoShape.TRIANGLE, 1.0 / max(swing.seconds.orElse(4f), 0.05f))
                ?.let { link(it, ModDest.PITCH, swing.semitones.coerceIn(-WIDEST, WIDEST)) }
        }
        if (viaFm) vibrateByFm(vibrato!!, main.hz * 2.0.pow(-shift / 12), heard)
        return shift
    }

    /**
     * Vibrato sem LFO: um seno lento desloca a fase das ondas, que passam pelas frequências delas quando a nota é [center] Hz. O
     * desvio de frequência é o índice vezes a velocidade, então o índice dobra a cada oitava para o vibrato ter os mesmos semitons
     * em todas as notas. O motor leva junto na varredura até os osciladores de Hz fixo: a velocidade deste vibrato sobe e desce com
     * ela, e só na média é a pedida.
     */
    private fun PatchBuilder.vibrateByFm(vibrato: Motion.Vibrato, center: Double, heard: List<ToneVoice>) {
        val modulator = heard.size
        val rate = vibrato.rate.orElse(5f).coerceIn(0.1f, FASTEST)
        osc(modulator) {
            wave = OscWave.SINE
            level = 0f
            hz = rate
            fixedPhase(0.75f)
        }
        fmKey = -1f
        val swing = MIDDLE_C * (2.0.pow(abs(vibrato.semitones).coerceAtMost(WIDEST) / 12.0) - 1) / rate
        heard.forEachIndexed { i, v ->
            if (!v.wave.isNoise) fm(from = modulator, to = i, index = (swing * v.hz / center).toFloat().coerceAtMost(HIGHEST_INDEX))
        }
    }

    /** Os mesmos números de `trim` em `tone.cpp`, que igualam a sensação de volume entre as ondas. */
    private fun trim(wave: WaveKind): Float = when (wave) {
        WaveKind.SQUARE, WaveKind.PULSE -> 0.80f
        WaveKind.SAW_UP, WaveKind.SAW_DOWN -> 0.90f
        WaveKind.WHITE_NOISE -> 0.35f
        WaveKind.PINK_NOISE -> 0.80f
        WaveKind.BROWN_NOISE -> 0.95f
        else -> 1f
    }

    /** Alcance de um oscilador: 60 semitons e mais 12 em cents. */
    private const val FARTHEST = 72.0

    // As outras faixas do motor.
    private const val LONGEST = 60f
    private const val FASTEST = 40f
    private const val WIDEST = 60f
    private const val HIGHEST_INDEX = 32f
    private const val MIDDLE_C = 261.6256
    private const val SQRT2 = 1.4142135f

    private val JSON = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        allowSpecialFloatingPointValues = true
        encodeDefaults = true
    }
}
