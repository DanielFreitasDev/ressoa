package app.ressoa.feature.editor

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.KeyGroup
import app.ressoa.design.PlateHeader
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSizes
import app.ressoa.design.PlayDisc
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.Ribbon
import app.ressoa.design.SongShape
import app.ressoa.design.StripCell
import app.ressoa.design.StripScroll
import app.ressoa.design.TimbreShape
import app.ressoa.design.isLow
import app.ressoa.design.isWide
import app.ressoa.design.rememberStripScroll
import app.ressoa.design.stripPlace
import app.ressoa.design.stripScroll
import app.ressoa.sound.ui.TimbreGlyph
import app.ressoa.sound.ui.rememberDeckGlow
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.sound.ui.timbreWave
import app.ressoa.theory.Song
import app.ressoa.design.R as DesignR

/** A gaveta aberta por cima dos controles. */
internal enum class Sheet { TRACKS, TRACK, NEW_TRACK, SONG }

/** Notas em rolo, bateria em passos e faixas da música [songId]. */
@Composable
fun EditorScreen(
    state: EditorState, songId: String, onBack: () -> Unit, onShare: (Song) -> Unit, modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val activity = LocalActivity.current
    var shown by rememberSaveable(songId) { mutableStateOf(songId) }
    LaunchedEffect(shown) { state.open(shown) { resources.getString(R.string.copy_title, it) } }
    LaunchedEffect(state.copyId) { state.copyId?.let { shown = it } }
    DisposableEffect(state) {
        // Com a saída já aberta, a nota soa junto com o toque.
        state.warmUp()
        onDispose {
            state.coolDown()
            // Girar o celular refaz a tela, mas a pessoa continua no editor.
            if (activity?.isChangingConfigurations != true) state.close()
        }
    }
    val focus = remember { FocusRequester() }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    val glow = rememberDeckGlow(state.deck)
    // O campo do nome, em uma gaveta, fica com o teclado; fechada ela, os atalhos voltam.
    LaunchedEffect(state.editor == null, sheet == null) { focus.requestFocus() }
    Box(modifier.fillMaxSize().onKeyEvent(state::onKey).focusRequester(focus).focusable()) {
        if (state.song == null) {
            Column(Modifier.fillMaxSize()) {
                PlateHeader(stringResource(R.string.editor_title), onBack)
                if (state.failed) Failed(Modifier.weight(1f))
            }
        } else {
            Workbench(state, glow, onBack) { sheet = it }
        }
        TracksSheet(state, sheet.takeIf { it != Sheet.SONG }, glow) { sheet = null }
        SongSheet(state, sheet == Sheet.SONG, glow, onShare) { sheet = null }
    }
}

@Composable
private fun Failed(modifier: Modifier) = Box(modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
    Text(stringResource(R.string.edit_failed), style = RessoaType.readout, color = Ressoa.material.resting, textAlign = TextAlign.Center)
}

/** Teclado físico. As teclas que um campo de texto ou um controle usa não chegam aqui. */
private fun EditorState.onKey(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown || editor == null) return false
    val shift = event.isShiftPressed
    if (event.isCtrlPressed || event.isMetaPressed) {
        when (event.key) {
            Key.Z -> if (shift) redo() else undo()
            Key.Y -> redo()
            Key.C -> copy()
            Key.X -> cut()
            Key.V -> paste()
            Key.A -> selectAll()
            Key.D -> duplicateBar()
            else -> return false
        }
        return true
    }
    val picked = chosen.isNotEmpty()
    when (event.key) {
        Key.Spacebar -> deck.toggle()
        Key.Delete, Key.Backspace -> if (picked) eraseSelection() else return false
        Key.Escape -> if (picked) clearSelection() else return false
        Key.DirectionLeft -> if (picked) move(-grid.ticks, 0) else seekBar(-1)
        Key.DirectionRight -> if (picked) move(grid.ticks, 0) else seekBar(1)
        Key.DirectionUp -> if (picked) shiftPitch(if (shift) 12 else 1) else view.pan(0f, view.row * 2)
        Key.DirectionDown -> if (picked) shiftPitch(if (shift) -12 else -1) else view.pan(0f, -view.row * 2)
        else -> return false
    }
    return true
}

private fun EditorState.shiftPitch(semitones: Int) {
    if (isDrums) return
    move(0, semitones)
    chosen.singleOrNull()?.let { preview(it.pitch, it.velocity) }
}

/** Menos que isso, e a placa não mostra a régua e seis linhas de nota em que o dedo acerta. */
private val LEAST_PLATE = 150.dp

/** Girar ou dividir a tela muda as peças de lugar sem recriar nenhuma: a rolagem, o aviso e o gesto em curso continuam. */
@Composable
private fun Workbench(state: EditorState, glow: State<Color>, onBack: () -> Unit, onSheet: (Sheet) -> Unit) {
    val needle = rememberNeedle(state)
    val font = LocalDensity.current.fontScale
    // Fica aqui fora porque a fila de faixas sai de uma tela baixa e volta.
    val strip = rememberStripScroll(state.track)
    val sheetNow by rememberUpdatedState(onSheet)
    val board = remember(state, needle, glow) { movableContentOf { place: Modifier -> Board(state, needle, glow, place) } }
    val notice = remember(state) { movableContentOf { snug: Boolean, place: Modifier -> NoticeLine(state, snug, place) } }
    val tools = remember(state, glow) { movableContentOf { place: Modifier -> Tools(state, glow, place) } }
    val tape = remember(state, glow) { movableContentOf { place: Modifier -> Tape(state, glow, place) } }
    val tracks = remember(state, glow, strip) {
        movableContentOf { place: Modifier -> TrackStrip(state, strip, glow, place) { sheetNow(it) } }
    }
    val disc = remember(state, glow) { movableContentOf { size: Dp, place: Modifier -> Disc(state, glow, size, place) } }
    val title = state.song?.title ?: return

    @Composable
    fun Plate(modifier: Modifier) = Box(modifier) {
        board(Modifier.fillMaxSize())
        notice(false, Modifier.align(Alignment.BottomCenter))
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (isWide(maxWidth, maxHeight)) {
            val short = maxHeight < 560.dp
            val sizes = PlateSizes(if (short) maxHeight * 1.9f else maxHeight, font, short)
            val room = minOf(maxWidth * 0.46f, 460.dp)
            // Com folga dos dois lados, a mesa das faixas fica sempre à vista.
            val desk = !short && maxWidth >= 1_000.dp
            Column(Modifier.fillMaxSize()) {
                PlateHeader(title, onBack) {
                    tools(Modifier.width(room).height(48.dp))
                    History(state)
                }
                if (!short) tape(Modifier.padding(bottom = 8.dp))
                Row(Modifier.weight(1f)) {
                    Plate(Modifier.weight(1f).fillMaxHeight())
                    val side = if (short) 232.dp else if (desk) 380.dp else 280.dp
                    Column(Modifier.width(side).fillMaxHeight().padding(bottom = 10.dp), Arrangement.SpaceBetween) {
                        if (desk) {
                            Desk(
                                state, state.song?.tracks.orEmpty(), glow,
                                { if (it == state.track) onSheet(Sheet.TRACK) else state.show(it) },
                                { onSheet(Sheet.NEW_TRACK) }, Modifier.weight(1f)
                            )
                        } else {
                            tracks(Modifier.height(sizes.strip))
                        }
                        SideKeys(onSheet, state, !desk, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        disc(sizes.pads, Modifier.align(Alignment.CenterHorizontally))
                    }
                }
            }
        } else {
            val sizes = PlateSizes(maxHeight, font)
            val line = maxOf(48.dp, sizes.tabs)
            val rest = maxHeight - 52.dp - sizes.strip - line - sizes.pads - sizes.gap * 2
            val strips = maxHeight - 48.dp - LOW_FOOT - sizes.strip >= LEAST_PLATE
            if (isLow(maxHeight, font) || rest < LEAST_PLATE) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().height(48.dp)) {
                        LowLine(state, onBack, tools)
                        notice(true, Modifier.matchParentSize())
                    }
                    if (strips) tracks(Modifier.height(sizes.strip))
                    board(Modifier.weight(1f).fillMaxWidth())
                    LowTransport(state, onSheet, disc)
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    PlateHeader(title, onBack) { History(state) }
                    if (rest - tapeHeight() >= LEAST_PLATE) tape(Modifier)
                    tracks(Modifier.height(sizes.strip))
                    Plate(Modifier.weight(1f).fillMaxWidth())
                    tools(Modifier.fillMaxWidth().height(line))
                    Transport(state, sizes, onSheet, disc)
                }
            }
        }
    }
}

/** Em uma tira de tela dividida: voltar, a linha de ferramentas e as teclas do compasso. Com notas escolhidas, a linha é toda delas. */
@Composable
private fun LowLine(state: EditorState, onBack: () -> Unit, tools: @Composable (Modifier) -> Unit) =
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        val free = state.chosen.isEmpty()
        if (free) HeaderButton(RessoaIcons.Back, stringResource(DesignR.string.go_back), true, onBack)
        tools(Modifier.weight(1f).fillMaxHeight())
        if (free) {
            HeaderButton(RessoaIcons.Duplicate, stringResource(R.string.duplicate_spoken), true, state::duplicateBar)
            HeaderButton(RessoaIcons.Paste, stringResource(R.string.paste_spoken), state.canPaste, state::paste)
        }
    }

private val LOW_FOOT = 60.dp

@Composable
private fun LowTransport(state: EditorState, onSheet: (Sheet) -> Unit, disc: @Composable (Dp, Modifier) -> Unit) =
    Row(
        Modifier.fillMaxWidth().height(LOW_FOOT).padding(horizontal = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        HeaderButton(RessoaIcons.Mixer, stringResource(R.string.tracks), true) { onSheet(Sheet.TRACKS) }
        HeaderButton(RessoaIcons.Metronome, stringResource(R.string.song_spoken), true) { onSheet(Sheet.SONG) }
        disc(56.dp, Modifier)
        History(state)
    }

@Composable
private fun History(state: EditorState) {
    HeaderButton(RessoaIcons.Undo, stringResource(R.string.edit_undo), state.editor?.canUndo == true, state::undo)
    HeaderButton(RessoaIcons.Redo, stringResource(R.string.edit_redo), state.editor?.canRedo == true, state::redo)
}

@Composable
private fun HeaderButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) =
    IconButton(onClick, enabled = enabled) {
        Icon(icon, description, Modifier.size(26.dp).graphicsLayer { alpha = if (enabled) 1f else 0.35f }, tint = Ressoa.material.grain)
    }

@Composable
private fun tapeHeight(): Dp = 24.dp + 16.dp * LocalDensity.current.fontScale

/** A música inteira em uma fita: um toque leva a agulha e a placa para lá. */
@Composable
private fun Tape(state: EditorState, glow: State<Color>, modifier: Modifier) {
    val song = state.sent ?: state.song ?: return
    val english = Ressoa.english
    val shape = remember(song, english) { SongShape.of(song, english) }
    val progress = rememberDeckProgress(state.deck)
    val resources = LocalResources.current
    Ribbon(
        shape, progress, { at ->
            state.deck.seek(at * song.seconds)
            state.view.following = true
            state.view.reveal(state.cursor())
        }, { glow.value },
        stringResource(R.string.tape), { at -> resources.getString(R.string.tape_place, shape.barAt(at) + 1, shape.bars.size) },
        modifier.padding(horizontal = 20.dp), height = tapeHeight(),
    )
}

/** As faixas em fila, cada uma com a forma do timbre dela. Tocar na que já está à vista abre os ajustes. */
@Composable
private fun TrackStrip(state: EditorState, strip: StripScroll, glow: State<Color>, modifier: Modifier, onSheet: (Sheet) -> Unit) {
    val m = Ressoa.material
    val song = state.song ?: return
    val group = stringResource(R.string.tracks)
    Row(
        modifier.fillMaxWidth().stripScroll(strip).selectableGroup().semantics { contentDescription = group }
            .padding(horizontal = 12.dp),
    ) {
        song.tracks.forEachIndexed { i, track ->
            val on = i == state.track
            val silent = i in state.silent
            StripCell(trackName(track), on, { if (on) onSheet(Sheet.TRACK) else state.show(i) }, Modifier.stripPlace(strip, i), 66.dp) {
                TimbreGlyph(
                    track.timbre, { if (on) glow.value else m.resting }, Modifier.size(24.dp).struckOut(silent, m.grain), filled = on
                )
            }
        }
        if (state.editor?.canAddTrack == true) {
            StripCell(stringResource(R.string.track_new), false, { onSheet(Sheet.NEW_TRACK) }, width = 60.dp, role = Role.Button) {
                Icon(RessoaIcons.Add, null, Modifier.size(24.dp), tint = m.resting)
            }
        }
    }
}

/** Risco de "calada" por cima de um desenho. */
internal fun Modifier.struckOut(on: Boolean, color: Color): Modifier = drawWithContent {
    drawContent()
    if (on) drawLine(color, Offset(0f, size.height), Offset(size.width, 0f), 2.dp.toPx(), StrokeCap.Round)
}

@Composable
private fun Transport(
    state: EditorState, sizes: PlateSizes, onSheet: (Sheet) -> Unit, disc: @Composable (Dp, Modifier) -> Unit,
) = FourKeys {
    Row(
        Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val key = Modifier.fillMaxWidth()
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            TracksKey(onSheet, key.weight(1f))
            SongKey(onSheet, key.weight(1f))
        }
        disc(sizes.pads, Modifier.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            DuplicateKey(state, key.weight(1f))
            PasteKey(state, key.weight(1f))
        }
    }
}

@Composable
private fun FourKeys(content: @Composable () -> Unit) =
    KeyGroup(R.string.tracks, R.string.song, R.string.edit_duplicate, R.string.paste, content = content)

/** As mesmas quatro teclas do celular em pé, em duas fileiras. */
@Composable
private fun SideKeys(onSheet: (Sheet) -> Unit, state: EditorState, tracks: Boolean, modifier: Modifier) = FourKeys {
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            if (tracks) TracksKey(onSheet, Modifier.weight(1f))
            SongKey(onSheet, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            DuplicateKey(state, Modifier.weight(1f))
            PasteKey(state, Modifier.weight(1f))
        }
    }
}

/** Com letra muito grande, a palavra fica com o lugar do desenho. */
@Composable
private fun ImageVector.ifRoom(): ImageVector? = takeIf { LocalDensity.current.fontScale < BIG_TEXT }

internal const val BIG_TEXT = 1.5f

@Composable
private fun TracksKey(onSheet: (Sheet) -> Unit, modifier: Modifier) =
    PlateKey(stringResource(R.string.tracks), { onSheet(Sheet.TRACKS) }, modifier, icon = RessoaIcons.Mixer.ifRoom())

@Composable
private fun SongKey(onSheet: (Sheet) -> Unit, modifier: Modifier) =
    PlateKey(
        stringResource(R.string.song), { onSheet(Sheet.SONG) }, modifier, stringResource(R.string.song_spoken),
        RessoaIcons.Metronome.ifRoom()
    )

@Composable
private fun DuplicateKey(state: EditorState, modifier: Modifier) =
    PlateKey(
        stringResource(R.string.edit_duplicate), state::duplicateBar, modifier, stringResource(R.string.duplicate_spoken),
        RessoaIcons.Duplicate.ifRoom()
    )

@Composable
private fun PasteKey(state: EditorState, modifier: Modifier) =
    PlateKey(
        stringResource(R.string.paste), state::paste, modifier, stringResource(R.string.paste_spoken), RessoaIcons.Paste.ifRoom(),
        enabled = state.canPaste
    )

@Composable
private fun Disc(state: EditorState, glow: State<Color>, size: Dp, modifier: Modifier) {
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val timbre = state.current?.timbre.orEmpty()
    PlayDisc(
        playing, remember(timbre) { TimbreShape.of(timbreWave(timbre)) }, glow,
        stringResource(if (playing) R.string.edit_pause else R.string.edit_play), state.deck::toggle, modifier, size,
    )
}
