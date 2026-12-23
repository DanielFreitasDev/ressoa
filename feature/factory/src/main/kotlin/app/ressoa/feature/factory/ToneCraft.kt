package app.ressoa.feature.factory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import app.ressoa.design.Ressoa
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.engine.factory.FilterStyle
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.theory.Pitch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * "Virar nota": guarda o som da área Frequência como timbre, põe na bancada e chama [onReady] com o id dele, para abrir a Fábrica.
 * Se a frequência estava tocando, a frase da Fábrica assume o lugar dela.
 */
@Composable
fun rememberToneToNote(state: FactoryState, onReady: (String) -> Unit): (ToneSettings) -> Unit {
    val nouns = stringArrayResource(R.array.tone_nouns)
    val moves = stringArrayResource(R.array.tone_moves)
    val still = stringResource(R.string.tone_still)
    val title = stringResource(R.string.factory_title)
    val english = Ressoa.english
    val ready by rememberUpdatedState(onReady)
    return remember(state, nouns, moves, still, title, english) {
        { tone -> state.receive(tone, toneName(tone, nouns, moves, still, english), title) { ready(it) } }
    }
}

/** "Serra que treme" ou, sem movimento, "Serra em Lá4". */
internal fun toneName(tone: ToneSettings, nouns: Array<String>, moves: Array<String>, still: String, english: Boolean): String {
    val main = tone.leading
    val noun = nouns[main.wave.ordinal]
    val motion = tone.motion
    val move = listOf(motion.sweep, motion.pulse, motion.vibrato, motion.swing).indexOfFirst { it != null }
    return if (move >= 0) moves[move].format(noun) else still.format(noun, Pitch.name(Pitch.nearest(main.hz).midi, english))
}

/** A onda que dá nome e altura ao timbre: a mesma que `ToneTimbre` escolhe. */
private val ToneSettings.leading: ToneVoice
    get() = heard.let { on -> on.firstOrNull { !it.wave.isNoise } ?: on.firstOrNull() ?: voices.first() }

private val ToneSettings.heard get() = voices.filter { it.on && it.gain > 0f }

private fun ToneVoice.cycle(points: Int): FloatArray =
    if (wave != WaveKind.DRAWN) wave.cycle(points, width)
    else drawing?.takeIf { it.isNotEmpty() }?.let { d -> FloatArray(points) { d[it * d.size / points] } } ?: FloatArray(points)

/** As ondas somadas durante um ciclo da principal, com pico 1. */
internal fun ToneSettings.wave(points: Int): FloatArray {
    val main = leading
    val sum = FloatArray(points)
    for (voice in heard.ifEmpty { listOf(main) }) {
        val cycle = voice.cycle(points)
        val ratio = voice.hz / main.hz
        for (i in sum.indices) sum[i] += voice.gain * cycle[(i * ratio).toInt().mod(points)]
    }
    val peak = sum.maxOf { abs(it) }.coerceAtLeast(1e-6f)
    return FloatArray(points) { sum[it] / peak }
}

/**
 * O desenho mais parecido com este som, para quem quer mexer nele: os harmônicos da onda principal e das que soam em múltiplos dela,
 * com o mesmo vibrato e a mesma pulsação. O que não cabe em barras (uma varredura, uma quinta) fica de fora.
 */
internal fun ToneSettings.toDesign(): TimbreDesign {
    val main = leading
    val bars = FloatArray(TimbreDesign.BARS)
    for (voice in heard.ifEmpty { listOf(main) }) {
        if (voice.wave.isNoise) continue
        val step = (voice.hz / main.hz).roundToInt()
        if (step < 1 || abs(voice.hz / main.hz - step) > 0.02) continue
        val cycle = voice.cycle(ANALYSIS)
        for (n in 1..TimbreDesign.BARS / step) bars[n * step - 1] += voice.gain * harmonic(cycle, n)
    }
    val top = bars.max()
    val knobs = buildList {
        add(Knob.ATTACK to 0.008f)
        add(Knob.SUSTAIN to 1f)
        add(Knob.RELEASE to 0.12f)
        add(Knob.ROOM to 0f)
        if (main.wave.isNoise) add(Knob.BREATH to 1f)
        motion.vibrato?.let { add(Knob.VIBRATO to it.semitones); add(Knob.VIBRATO_SPEED to it.rate) }
        motion.pulse?.let { add(Knob.SWAY_VOLUME to it.depth); add(Knob.SWAY_SPEED to it.rate) }
    }
    val shares = if (top > 0f) bars.map { (it / top).takeIf { share -> share > FAINT } ?: 0f } else listOf(1f)
    return TimbreDesign.of(shares, FilterStyle.OFF, knobs = knobs.toTypedArray())
}

/** Força do harmônico [n] em um ciclo. */
private fun harmonic(cycle: FloatArray, n: Int): Float {
    var re = 0.0
    var im = 0.0
    for (i in cycle.indices) {
        re += cycle[i] * cos(2 * PI * n * i / cycle.size)
        im += cycle[i] * sin(2 * PI * n * i / cycle.size)
    }
    return (hypot(re, im) * 2 / cycle.size).toFloat()
}

private const val ANALYSIS = 512

/** Resto de arredondamento da conta: uma quadrada não tem harmônicos pares. */
private const val FAINT = 0.004f
