package app.ressoa.feature.songs

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.FitText
import app.ressoa.design.KeyGroup
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateRow
import app.ressoa.design.PlateSheet
import app.ressoa.design.PlateSizes
import app.ressoa.design.PlateTabs
import app.ressoa.design.PlayDisc
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.SnugText
import app.ressoa.design.SongShape
import app.ressoa.design.StageArea
import app.ressoa.design.StageFrame
import app.ressoa.design.TimbreShape
import app.ressoa.design.plateScroll
import app.ressoa.design.readFrom
import app.ressoa.design.readTogether
import app.ressoa.design.rememberTitleSize
import app.ressoa.engine.WaveKind
import app.ressoa.playback.Deck
import app.ressoa.playback.DeckState
import app.ressoa.playback.Layer
import app.ressoa.playback.PlayOrder
import app.ressoa.songs.CatalogSong
import app.ressoa.sound.ui.Tape
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.RhythmChange
import app.ressoa.visual.android.rememberStageIsland
import app.ressoa.visual.android.stageIsland
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.delay

/** O que está aberto: uma música em notas ou um arquivo do celular. Com [opened], a pessoa acabou de escolher na lista. */
@Composable
internal fun Player(state: SongsState, glow: State<Color>, opened: Boolean, onFullScreen: () -> Unit, onShare: (Song) -> Unit) =
    if (state.front === state.files) FilePlayer(state, glow, opened, onFullScreen)
    else SongPlayer(state, glow, opened, onFullScreen, onShare)

/** A armação dos dois tocadores: palco, teclas do teclado físico e o timer de dormir. */
@Composable
private fun PlayerFrame(
    state: SongsState, deck: Deck, onFullScreen: () -> Unit,
    controls: @Composable ColumnScope.(sizes: PlateSizes, panel: Modifier, onSleep: () -> Unit) -> Unit,
) {
    val focus = remember { FocusRequester() }
    var sleeping by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sleeping) { if (!sleeping) focus.requestFocus() }
    Box(Modifier.fillMaxSize()) {
        StageFrame(
            Modifier.onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.Spacebar -> deck.toggle()
                    Key.DirectionRight -> deck.seek(deck.position() + 5)
                    Key.DirectionLeft -> deck.seek(deck.position() - 5)
                    else -> return@onKeyEvent false
                }
                true
            }.focusRequester(focus).focusable(),
            stage = { StageArea(onFullScreen, it) },
            fitsLow = true,
        ) { sizes, clear -> Column(horizontalAlignment = Alignment.CenterHorizontally) { controls(sizes, clear) { sleeping = true } } }
        SleepSheet(state, sleeping) { sleeping = false }
    }
}

/** Uma música aberta: o título pousado na areia, a fita, as abas e o disco. */
@Composable
private fun SongPlayer(state: SongsState, glow: State<Color>, opened: Boolean, onFullScreen: () -> Unit, onShare: (Song) -> Unit) {
    val deck by state.deck.state.collectAsStateWithLifecycle()
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val song = state.find(deck.cue?.id)
    val title = song?.title?.get(Ressoa.english) ?: deck.cue?.title.orEmpty()
    val panels = remember(song) {
        PlayerPanel.entries.filter { (it != PlayerPanel.LIVE || state.hasLive(song?.id)) && (it != PlayerPanel.ABOUT || song != null) }
    }
    val panel = state.panel.takeIf { it in panels } ?: PlayerPanel.SKIN
    PlayerFrame(state, state.deck, onFullScreen) { sizes, clear, onSleep ->
        val share = { state.heard(title)?.let(onShare) ?: Unit }
        Plate(state, state.deck, title, opened, playing, deck.skin.shape, glow, sizes, clear, onFullScreen, onSleep, share) {
            val tall = panel == PlayerPanel.LIVE || panel == PlayerPanel.ALONG || panel == PlayerPanel.ABOUT
            SupportLine(state, deck, song, title, panel, sizes, share)
            // Deitado, o piano e a ficha precisam da altura da fita.
            if (!(sizes.short && tall)) SongTape(state, deck, glow)
            PlateTabs(
                panels.map { panelName(it) }, panels.indexOf(panel), { state.panel = panels[it] }, { glow.value }, height = sizes.tabs,
                marks = panels.map { panelMark(state, deck, it) },
            )
            val height by animateDpAsState(
                if (tall) sizes.strip * 2.2f else sizes.strip, spring(dampingRatio = 0.86f, stiffness = 500f), label = "faixa",
            )
            AnimatedContent(
                panel, Modifier.fillMaxWidth().height(height),
                transitionSpec = {
                    val side = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(200)) { side * it / 5 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(160)) { -side * it / 5 } + fadeOut(tween(90)))
                },
                label = "aba",
            ) { shown ->
                when (shown) {
                    PlayerPanel.LIVE -> LivePanel(state, glow)
                    PlayerPanel.SKIN -> SkinPanel(state, deck, glow)
                    PlayerPanel.VARY -> VaryPanel(state, deck, glow)
                    PlayerPanel.LAYERS -> LayersPanel(state, deck, playing)
                    PlayerPanel.TEMPO -> TempoPanel(state, deck, glow)
                    PlayerPanel.ALONG -> AlongPanel(state, deck.song)
                    PlayerPanel.ABOUT -> if (song != null) AboutPanel(song)
                }
            }
        }
    }
}

/** Um arquivo do celular aberto: a fita é o volume dele, e os controles ao vivo ficam sempre à mão. */
@Composable
private fun FilePlayer(state: SongsState, glow: State<Color>, opened: Boolean, onFullScreen: () -> Unit) {
    val m = Ressoa.material
    val deck by state.files.state.collectAsStateWithLifecycle()
    val playing by state.files.playing.collectAsStateWithLifecycle()
    val volume = rememberVolume(state, deck.cue?.uri)
    PlayerFrame(state, state.files, onFullScreen) { sizes, clear, onSleep ->
        Plate(state, state.files, deck.cue?.title.orEmpty(), opened, playing, WaveKind.SINE, glow, sizes, clear, onFullScreen, onSleep) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp).height(sizes.note).readTogether(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val skipped = briefly(deck.skipped)
                val text = when {
                    deck.empty -> stringResource(R.string.phone_silent)
                    deck.failed -> stringResource(R.string.phone_failed)
                    skipped != null -> stringResource(R.string.phone_skipped, skipped.title)
                    else -> deck.cue?.artist.orEmpty()
                }
                val news = deck.empty || deck.failed || skipped != null
                FitText(
                    text, RessoaType.readout, if (deck.failed || skipped != null) m.warning else m.resting,
                    Modifier.weight(1f).semantics { if (news) liveRegion = LiveRegionMode.Polite },
                )
                QuietAction(
                    stringResource(R.string.player_list), RessoaIcons.List, { state.open = false },
                    Modifier.wrapContentHeight(unbounded = true),
                    bare = LocalDensity.current.fontScale > 1.4f || sizes.low,
                )
            }
            val total = deck.cue?.seconds ?: 0.0
            val shape = remember(volume) { SongShape(FloatArray(TAPE_BARS) { it / TAPE_BARS.toFloat() }, tapeBars(volume), emptyList()) }
            val now = state.files.state.collectAsStateWithLifecycle()
            Tape(shape, { now.value.seconds }, total, state.files::seek, glow)
            FilePanel(state, glow, Modifier.fillMaxWidth().height(sizes.strip * 2.2f))
        }
    }
}

/** O que foi pulado fica escrito por um instante; depois a linha volta a dizer de quem é a música que toca. */
@Composable
private fun <T : Any> briefly(value: T?): T? = produceState(value, value) {
    this.value = value
    delay(6_000)
    this.value = null
}.value

/**
 * O título em cima, o disco embaixo e, entre eles, o que cada tocador tem de seu. Sem altura para tudo, os dois ficam no lugar e o meio
 * rola, já com as teclas que não couberam ao lado do disco.
 */
@Composable
private fun ColumnScope.Plate(
    state: SongsState, deck: Deck, title: String, opened: Boolean, playing: Boolean, wave: WaveKind, glow: State<Color>, sizes: PlateSizes,
    clear: Modifier, onFullScreen: () -> Unit, onSleep: () -> Unit, onShare: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val aside = onShare?.takeIf { sizes.crowded() }
    if (!sizes.low) {
        if (aside == null) Title(title, opened, sizes) else Row(
            Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.Bottom,
        ) {
            Title(title, opened, sizes, Modifier.weight(1f), beside = 60.dp)
            ShareKey(aside)
        }
        Column(clear, horizontalAlignment = Alignment.CenterHorizontally) {
            content()
            Transport(state, deck, playing, wave, glow, sizes, onSleep)
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Title(title, opened, sizes, Modifier.weight(1f))
        if (aside != null) ShareKey(aside)
        if (sizes.stageless) IconButton(onFullScreen) {
            Icon(RessoaIcons.FullScreen, stringResource(R.string.player_full), Modifier.size(24.dp), tint = Ressoa.material.grain)
        }
    }
    Column(clear.weight(1f, fill = false).plateScroll(), horizontalAlignment = Alignment.CenterHorizontally) {
        content()
        TransportKeys {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(48.dp), Arrangement.spacedBy(8.dp)) {
                OrderKey(deck, Modifier.weight(1f).fillMaxHeight())
                SleepKey(state, glow, Modifier.weight(1f).fillMaxHeight(), onSleep)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        PlateKey("", deck::previous, Modifier.weight(1f).height(48.dp), stringResource(R.string.player_previous), RessoaIcons.Previous)
        Disc(deck, playing, wave, glow, Modifier.padding(horizontal = 8.dp), 56.dp)
        PlateKey("", deck::next, Modifier.weight(1f).height(48.dp), stringResource(R.string.player_next), RessoaIcons.Next)
    }
}

/** Com a letra grande ou sem altura para tudo, a linha de quem compôs não divide lugar com Compartilhar, que sobe até o título. */
@Composable
private fun PlateSizes.crowded(): Boolean = low || LocalDensity.current.fontScale > 1.4f

@Composable
private fun ShareKey(onShare: () -> Unit, modifier: Modifier = Modifier) =
    QuietAction(stringResource(R.string.player_share), RessoaIcons.Share, onShare, modifier, bare = true)

/** Uma barra a cada 4 dp, mais ou menos, na largura de um celular em pé. */
private const val TAPE_BARS = 80

private fun tapeBars(volume: FloatArray?): FloatArray {
    val full = volume ?: return FloatArray(TAPE_BARS)
    return FloatArray(TAPE_BARS) { i -> (full[i * full.size / TAPE_BARS] + full[(i * full.size + full.size / 2) / TAPE_BARS]) / 2 }
}

/** Uma ou duas linhas, encolhendo só se não couber. A areia corre rente às letras ou, se há uma tecla ao lado, passa por cima das duas. */
@Composable
private fun Title(text: String, opened: Boolean, sizes: PlateSizes, modifier: Modifier = Modifier, beside: Dp = 0.dp) {
    val style = RessoaType.material.headlineLarge
    val island = rememberStageIsland()
    val key = with(LocalDensity.current) { beside.toPx() }
    val room = if (sizes.low) 48.dp else sizes.number * 1.25f
    Box(
        modifier.fillMaxWidth().then(if (sizes.low) Modifier.height(room) else Modifier.heightIn(max = room))
            .padding(start = 20.dp, end = if (sizes.low) 4.dp else 20.dp, bottom = 2.dp),
        Alignment.BottomStart,
    ) {
        Text(
            text, Modifier.fillMaxWidth().stageIsland(island).readFrom(opened).semantics { heading() },
            color = Ressoa.material.grain, style = style,
            autoSize = rememberTitleSize(style, room - 2.dp),
            // Deitado, uma segunda linha de título sairia da altura das teclas.
            maxLines = if (sizes.short && !sizes.stageless) 1 else 2, overflow = TextOverflow.Ellipsis,
            onTextLayout = { layout ->
                val edge = (0 until layout.lineCount).maxOfOrNull(layout::getLineRight) ?: 0f
                island.resize(if (key > 0f) layout.size.width + key else edge)
            },
        )
    }
}

/** De quem é a música, a estrela e, à direita, o que dá para fazer na aba aberta. */
@Composable
private fun SupportLine(
    state: SongsState, deck: DeckState, song: CatalogSong?, title: String, panel: PlayerPanel, sizes: PlateSizes, onShare: () -> Unit,
) {
    val m = Ressoa.material
    val favorites by state.favorites.collectAsStateWithLifecycle()
    // Abrir instrumentos gravados leva um instante: só avisa se passar de meio segundo.
    val slow by produceState(false, deck.loading) {
        value = false
        if (deck.loading) {
            delay(500)
            value = true
        }
    }
    val big = LocalDensity.current.fontScale > 1.4f
    val skipped = briefly(deck.skipped)
    // O leitor de tela fala por cima da música só para dar um aviso: o autor da próxima da fila ele diz quando a pessoa chega à linha.
    val news = deck.failed || skipped != null || slow
    val text = when {
        deck.failed -> stringResource(R.string.player_failed)
        skipped != null -> stringResource(R.string.player_skipped, skipped.title)
        slow -> stringResource(R.string.player_loading)
        // Com letra grande, autor, estilo e andamento não cabem juntos. O autor continua na lista e na Ficha.
        song != null && song.bpm > 0 && big -> stringResource(R.string.songs_detail_beat, styleName(song.style), song.bpm)
        song != null -> detail(song, Ressoa.english)
        else -> deck.cue?.artist.orEmpty()
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp).height(sizes.note).readTogether(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            SnugText(
                text, RessoaType.readoutCuts, if (deck.failed || skipped != null) m.warning else m.resting,
                Modifier.weight(1f, fill = false).semantics { if (news) liveRegion = LiveRegionMode.Polite }, single = true,
            )
            if (song != null) {
                FavoriteStar(song.id in favorites, { state.toggleFavorite(song.id) }, Modifier.wrapContentHeight(unbounded = true))
            }
        }
        // A área de toque passa da altura da linha de propósito, para caber o dedo sem empurrar o resto.
        val action = Modifier.wrapContentHeight(unbounded = true)
        val bare = big || sizes.low
        when {
            panel == PlayerPanel.VARY && deck.variation != null -> KeepAction(state, deck, title, bare, action)
            panel == PlayerPanel.ALONG -> {
                val off = Layer.MELODY in deck.silent
                QuietAction(
                    stringResource(if (off) R.string.along_melody_on else R.string.along_melody_off),
                    if (off) RessoaIcons.Volume else RessoaIcons.Mute,
                    { state.deck.setLayer(Layer.MELODY, off) }, action, bare,
                )
            }
            else -> {
                if (!sizes.crowded()) ShareKey(onShare, action)
                QuietAction(stringResource(R.string.player_list), RessoaIcons.List, { state.open = false }, action, bare = true)
            }
        }
    }
}

/** Guarda a variação em Minhas músicas e confirma ali mesmo. */
@Composable
private fun KeepAction(state: SongsState, deck: DeckState, title: String, bare: Boolean, modifier: Modifier) {
    var kept by remember(deck.variation) { mutableStateOf(false) }
    val rhythm = deck.variation?.rhythm ?: RhythmChange.KEEP
    val how = if (rhythm == RhythmChange.KEEP) stringResource(R.string.vary_plain) else rhythmName(rhythm).lowercase()
    val name = stringResource(R.string.vary_name, title, how)
    if (kept) {
        QuietAction(stringResource(R.string.vary_kept), RessoaIcons.Check, {}, modifier, bare)
    } else {
        QuietAction(stringResource(R.string.vary_keep), RessoaIcons.Save, { state.keep(name) { kept = true } }, modifier, bare)
    }
}

/** A fita da música em notas, com as seções e o trecho que se repete. */
@Composable
private fun SongTape(state: SongsState, deck: DeckState, glow: State<Color>) {
    val english = Ressoa.english
    val song = deck.song ?: deck.original
    val shape = remember(song, english) { song?.let { SongShape.of(it, english) } ?: SongShape.NONE }
    val position = state.deck.place.collectAsStateWithLifecycle()
    val transport by state.deck.transport.collectAsStateWithLifecycle()
    val loop = remember(song, transport.loop) { song?.let { s -> transport.loop?.let { LoopScale(s).fraction(it) } } }
    Tape(shape, { position.value.seconds }, song?.seconds ?: 0.0, state.deck::seek, glow, loop = loop) { range ->
        song?.let { LoopScale(it).ticks(range) }?.let { state.deck.setLoop(it.first, it.last + 1) }
    }
}

/** Vai e volta entre tiques e lugares da fita, sempre em começo de compasso. */
private class LoopScale(song: Song) {
    private val map = TempoMap(song)
    private val total = map.seconds(song.lengthTicks).coerceAtLeast(0.001)
    private val bars = map.barStarts(song.lengthTicks) + song.lengthTicks

    fun fraction(ticks: IntRange) = (map.seconds(ticks.first) / total).toFloat()..(map.seconds(ticks.last + 1) / total).toFloat()

    fun ticks(range: ClosedFloatingPointRange<Float>): IntRange? {
        fun bar(at: Float) = bars.minBy { abs(map.seconds(it) / total - at) }
        return (bar(range.start) until bar(range.endInclusive)).takeIf { !it.isEmpty() }
    }
}

/** A ordem e o timer, com a mesma letra em qualquer ordem. */
@Composable
private fun TransportKeys(content: @Composable () -> Unit) =
    KeyGroup(R.string.order_all, R.string.order_shuffle, R.string.order_one, R.string.sleep, content = content)

/** O disco, com a ordem da fila de um lado e o timer de dormir do outro. */
@Composable
private fun Transport(
    state: SongsState, deck: Deck, playing: Boolean, wave: WaveKind, glow: State<Color>, sizes: PlateSizes, onSleep: () -> Unit,
) = TransportKeys {
    val side = Modifier.fillMaxWidth()
    Row(
        Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            PlateKey("", deck::previous, side.weight(1f), stringResource(R.string.player_previous), RessoaIcons.Previous)
            OrderKey(deck, side.weight(1f))
        }
        Disc(deck, playing, wave, glow, Modifier.padding(horizontal = 12.dp), sizes.pads)
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            PlateKey("", deck::next, side.weight(1f), stringResource(R.string.player_next), RessoaIcons.Next)
            SleepKey(state, glow, side.weight(1f), onSleep)
        }
    }
}

@Composable
private fun Disc(deck: Deck, playing: Boolean, wave: WaveKind, glow: State<Color>, modifier: Modifier, size: Dp) = PlayDisc(
    playing, remember(wave) { TimbreShape.of(wave) }, glow,
    stringResource(if (playing) R.string.player_pause else R.string.player_play), deck::toggle,
    modifier, size,
)

@Composable
private fun SleepKey(state: SongsState, glow: State<Color>, modifier: Modifier, onSleep: () -> Unit) {
    val left = sleepMinutes(state)
    PlateKey(
        left?.let { stringResource(R.string.sleep_left, it) } ?: stringResource(R.string.sleep), onSleep, modifier,
        left?.let { pluralStringResource(R.plurals.sleep_left_spoken, it, it) } ?: stringResource(R.string.sleep_title), RessoaIcons.Moon,
        accent = { glow.value }, marked = left != null,
    )
}

/** Uma tecla para as três ordens: na sequência, aleatória e só esta. */
@Composable
private fun OrderKey(deck: Deck, modifier: Modifier) {
    val order by deck.order.collectAsStateWithLifecycle()
    val (label, icon) = when (order) {
        PlayOrder.LIST -> R.string.order_all to RessoaIcons.InOrder
        PlayOrder.SHUFFLE -> R.string.order_shuffle to RessoaIcons.Shuffle
        PlayOrder.SAME -> R.string.order_one to RessoaIcons.RepeatOne
    }
    PlateKey(
        stringResource(label), { deck.setOrder(PlayOrder.entries[(order.ordinal + 1) % PlayOrder.entries.size]) }, modifier, icon = icon,
    )
}

/** A forma do disco é a do timbre: a roupagem escolhe a onda que mais lembra o som dela. */
private val Skin.shape: WaveKind
    get() = when (this) {
        Skin.INSTRUMENTS -> WaveKind.TRIANGLE
        Skin.PURE_WAVES -> WaveKind.SINE
        Skin.CHIPTUNE -> WaveKind.SQUARE
        Skin.MUSIC_BOX -> WaveKind.PULSE
        Skin.ELECTRONIC -> WaveKind.SAW_UP
        Skin.SPEAKER_SHAKER -> WaveKind.HALF_SINE
    }

/** Minutos que faltam para o som sumir, ou nulo sem timer. */
@Composable
private fun sleepMinutes(state: SongsState): Int? {
    val at by state.sleepAt.collectAsStateWithLifecycle()
    val left by produceState<Int?>(null, at) {
        val end = at
        value = null
        while (end != null) {
            value = ceil((end - SystemClock.elapsedRealtime()) / 60_000.0).toInt().coerceAtLeast(1)
            delay(5_000)
        }
    }
    return left
}

@Composable
private fun SleepSheet(state: SongsState, visible: Boolean, onDismiss: () -> Unit) {
    val at by state.sleepAt.collectAsStateWithLifecycle()
    PlateSheet(visible, stringResource(R.string.sleep_title), onDismiss) {
        Column(Modifier.widthIn(max = 640.dp).plateScroll()) {
            if (at != null) PlateRow(stringResource(R.string.sleep_off), onClick = { state.sleepIn(null); onDismiss() }, end = {})
            for (minutes in SLEEP_MINUTES) {
                PlateRow(
                    stringResource(R.string.sleep_minutes, minutes), onClick = { state.sleepIn(minutes); onDismiss() },
                    last = minutes == SLEEP_MINUTES.last(), end = {},
                )
            }
        }
    }
}

private val SLEEP_MINUTES = listOf(10, 20, 30, 45, 60)
