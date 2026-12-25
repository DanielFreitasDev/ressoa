package app.ressoa.feature.frequency

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ressoa.design.Fader
import app.ressoa.design.PlateKey
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.engine.Motion
import app.ressoa.engine.SweepMode
import app.ressoa.engine.WaveKind
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Um dos lados do botão de tocar: duas fileiras de teclas ou de ajustes, conforme a aba. */
@Composable
internal fun SidePad(state: FrequencyState, accent: State<Color>, left: Boolean, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val row = Modifier.weight(1f).fillMaxWidth()
        UpperPad(state, accent, left, row)
        LowerPad(state, accent, left, row)
    }
}

/** A fileira que muda com a aba: teclas de oitava e dezena, ou os ajustes do que está aberto. */
@Composable
internal fun UpperPad(state: FrequencyState, accent: State<Color>, left: Boolean, modifier: Modifier) = when {
    // Uma brincadeira só muda de altura.
    state.toy != null -> WideKeys(state, left, modifier)
    state.panel == Panel.MIX && state.tone.voices.size > 1 -> MixFader(state, accent, left, modifier)
    state.panel == Panel.MOTION && state.tuned != null -> MotionFader(state, state.tone.motion, accent, left, modifier)
    state.panel == Panel.WAVE && state.voice.wave == WaveKind.PULSE && left -> PulseWidth(state, accent, modifier)
    else -> WideKeys(state, left, modifier)
}

/** As teclas finas, perto do polegar; na varredura, as duas pontas dela. */
@Composable
internal fun LowerPad(state: FrequencyState, accent: State<Color>, left: Boolean, modifier: Modifier) {
    val sweep = state.tone.motion.sweep.takeIf { state.toy == null && state.panel == Panel.MOTION && state.tuned == MotionKind.SWEEP }
    if (sweep == null) return FineKeys(state, left, modifier)
    val locale = LocalConfiguration.current.locales[0]
    val color = { accent.value }
    if (left) EndKey(state, SweepEnd.FROM, stringResource(R.string.sweep_from, shortHz(sweep.fromHz, locale)), color, modifier)
    else EndKey(state, SweepEnd.TO, stringResource(R.string.sweep_to, shortHz(sweep.toHz, locale)), color, modifier)
}

/** Oitava e dezena. As teclas maiores ficam na fileira de cima, e as finas, perto do polegar. */
@Composable
private fun WideKeys(state: FrequencyState, left: Boolean, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val key = Modifier.weight(1f).fillMaxHeight()
        if (left) {
            val short = stringResource(R.string.freq_octave_down_short)
            StepKey(state, short, stringResource(R.string.freq_octave_down), key) { octave(false) }
            StepKey(state, "−10", stringResource(R.string.freq_minus, "10"), key) { step(-10.0) }
        } else {
            StepKey(state, "+10", stringResource(R.string.freq_plus, "10"), key) { step(10.0) }
            StepKey(state, stringResource(R.string.freq_octave_up_short), stringResource(R.string.freq_octave_up), key) { octave(true) }
        }
    }
}

@Composable
private fun StepKey(state: FrequencyState, label: String, description: String, modifier: Modifier, onStep: FrequencyState.() -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    RepeatKey(label, description, { state.onStep() }, modifier) { formatHz(state.shownHz, locale) + " Hz" }
}

@Composable
private fun FineKeys(state: FrequencyState, left: Boolean, modifier: Modifier) {
    val tenth = if (Ressoa.english) "0.1" else "0,1"
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val key = Modifier.weight(1f).fillMaxHeight()
        if (left) {
            StepKey(state, "−$tenth", stringResource(R.string.freq_minus, tenth), key) { step(-0.1) }
            StepKey(state, "−1", stringResource(R.string.freq_minus, "1"), key) { step(-1.0) }
        } else {
            StepKey(state, "+1", stringResource(R.string.freq_plus, "1"), key) { step(1.0) }
            StepKey(state, "+$tenth", stringResource(R.string.freq_plus, tenth), key) { step(0.1) }
        }
    }
}

@Composable
private fun PulseWidth(state: FrequencyState, accent: State<Color>, modifier: Modifier) {
    val width = state.voice.width
    Fader(
        { (width - 0.02f) / 0.48f }, { state.setWidth(0.02f + 0.48f * it) },
        stringResource(R.string.freq_width), "${(width * 100).roundToInt()}%",
        { accent.value }, modifier,
    )
}

@Composable
private fun MixFader(state: FrequencyState, accent: State<Color>, left: Boolean, modifier: Modifier) {
    val voice = state.voice
    if (left) {
        // O ouvido sente o volume em proporção, e não em soma: a raiz deixa o curso mais uniforme.
        Fader(
            { voice.gain.pow(0.5f) }, { state.setGain(it * it) },
            stringResource(R.string.freq_volume), "${(voice.gain.pow(0.5f) * 100).roundToInt()}%",
            { accent.value }, modifier,
        )
    } else {
        val side = when {
            abs(voice.pan) < 0.01f -> stringResource(R.string.pan_middle)
            voice.pan < 0 -> stringResource(R.string.pan_left, (-voice.pan * 100).roundToInt())
            else -> stringResource(R.string.pan_right, (voice.pan * 100).roundToInt())
        }
        Fader(
            { voice.pan / 2 + 0.5f }, { state.setPan(it * 2 - 1) }, stringResource(R.string.freq_side), side, { accent.value },
            modifier, center = true,
        )
    }
}

@Composable
private fun MotionFader(state: FrequencyState, motion: Motion, accent: State<Color>, left: Boolean, row: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val color = { accent.value }
    val speed = stringResource(R.string.motion_speed)
    val time = stringResource(R.string.motion_time)
    val amount = stringResource(R.string.motion_amount)
    when (state.tuned) {
        MotionKind.SWEEP -> {
            val sweep = motion.sweep ?: return
            if (left) {
                Fader(
                    { SWEEP_TIME.of(sweep.seconds) }, { at -> state.tune { it.copy(sweep = it.sweep?.copy(seconds = SWEEP_TIME.at(at))) } },
                    time, seconds(sweep.seconds, locale), color, row,
                )
            } else {
                val mode = stringResource(
                    when (sweep.mode) {
                        SweepMode.ONCE -> R.string.sweep_once
                        SweepMode.LOOP -> R.string.sweep_loop
                        SweepMode.PING_PONG -> R.string.sweep_ping_pong
                    },
                )
                PlateKey(mode, state::nextSweepMode, row, description = stringResource(R.string.sweep_mode, mode))
            }
        }
        MotionKind.PULSE -> {
            val pulse = motion.pulse ?: return
            if (left) Fader(
                { PULSE_RATE.of(pulse.rate) }, { at -> state.tune { it.copy(pulse = it.pulse?.copy(rate = PULSE_RATE.at(at))) } },
                speed, rate(pulse.rate, locale), color, row,
            )
            else Fader(
                { pulse.depth }, { at -> state.tune { it.copy(pulse = it.pulse?.copy(depth = at)) } },
                amount, "${(pulse.depth * 100).roundToInt()}%", color, row,
            )
        }
        MotionKind.VIBRATO -> {
            val vibrato = motion.vibrato ?: return
            if (left) Fader(
                { VIBRATO_RATE.of(vibrato.rate) }, { at -> state.tune { it.copy(vibrato = it.vibrato?.copy(rate = VIBRATO_RATE.at(at))) } },
                speed, rate(vibrato.rate, locale), color, row,
            )
            else Fader(
                { VIBRATO_WIDTH.of(vibrato.semitones) },
                { at -> state.tune { it.copy(vibrato = it.vibrato?.copy(semitones = VIBRATO_WIDTH.at(at))) } },
                amount, semitones(vibrato.semitones, locale), color, row,
            )
        }
        MotionKind.SWING -> {
            val swing = motion.swing ?: return
            if (left) Fader(
                { SWING_TIME.of(swing.seconds) }, { at -> state.tune { it.copy(swing = it.swing?.copy(seconds = SWING_TIME.at(at))) } },
                time, seconds(swing.seconds, locale), color, row,
            )
            else Fader(
                { SWING_WIDTH.of(swing.semitones) },
                { at -> state.tune { it.copy(swing = it.swing?.copy(semitones = SWING_WIDTH.at(at))) } },
                amount, semitones(swing.semitones, locale), color, row,
            )
        }
        null -> Unit
    }
}

/** Parte do movimento que vale agora, e não do que a tela mostrava: dois polegares podem mexer nos dois controles ao mesmo tempo. */
private fun FrequencyState.tune(edit: (Motion) -> Motion) = retune(edit(tone.motion))

/** Escolhe a ponta da varredura que a roda muda. */
@Composable
private fun EndKey(state: FrequencyState, end: SweepEnd, label: String, accent: () -> Color, modifier: Modifier) =
    PlateKey(
        label, { state.sweepEnd = end }, modifier, selected = state.sweepEnd == end, accent = accent,
        style = RessoaType.material.labelLarge,
    )

/** Faixa em que cada passo do controle multiplica o valor, como o ouvido espera de velocidade e tempo. */
internal class Curve(private val low: Float, private val high: Float) {
    fun at(position: Float): Float = low * (high / low).pow(position.coerceIn(0f, 1f))
    fun of(value: Float): Float = (ln(value / low) / ln(high / low)).coerceIn(0f, 1f)
}

private val SWEEP_TIME = Curve(0.2f, 60f)
private val PULSE_RATE = Curve(0.2f, 40f)
private val VIBRATO_RATE = Curve(0.5f, 14f)
private val VIBRATO_WIDTH = Curve(0.05f, 3f)
private val SWING_TIME = Curve(0.25f, 30f)
private val SWING_WIDTH = Curve(0.5f, 24f)

private fun seconds(value: Float, locale: Locale) = String.format(locale, if (value < 10) "%.1f s" else "%.0f s", value)
private fun rate(value: Float, locale: Locale) = String.format(locale, if (value < 10) "%.1f/s" else "%.0f/s", value)

@Composable
private fun semitones(value: Float, locale: Locale) =
    stringResource(R.string.semitones_short, String.format(locale, if (value < 10) "%.1f" else "%.0f", value))
