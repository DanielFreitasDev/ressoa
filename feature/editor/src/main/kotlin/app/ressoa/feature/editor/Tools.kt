package app.ressoa.feature.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import app.ressoa.design.Fader
import app.ressoa.design.FitText
import app.ressoa.design.PlateTabs
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.engravedLine
import app.ressoa.design.noteName
import app.ressoa.design.upTo
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Track
import app.ressoa.theory.TrackNames
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private enum class Tool { GRID, CHOSEN, TOUCHED }

/**
 * A linha que muda com o que a pessoa faz: a grade em que as notas se encaixam, o que dá para fazer com as escolhidas ou o nome
 * da nota que o dedo leva.
 */
@Composable
internal fun Tools(state: EditorState, glow: State<Color>, modifier: Modifier = Modifier) {
    val tool = when {
        state.touched != null -> Tool.TOUCHED
        state.chosen.isNotEmpty() -> Tool.CHOSEN
        else -> Tool.GRID
    }
    AnimatedContent(
        tool, modifier, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) }, contentAlignment = Alignment.Center,
        label = "linha"
    ) {
        when (it) {
            Tool.GRID -> GridTools(state, glow)
            Tool.CHOSEN -> ChosenTools(state, glow)
            Tool.TOUCHED -> TouchedLine(state)
        }
    }
}

@Composable
private fun GridTools(state: EditorState, glow: State<Color>) {
    val group = stringResource(R.string.grid)
    PlateTabs(
        Grid.entries.map { gridName(it) }, state.grid.ordinal, { state.grid = Grid.entries[it] }, { glow.value },
        Modifier.fillMaxSize().semantics { contentDescription = group }, margin = 16.dp,
    )
}

@Composable
private fun ChosenTools(state: EditorState, glow: State<Color>) {
    val m = Ressoa.material
    val english = Ressoa.english
    val chosen = state.chosen
    // A linha ainda está saindo quando a última nota some.
    val first = chosen.firstOrNull() ?: return
    val name = when {
        chosen.size > 1 -> pluralStringResource(R.plurals.notes, chosen.size, chosen.size)
        state.isDrums -> drumName(first.pitch, english)
        else -> Pitch.name(first.pitch, english)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Em uma linha estreita, o deslizante de força fica com o lugar do nome: as notas escolhidas já aparecem na placa.
        val named = maxWidth >= 340.dp
        Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (named) {
                FitText(
                    noteName(name), RessoaType.readout.upTo(24.dp), m.grain,
                    Modifier.widthIn(min = 44.dp, max = 92.dp).padding(end = 14.dp),
                )
            }
            val force = chosen.sumOf { it.velocity } / chosen.size
            Fader(
                { force / 127f }, { state.setVelocity((it * 127).roundToInt()) }, stringResource(R.string.force), percent(force),
                { glow.value }, Modifier.weight(1f),
                onDone = {
                    state.endDrag()
                    state.chosen.firstOrNull()?.let { state.preview(it.pitch, it.velocity) }
                },
            )
            LineButton(RessoaIcons.Copy, stringResource(R.string.copy)) {
                state.copy()
                state.clearSelection()
            }
            LineButton(RessoaIcons.Delete, stringResource(R.string.erase), state::eraseSelection)
            LineButton(RessoaIcons.Close, stringResource(R.string.release), state::clearSelection)
        }
    }
}

/** O nome da nota sob o dedo, que o próprio dedo tapa. */
@Composable
private fun TouchedLine(state: EditorState) {
    val m = Ressoa.material
    val touched = state.touched ?: return
    val english = Ressoa.english
    Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        FitText(
            noteName(if (state.isDrums) drumName(touched.pitch, english) else Pitch.name(touched.pitch, english)),
            RessoaType.material.titleLarge.upTo(30.dp),
            if (state.isDrums) m.grain else m.note(touched.pitch), Modifier.weight(1f),
        )
        Text(stringResource(
            R.string.force_value, percent(touched.velocity)
        ), style = RessoaType.readout.upTo(24.dp), color = m.resting, maxLines = 1)
    }
}

/**
 * O que a pessoa precisa saber sobre a música, em uma tira por cima do pé da placa: as ferramentas continuam à mão. Com [snug], ela tem a
 * altura de uma linha de teclas, e o texto se aperta.
 */
@Composable
internal fun NoticeLine(state: EditorState, snug: Boolean, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val notice = state.notice
    // Enquanto a tira sai, ela ainda diz o que dizia.
    var last by remember { mutableStateOf<Notice>(Notice.Copied) }
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        last = notice
        delay(NOTICE_MILLIS)
        state.notice = null
    }
    AnimatedVisibility(
        notice != null, modifier, fadeIn(tween(160)) + slideInVertically { it / 2 }, fadeOut(tween(120)) + slideOutVertically { it / 2 }
    ) {
        Row(
            Modifier.fillMaxWidth().background(m.panel).drawBehind { engravedLine(m, 0f) }.heightIn(min = 48.dp)
                .padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val style = RessoaType.material.bodyMedium
            Text(
                when (val said = notice ?: last) {
                    Notice.Copied -> stringResource(R.string.notice_copied)
                    is Notice.Joined -> pluralStringResource(R.plurals.notice_joined, said.tracks, said.tracks)
                },
                Modifier.weight(1f).padding(vertical = if (snug) 2.dp else 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = m.grain, style = if (snug) RessoaType.detailCuts.last().upTo(17.dp).copy(lineBreak = LineBreak.Heading) else style,
                maxLines = if (snug) 2 else Int.MAX_VALUE,
            )
            LineButton(RessoaIcons.Check, stringResource(R.string.notice_ok)) { state.notice = null }
        }
    }
}

private const val NOTICE_MILLIS = 9_000L

@Composable
private fun LineButton(icon: ImageVector, description: String, onClick: () -> Unit) =
    IconButton(onClick) { Icon(icon, description, Modifier.size(24.dp), tint = Ressoa.material.grain) }

internal fun percent(velocity: Int) = "${(velocity / 1.27f).roundToInt()}%"

@Composable
internal fun gridName(grid: Grid): String = when (grid) {
    Grid.QUARTER -> "1/4"
    Grid.EIGHTH -> "1/8"
    Grid.SIXTEENTH -> "1/16"
    Grid.THIRTY_SECOND -> "1/32"
    Grid.TRIPLET -> stringResource(R.string.grid_triplet)
}

/** O nome da faixa, na língua da tela se foi o app que o escreveu, ou, sem nome, o papel dela. */
@Composable
internal fun trackName(track: Track): String = TrackNames.shown(track.name, Ressoa.english).ifEmpty { roleName(track.role) }

@Composable
internal fun roleName(role: Role): String = stringResource(
    when (role) {
        Role.MELODY -> R.string.role_melody
        Role.COUNTER -> R.string.role_counter
        Role.HARMONY -> R.string.role_harmony
        Role.PAD -> R.string.role_pad
        Role.ARPEGGIO -> R.string.role_arpeggio
        Role.BASS -> R.string.role_bass
        Role.SUB -> R.string.role_sub
        Role.DRUMS -> R.string.role_drums
        Role.EFFECTS -> R.string.role_effects
    },
)
