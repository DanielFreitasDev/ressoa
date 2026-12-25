package app.ressoa.feature.create

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.data.SongInfo
import app.ressoa.design.Contour
import app.ressoa.design.FitText
import app.ressoa.design.KeyGroup
import app.ressoa.design.Outline
import app.ressoa.design.PlateField
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSizes
import app.ressoa.design.PlateTabs
import app.ressoa.design.PlayDisc
import app.ressoa.design.QuietAction
import app.ressoa.design.ReadBack
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StageArea
import app.ressoa.design.StageFrame
import app.ressoa.design.TimbreShape
import app.ressoa.design.readFrom
import app.ressoa.design.readTogether
import app.ressoa.design.rememberReadBack
import app.ressoa.design.rememberTitleSize
import app.ressoa.design.tabMark
import app.ressoa.engine.WaveKind
import app.ressoa.playback.Layer
import app.ressoa.sound.ui.DeckTape
import app.ressoa.sound.ui.MiniBar
import app.ressoa.sound.ui.TimbreSheet
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.theory.Role as SongRole
import app.ressoa.theory.Song
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.Timbres
import app.ressoa.theory.compose.Styles
import app.ressoa.visual.android.rememberStageIsland
import app.ressoa.visual.android.stageIsland
import kotlinx.coroutines.delay

/** Compor, Camadas e Minhas músicas. [onEdit] recebe o id da música que vai para o editor. */
@Composable
fun CreateScreen(
    state: CreateState, glow: State<Color>, onFullScreen: () -> Unit, onEdit: (String) -> Unit, onShare: (Song) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    var allStyles by rememberSaveable { mutableStateOf(false) }
    // A camada que troca de timbre. Fechada a gaveta, ela fica: o conteúdo não pode mudar enquanto desce.
    var voice by rememberSaveable { mutableStateOf(Layer.MELODY) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // A música que está ganhando nome.
    var naming by rememberSaveable { mutableStateOf<String?>(null) }
    DisposableEffect(state) {
        state.enter()
        onDispose(state::leave)
    }
    val library by state.library.collectAsStateWithLifecycle()
    val picker = state.picker
    val named = rememberReadBack(naming != null)
    val picked = rememberReadBack(picker != null)
    // Um campo, uma gaveta e as quatro notas tomam o foco e o levam embora ao fechar: sem ele, os atalhos do teclado físico não valem.
    val free = naming == null && picker == null && !allStyles && !picking && state.similar == null
    LaunchedEffect(free) { if (free) focus.requestFocus() }
    val actions = SongActions({ naming = it.id }, onEdit, onShare)
    Box(modifier.fillMaxSize()) {
        StageFrame(
            Modifier.onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || naming != null || picker != null) return@onKeyEvent false
                when (event.key) {
                    Key.Spacebar -> state.deck.toggle()
                    Key.DirectionRight -> state.deck.seek(state.deck.position() + 5)
                    Key.DirectionLeft -> state.deck.seek(state.deck.position() - 5)
                    else -> return@onKeyEvent false
                }
                true
            }.focusRequester(focus).focusable(),
            stage = { StageArea(onFullScreen, it) },
        ) { sizes, clear ->
            if (picker != null) return@StageFrame PickerControls(picker, sizes, clear, state::closePicker, state::composeFromPicked)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val song = state.song
                val target = naming
                if (target != null) {
                    // O nome é desta música, mesmo que outra fique pronta e abra enquanto a pessoa escreve.
                    val initial = rememberSaveable(target) {
                        val others = library.orEmpty().filter { it.id != target }.map { it.title }
                        library.orEmpty().firstOrNull { it.id == target }?.title ?: freeTitle(song?.title.orEmpty(), others)
                    }
                    // Pedir o nome de outra com o campo aberto começa outro campo: o texto de uma não serve à outra.
                    key(target) {
                        NameField(initial, { naming = null }) { name ->
                            state.rename(target, name)
                            naming = null
                        }
                    }
                } else {
                    Title(song?.title.orEmpty(), sizes, named)
                }
                Column(clear.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                    val saved = library.orEmpty().firstOrNull { it.id == song?.id }
                    SupportLine(state, sizes, saved, onShare)
                    // Deitado, a lista e as camadas precisam da altura da fita.
                    val tape = state.panel != CreatePanel.LIBRARY && !sizes.short
                    if (tape) DeckTape(state.deck, glow)
                    PlateTabs(
                        listOf(
                            stringResource(R.string.tab_compose), stringResource(R.string.tab_layers), stringResource(R.string.tab_library),
                        ),
                        state.panel.ordinal, { state.panel = CreatePanel.entries[it] }, { glow.value }, height = sizes.tabs,
                        marks = listOf(null, tabMark(state.heldLayers())),
                    )
                    Panels(
                        state, glow, sizes, actions, picked, Modifier.weight(1f, fill = false),
                        onPickTimbre = { voice = it; picking = true }, onAllStyles = { allStyles = true },
                    )
                    Transport(state, glow, sizes, saved != null, { naming = song?.id }, onEdit)
                }
            }
        }
        StylesSheet(state, glow, allStyles) { allStyles = false }
        SimilarSheet(state)
        val track = state.song?.voice(voice)
        val mine by state.mine.collectAsStateWithLifecycle()
        TimbreSheet(
            picking && track != null, track?.timbre.orEmpty(), mine.orEmpty(), { glow.value }, { state.tryTimbre(voice, it) },
            { state.setTimbre(voice, it) }, { picking = false }, kits = voice == Layer.DRUMS,
        )
    }
}

@Composable
private fun Panels(
    state: CreateState, glow: State<Color>, sizes: PlateSizes, actions: SongActions, picked: ReadBack, modifier: Modifier,
    onPickTimbre: (Layer) -> Unit, onAllStyles: () -> Unit,
) {
    val marked = state.recipe?.notes?.isNotEmpty() == true
    val layers = state.song?.let { song -> Layer.entries.count { it.isIn(song) } } ?: 0
    val target = when (state.panel) {
        CreatePanel.COMPOSE -> composeHeight(sizes, marked)
        CreatePanel.LAYERS -> layerRow(sizes) * layers + 4.dp
        CreatePanel.LIBRARY -> sizes.strip * 2 + 170.dp
    }
    val still = Ressoa.reduced
    val height by animateDpAsState(target, if (still) snap() else spring(dampingRatio = 0.86f, stiffness = 500f), label = "painel")
    AnimatedContent(
        state.panel, modifier.fillMaxWidth().height(height),
        transitionSpec = {
            val side = if (targetState > initialState) 1 else -1
            if (still) {
                fadeIn(tween(180)) togetherWith fadeOut(tween(90))
            } else {
                (slideInHorizontally(tween(200)) { side * it / 5 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(160)) { -side * it / 5 } + fadeOut(tween(90)))
            }
        },
        label = "aba",
    ) { panel ->
        when (panel) {
            CreatePanel.COMPOSE -> ComposePanel(state, glow, sizes, picked, onAllStyles)
            CreatePanel.LAYERS -> LayersPanel(state, sizes, onPickTimbre)
            CreatePanel.LIBRARY -> LibraryPanel(state, glow, actions)
        }
    }
}

/** Uma ou duas linhas, encolhendo só se não couber. A areia corre rente às letras. */
@Composable
private fun Title(text: String, sizes: PlateSizes, named: ReadBack) {
    val style = RessoaType.material.headlineLarge
    val island = rememberStageIsland()
    val room = sizes.number * if (sizes.short) 0.7f else 1.25f
    Box(Modifier.fillMaxWidth().heightIn(max = room).padding(start = 20.dp, end = 20.dp, bottom = 2.dp), Alignment.BottomStart) {
        Text(
            text, Modifier.fillMaxWidth().stageIsland(island).readFrom(named).semantics { heading() },
            color = Ressoa.material.grain, style = style,
            autoSize = rememberTitleSize(style, room - 2.dp),
            maxLines = if (sizes.short) 1 else 2, overflow = TextOverflow.Ellipsis,
            onTextLayout = { layout -> island.resize((0 until layout.lineCount).maxOfOrNull(layout::getLineRight) ?: 0f) },
        )
    }
}

/** O nome se escreve no lugar do título: embaixo, o teclado do celular taparia o campo. */
@Composable
private fun NameField(initial: String, onCancel: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val island = rememberStageIsland()
    val whole = with(LocalDensity.current) { 4000.dp.toPx() }
    LaunchedEffect(island) { island.resize(whole) }
    val finish = { if (name.isBlank()) onCancel() else onDone(name) }
    BackHandler(onBack = onCancel)
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp).stageIsland(island), Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        PlateField(initial, stringResource(R.string.name_label), { name = it }, finish, Modifier.weight(1f))
        QuietAction(stringResource(R.string.create_close), RessoaIcons.Close, onCancel, Modifier.heightIn(min = 48.dp), bare = true)
        QuietAction(stringResource(R.string.done), RessoaIcons.Check, finish, Modifier.heightIn(min = 48.dp), bare = true)
    }
}

/** Verdadeiro se [on] já dura mais que [millis]: o que é rápido não pisca um aviso na tela. */
@Composable
private fun lasting(on: Boolean, millis: Long): Boolean {
    val slow by produceState(false, on) {
        value = false
        if (on) {
            delay(millis)
            value = true
        }
    }
    return slow
}

@Composable
private fun SupportLine(state: CreateState, sizes: PlateSizes, saved: SongInfo?, onShare: (Song) -> Unit) {
    val deck by state.deck.state.collectAsStateWithLifecycle()
    val english = Ressoa.english
    val writing = state.writing
    val slow = lasting(writing != null, 300)
    val opening = lasting(deck.loading, 500)
    val song = state.song
    val recipe = state.recipe
    val style = song?.style?.let { Styles[it] }?.label(english)
    val text = when {
        song == null -> stringResource(R.string.first_song)
        slow -> stringResource(if (writing == Writing.LAYERS) R.string.redoing else R.string.composing)
        state.failed -> stringResource(R.string.failed_compose)
        deck.failed -> stringResource(R.string.failed_open)
        opening -> stringResource(R.string.opening)
        state.panel == CreatePanel.LAYERS && recipe == null -> stringResource(R.string.layers_hint_fixed)
        state.panel == CreatePanel.LAYERS && !song.hasMelody -> stringResource(R.string.layers_hint_melody)
        state.panel == CreatePanel.LAYERS && state.locked.isEmpty() -> stringResource(R.string.layers_hint)
        state.panel == CreatePanel.LAYERS && !song.canRedo(state.locked) -> stringResource(R.string.layers_hint_all)
        // Uma gravação não tem estilo nem autor: diz ao menos de onde veio.
        style == null -> song.composer.ifEmpty { saved?.let { originName(it.origin) }.orEmpty().replaceFirstChar(Char::uppercase) }
        recipe == null -> style
        else -> stringResource(R.string.detail, style, (if (english) recipe.mood.en else recipe.mood.pt).lowercase())
    }
    SupportRow(
        text, sizes, alert = state.failed && !slow || deck.failed, live = slow || state.failed,
        badge = { if (song != null) LikeStar(saved?.liked == true, state::like, it) },
    ) { modifier, bare ->
        if (song != null) QuietAction(stringResource(R.string.share), RessoaIcons.Share, { state.heard()?.let(onShare) }, modifier, bare)
    }
}

/** Um texto à esquerda, com uma marca colada nele, e uma ação à direita. */
@Composable
internal fun SupportRow(
    text: String, sizes: PlateSizes, alert: Boolean = false, live: Boolean = false, badge: @Composable (Modifier) -> Unit = {},
    action: @Composable (Modifier, bare: Boolean) -> Unit,
) {
    val m = Ressoa.material
    // A área de toque passa da altura da linha de propósito, para caber o dedo sem empurrar o resto.
    val loose = Modifier.wrapContentHeight(unbounded = true)
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp).height(sizes.note).readTogether(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            FitText(
                text, RessoaType.readout, if (alert) m.warning else m.resting,
                Modifier.weight(1f, fill = false).semantics { if (live) liveRegion = LiveRegionMode.Polite },
            )
            badge(loose)
        }
        action(loose, LocalDensity.current.fontScale > 1.4f)
    }
}

@Composable
private fun LikeStar(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier) {
    val m = Ressoa.material
    val description = stringResource(R.string.like)
    Icon(
        if (on) RessoaIcons.StarFilled else RessoaIcons.Star, null,
        modifier
            .toggleable(
                on, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 24.dp), role = Role.Checkbox,
                onValueChange = onChange,
            )
            .semantics { contentDescription = description }
            .padding(14.dp)
            .size(20.dp),
        tint = if (on) m.grain else m.resting,
    )
}

/** O disco e, dos lados, as teclas da aba aberta. */
@Composable
private fun Transport(
    state: CreateState, glow: State<Color>, sizes: PlateSizes, saved: Boolean, onName: () -> Unit, onEdit: (String) -> Unit,
) = KeyGroup(R.string.compose, R.string.similar, R.string.recompose, R.string.edit, R.string.save, R.string.saved) {
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val song = state.song
    val idle = song != null && state.writing == null
    val known = idle && state.recipe != null
    val inLibrary = state.panel == CreatePanel.LIBRARY
    SideKeys(
        sizes,
        left = { side ->
            when (state.panel) {
                CreatePanel.COMPOSE -> PlateKey(
                    stringResource(R.string.compose), { state.compose() }, side, icon = RessoaIcons.Create, enabled = idle,
                )
                CreatePanel.LAYERS -> {
                    PlateKey(
                        stringResource(R.string.recompose), state::recompose, side, icon = RessoaIcons.Dice,
                        enabled = known && song?.canRedo(state.locked) == true,
                    )
                }
                CreatePanel.LIBRARY -> StepKey(state, -1, side)
            }
            if (!inLibrary) {
                Row(side, Arrangement.spacedBy(8.dp)) {
                    val half = Modifier.weight(1f).fillMaxHeight()
                    PlateKey("", state::undo, half, stringResource(R.string.song_before), RessoaIcons.Undo, enabled = state.canUndo)
                    PlateKey("", state::redo, half, stringResource(R.string.song_after), RessoaIcons.Redo, enabled = state.canRedo)
                }
            }
        },
        disc = { modifier, size ->
            val wave = remember(song) { song?.wave ?: WaveKind.SINE }
            PlayDisc(
                playing, remember(wave) { TimbreShape.of(wave) }, glow, stringResource(if (playing) R.string.pause else R.string.play),
                state.deck::toggle, modifier, size,
            )
        },
        right = { side ->
            when (state.panel) {
                CreatePanel.COMPOSE -> PlateKey(
                    stringResource(R.string.similar), state::findSimilar, side, icon = RessoaIcons.Similar, enabled = known,
                )
                CreatePanel.LAYERS ->
                    PlateKey(
                        stringResource(R.string.edit), { song?.let { onEdit(it.id) } }, side, icon = RessoaIcons.Draw,
                        enabled = song != null,
                    )
                CreatePanel.LIBRARY -> StepKey(state, 1, side)
            }
            if (!inLibrary) {
                PlateKey(
                    stringResource(if (saved) R.string.saved else R.string.save), onName, side,
                    stringResource(if (saved) R.string.saved_spoken else R.string.save), if (saved) RessoaIcons.Check else RessoaIcons.Save,
                    enabled = song != null,
                )
            }
        },
        // Deitado, com uma tecla só de cada lado, o disco cede altura para a lista.
        size = if (sizes.short && inLibrary) 56.dp else sizes.pads,
        key = if (inLibrary) maxOf(40.dp, (sizes.pads - 8.dp) / 2) else (sizes.pads - 8.dp) / 2,
    )
}

/** O que está mudado nas camadas da música aberta, contando cada uma calada e cada trava: Compor obedece às travas com a aba fechada. */
@Composable
private fun CreateState.heldLayers(): Int {
    val deck by deck.state.collectAsStateWithLifecycle()
    val song = song ?: return 0
    return deck.silent.count { it.isIn(song) } + locked.count { it.isIn(song) }
}

/** Sobrou alguma camada destravada para refazer, ou falta a melodia, que "Refazer" escreve de qualquer jeito. */
private fun Song.canRedo(locked: Set<Layer>) = !hasMelody || Layer.entries.any { it.isIn(this) && it !in locked }

private val Song.hasMelody: Boolean get() = track(SongRole.MELODY)?.notes?.isNotEmpty() == true

/** Anda na lista a partir da música aberta. */
@Composable
private fun StepKey(state: CreateState, by: Int, modifier: Modifier) {
    val list = state.library.collectAsStateWithLifecycle().value.orEmpty()
    val at = list.indexOfFirst { it.id == state.song?.id }
    val next = list.getOrNull(if (at < 0) (if (by > 0) 0 else list.lastIndex) else (at + by).mod(list.size.coerceAtLeast(1)))
    PlateKey(
        "", { next?.let { state.play(it.id) } }, modifier, stringResource(if (by < 0) R.string.previous else R.string.next),
        if (by < 0) RessoaIcons.Previous else RessoaIcons.Next, enabled = next != null && next.id != state.song?.id,
    )
}

/** O disco no meio, com o lado de [size], e uma coluna de teclas de cada lado. */
@Composable
internal fun SideKeys(
    sizes: PlateSizes, left: @Composable (Modifier) -> Unit, disc: @Composable (Modifier, Dp) -> Unit,
    right: @Composable (Modifier) -> Unit, size: Dp = sizes.pads, key: Dp = (size - 8.dp) / 2,
) {
    val column = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    val each = Modifier.fillMaxWidth().height(key)
    val room = Modifier.fillMaxWidth().height(size + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap)
    Row(room, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).fillMaxHeight(), column) { left(each) }
        disc(Modifier.padding(horizontal = 12.dp), size)
        Column(Modifier.weight(1f).fillMaxHeight(), column) { right(each) }
    }
}

/** A forma do disco é a do timbre: a onda que mais lembra a família do instrumento que canta a melodia. */
private val Song.wave: WaveKind
    get() = when (track(SongRole.MELODY)?.timbre?.let { Timbres[it] }?.family) {
        TimbreFamily.KEYS, TimbreFamily.PLUCKED -> WaveKind.TRIANGLE
        TimbreFamily.BELLS -> WaveKind.PULSE
        TimbreFamily.BOWED -> WaveKind.SAW_UP
        TimbreFamily.LEADS -> WaveKind.SQUARE
        TimbreFamily.BASS -> WaveKind.HALF_SINE
        else -> WaveKind.SINE
    }

/** O tocador pequeno, para quando a música segue tocando e a pessoa está em outra tela. */
@Composable
fun CreateMini(state: CreateState, glow: State<Color>, onOpen: () -> Unit, modifier: Modifier = Modifier, onTop: Boolean = false) {
    val deck by state.deck.state.collectAsStateWithLifecycle()
    val cue = deck.cue ?: return
    val outline = remember(deck.compiled) { deck.original?.let { Outline.of(it) } }
    val progress = rememberDeckProgress(state.deck)
    MiniBar(state.deck, cue.title, cue.artist, progress, glow, onOpen, modifier, onTop) {
        if (outline != null) Contour(outline, Modifier.padding(end = 14.dp).size(56.dp, 26.dp), 2.dp, progress)
    }
}
