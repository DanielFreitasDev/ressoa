package app.ressoa.feature.frequency

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.StripCell
import app.ressoa.design.WaveGlyph
import app.ressoa.design.rememberStripScroll
import app.ressoa.design.stripPlace
import app.ressoa.design.stripScroll
import app.ressoa.engine.Motion
import app.ressoa.engine.SweepMode
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.WaveKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val CELL = 72.dp

/** Os símbolos das ondas, desenhados pela mesma função que gera o som. */
@Composable
internal fun WaveStrip(state: FrequencyState, accent: State<Color>) {
    val m = Ressoa.material
    val english = Ressoa.english
    val group = stringResource(R.string.freq_waves)
    val voice = state.voice
    val saved by state.drawings.collectAsStateWithLifecycle()
    val sounding = if (voice.wave == WaveKind.DRAWN) saved.firstOrNull { it.points == voice.drawing } else null
    // O desenho que ainda não tem nome ganha uma casa só dele, para não se perder ao provar outra onda.
    val unnamed = state.unnamed(saved)
    val strip = rememberStripScroll(sounding?.id ?: voice.wave)
    Row(Modifier.fillMaxSize().stripScroll(strip).selectableGroup().semantics { contentDescription = group }.padding(horizontal = 12.dp)) {
        WaveKind.entries.filter { it != WaveKind.DRAWN || unnamed != null }.forEach { wave ->
            val on = wave == voice.wave && sounding == null && state.toy == null
            val drawing = unnamed.takeIf { wave == WaveKind.DRAWN }
            val choose = { if (drawing == null) state.setWave(wave) else state.setDrawing(drawing) }
            StripCell(if (english) wave.en else wave.pt, on, choose, Modifier.stripPlace(strip, wave), CELL) {
                WaveGlyph(
                    wave, { if (on) accent.value else m.resting }, Modifier.size(44.dp, 26.dp),
                    width = voice.width, drawing = drawing, stroke = if (on) 3.dp else 1.8.dp,
                )
            }
        }
        saved.forEach { drawing ->
            val on = drawing == sounding && state.toy == null
            val choose = { state.setDrawing(drawing.points) }
            StripCell(drawing.name, on, choose, Modifier.stripPlace(strip, drawing.id).widthIn(max = 120.dp), CELL) {
                WaveGlyph(
                    WaveKind.DRAWN, { if (on) accent.value else m.resting }, Modifier.size(44.dp, 26.dp),
                    drawing = drawing.points, stroke = if (on) 3.dp else 1.8.dp,
                )
            }
        }
        StripCell(stringResource(R.string.freq_draw), false, state::startDrawing, width = CELL, role = Role.Button) {
            Icon(RessoaIcons.Draw, null, Modifier.size(26.dp), tint = m.resting)
        }
    }
}

/** As até quatro ondas que soam juntas. A altura do desenho é o volume de cada uma. */
@Composable
internal fun MixStrip(state: FrequencyState, accent: State<Color>) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    val group = stringResource(R.string.freq_mix)
    val names = state.tone.voices.map { shortHz(it.hz, locale) + " Hz" }
    Row(Modifier.fillMaxSize().selectableGroup().semantics { contentDescription = group }.padding(horizontal = 12.dp)) {
        state.tone.voices.forEachIndexed { i, voice ->
            val on = i == state.selected && state.toy == null
            StripCell(names[i], on, { state.select(i) }, Modifier.weight(1f), words = names) {
                WaveGlyph(
                    voice.wave, { if (on) accent.value else m.resting },
                    Modifier.size(52.dp, 26.dp).graphicsLayer {
                        scaleY = 0.12f + 0.88f * voice.gain
                        translationX = voice.pan * 8.dp.toPx()
                    },
                    width = voice.width, drawing = voice.drawing, stroke = if (on) 3.dp else 1.8.dp,
                )
            }
        }
        if (state.tone.voices.size < ToneSettings.MAX_VOICES) {
            StripCell(stringResource(R.string.freq_add_wave), false, state::addVoice, Modifier.weight(1f), role = Role.Button) {
                Icon(RessoaIcons.Add, null, Modifier.size(26.dp), tint = m.resting)
            }
        }
        repeat(ToneSettings.MAX_VOICES - 1 - state.tone.voices.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** Os quatro movimentos, cada um desenhado pela curva que ele faz. */
@Composable
internal fun MotionStrip(state: FrequencyState, accent: State<Color>) {
    val m = Ressoa.material
    val group = stringResource(R.string.freq_motion)
    val names = MotionKind.entries.map { motionName(it) }
    Row(Modifier.fillMaxSize().semantics { contentDescription = group }.padding(horizontal = 12.dp)) {
        MotionKind.entries.forEach { kind ->
            val on = state.toy == null && state.tone.motion.has(kind)
            StripCell(names[kind.ordinal], on, { state.tapMotion(kind) }, Modifier.weight(1f), role = Role.Switch, words = names) {
                MotionGlyph(
                    kind, state.tone.motion, { if (on) accent.value else m.resting }, Modifier.size(52.dp, 26.dp),
                    if (on) 3.dp else 1.8.dp,
                )
            }
        }
    }
}

@Composable
internal fun motionName(kind: MotionKind): String = stringResource(
    when (kind) {
        MotionKind.SWEEP -> R.string.motion_sweep
        MotionKind.PULSE -> R.string.motion_pulse
        MotionKind.VIBRATO -> R.string.motion_vibrato
        MotionKind.SWING -> R.string.motion_swing
    },
)

/** A curva do movimento no tempo, com a velocidade e a força que estão valendo. */
@Composable
internal fun MotionGlyph(kind: MotionKind, motion: Motion, color: () -> Color, modifier: Modifier = Modifier, stroke: Dp = 2.dp) {
    val path = remember { Path() }
    val falls = (motion.sweep?.let { it.toHz < it.fromHz }) ?: false
    val mode = motion.sweep?.mode ?: SweepMode.PING_PONG
    val depth = when (kind) {
        MotionKind.PULSE -> motion.pulse?.depth ?: 0.9f
        MotionKind.VIBRATO -> ((motion.vibrato?.semitones ?: 0.5f) / 1.2f).coerceIn(0.25f, 1f)
        MotionKind.SWING -> ((motion.swing?.semitones ?: 7f) / 12f).coerceIn(0.3f, 1f)
        MotionKind.SWEEP -> 1f
    }
    Spacer(
        modifier.drawWithCache {
            path.reset()
            val inset = stroke.toPx()
            val w = size.width - inset * 2
            val h = size.height - inset * 2
            fun plot(points: Int, y: (Float) -> Float) {
                for (i in 0..points) {
                    val t = i / points.toFloat()
                    val at = inset + w * t
                    val up = inset + h * (0.5f - 0.5f * y(t))
                    if (i == 0) path.moveTo(at, up) else path.lineTo(at, up)
                }
            }
            when (kind) {
                MotionKind.SWEEP -> when (mode) {
                    SweepMode.ONCE -> plot(32) { t -> (if (falls) -1f else 1f) * (minOf(t / 0.72f, 1f) * 2f - 1f) }
                    SweepMode.PING_PONG -> plot(48) { t -> (if (falls) -1f else 1f) * (1f - 2f * abs(1f - (t * 2f) % 2f)) }
                    SweepMode.LOOP -> repeat(2) { k ->
                        val x = inset + w * k / 2f
                        path.moveTo(x, if (falls) inset else inset + h)
                        path.lineTo(x + w / 2f, if (falls) inset + h else inset)
                        if (k == 0) path.lineTo(x + w / 2f, if (falls) inset else inset + h)
                    }
                }
                MotionKind.PULSE -> plot(160) { t ->
                    sin(t * 2 * PI.toFloat() * 11f) * (1f - depth * (0.5f + 0.5f * cos(t * 2 * PI.toFloat() * 2f)))
                }
                MotionKind.VIBRATO -> plot(96) { t -> sin(t * 2 * PI.toFloat() * 4f) * depth }
                MotionKind.SWING -> plot(64) { t -> -cos(t * 2 * PI.toFloat() * 1.5f) * depth }
            }
            val style = Stroke(
                if (kind == MotionKind.PULSE) stroke.toPx() * 0.7f else stroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round,
            )
            onDrawBehind { drawPath(path, color(), style = style) }
        },
    )
}
