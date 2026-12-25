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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import app.ressoa.design.KeyGroup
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
import app.ressoa.design.isLow
import app.ressoa.design.isWide
import app.ressoa.design.plateScroll
import app.ressoa.design.readFrom
import app.ressoa.design.rememberPianoState
import app.ressoa.design.rememberReadBack
import app.ressoa.design.sideWidth
import app.ressoa.engine.WaveKind
import app.ressoa.design.R as DesignR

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
    // Lido na hora: o piano e o disco são peças móveis, e guardariam a luz de antes de haver frase.
    val glow by rememberUpdatedState(rememberFactoryGlow(state))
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
    }
    // Um campo e uma gaveta tomam o foco e o levam embora ao fechar: sem ele, os atalhos do teclado físico não valem.
    val free = naming == null && !listing
    LaunchedEffect(free) { if (free) focus.requestFocus() }
    BackHandler(state.varying) { state.closeRelatives() }

    // Girar ou dividir a tela muda as peças de lugar sem recriar nenhuma: o nome que se escreve, a rolagem e o gesto continuam.
    val name = remember(state) {
        movableContentOf { bare: Boolean, sign: Boolean, place: Modifier -> NameLine(state, naming, { naming = it }, bare, sign, place) }
    }
    val wave = remember(state) { movableContentOf { place: Modifier -> WaveDesk(state, accent, place) } }
    val tabs = remember(state) { movableContentOf { sizes: PlateSizes, place: Modifier -> Tabs(state, accent, sizes, place) } }
    val panel = remember(state) { movableContentOf { sizes: PlateSizes, place: Modifier -> Panel(state, accent, sizes, place) } }
    val piano = remember(state) { movableContentOf { place: Modifier -> HandPiano(state, glow, place) } }
    val disc = remember(state) { movableContentOf { size: Dp, place: Modifier -> Disc(state, glow, size, place) } }
    val onList = { listing = true }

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
        val line = 20.dp + 24.dp * font.coerceAtMost(1.6f)
        val side = sideWidth(maxWidth)
        // Em meia tela e com letra grande, a palavra ao lado deixava o nome do timbre menor que ela.
        fun signs(beside: Dp) = font > 1.4f && maxWidth - beside < 320.dp
        if (isWide(maxWidth, maxHeight)) {
            val short = maxHeight < 560.dp
            val sizes = PlateSizes(if (short) maxHeight * 1.7f else maxHeight, font, short)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    PlateHeader(title, onBack)
                    name(false, signs(side), Modifier.fillMaxWidth().height(line).padding(start = 20.dp))
                    wave(Modifier.fillMaxWidth().weight(1f))
                    val tall = if (short) 84.dp else 132.dp
                    piano(Modifier.fillMaxWidth().padding(start = 16.dp, bottom = 12.dp).height(tall))
                }
                Column(Modifier.width(side).fillMaxHeight(), Arrangement.Bottom) {
                    tabs(sizes, Modifier.fillMaxWidth())
                    panel(sizes, Modifier.fillMaxWidth().weight(1f))
                    DiscRow(state, glow, sizes, disc, onList)
                }
            }
        } else {
            val sizes = PlateSizes(maxHeight, font)
            val desk = sizes.wheel * 3.9f
            val keys = sizes.wheel * 1.4f + sizes.gap
            val taken = 52.dp + line + sizes.tabs + desk + keys + sizes.pads + sizes.gap * 2
            if (!isLow(maxHeight, font) && maxHeight - taken >= LEAST_WAVE) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    PlateHeader(title, onBack)
                    name(false, signs(0.dp), Modifier.fillMaxWidth().height(line).padding(start = 20.dp))
                    wave(Modifier.fillMaxWidth().weight(1f))
                    Column(Modifier.widthIn(max = 640.dp)) {
                        tabs(sizes, Modifier.fillMaxWidth())
                        panel(sizes, Modifier.fillMaxWidth().height(desk))
                        piano(Modifier.fillMaxWidth().padding(top = sizes.gap).height(sizes.wheel * 1.4f))
                        DiscRow(state, glow, sizes, disc, onList)
                    }
                }
            } else {
                // Tela dividida: o título sai, e o que mais couber entra por ordem de falta que faz: os controles, o piano, a onda.
                val top = maxOf(48.dp, line)
                val rest = maxHeight - top - LOW_FOOT - sizes.tabs - desk
                val roomy = rest >= 0.dp
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().height(if (roomy) top else 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (roomy || naming == null) IconButton(onBack) {
                            val back = stringResource(DesignR.string.go_back)
                            Icon(RessoaIcons.Back, back, Modifier.size(24.dp), tint = Ressoa.material.grain)
                        }
                        if (!roomy && naming == null) tabs(sizes, Modifier.weight(1f))
                        val beside = if (!roomy && naming == null) Modifier else Modifier.weight(1f)
                        name(!roomy, !roomy || signs(48.dp), beside.padding(start = if (naming == null) 4.dp else 16.dp))
                    }
                    val waves = rest - keys >= LEAST_WAVE
                    if (waves) wave(Modifier.fillMaxWidth().weight(1f))
                    if (roomy) tabs(sizes, Modifier.fillMaxWidth())
                    val middle = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                    panel(sizes, middle.then(if (waves) Modifier.height(desk) else Modifier.weight(1f)))
                    if (rest >= keys) piano(middle.padding(top = sizes.gap).height(sizes.wheel * 1.4f))
                    LowDiscRow(state, glow, disc, onList)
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

/** Menos que isso, e a onda não se lê. */
private val LEAST_WAVE = 48.dp
private val LOW_FOOT = 60.dp

/**
 * O nome do timbre e, à direita, salvar. Com [sign], só o desenho de salvar; com [bare], nem o nome. Ao salvar, o nome é escrito no lugar
 * dele, onde o teclado não alcança.
 */
@Composable
private fun NameLine(
    state: FactoryState, naming: Naming?, onNaming: (Naming?) -> Unit, bare: Boolean, sign: Boolean, modifier: Modifier,
) {
    val m = Ressoa.material
    val unnamed = stringResource(R.string.factory_unnamed)
    val name = state.bench.name?.get(Ressoa.english) ?: unnamed
    val named = rememberReadBack(naming != null)
    Row(modifier.padding(end = if (sign) 8.dp else 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (naming != null) {
            val initial = naming.timbre?.name ?: name
            var text by remember(naming) { mutableStateOf(initial) }
            val done = {
                if (naming.timbre != null) state.rename(naming.timbre, text) else state.save(text.ifBlank { initial })
                onNaming(null)
            }
            BackHandler { onNaming(null) }
            key(naming) { PlateField(initial, stringResource(R.string.save_name), { text = it }, done, Modifier.weight(1f)) }
            PlateKey(stringResource(if (naming.timbre == null && state.replaces(text)) R.string.save_over else R.string.timbre_save), done)
            PlateKey("", { onNaming(null) }, description = stringResource(R.string.save_cancel), icon = RessoaIcons.Close)
        } else {
            if (!bare) FitText(
                name, RessoaType.material.titleLarge, if (state.bench.name == null) m.resting else m.grain,
                Modifier.weight(1f).semantics { heading() }, smallest = 14.dp,
            )
            // Uma tecla só: se virasse outra ao guardar, o leitor de tela perderia o lugar.
            val saved = state.saved
            QuietAction(
                stringResource(if (saved) R.string.timbre_saved else R.string.timbre_save),
                if (saved) RessoaIcons.Check else RessoaIcons.Save, { onNaming(Naming()) }, Modifier.readFrom(named), sign,
                { if (saved) m.resting else m.grain },
            )
        }
    }
}

/** Um som que veio da Frequência não tem barras, envelope nem filtro para mexer: sem controles, sem abas. */
@Composable
private fun Tabs(state: FactoryState, accent: () -> Color, sizes: PlateSizes, modifier: Modifier) {
    if (state.design == null) return Spacer(modifier.height(sizes.tabs))
    val labels = listOf(
        stringResource(R.string.tab_harmonics), stringResource(R.string.tab_envelope), stringResource(R.string.tab_filter),
        stringResource(R.string.tab_movement), stringResource(R.string.tab_effects),
    )
    PlateTabs(labels, state.tab.ordinal, { state.show(FactoryTab.entries[it]) }, accent, modifier, height = sizes.tabs)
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

/**
 * Um som que veio da Frequência toca como lá. Para mexer nele ou variar, vira barras, e pode mudar um pouco: a pessoa decide. Uma
 * brincadeira nem isso pode, e a tela só conta o que ela é.
 */
@Composable
private fun ToneCard(state: FactoryState, modifier: Modifier) {
    Column(
        modifier.plateScroll().padding(horizontal = 32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        val toy = state.bench.craft is Craft.Toy
        Text(
            stringResource(if (toy) R.string.toy_text else if (state.varying) R.string.tone_vary_text else R.string.tone_text),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ressoa.material.resting,
            style = RessoaType.material.bodyLarge, textAlign = TextAlign.Center,
        )
        if (toy) return@Column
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
private fun Disc(state: FactoryState, glow: FactoryGlow, size: Dp, modifier: Modifier) {
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val shape = remember(state.restingWave) { TimbreShape.of(WaveKind.DRAWN, state.restingWave.toList()) }
    PlayDisc(
        playing, shape, glow.color, stringResource(if (playing) R.string.factory_stop else R.string.factory_play), state::toggle, modifier,
        size,
    )
}

@Composable
private fun DiscRow(
    state: FactoryState, glow: FactoryGlow, sizes: PlateSizes, disc: @Composable (Dp, Modifier) -> Unit, onList: () -> Unit,
) = KeyGroup(R.string.invent, R.string.timbre_undo, R.string.vary, R.string.mine) {
    Row(
        Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val key = Modifier.fillMaxWidth()
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            InventKey(state, true, key.weight(1f))
            UndoKey(state, true, key.weight(1f))
        }
        disc(sizes.pads, Modifier.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            VaryKey(state, glow, true, key.weight(1f))
            MineKey(onList, true, key.weight(1f))
        }
    }
}

/** As mesmas quatro teclas em uma linha só, sem as palavras. */
@Composable
private fun LowDiscRow(state: FactoryState, glow: FactoryGlow, disc: @Composable (Dp, Modifier) -> Unit, onList: () -> Unit) = Row(
    Modifier.widthIn(max = 640.dp).fillMaxWidth().height(LOW_FOOT).padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp),
    Alignment.CenterVertically,
) {
    val key = Modifier.weight(1f).height(48.dp)
    InventKey(state, false, key)
    UndoKey(state, false, key)
    disc(56.dp, Modifier)
    VaryKey(state, glow, false, key)
    MineKey(onList, false, key)
}

@Composable
private fun InventKey(state: FactoryState, named: Boolean, modifier: Modifier) {
    val name = stringResource(R.string.invent)
    PlateKey(if (named) name else "", state::invent, modifier, name, RessoaIcons.Dice, enabled = !state.making)
}

@Composable
private fun UndoKey(state: FactoryState, named: Boolean, modifier: Modifier) {
    val name = stringResource(R.string.timbre_undo)
    PlateKey(if (named) name else "", state::undo, modifier, name, RessoaIcons.Undo, enabled = state.canUndo)
}

@Composable
private fun VaryKey(state: FactoryState, glow: FactoryGlow, named: Boolean, modifier: Modifier) {
    val name = stringResource(R.string.vary)
    PlateKey(
        if (named) name else "", state::vary, modifier, name, RessoaIcons.Effect, selected = state.varying, enabled = state.canVary,
        accent = { glow.color.value },
    )
}

@Composable
private fun MineKey(onList: () -> Unit, named: Boolean, modifier: Modifier) =
    PlateKey(if (named) stringResource(R.string.mine) else "", onList, modifier, stringResource(R.string.mine_title), RessoaIcons.List)
