package app.ressoa.feature.frequency

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.FitText
import app.ressoa.design.HzNumber
import app.ressoa.design.PlateTabs
import app.ressoa.design.PlayDisc
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.TimbreShape
import app.ressoa.playback.RouteHint
import app.ressoa.theory.Pitch
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.rememberStageIsland
import app.ressoa.visual.android.StageEdge
import app.ressoa.visual.android.stageClear
import app.ressoa.visual.android.stageFocus
import app.ressoa.visual.android.stageIsland

/** Altura e cor do que se ouve agora na Frequência. A casca do app usa a mesma cor na barra de áreas. */
@Stable
class FrequencyGlow internal constructor(val color: State<Color>, internal val live: () -> Double?)

/** Em silêncio, a cor é a do grão. Com o som andando sozinho, altura e cor andam junto, quadro a quadro. */
@Composable
fun rememberFrequencyGlow(state: FrequencyState): FrequencyGlow {
    val m = Ressoa.material
    val playing by state.playing.collectAsStateWithLifecycle()
    val live = rememberLiveHz(state, playing)
    val settled = animateColorAsState(if (playing) m.frequency(state.voice.hz) else m.grain, tween(140), label = "cor da nota")
    return remember(m, live) { FrequencyGlow(derivedStateOf { live()?.let(m::frequency) ?: settled.value }, live) }
}

/**
 * Alturas das peças. A placa fica com metade da tela ou mais: em tela baixa as peças encolhem juntas, e com letra grande só
 * crescem as que têm texto.
 */
private class Sizes(room: Dp, font: Float) {
    private val scale = (room / 660.dp).coerceIn(0.80f, 1.25f)
    val number = 64.dp * scale
    val note = 14.dp + 10.dp * font
    val tabs = maxOf(36.dp * scale, 24.dp * font)
    val strip = 36.dp * scale + 14.dp * font
    val wheel = 56.dp * scale
    val pads = 88.dp * scale
    val gap = 6.dp * scale
}

/**
 * A tela que abre o app. Em cima, o palco; embaixo, o número de Hz e os controles ao alcance do polegar. Deitado, o palco fica à
 * esquerda e os controles à direita.
 */
@Composable
fun FrequencyScreen(state: FrequencyState, glow: FrequencyGlow, onFullScreen: () -> Unit, onToNote: () -> Unit, modifier: Modifier = Modifier) {
    val playing by state.playing.collectAsStateWithLifecycle()
    val accent = glow.color
    val stage = LocalStage.current
    val focus = remember { FocusRequester() }
    var typing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(stage) { stage?.update { it.copy(idleHz = state.tone.main.hz) } }
    LaunchedEffect(Unit) { focus.requestFocus() }

    BoxWithConstraints(
        modifier.fillMaxSize().onKeyEvent { event ->
            // Teclado físico, no DeX ou com capa: setas andam 1 Hz ou uma oitava, espaço toca.
            if (typing || event.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (event.key) {
                Key.DirectionRight -> state.step(1.0)
                Key.DirectionLeft -> state.step(-1.0)
                Key.DirectionUp -> state.octave(true)
                Key.DirectionDown -> state.octave(false)
                Key.Spacebar -> state.toggle()
                else -> return@onKeyEvent false
            }
            true
        }.focusRequester(focus).focusable(),
    ) {
        val wide = maxWidth > maxHeight && maxHeight < 560.dp || maxWidth >= 840.dp
        val font = LocalDensity.current.fontScale
        val controls: @Composable (Sizes, Modifier, Modifier) -> Unit = { sizes, all, panel ->
            Controls(state, playing, glow, sizes, typing, { typing = it }, onToNote, all, panel)
        }
        val board: @Composable (Modifier) -> Unit = { m -> if (state.drawing) WaveBoard(state, accent, m) else StageArea(onFullScreen, m) }
        if (wide) {
            // No tablet sobra altura: a areia continua por cima dos controles, como em pé.
            val tall = maxHeight >= 560.dp
            Row(Modifier.fillMaxSize()) {
                board(Modifier.weight(1f).fillMaxHeight())
                controls(
                    Sizes(maxOf(this@BoxWithConstraints.maxHeight * 1.9f, 520.dp), font),
                    Modifier.width(minOf(this@BoxWithConstraints.maxWidth * 0.48f, 460.dp)).fillMaxHeight()
                        .then(if (tall) Modifier else Modifier.stageClear(stage, StageEdge.END, StageEdge.TOP, StageEdge.BOTTOM)),
                    if (tall) Modifier.stageClear(stage, StageEdge.END, StageEdge.BOTTOM, margin = 12.dp) else Modifier,
                )
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                board(Modifier.weight(1f).fillMaxWidth())
                // O número repousa na placa, com a areia correndo em volta; o painel limpo só começa na linha da nota.
                controls(
                    Sizes(this@BoxWithConstraints.maxHeight, font), Modifier.widthIn(max = 640.dp),
                    Modifier.stageClear(stage, StageEdge.BOTTOM, StageEdge.START, StageEdge.END, margin = 12.dp),
                )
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
            .semantics { contentDescription = description; role = Role.Button; onClick { onFullScreen(); true } }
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
    state: FrequencyState, playing: Boolean, glow: FrequencyGlow, sizes: Sizes, typing: Boolean, onTyping: (Boolean) -> Unit, onToNote: () -> Unit,
    modifier: Modifier, panel: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(
            typing,
            transitionSpec = {
                val move = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.85f, stiffness = 500f)
                (slideInVertically(move) { it / 3 } + fadeIn(tween(160))) togetherWith (slideOutVertically(move) { it / 3 } + fadeOut(tween(90)))
            },
            label = "digitar",
        ) { open ->
            if (open) {
                NumberPad(state.shownHz, glow.color, panel, onCancel = { onTyping(false) }) { state.setHz(it); onTyping(false) }
            } else {
                Instrument(state, playing, glow, sizes, onType = { onTyping(true) }, onToNote, panel)
            }
        }
    }
}

/** Altura que se ouve agora, quando o som anda sozinho; nula com o som parado em uma frequência ou logo depois de um ajuste. */
@Composable
private fun rememberLiveHz(state: FrequencyState, playing: Boolean): () -> Double? {
    val hz = remember { mutableDoubleStateOf(Double.NaN) }
    val moving = playing && state.wanders
    LaunchedEffect(moving) {
        if (!moving) hz.doubleValue = Double.NaN
        while (moving) withFrameNanos { now -> hz.doubleValue = if (now - state.touchedAt < 900_000_000L) Double.NaN else state.soundingHz() }
    }
    return remember { { hz.doubleValue.takeIf { it.isFinite() && it > 0 } } }
}

@Composable
private fun Instrument(
    state: FrequencyState, playing: Boolean, glow: FrequencyGlow, sizes: Sizes, onType: () -> Unit, onToNote: () -> Unit, panel: Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Readout(state, playing, glow, sizes, onType)
        Column(panel, horizontalAlignment = Alignment.CenterHorizontally) {
            NoteLine(state, glow.live, sizes, onToNote)
            Panels(state, playing, glow, sizes)
        }
    }
}

@Composable
private fun Panels(state: FrequencyState, playing: Boolean, glow: FrequencyGlow, sizes: Sizes) {
    val accent = glow.color
    val locale = LocalConfiguration.current.locales[0]
    val tabs = listOf(
        stringResource(R.string.freq_wave), stringResource(R.string.freq_mix), stringResource(R.string.freq_motion), stringResource(R.string.freq_toys),
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PlateTabs(tabs, state.panel.ordinal, { state.panel = Panel.entries[it] }, { accent.value }, Modifier.padding(horizontal = 20.dp), sizes.tabs)
        AnimatedContent(
            state.panel,
            Modifier.fillMaxWidth().height(sizes.strip),
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(200)) { side * it / 5 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(160)) { -side * it / 5 } + fadeOut(tween(90)))
            },
            label = "faixa",
        ) { panel ->
            when (panel) {
                Panel.WAVE -> WaveStrip(state, accent)
                Panel.MIX -> MixStrip(state, accent)
                Panel.MOTION -> MotionStrip(state, accent)
                Panel.TOYS -> Box(Modifier)
            }
        }
        FrequencyWheel(
            hz = { state.shownHz }, onChange = state::setHz, accent = accent,
            description = stringResource(R.string.freq_wheel), value = formatHz(state.shownHz, locale) + " Hz",
            modifier = Modifier.padding(top = sizes.gap), height = sizes.wheel, live = glow.live,
        )
        Row(Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap), verticalAlignment = Alignment.CenterVertically) {
            SidePad(state, accent, left = true, Modifier.weight(1f).fillMaxHeight())
            PlayDisc(
                playing, remember(state.voice.wave, state.voice.drawing) { TimbreShape.of(state.voice.wave, state.voice.drawing) }, accent,
                stringResource(if (playing) R.string.freq_stop else R.string.freq_play), state::toggle, Modifier.padding(horizontal = 12.dp), sizes.pads,
            )
            SidePad(state, accent, left = false, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/**
 * O número, pousado na placa: a areia desvia só dos algarismos e continua à direita deles. Quando a saída atrapalha o som, o aviso
 * fica logo acima.
 */
@Composable
private fun Readout(state: FrequencyState, playing: Boolean, glow: FrequencyGlow, sizes: Sizes, onType: () -> Unit) {
    val m = Ressoa.material
    val english = Ressoa.english
    val locale = LocalConfiguration.current.locales[0]
    val hz = { glow.live() ?: state.shownHz }
    val island = rememberStageIsland()
    val widths = remember { FloatArray(2) }
    fun fit(line: Int, width: Float) {
        widths[line] = width
        island.resize(widths.max())
    }

    val spoken = stringResource(R.string.freq_hertz_spoken, formatHz(state.shownHz, locale), Pitch.nearest(state.shownHz).label(english))
    val warning = if (playing) soundWarning(state) else null
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).stageIsland(island)) {
        AnimatedVisibility(warning != null, enter = fadeIn(tween(200)) + expandVertically(), exit = fadeOut(tween(120)) + shrinkVertically()) {
            DisposableEffect(Unit) { onDispose { fit(1, 0f) } }
            // O texto fica guardado para não sumir antes da animação de saída.
            val text = remember { mutableStateOf("") }.apply { if (warning != null) value = warning }
            FitText(
                text.value, RessoaType.material.labelLarge, m.warning,
                Modifier.wrapContentWidth(Alignment.Start).onSizeChanged { fit(1, it.width.toFloat()) }.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        HzNumber(
            { formatHz(hz(), locale) }, hz, glow.color, m.resting,
            Modifier
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onType)
                .clearAndSetSemantics { contentDescription = spoken; role = Role.Button; onClick { onType(); true } },
            sizes.number, { fit(0, it) },
        )
    }
}

/** O que impede de ouvir direito o som que está tocando, ou nulo se nada impede. */
@Composable
private fun soundWarning(state: FrequencyState): String? {
    val route by state.route.collectAsStateWithLifecycle()
    val muted by state.muted.collectAsStateWithLifecycle()
    return when (if (muted) RouteHint.MUTED else state.hint(route)) {
        RouteHint.MUTED -> stringResource(R.string.hint_muted)
        RouteHint.PHONE_TOO_LOW -> stringResource(R.string.hint_phone_low)
        RouteHint.SPEAKER_TOO_LOW -> stringResource(R.string.hint_speaker_low, route.name)
        RouteHint.TOO_HIGH -> stringResource(R.string.hint_high)
        null -> null
    }
}

/** Nome da nota mais próxima e, à direita, o que dá para fazer com a onda. */
@Composable
private fun NoteLine(state: FrequencyState, live: () -> Double?, sizes: Sizes, onToNote: () -> Unit) {
    val english = Ressoa.english
    val note by remember(english) { derivedStateOf { Pitch.nearest(live() ?: state.shownHz).label(english) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(sizes.note), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            FitText(note, RessoaType.readout, Ressoa.material.resting, Modifier.weight(1f, fill = false))
            FavoriteStar(state)
        }
        // A área de toque passa da altura da linha de propósito, para caber o dedo sem empurrar o resto.
        val action = Modifier.wrapContentHeight(unbounded = true)
        if (state.panel == Panel.MIX) {
            if (state.tone.voices.size > 1) QuietAction(stringResource(R.string.freq_remove_wave), RessoaIcons.Close, { state.removeVoice() }, action)
        } else {
            QuietAction(stringResource(R.string.freq_to_note), RessoaIcons.ToNote, onToNote, action)
        }
    }
}

/** Marca o som que o widget e o botão das Configurações rápidas tocam. */
@Composable
private fun FavoriteStar(state: FrequencyState) {
    val m = Ressoa.material
    val favorite by state.favorite.collectAsStateWithLifecycle()
    val on = favorite?.tone == state.tone
    val name = shortHz(state.tone.main.hz, LocalConfiguration.current.locales[0]) + " Hz"
    val description = stringResource(R.string.freq_favorite)
    Icon(
        if (on) RessoaIcons.StarFilled else RessoaIcons.Star, description,
        Modifier
            .wrapContentHeight(unbounded = true)
            .toggleable(on, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 24.dp), role = Role.Checkbox) { state.toggleFavorite(name) }
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .size(20.dp),
        tint = if (on) m.grain else m.resting,
    )
}
