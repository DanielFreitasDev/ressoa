package app.ressoa.feature.factory

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.data.UserTimbre
import app.ressoa.design.FitText
import app.ressoa.design.Piano
import app.ressoa.design.PlateField
import app.ressoa.design.PlateHeader
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSizes
import app.ressoa.design.PlateTabs
import app.ressoa.design.PlayDisc
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.TimbreShape
import app.ressoa.design.isWide
import app.ressoa.design.rememberPianoState
import app.ressoa.design.sideWidth
import app.ressoa.engine.WaveKind

/** O que está recebendo um nome: um timbre da lista ou, sem ele, o da bancada. */
private class Naming(val timbre: UserTimbre? = null)

/**
 * A Fábrica de timbres. [timbreId] é o timbre guardado que se abre; nulo continua no que estava na bancada.
 *
 * De cima para baixo: o nome, a onda, a aba com os controles, o piano e o disco. Deitada, a onda e o piano ficam à esquerda, e os
 * controles com o disco, à direita.
 */
@Composable
fun FactoryScreen(state: FactoryState, timbreId: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val title = stringResource(R.string.factory_title)
    val glow = rememberFactoryGlow(state)
    val accent = { glow.color.value }
    var opened by rememberSaveable { mutableStateOf(false) }
    var naming by remember { mutableStateOf<Naming?>(null) }
    var listing by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    DisposableEffect(state, title) {
        state.enter(title)
        onDispose(state::leave)
    }
    LaunchedEffect(Unit) {
        if (!opened && timbreId != null) state.open(timbreId)
        opened = true
        focus.requestFocus()
    }
    BackHandler(state.varying) { state.closeRelatives() }

    BoxWithConstraints(
        modifier.fillMaxSize().onKeyEvent { event ->
            if (naming != null || event.type != KeyEventType.KeyDown) return@onKeyEvent false
            when {
                event.key == Key.Spacebar -> state.toggle()
                event.key == Key.Z && event.isCtrlPressed -> state.undo()
                else -> return@onKeyEvent false
            }
            true
        }.focusRequester(focus).focusable(),
    ) {
        val font = LocalDensity.current.fontScale
        val short = maxHeight < 560.dp
        val name: @Composable () -> Unit = { NameLine(state, naming, { naming = it }, 20.dp + 24.dp * font.coerceAtMost(1.6f)) }
        val wide = isWide(maxWidth, maxHeight)
        val side = sideWidth(maxWidth)
        if (wide) {
            val sizes = PlateSizes(if (short) maxHeight * 1.7f else maxHeight, font, short)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    PlateHeader(title, onBack)
                    name()
                    WaveDesk(state, accent, Modifier.fillMaxWidth().weight(1f))
                    val tall = if (short) 84.dp else 132.dp
                    HandPiano(state, glow, Modifier.fillMaxWidth().padding(start = 16.dp, bottom = 12.dp).height(tall))
                }
                Column(Modifier.width(side).fillMaxHeight(), Arrangement.Bottom) {
                    Tabs(state, accent, sizes)
                    Panel(state, accent, sizes, Modifier.fillMaxWidth().weight(1f))
                    DiscRow(state, glow, sizes) { listing = true }
                }
            }
        } else {
            val sizes = PlateSizes(maxHeight, font)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                PlateHeader(title, onBack)
                name()
                WaveDesk(state, accent, Modifier.fillMaxWidth().weight(1f))
                Column(Modifier.widthIn(max = 640.dp)) {
                    Tabs(state, accent, sizes)
                    Panel(state, accent, sizes, Modifier.fillMaxWidth().height(sizes.wheel * 3.9f))
                    HandPiano(state, glow, Modifier.fillMaxWidth().padding(top = sizes.gap).height(sizes.wheel * 1.4f))
                    DiscRow(state, glow, sizes) { listing = true }
                }
            }
        }
        MyTimbres(
            state, listing, accent,
            // O teclado cobre a gaveta: o nome se escreve no alto da tela.
            onRename = { listing = false; naming = Naming(it) },
            onDismiss = { listing = false; state.forgetErased() },
        )
    }
}

/** O nome do timbre e, à direita, guardar. Ao guardar, o nome é escrito no lugar dele, onde o teclado não alcança. */
@Composable
private fun NameLine(state: FactoryState, naming: Naming?, onNaming: (Naming?) -> Unit, height: Dp) {
    val m = Ressoa.material
    val unnamed = stringResource(R.string.factory_unnamed)
    val name = state.bench.name?.get(Ressoa.english) ?: unnamed
    Row(
        Modifier.fillMaxWidth().height(height).padding(start = 20.dp, end = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        if (naming != null) {
            val initial = naming.timbre?.name ?: name
            var text by remember(naming) { mutableStateOf(initial) }
            val done = {
                if (naming.timbre != null) state.rename(naming.timbre, text) else state.save(text.ifBlank { initial })
                onNaming(null)
            }
            BackHandler { onNaming(null) }
            PlateField(initial, stringResource(R.string.save_name), { text = it }, done, Modifier.weight(1f))
            PlateKey(stringResource(if (naming.timbre == null && state.replaces(text)) R.string.save_over else R.string.save), done)
            PlateKey("", { onNaming(null) }, description = stringResource(R.string.save_cancel), icon = RessoaIcons.Close)
        } else {
            FitText(
                name, RessoaType.material.titleLarge, if (state.bench.name == null) m.resting else m.grain,
                Modifier.weight(1f).semantics { heading() }, smallest = 14.dp,
            )
            if (state.saved) {
                QuietAction(stringResource(R.string.saved), RessoaIcons.Check, { onNaming(Naming()) }, tint = { m.resting })
            } else {
                QuietAction(stringResource(R.string.save), RessoaIcons.Save, { onNaming(Naming()) })
            }
        }
    }
}

@Composable
private fun Tabs(state: FactoryState, accent: () -> Color, sizes: PlateSizes) {
    val labels = listOf(
        stringResource(R.string.tab_harmonics), stringResource(R.string.tab_envelope), stringResource(R.string.tab_filter),
        stringResource(R.string.tab_movement), stringResource(R.string.tab_effects),
    )
    PlateTabs(labels, state.tab.ordinal, { state.show(FactoryTab.entries[it]) }, accent, height = sizes.tabs)
}

private enum class Shown { HARMONICS, ENVELOPE, FILTER, MOVEMENT, EFFECTS, RELATIVES, TONE }

@Composable
private fun Panel(state: FactoryState, accent: () -> Color, sizes: PlateSizes, modifier: Modifier) {
    val shown = if (state.design == null) Shown.TONE else if (state.varying) Shown.RELATIVES else Shown.entries[state.tab.ordinal]
    val still = Ressoa.reduced
    AnimatedContent(
        shown, modifier,
        transitionSpec = {
            val side = if (still) 0 else if (targetState > initialState) 1 else -1
            (slideInHorizontally(tween(200)) { side * it / 5 } + fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(tween(160)) { -side * it / 5 } + fadeOut(tween(90)))
        },
        label = "aba",
    ) { panel ->
        val fill = Modifier.fillMaxSize()
        when (panel) {
            Shown.HARMONICS -> Harmonics(state, accent, fill.padding(top = 4.dp))
            Shown.ENVELOPE -> EnvelopeCurve(state, accent, fill.padding(top = 4.dp))
            Shown.FILTER -> FilterPanel(state, accent, sizes.strip, fill)
            Shown.MOVEMENT -> MovementPanel(state, accent, sizes.strip, fill)
            Shown.EFFECTS -> EffectsPanel(state, accent, fill)
            Shown.RELATIVES -> Relatives(state, accent, fill)
            Shown.TONE -> ToneCard(state, fill)
        }
    }
}

/** Um som que veio da Frequência toca como lá. Para mexer nele ou variar, vira barras, e pode mudar um pouco: a pessoa decide. */
@Composable
private fun ToneCard(state: FactoryState, modifier: Modifier) {
    Column(modifier.padding(horizontal = 32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(
            stringResource(if (state.varying) R.string.tone_vary_text else R.string.tone_text),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ressoa.material.resting,
            style = RessoaType.material.bodyLarge, textAlign = TextAlign.Center,
        )
        if (state.varying) PlateKey(stringResource(R.string.tone_vary), state::varyAnyway)
        else PlateKey(stringResource(R.string.tone_reshape), state::reshape)
    }
}

/** Duas oitavas, que acompanham a região em que o timbre se mostra melhor. A frase também acende as teclas. */
@Composable
private fun HandPiano(state: FactoryState, glow: FactoryGlow, modifier: Modifier) {
    val piano = rememberPianoState(octave = 4)
    LaunchedEffect(state.bench.note) { piano.reveal(state.bench.note) }
    BoxWithConstraints(modifier) {
        Piano(
            piano, state::press, { finger, _ -> state.release(finger) }, Modifier.fillMaxSize(), keyWidth = maxWidth / 15, lit = glow::lit,
        )
    }
}

@Composable
private fun DiscRow(state: FactoryState, glow: FactoryGlow, sizes: PlateSizes, onList: () -> Unit) {
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val shape = remember(state.restingWave) { TimbreShape.of(WaveKind.DRAWN, state.restingWave.toList()) }
    Row(
        Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val key = Modifier.fillMaxWidth()
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            PlateKey(stringResource(R.string.invent), state::invent, key.weight(1f), icon = RessoaIcons.Dice, enabled = !state.making)
            PlateKey(stringResource(R.string.undo), state::undo, key.weight(1f), icon = RessoaIcons.Undo, enabled = state.canUndo)
        }
        PlayDisc(
            playing, shape, glow.color, stringResource(if (playing) R.string.factory_stop else R.string.factory_play), state::toggle,
            Modifier.padding(horizontal = 12.dp), sizes.pads,
        )
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            PlateKey(
                stringResource(R.string.vary), state::vary, key.weight(1f), icon = RessoaIcons.Effect, enabled = !state.making,
                selected = state.varying, accent = { glow.color.value },
            )
            PlateKey(
                stringResource(R.string.mine), onList, key.weight(1f), description = stringResource(R.string.mine_title),
                icon = RessoaIcons.List,
            )
        }
    }
}
