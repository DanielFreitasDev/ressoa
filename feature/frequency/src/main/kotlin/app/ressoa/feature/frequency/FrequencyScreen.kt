package app.ressoa.feature.frequency

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.HzNumber
import app.ressoa.design.PlayDisc
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.TimbreShape
import app.ressoa.design.WaveGlyph
import app.ressoa.design.engravedLine
import app.ressoa.engine.WaveKind
import app.ressoa.theory.Pitch
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.StageEdge
import app.ressoa.visual.android.stageClear
import app.ressoa.visual.android.stageFocus
import androidx.compose.ui.draw.drawBehind

/** Cor da nota que está soando; em silêncio, a do grão. */
@Composable
fun rememberAccent(playing: Boolean, hz: Double): State<Color> {
    val m = Ressoa.material
    return animateColorAsState(if (playing) m.frequency(hz) else m.grain, tween(140), label = "cor da nota")
}

/**
 * A tela que abre o app. Em cima, o palco; embaixo, o número de Hz e os controles ao alcance do polegar. Deitado, o palco fica à
 * esquerda e os controles à direita.
 */
@Composable
fun FrequencyScreen(state: FrequencyState, onFullScreen: () -> Unit, modifier: Modifier = Modifier) {
    val playing by state.playing.collectAsStateWithLifecycle()
    val accent = rememberAccent(playing, state.voice.hz)
    val stage = LocalStage.current
    var typing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(stage) { stage?.update { it.copy(idleHz = state.tone.main.hz) } }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxHeight < 560.dp || maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                StageArea(onFullScreen, Modifier.weight(1f).fillMaxHeight())
                Controls(
                    state, playing, accent, typing, { typing = it }, compact = this@BoxWithConstraints.maxHeight < 420.dp,
                    Modifier.width(minOf(this@BoxWithConstraints.maxWidth * 0.46f, 440.dp)).fillMaxHeight()
                        .stageClear(stage, StageEdge.END, StageEdge.TOP, StageEdge.BOTTOM),
                )
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                StageArea(onFullScreen, Modifier.weight(1f).fillMaxWidth())
                Box(Modifier.fillMaxWidth().stageClear(stage, StageEdge.BOTTOM, StageEdge.START, StageEdge.END), contentAlignment = Alignment.Center) {
                    Controls(state, playing, accent, typing, { typing = it }, compact = this@BoxWithConstraints.maxHeight < 600.dp, Modifier.widthIn(max = 640.dp))
                }
            }
        }
    }
}

/** A parte livre do palco: toque duplo abre a tela cheia, e o dedo empurra a areia. */
@Composable
private fun StageArea(onFullScreen: () -> Unit, modifier: Modifier) {
    val stage = LocalStage.current
    val description = stringResource(R.string.freq_stage)
    Box(
        modifier
            .stageFocus(stage)
            .semantics { contentDescription = description }
            .stageTouch()
            .pointerInput(onFullScreen) { detectTapGestures(onDoubleTap = { onFullScreen() }) },
    )
}

/** Leva a posição do dedo até o palco, sem consumir o gesto. */
@Composable
fun Modifier.stageTouch(): Modifier {
    val stage = LocalStage.current ?: return this
    val origin = remember { FloatArray(2) }
    return onGloballyPositioned { val b = it.boundsInWindow(); origin[0] = b.left; origin[1] = b.top }
        .pointerInput(stage) {
            awaitEachGesture {
                val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                stage.touch(first.position.x + origin[0], first.position.y + origin[1], first.pressure.coerceIn(0.3f, 1f))
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val point = event.changes.firstOrNull { it.id == first.id } ?: break
                    if (!point.pressed) break
                    stage.touch(point.position.x + origin[0], point.position.y + origin[1], point.pressure.coerceIn(0.3f, 1f))
                }
                stage.touch(0f, 0f, 0f)
            }
        }
}

@Composable
private fun Controls(
    state: FrequencyState, playing: Boolean, accent: State<Color>, typing: Boolean, onTyping: (Boolean) -> Unit, compact: Boolean, modifier: Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(
        modifier.onPreviewKeyEvent { event ->
            // Teclado físico, no DeX ou com capa: setas andam 1 Hz, espaço toca.
            if (typing || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionRight -> state.step(1.0)
                Key.DirectionLeft -> state.step(-1.0)
                Key.DirectionUp -> state.octave(true)
                Key.DirectionDown -> state.octave(false)
                Key.Spacebar -> state.toggle()
                else -> return@onPreviewKeyEvent false
            }
            true
        },
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            typing,
            transitionSpec = {
                val move = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.85f, stiffness = 500f)
                (slideInVertically(move) { it / 3 } + fadeIn(tween(160))) togetherWith (slideOutVertically(move) { it / 3 } + fadeOut(tween(90)))
            },
            label = "digitar",
        ) { open ->
            if (open) {
                NumberPad(state.voice.hz, accent, onCancel = { onTyping(false) }) { state.setHz(it); onTyping(false) }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Readout(state, accent, compact) { onTyping(true) }
                    WaveRow(state.voice.wave, state.voice.width, state.voice.drawing, accent, state::setWave, Modifier.padding(top = if (compact) 2.dp else 8.dp))
                    FrequencyWheel(
                        hz = { state.voice.hz }, onChange = state::setHz, accent = accent,
                        description = stringResource(R.string.freq_wheel), value = formatHz(state.voice.hz, locale) + " Hz",
                        modifier = Modifier.padding(top = 6.dp), height = if (compact) 54.dp else 70.dp,
                    )
                    PlayRow(state, playing, accent, if (compact) 76.dp else 96.dp, Modifier.padding(vertical = if (compact) 6.dp else 12.dp))
                }
            }
        }
    }
}

@Composable
private fun Readout(state: FrequencyState, accent: State<Color>, compact: Boolean, onType: () -> Unit) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    val hz = state.voice.hz
    val number = formatHz(hz, locale)
    val note = Pitch.nearest(hz).label(Ressoa.english)
    val spoken = stringResource(R.string.freq_hertz_spoken, number, note)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onType)
            .padding(horizontal = 20.dp)
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        HzNumber({ formatHz(state.voice.hz, locale) }, { state.voice.hz }, accent, m.resting, height = if (compact) 60.dp else 82.dp)
        Text(note, style = RessoaType.readout, color = m.resting, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Os símbolos das ondas, desenhados pela mesma função que gera o som. */
@Composable
private fun WaveRow(selected: WaveKind, width: Float, drawing: List<Float>?, accent: State<Color>, onSelect: (WaveKind) -> Unit, modifier: Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val group = stringResource(R.string.freq_waves)
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().semantics { contentDescription = group }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WaveKind.entries.filter { it != WaveKind.DRAWN || drawing != null }.forEach { wave ->
            val on = wave == selected
            Column(
                Modifier
                    .width(72.dp)
                    .selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onSelect(wave) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WaveGlyph(
                    wave, { if (on) accent.value else m.resting }, Modifier.size(46.dp, 28.dp),
                    width = width, drawing = drawing, stroke = if (on) 3.dp else 1.8.dp,
                )
                Text(
                    if (english) wave.en else wave.pt, style = RessoaType.tiny, color = if (on) m.grain else m.resting,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun PlayRow(state: FrequencyState, playing: Boolean, accent: State<Color>, disc: Dp, modifier: Modifier) {
    val key = Modifier.height((disc - 8.dp) / 2)
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatKey(stringResource(R.string.freq_octave_down_short), stringResource(R.string.freq_octave_down), { state.octave(false) }, key.weight(1f))
                RepeatKey("−10", stringResource(R.string.freq_minus, "10"), { state.step(-10.0) }, key.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatKey(tenth("−"), stringResource(R.string.freq_minus, tenth("")), { state.step(-0.1) }, key.weight(1f))
                RepeatKey("−1", stringResource(R.string.freq_minus, "1"), { state.step(-1.0) }, key.weight(1f))
            }
        }
        PlayDisc(
            playing, remember(state.voice.wave, state.voice.drawing) { TimbreShape.of(state.voice.wave, state.voice.drawing) }, accent,
            stringResource(if (playing) R.string.freq_stop else R.string.freq_play), state::toggle, Modifier.padding(horizontal = 14.dp), disc,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatKey("+10", stringResource(R.string.freq_plus, "10"), { state.step(10.0) }, key.weight(1f))
                RepeatKey(stringResource(R.string.freq_octave_up_short), stringResource(R.string.freq_octave_up), { state.octave(true) }, key.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatKey("+1", stringResource(R.string.freq_plus, "1"), { state.step(1.0) }, key.weight(1f))
                RepeatKey(tenth("+"), stringResource(R.string.freq_plus, tenth("")), { state.step(0.1) }, key.weight(1f))
            }
        }
    }
}

@Composable
private fun tenth(sign: String) = sign + if (Ressoa.english) "0.1" else "0,1"
