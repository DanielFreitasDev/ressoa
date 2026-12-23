package app.ressoa.feature.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.ressoa.design.Fader
import app.ressoa.design.PlateField
import app.ressoa.design.PlateRow
import app.ressoa.design.PlateSheet
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.engravedLine
import app.ressoa.sound.ui.TimbreGlyph
import app.ressoa.theory.Kit
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import kotlin.math.roundToInt
import app.ressoa.theory.Role as TrackRole

/** O que a gaveta das faixas mostra: a mesa com todas, os ajustes de uma, a lista de timbres ou o papel da faixa nova. */
private sealed interface Page {
    val track: Int? get() = null

    data object Desk : Page
    data class One(override val track: Int) : Page
    data class Timbre(override val track: Int) : Page
    data object New : Page
}

@Composable
internal fun TracksSheet(
    state: EditorState, sheet: Sheet?, glow: State<Color>, onPickTimbre: ((current: String, picked: (String) -> Unit) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val m = Ressoa.material
    var page by remember { mutableStateOf<Page>(Page.Desk) }
    var naming by remember(page) { mutableStateOf(false) }
    LaunchedEffect(sheet) {
        when (sheet) {
            Sheet.TRACKS -> page = Page.Desk
            Sheet.TRACK -> page = Page.One(state.track)
            Sheet.NEW_TRACK -> page = Page.New
            else -> Unit
        }
    }
    val song = state.song ?: return
    // Desfazer pode levar embora a faixa que a gaveta mostrava.
    val shown = page.takeIf { it.track == null || it.track in song.tracks.indices } ?: Page.Desk
    val title = when (shown) {
        Page.Desk -> stringResource(R.string.tracks)
        Page.New -> stringResource(R.string.track_new_title)
        is Page.One -> trackName(song.tracks[shown.track])
        is Page.Timbre -> stringResource(R.string.timbre)
    }
    PlateSheet(sheet != null, title, onDismiss, share = 0.66f, actions = {
        if (shown is Page.One && !naming) {
            IconButton({ naming = true }) {
                Icon(RessoaIcons.Rename, stringResource(R.string.track_rename), Modifier.size(24.dp), tint = m.grain)
            }
        }
        if (shown != Page.Desk) {
            IconButton({ page = if (shown is Page.Timbre) Page.One(shown.track) else Page.Desk }) {
                Icon(RessoaIcons.Back, stringResource(R.string.sheet_up), Modifier.size(24.dp), tint = m.grain)
            }
        }
    }) {
        AnimatedContent(
            shown,
            transitionSpec = {
                val side = if (targetState != Page.Desk && initialState !is Page.Timbre) 1 else -1
                (slideInHorizontally(tween(200)) { side * it / 6 } + fadeIn(tween(180))) togetherWith (
                    slideOutHorizontally(tween(160)) { -side * it / 6 } + fadeOut(tween(90))
                )
            },
            label = "página",
        ) { at ->
            when (at) {
                Page.Desk -> Desk(state, song.tracks, glow, onOpen = {
                    state.show(it)
                    page = Page.One(it)
                }, onNew = { page = Page.New })
                Page.New -> NewTrack(onRole = { role ->
                    state.addTrack(role)
                    page = Page.One(state.track)
                })
                is Page.One -> song.tracks.getOrNull(at.track)?.let { track ->
                    TrackPage(state, at.track, track, glow, naming, onNamed = { naming = false }, onTimbre = {
                        // As baterias só existem aqui: a outra área escolhe timbres de notas.
                        if (onPickTimbre == null || track.role == TrackRole.DRUMS) page = Page.Timbre(at.track)
                        else onPickTimbre(track.timbre) { state.setTimbre(at.track, it) }
                    }, onRemove = {
                        state.removeTrack(at.track)
                        page = Page.Desk
                    })
                }
                is Page.Timbre -> song.tracks.getOrNull(at.track)?.let { track ->
                    TimbreList(track, glow) { state.setTimbre(at.track, it) }
                }
            }
        }
    }
}

/** A mesa de som: uma linha por faixa, com volume, "só esta" e "calar". */
@Composable
internal fun Desk(
    state: EditorState, tracks: List<Track>, glow: State<Color>, onOpen: (Int) -> Unit, onNew: () -> Unit, modifier: Modifier = Modifier,
) {
    val m = Ressoa.material
    // Com letra muito grande não cabe tudo na linha: o volume fica só na página da faixa.
    val roomy = LocalDensity.current.fontScale < BIG_TEXT
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        tracks.forEachIndexed { i, track ->
            val name = trackName(track)
            val silent = i in state.silent
            Row(
                Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.heightIn(min = 60.dp)
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val open = stringResource(R.string.track_open, name)
                Row(
                    Modifier.weight(1f).heightIn(min = 56.dp).clickable(
                        remember { MutableInteractionSource() }, null, onClickLabel = open, role = Role.Button
                    ) { onOpen(i) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimbreGlyph(
                        track.timbre, { if (i == state.track) glow.value else m.resting }, Modifier.size(26.dp).struckOut(silent, m.grain),
                        filled = i == state.track
                    )
                    Column(Modifier.padding(start = 12.dp, end = 10.dp)) {
                        Text(
                            name, style = RessoaType.material.titleSmall, color = if (silent) m.resting else m.grain, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            trackDetail(track, name), style = RessoaType.material.bodySmall, color = m.resting, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (roomy) Gain(state, i, track, glow, Modifier.width(116.dp))
                Switch(
                    RessoaIcons.Star, RessoaIcons.StarFilled, stringResource(R.string.track_alone, name), state.isAlone(i)
                ) { state.toggleAlone(i) }
                Switch(RessoaIcons.Volume, RessoaIcons.Mute, stringResource(R.string.track_silent, name), silent) { state.toggleSilent(i) }
            }
        }
        if (state.editor?.canAddTrack == true) PlateRow(
            stringResource(R.string.track_new_title), icon = RessoaIcons.Add, onClick = onNew, last = true, end = {}
        )
    }
}

@Composable
private fun Switch(off: ImageVector, on: ImageVector, description: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val m = Ressoa.material
    Row(
        Modifier.size(48.dp).toggleable(value, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = description }
            .drawBehind {
                val y = size.height - 5.dp.toPx()
                if (value) drawLine(m.grain, Offset(size.width * 0.3f, y), Offset(size.width * 0.7f, y), 3.dp.toPx(), StrokeCap.Round)
            },
        Arrangement.Center, Alignment.CenterVertically,
    ) { Icon(if (value) on else off, null, Modifier.size(22.dp), tint = if (value) m.grain else m.resting) }
}

/** De -36 a +6 dB: abaixo disso já não se ouve ao lado das outras. */
@Composable
private fun Gain(state: EditorState, index: Int, track: Track, glow: State<Color>, modifier: Modifier) {
    val value = ((track.sound.gainDb - LOW_DB) / (HIGH_DB - LOW_DB)).coerceIn(0f, 1f)
    Fader(
        { value }, { state.setGain(index, LOW_DB + it * (HIGH_DB - LOW_DB)) }, stringResource(R.string.volume),
        "${(value * 100).roundToInt()}%", { glow.value }, modifier, onDone = state::endDrag,
    )
}

private const val LOW_DB = -36f
private const val HIGH_DB = 6f

@Composable
private fun TrackPage(
    state: EditorState, index: Int, track: Track, glow: State<Color>, naming: Boolean, onNamed: () -> Unit, onTimbre: () -> Unit,
    onRemove: () -> Unit,
) {
    val m = Ressoa.material
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        if (naming) TrackName(trackName(track)) { name ->
            state.renameTrack(index, name)
            onNamed()
        }
        Row(
            Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onTimbre)
                .heightIn(min = 60.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimbreGlyph(track.timbre, { glow.value }, Modifier.size(28.dp), filled = true)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(soundName(track), style = RessoaType.material.titleMedium, color = m.grain)
                Text(stringResource(R.string.timbre), style = RessoaType.material.bodyMedium, color = m.resting)
            }
            Icon(RessoaIcons.Forward, null, Modifier.size(20.dp), tint = m.resting)
        }
        Row(
            Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.padding(horizontal = 20.dp, vertical = 10.dp),
            Arrangement.spacedBy(18.dp),
        ) {
            Gain(state, index, track, glow, Modifier.weight(1f))
            val pan = track.sound.pan
            Fader(
                { (pan + 1) / 2 }, { state.setPan(index, it * 2 - 1) }, stringResource(R.string.side), sideName(pan), { glow.value },
                Modifier.weight(1f), center = true, onDone = state::endDrag,
            )
        }
        if (state.canRemoveTrack) PlateRow(
            stringResource(R.string.track_remove), icon = RessoaIcons.Delete, onClick = onRemove, last = true, end = {}
        )
    }
}

/** O campo do nome. Vazio, a faixa volta a se chamar pelo papel dela. */
@Composable
private fun TrackName(now: String, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(now) }
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PlateField(name, stringResource(R.string.track_name), { name = it }, { onDone(name) }, Modifier.weight(1f), limit = 24)
        IconButton({ onDone(name) }) {
            Icon(RessoaIcons.Check, stringResource(R.string.track_name_ok), Modifier.size(24.dp), tint = Ressoa.material.grain)
        }
    }
}

@Composable
private fun sideName(pan: Float): String {
    val much = (pan * 100).roundToInt()
    return when {
        much == 0 -> stringResource(R.string.side_middle)
        much < 0 -> stringResource(R.string.side_left, -much)
        else -> stringResource(R.string.side_right, much)
    }
}

/** Uma faixa nova começa pelo que ela vai fazer; o timbre já vem escolhido e se troca depois. */
@Composable
private fun NewTrack(onRole: (TrackRole) -> Unit) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
    val m = Ressoa.material
    for (role in TrackRole.entries) {
        Row(
            Modifier.fillMaxWidth().drawBehind { if (role != TrackRole.entries.last()) engravedLine(m, size.height - 1.dp.toPx()) }
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onRole(role) }
                .heightIn(min = 56.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimbreGlyph(role.firstTimbre, { m.resting }, Modifier.size(26.dp))
            Text(roleName(role), Modifier.weight(1f).padding(horizontal = 14.dp), style = RessoaType.material.titleMedium, color = m.grain)
            Text(soundName(role.firstTimbre), style = RessoaType.material.bodyMedium, color = m.resting)
        }
    }
}

/** Todos os sons por família, ou as baterias. Cada toque já se ouve, e a gaveta continua aberta para comparar. */
@Composable
private fun TimbreList(track: Track, glow: State<Color>, onPick: (String) -> Unit) {
    val m = Ressoa.material
    val english = Ressoa.english
    val drums = track.role == TrackRole.DRUMS
    val rows = remember(drums, english) {
        if (drums) Kit.entries.map { it.id to (if (english) it.en else it.pt) } else TimbreFamily.entries.flatMap { family ->
            val sounds = Timbres.all.filter { it.family == family }.map { it.id to (if (english) it.en else it.pt) }
            listOf(null to (if (english) family.en else family.pt)) + sounds
        }
    }
    val list = rememberLazyListState((rows.indexOfFirst { it.first == track.timbre } - 2).coerceAtLeast(0))
    LazyColumn(Modifier.fillMaxWidth(), list) {
        items(rows, contentType = { it.first == null }) { (id, name) ->
            if (id == null) {
                Text(
                    name, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                    style = RessoaType.material.labelLarge, color = m.resting,
                )
            } else {
                val on = id == track.timbre
                Row(
                    Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }
                        .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { onPick(id) }
                        .heightIn(min = 52.dp).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimbreGlyph(id, { if (on) glow.value else m.resting }, Modifier.size(26.dp), filled = on)
                    Text(name, Modifier.weight(1f).padding(horizontal = 14.dp), style = RessoaType.material.titleMedium, color = m.grain)
                    Icon(RessoaIcons.Check, null, Modifier.size(22.dp).graphicsLayer { alpha = if (on) 1f else 0f }, tint = m.grain)
                }
            }
        }
    }
}

/** Papel e timbre, sem repetir o que o nome já diz. */
@Composable
private fun trackDetail(track: Track, name: String): String =
    listOf(roleName(track.role), soundName(track)).filter { it != name }.joinToString(" · ")

@Composable
internal fun soundName(track: Track): String = soundName(track.timbre)

@Composable
internal fun soundName(timbre: String): String {
    val english = Ressoa.english
    return Timbres[timbre]?.let { if (english) it.en else it.pt }
        ?: Kit.byId(timbre)?.let { if (english) it.en else it.pt }
        ?: stringResource(R.string.timbre_mine)
}
