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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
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
import app.ressoa.design.PlateSizes
import app.ressoa.design.PlateTabs
import app.ressoa.design.PlayDisc
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StageArea
import app.ressoa.design.StageFrame
import app.ressoa.design.TabMark
import app.ressoa.design.TimbreShape
import app.ressoa.design.hasChanged
import app.ressoa.design.plateScroll
import app.ressoa.design.readFrom
import app.ressoa.design.readTogether
import app.ressoa.playback.RouteHint
import app.ressoa.theory.Pitch
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.rememberStageIsland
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
    val settled = animateColorAsState(if (playing) m.frequency(state.mainHz) else m.grain, tween(140), label = "cor da nota")
    return remember(m, live) { FrequencyGlow(derivedStateOf { live()?.let(m::frequency) ?: settled.value }, live) }
}

/**
 * A tela que abre o app. Em cima, o palco; embaixo, o número de Hz e os controles ao alcance do polegar. Deitado, o palco fica à
 * esquerda e os controles à direita.
 */
@Composable
fun FrequencyScreen(
    state: FrequencyState,
    glow: FrequencyGlow,
    onFullScreen: () -> Unit,
    onToNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing by state.playing.collectAsStateWithLifecycle()
    val accent = glow.color
    val stage = LocalStage.current
    val focus = remember { FocusRequester() }
    var typing by rememberSaveable { mutableStateOf(false) }
    var allToys by rememberSaveable { mutableStateOf(false) }
    // Um campo e uma gaveta tomam o foco e o levam embora ao fechar: sem ele, os atalhos do teclado físico não valem.
    val free = !typing && !allToys && !state.drawing
    LaunchedEffect(free) { if (free) focus.requestFocus() }

    Box(modifier.fillMaxSize()) {
        StageFrame(
            Modifier.onKeyEvent { event ->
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
            stage = { place -> if (state.drawing) WaveBoard(state, accent, place) else StageArea(onFullScreen, place) },
            fitsLow = true,
        ) { sizes, panel ->
            // O número repousa na placa, com a areia correndo em volta; o painel limpo só começa na linha da nota.
            Controls(state, playing, glow, sizes, typing, { typing = it }, { allToys = true }, onToNote, onFullScreen, panel)
        }
        ToysSheet(state, accent, allToys) { allToys = false }
    }
}

@Composable
private fun Controls(
    state: FrequencyState, playing: Boolean, glow: FrequencyGlow, sizes: PlateSizes, typing: Boolean, onTyping: (Boolean) -> Unit,
    onAllToys: () -> Unit,
    onToNote: () -> Unit, onFullScreen: () -> Unit, panel: Modifier,
) {
    val typed = hasChanged(typing)
    AnimatedContent(
        typing,
        transitionSpec = {
            val move = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.85f, stiffness = 500f)
            (slideInVertically(move) { it / 3 } + fadeIn(tween(160))) togetherWith
                (slideOutVertically(move) { it / 3 } + fadeOut(tween(90)))
        },
        label = "digitar",
    ) { open ->
        if (open) {
            NumberPad(state.shownHz, glow.color, sizes, panel, onCancel = { onTyping(false) }) { state.setHz(it); onTyping(false) }
        } else {
            // O que está saindo também vê a mudança, e pediria a leitura para si: vale a de quando a tela nasceu.
            val back = remember { typed }
            Instrument(state, playing, glow, sizes, onType = { onTyping(true) }, back, onAllToys, onToNote, onFullScreen, panel)
        }
    }
}

/** Uma segunda onda ou um movimento continua soando com a aba fechada, e o número grande só mostra uma altura. */
@Composable
private fun tabMarks(state: FrequencyState): List<TabMark?> {
    // Com uma brincadeira no lugar delas, as ondas e os movimentos esperam calados.
    if (state.toy != null) return emptyList()
    val waves = state.tone.voices.size
    val motions = MotionKind.entries.filter { state.tone.motion.has(it) }.map { motionName(it) }
    return listOf(
        null,
        if (waves > 1) TabMark(waves, pluralStringResource(R.plurals.freq_mix_waves, waves, waves)) else null,
        if (motions.isNotEmpty()) TabMark(motions.size, motions.joinToString()) else null,
    )
}

/** Altura que se ouve agora, quando o som anda sozinho; nula com o som parado em uma frequência ou logo depois de um ajuste. */
@Composable
private fun rememberLiveHz(state: FrequencyState, playing: Boolean): () -> Double? {
    val hz = remember { mutableDoubleStateOf(Double.NaN) }
    val moving = playing && state.wanders
    LaunchedEffect(moving) {
        if (!moving) hz.doubleValue = Double.NaN
        while (moving) withFrameNanos { now ->
            hz.doubleValue = if (now - state.touchedAt < 900_000_000L) Double.NaN else state.soundingHz()
        }
    }
    return remember { { hz.doubleValue.takeIf { it.isFinite() && it > 0 } } }
}

@Composable
private fun Instrument(
    state: FrequencyState, playing: Boolean, glow: FrequencyGlow, sizes: PlateSizes, onType: () -> Unit, typed: Boolean,
    onAllToys: () -> Unit, onToNote: () -> Unit, onFullScreen: () -> Unit, panel: Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val drawing = state.drawing && (sizes.stageless || sizes.tight)
        if (!sizes.low && !drawing) {
            Readout(state, playing, glow, sizes.number, onType, typed, held = sizes.short)
            Column(panel, horizontalAlignment = Alignment.CenterHorizontally) {
                NoteLine(state, glow.live, sizes, onToNote)
                Panels(state, glow, sizes, onAllToys)
                Row(
                    Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SidePad(state, glow.color, left = true, Modifier.weight(1f).fillMaxHeight())
                    Disc(state, playing, glow, Modifier.padding(horizontal = 12.dp), sizes.pads)
                    SidePad(state, glow.color, left = false, Modifier.weight(1f).fillMaxHeight())
                }
            }
            return@Column
        }
        // Desenhar pede altura: na tela dividida, a prancheta fica com a dos controles que não mudam o desenho.
        if (drawing && sizes.tight) Readout(state, playing, glow, sizes.number, onType, typed)
        // Sem altura para tudo, o número e o disco não saem do lugar: o resto rola entre eles.
        if (!drawing) {
            Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Readout(state, playing, glow, LOW_ROW, onType, typed, Modifier.weight(1f))
                if (sizes.stageless) IconButton(onFullScreen) {
                    Icon(RessoaIcons.FullScreen, stringResource(R.string.freq_full), Modifier.size(24.dp), tint = Ressoa.material.grain)
                }
            }
            Column(panel.weight(1f, fill = false).plateScroll(), horizontalAlignment = Alignment.CenterHorizontally) {
                NoteLine(state, glow.live, sizes, onToNote)
                Panels(state, glow, sizes, onAllToys)
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(LOW_ROW), Arrangement.spacedBy(8.dp)) {
                    UpperPad(state, glow.color, left = true, Modifier.weight(1f).fillMaxHeight())
                    UpperPad(state, glow.color, left = false, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LowerPad(state, glow.color, left = true, Modifier.weight(1f).height(LOW_ROW))
            Disc(state, playing, glow, Modifier.padding(horizontal = 4.dp), 56.dp)
            LowerPad(state, glow.color, left = false, Modifier.weight(1f).height(LOW_ROW))
        }
    }
}

/** Uma fileira de teclas quando os controles rolam. */
private val LOW_ROW = 48.dp

@Composable
private fun Disc(state: FrequencyState, playing: Boolean, glow: FrequencyGlow, modifier: Modifier, size: Dp) {
    val portrait = rememberPortrait(state.toy)
    val shape = remember(state.voice.wave, state.voice.drawing, portrait) {
        if (portrait != null) TimbreShape.of(portrait) else TimbreShape.of(state.voice.wave, state.voice.drawing)
    }
    PlayDisc(
        playing, shape, glow.color, stringResource(if (playing) R.string.freq_stop else R.string.freq_play), state::toggle,
        modifier, size,
    )
}

@Composable
private fun Panels(state: FrequencyState, glow: FrequencyGlow, sizes: PlateSizes, onAllToys: () -> Unit) {
    val accent = glow.color
    val locale = LocalConfiguration.current.locales[0]
    val tabs = listOf(
        stringResource(R.string.freq_wave), stringResource(R.string.freq_mix), stringResource(R.string.freq_motion),
        stringResource(R.string.freq_toys),
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PlateTabs(
            tabs, state.panel.ordinal, { state.panel = Panel.entries[it] }, { accent.value }, height = sizes.tabs, marks = tabMarks(state),
        )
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
                Panel.TOYS -> ToyStrip(state, accent, onAllToys)
            }
        }
        // Mais baixa que a faixa de outras telas: aqui o palco ocupa mais da metade.
        FrequencyWheel(
            hz = { state.shownHz }, onChange = state::setHz, accent = accent,
            description = stringResource(R.string.freq_wheel), value = formatHz(state.shownHz, locale) + " Hz",
            modifier = Modifier.padding(top = sizes.gap), height = maxOf(sizes.wheel - 8.dp, 45.dp), live = glow.live,
        )
    }
}

/**
 * O número, pousado na placa: a areia desvia só dos algarismos e continua à direita deles. Quando a saída atrapalha o som, o aviso
 * fica logo acima. Deitado não sobra altura: com [held], ele ocupa um pedaço da do número, e nenhuma tecla sai do lugar. Com [typed], o
 * teclado de algarismos acabou de fechar, e o leitor de tela continua pelo número.
 */
@Composable
private fun Readout(
    state: FrequencyState,
    playing: Boolean,
    glow: FrequencyGlow,
    height: Dp,
    onType: () -> Unit,
    typed: Boolean,
    modifier: Modifier = Modifier,
    held: Boolean = false,
) {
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
    val whole = modifier.fillMaxWidth().padding(horizontal = 20.dp).stageIsland(island)
    Column(if (held) whole.height(height) else whole) {
        AnimatedVisibility(
            warning != null, enter = fadeIn(tween(200)) + expandVertically(), exit = fadeOut(tween(120)) + shrinkVertically(),
        ) {
            DisposableEffect(Unit) { onDispose { fit(1, 0f) } }
            // O texto fica guardado para não sumir antes da animação de saída.
            val text = remember { mutableStateOf("") }.apply { if (warning != null) value = warning }
            FitText(
                text.value, RessoaType.material.labelLarge, m.warning,
                // A beira da areia ondula para dentro da área limpa: a folga em cima deixa essa beira longe das letras.
                Modifier.padding(top = if (held) 0.dp else height / 5).wrapContentWidth(Alignment.Start)
                    .onSizeChanged { fit(1, it.width.toFloat()) }
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        HzNumber(
            { formatHz(hz(), locale) }, hz, glow.color, m.resting,
            (if (held) Modifier.weight(1f) else Modifier)
                .readFrom(typed)
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onType)
                .clearAndSetSemantics { contentDescription = spoken; role = Role.Button; onClick { onType(); true } },
            height, { fit(0, it) },
        )
    }
}

/** O que impede de ouvir direito o som que está tocando, ou nulo se nada impede. */
@Composable
private fun soundWarning(state: FrequencyState): String? {
    val route by state.route.collectAsStateWithLifecycle()
    val muted by state.muted.collectAsStateWithLifecycle()
    val guarded by state.guarded.collectAsStateWithLifecycle()
    return when (if (muted) RouteHint.MUTED else state.hint(route)) {
        RouteHint.MUTED -> stringResource(R.string.hint_muted)
        RouteHint.PHONE_TOO_LOW -> stringResource(R.string.hint_phone_low)
        RouteHint.SPEAKER_TOO_LOW -> stringResource(if (guarded) R.string.hint_speaker_low else R.string.hint_speaker_low_open, route.name)
        RouteHint.SPEAKER_UNKNOWN -> if (guarded) stringResource(R.string.hint_speaker_unknown, route.name) else null
        RouteHint.TOO_HIGH -> stringResource(if (guarded) R.string.hint_high else R.string.hint_high_open)
        null -> null
    }
}

/** Nome da nota mais próxima e, à direita, o que dá para fazer com a onda. */
@Composable
private fun NoteLine(state: FrequencyState, live: () -> Double?, sizes: PlateSizes, onToNote: () -> Unit) {
    val english = Ressoa.english
    val note by remember(english) { derivedStateOf { Pitch.nearest(live() ?: state.shownHz).label(english) } }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(sizes.note).readTogether(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            FitText(note, RessoaType.readout, Ressoa.material.resting, Modifier.weight(1f, fill = false))
            // O widget toca ondas, e não brincadeiras.
            if (state.toy == null) FavoriteStar(state)
        }
        // A área de toque passa da altura da linha de propósito, para caber o dedo sem empurrar o resto.
        val action = Modifier.wrapContentHeight(unbounded = true)
        // Com letra grande, duas ações por extenso deixavam o nome da nota menor que tudo em volta.
        val signs = LocalDensity.current.fontScale > 1.4f
        val alone = when {
            state.toy != null -> {
                QuietAction(stringResource(R.string.freq_leave_toy), RessoaIcons.Close, state::leaveToy, action, bare = signs)
                false
            }
            state.panel == Panel.MIX && state.tone.voices.size > 1 -> {
                QuietAction(stringResource(R.string.freq_remove_wave), RessoaIcons.Close, { state.removeVoice() }, action, bare = signs)
                false
            }
            state.waiting != null -> {
                QuietAction(stringResource(R.string.freq_give_back), RessoaIcons.Undo, state::giveBack, action, bare = signs)
                false
            }
            else -> true
        }
        // Qualquer som que esteja tocando vira nota: ao lado de outra ação, fica o símbolo, no mesmo canto.
        QuietAction(stringResource(R.string.freq_to_note), RessoaIcons.ToNote, onToNote, action, bare = !alone)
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
            .toggleable(on, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 24.dp), role = Role.Checkbox) {
                state.toggleFavorite(name)
            }
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .size(20.dp),
        tint = if (on) m.grain else m.resting,
    )
}
