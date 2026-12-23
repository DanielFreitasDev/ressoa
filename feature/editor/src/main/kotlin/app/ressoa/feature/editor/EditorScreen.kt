package app.ressoa.feature.editor

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.ressoa.design.TimbreShape
import app.ressoa.design.isWide
import app.ressoa.design.rememberStripScroll
import app.ressoa.design.stripPlace
import app.ressoa.sound.ui.TimbreGlyph
import app.ressoa.sound.ui.rememberDeckGlow
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.sound.ui.timbreWave
import app.ressoa.theory.Song

/** A gaveta aberta por cima dos controles. */
internal enum class Sheet { TRACKS, TRACK, NEW_TRACK, SONG }

/**
 * Notas em rolo, bateria em passos e faixas da música [songId].
 *
 * [onPickTimbre] abre a escolha de timbre de outra área: recebe o id do atual e quem chamar com o novo. Sem ela, uma lista simples
 * por família serve.
 */
@Composable
fun EditorScreen(
    state: EditorState, songId: String, onBack: () -> Unit, onShare: (Song) -> Unit, modifier: Modifier = Modifier, onPickTimbre: (
        (current: String, picked: (String) -> Unit) -> Unit
    )? = null,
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
        TracksSheet(state, sheet.takeIf { it != Sheet.SONG }, glow, onPickTimbre) { sheet = null }
        SongSheet(state, sheet == Sheet.SONG, glow, onShare) { sheet = null }
    }
}

@Composable
private fun Failed(modifier: Modifier) = Box(modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
    Text(stringResource(R.string.failed), style = RessoaType.readout, color = Ressoa.material.resting, textAlign = TextAlign.Center)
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

@Composable
private fun Workbench(state: EditorState, glow: State<Color>, onBack: () -> Unit, onSheet: (Sheet) -> Unit) {
    val song = state.song ?: return
    val needle = rememberNeedle(state)
    val font = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (isWide(maxWidth, maxHeight)) {
            val short = maxHeight < 560.dp
            val sizes = PlateSizes(if (short) maxHeight * 1.9f else maxHeight, font, short)
            val room = minOf(maxWidth * 0.46f, 460.dp)
            // Com folga dos dois lados, a mesa das faixas fica sempre à vista.
            val desk = !short && maxWidth >= 1_000.dp
            Column(Modifier.fillMaxSize()) {
                PlateHeader(song.title, onBack) {
                    Tools(state, glow, Modifier.width(room).height(48.dp))
                    History(state)
                }
                if (!short) Tape(state, state.sent ?: song, glow, Modifier.padding(bottom = 8.dp))
                Row(Modifier.weight(1f)) {
                    Plate(state, needle, glow, Modifier.weight(1f).fillMaxHeight())
                    val side = if (short) 232.dp else if (desk) 380.dp else 280.dp
                    Column(Modifier.width(side).fillMaxHeight().padding(bottom = 10.dp), Arrangement.SpaceBetween) {
                        if (desk) {
                            Desk(
                                state, song.tracks, glow, { if (it == state.track) onSheet(Sheet.TRACK) else state.show(it) },
                                { onSheet(Sheet.NEW_TRACK) }, Modifier.weight(1f)
                            )
                        } else {
                            TrackStrip(state, song, glow, Modifier.height(sizes.strip), onSheet)
                        }
                        SideKeys(onSheet, state, !desk, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        Disc(state, glow, sizes.pads, Modifier.align(Alignment.CenterHorizontally))
                    }
                }
            }
        } else {
            val sizes = PlateSizes(maxHeight, font)
            Column(Modifier.fillMaxSize()) {
                PlateHeader(song.title, onBack) { History(state) }
                Tape(state, state.sent ?: song, glow)
                TrackStrip(state, song, glow, Modifier.height(sizes.strip), onSheet)
                Plate(state, needle, glow, Modifier.weight(1f).fillMaxWidth())
                Tools(state, glow, Modifier.fillMaxWidth().height(maxOf(48.dp, sizes.tabs)))
                Transport(state, glow, sizes, onSheet)
            }
        }
    }
}

@Composable
private fun Plate(state: EditorState, needle: State<Double>, glow: State<Color>, modifier: Modifier) = Box(modifier) {
    Board(state, needle, glow, Modifier.fillMaxSize())
    NoticeLine(state, Modifier.align(Alignment.BottomCenter))
}

@Composable
private fun History(state: EditorState) {
    HeaderButton(RessoaIcons.Undo, stringResource(R.string.undo), state.editor?.canUndo == true, state::undo)
    HeaderButton(RessoaIcons.Redo, stringResource(R.string.redo), state.editor?.canRedo == true, state::redo)
}

@Composable
private fun HeaderButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) =
    IconButton(onClick, enabled = enabled) {
        Icon(icon, description, Modifier.size(26.dp).graphicsLayer { alpha = if (enabled) 1f else 0.35f }, tint = Ressoa.material.grain)
    }

/** A música inteira em uma fita: um toque leva a agulha e a placa para lá. */
@Composable
private fun Tape(state: EditorState, song: Song, glow: State<Color>, modifier: Modifier = Modifier) {
    val english = Ressoa.english
    val shape = remember(song, english) { SongShape.of(song, english) }
    val progress = rememberDeckProgress(state.deck)
    val place = stringResource(R.string.tape_place, barForReader(state) + 1, state.bars.count)
    Ribbon(
        shape, progress, { at ->
            state.deck.seek(at * song.seconds)
            state.view.following = true
            state.view.reveal(state.cursor())
        }, { glow.value },
        stringResource(R.string.tape), place, modifier.padding(horizontal = 20.dp), height = 24.dp + 16.dp * LocalDensity.current.fontScale,
    )
}

/** As faixas em fila, cada uma com a forma do timbre dela. Tocar na que já está à vista abre os ajustes. */
@Composable
private fun TrackStrip(state: EditorState, song: Song, glow: State<Color>, modifier: Modifier, onSheet: (Sheet) -> Unit) {
    val m = Ressoa.material
    val group = stringResource(R.string.tracks)
    val strip = rememberStripScroll(state.track)
    Row(
        modifier.fillMaxWidth().horizontalScroll(strip.state).selectableGroup().semantics { contentDescription = group }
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
private fun Transport(state: EditorState, glow: State<Color>, sizes: PlateSizes, onSheet: (Sheet) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val key = Modifier.fillMaxWidth()
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            TracksKey(onSheet, key.weight(1f))
            SongKey(onSheet, key.weight(1f))
        }
        Disc(state, glow, sizes.pads, Modifier.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            DuplicateKey(state, key.weight(1f))
            PasteKey(state, key.weight(1f))
        }
    }
}

/** As mesmas quatro teclas do celular em pé, em duas fileiras. */
@Composable
private fun SideKeys(onSheet: (Sheet) -> Unit, state: EditorState, tracks: Boolean, modifier: Modifier) = Column(
    modifier, Arrangement.spacedBy(8.dp),
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        if (tracks) TracksKey(onSheet, Modifier.weight(1f))
        SongKey(onSheet, Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        DuplicateKey(state, Modifier.weight(1f))
        PasteKey(state, Modifier.weight(1f))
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
        stringResource(R.string.duplicate), state::duplicateBar, modifier, stringResource(R.string.duplicate_spoken),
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
        stringResource(if (playing) R.string.pause else R.string.play), state.deck::toggle, modifier, size,
    )
}
