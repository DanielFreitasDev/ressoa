package app.ressoa.feature.create

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Fader
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSheet
import app.ressoa.design.PlateSizes
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.SnugText
import app.ressoa.design.StripCell
import app.ressoa.design.plateScroll
import app.ressoa.design.rememberStripScroll
import app.ressoa.design.softEdges
import app.ressoa.design.stripPlace
import app.ressoa.design.upTo
import app.ressoa.sound.ui.clock
import app.ressoa.theory.Pitch
import app.ressoa.theory.Song
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Style
import app.ressoa.theory.compose.Styles
import kotlin.math.roundToInt

/** A altura do que a aba mostra; com as quatro notas marcadas, mais uma faixa. */
internal fun composeHeight(sizes: PlateSizes, marked: Boolean): Dp = sizes.strip * 2 + 60.dp + if (marked) MARKS_HEIGHT else 0.dp

private val MARKS_HEIGHT = 56.dp

@Composable
internal fun ComposePanel(state: CreateState, accent: State<Color>, sizes: PlateSizes, onAllStyles: () -> Unit) {
    val color = { accent.value }
    Column(Modifier.plateScroll()) {
        val song = state.song
        val notes = state.recipe?.notes.orEmpty()
        if (song != null && notes.isNotEmpty()) {
            MarkedMelody(song, notes, Modifier.fillMaxWidth().height(MARKS_HEIGHT).padding(horizontal = 20.dp, vertical = 4.dp))
        }
        StyleStrip(state, color, Modifier.height(sizes.strip), onAllStyles)
        MoodStrip(state, color, Modifier.height(sizes.strip))
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 16.dp), Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            val range = CreateState.SECONDS
            val span = (range.last - range.first).toFloat()
            Fader(
                { (state.seconds - range.first) / span },
                { at ->
                    val step = CreateState.SECONDS_STEP
                    state.choose(seconds = range.first + (at * span / step).roundToInt() * step)
                },
                stringResource(R.string.duration), clock(state.seconds), color, Modifier.weight(1f),
            )
            PlateKey(
                stringResource(R.string.four_notes), state::openPicker, Modifier.height(48.dp), stringResource(R.string.four_notes_spoken),
                RessoaIcons.Notes,
            )
        }
    }
}

@Composable
private fun StyleStrip(state: CreateState, accent: () -> Color, modifier: Modifier, onAll: () -> Unit) {
    val m = Ressoa.material
    val group = stringResource(R.string.styles)
    val spoken = stringResource(R.string.styles_all_spoken)
    val strip = rememberStripScroll(state.style.id)
    Row(modifier.fillMaxWidth().padding(start = 8.dp)) {
        // Fora da rolagem: a faixa anda sozinha até o estilo escolhido, e o caminho para os outros 47 sumiria com ela.
        StripCell(
            stringResource(R.string.styles_all), false, onAll, Modifier.semantics { contentDescription = spoken }, 64.dp, Role.Button,
        ) {
            Icon(RessoaIcons.List, null, Modifier.size(26.dp), tint = m.resting)
        }
        Divider()
        Row(
            Modifier.weight(1f).drawWithContent {
                drawContent()
                // Junto do risco, um nome cortado ao meio parece defeito: ele some aos poucos.
                val fade = minOf(32.dp.toPx(), strip.state.value.toFloat())
                val veil = listOf(m.plate, m.plate.copy(alpha = 0f))
                if (fade > 0) drawRect(Brush.horizontalGradient(veil, endX = fade), size = Size(fade, size.height))
            }.horizontalScroll(strip.state).selectableGroup().semantics { contentDescription = group }.padding(end = 8.dp),
        ) {
            for (style in Styles.songs) StyleCell(state, style, accent, Modifier.stripPlace(strip, style.id))
            Divider()
            for (style in ClubStyles.all) StyleCell(state, style, accent, Modifier.stripPlace(strip, style.id))
        }
    }
}

@Composable
private fun StyleCell(state: CreateState, style: Style, accent: () -> Color, modifier: Modifier) {
    val on = style.id == state.style.id
    StripCell(style.label(Ressoa.english), on, { state.choose(style = style) }, modifier, 80.dp) { StyleBeat(state, style, on, accent) }
}

/** A batida do estilo, que anda com a música quando ela é desse estilo. */
@Composable
private fun StyleBeat(state: CreateState, style: Style, on: Boolean, accent: () -> Color) {
    val m = Ressoa.material
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val place = state.deck.place.collectAsStateWithLifecycle()
    val alive = playing && state.song?.style == style.id
    BeatGlyph(
        remember(style) { Beat.of(style) }, { if (on) accent() else m.resting }, Modifier.size(60.dp, 26.dp),
        if (alive) ({ place.value.tick }) else null,
    )
}

/** A casa da gaveta. Na faixa ela se alarga; aqui a largura é a da coluna, e é o nome que se estreita ou quebra. */
@Composable
private fun StyleTile(
    state: CreateState, style: Style, accent: () -> Color, names: List<TextStyle>, modifier: Modifier, onChosen: () -> Unit,
) {
    val m = Ressoa.material
    val on = style.id == state.style.id
    Column(
        modifier.selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
            state.choose(style = style)
            onChosen()
        }.padding(horizontal = 4.dp),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        StyleBeat(state, style, on, accent)
        SnugText(style.label(Ressoa.english), names, if (on) m.grain else m.resting)
    }
}

@Composable
private fun MoodStrip(state: CreateState, accent: () -> Color, modifier: Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val group = stringResource(R.string.moods)
    val strip = rememberStripScroll(state.mood)
    Row(
        modifier.fillMaxWidth().horizontalScroll(strip.state).selectableGroup().semantics { contentDescription = group }
            .padding(horizontal = 8.dp),
    ) {
        for (mood in Mood.entries) {
            val on = mood == state.mood
            StripCell(if (english) mood.en else mood.pt, on, { state.choose(mood = mood) }, Modifier.stripPlace(strip, mood), 76.dp) {
                MoodGlyph(mood, { if (on) accent() else m.resting }, Modifier.size(48.dp, 24.dp))
            }
        }
    }
}

@Composable
private fun Divider() {
    val m = Ressoa.material
    Spacer(
        Modifier.width(13.dp).fillMaxHeight().padding(vertical = 10.dp)
            .drawBehind { drawLine(m.outline, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx()) },
    )
}

/** Os 48 estilos de uma vez, nos dois grupos. */
@Composable
internal fun StylesSheet(state: CreateState, accent: State<Color>, visible: Boolean, onDismiss: () -> Unit) {
    val names = RessoaType.detailCuts.map { it.copy(textAlign = TextAlign.Center).upTo(19.dp) }
    val big = LocalDensity.current.fontScale > 1.4f
    PlateSheet(visible, stringResource(R.string.styles), onDismiss, share = 0.66f) {
        val grid = rememberLazyGridState()
        LazyVerticalGrid(
            GridCells.Adaptive(if (big) 108.dp else 84.dp), Modifier.fillMaxWidth().padding(horizontal = 12.dp).softEdges(grid), grid,
        ) {
            fun group(title: Int, styles: List<Style>) {
                heading(title)
                items(styles, { it.id }, contentType = { "estilo" }) { style ->
                    StyleTile(state, style, { accent.value }, names, Modifier.heightIn(min = if (big) 92.dp else 62.dp), onDismiss)
                }
            }
            group(R.string.styles_songs, Styles.songs)
            group(R.string.styles_club, ClubStyles.all)
        }
    }
}

private fun LazyGridScope.heading(title: Int) = item(title, { GridItemSpan(maxLineSpan) }) {
    Text(
        stringResource(title), Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp).semantics { heading() },
        style = RessoaType.material.titleSmall, color = Ressoa.material.resting,
    )
}

/** O começo da melodia, com as quatro notas da pessoa na cor delas e com nome; o que o app escreveu em volta fica na cor do grão parado. */
@Composable
internal fun MarkedMelody(song: Song, picked: List<Int>, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val from = remember(song, picked) { SeedMarks.find(song, picked) } ?: return
    val melody = remember(song) { SeedMarks.melody(song) }
    val names = remember(picked, english) { picked.map { Pitch.name(it, english) } }
    val spoken = stringResource(R.string.notes_mark, names.joinToString(", "))
    val measurer = rememberTextMeasurer()
    val style = RessoaType.tiny.upTo(15.dp)
    Spacer(
        modifier.semantics { contentDescription = spoken }.drawWithCache {
            val first = melody[(from - 2).coerceAtLeast(0)].start
            val end = melody[from + picked.lastIndex].end
            // As quatro ocupam perto da metade do desenho: é delas que se fala aqui.
            val span = maxOf(song.meters.first().barTicks, (end - first) * 9 / 4)
            val shown = melody.withIndex().filter { it.value.start in first until first + span }
            val low = shown.minOf { it.value.pitch }
            val spread = maxOf(shown.maxOf { it.value.pitch } - low, 7)
            val labels = names.map { measurer.measure(it, style) }
            val line = 3.2.dp.toPx()
            // Os nomes ficam em uma fileira só, e um fio leva cada um até a nota dele: em cima das notas, cobririam as vizinhas.
            val names = labels.maxOf { it.size.height }.toFloat()
            val top = names + 5.dp.toPx()
            onDrawBehind {
                var free = 0f
                for ((i, note) in shown) {
                    val x = line / 2 + (note.start - first).toFloat() / span * (size.width - line)
                    val until = (line / 2 + (note.end - first).toFloat() / span * (size.width - line) - line * 1.3f).coerceIn(
                        x + 0.1f, size.width - line / 2,
                    )
                    val y = top + (1 - (note.pitch - low).toFloat() / spread) * (size.height - top - line / 2)
                    val mine = i - from in picked.indices
                    drawLine(
                        if (mine) m.note(note.pitch) else m.resting.copy(alpha = 0.55f), Offset(x, y), Offset(until, y), line,
                        StrokeCap.Round,
                    )
                    if (!mine) continue
                    val label = labels[i - from]
                    val left = maxOf(x - line / 2, free).coerceAtMost(size.width - label.size.width)
                    free = left + label.size.width + 6.dp.toPx()
                    drawText(label, m.grain, Offset(left, 0f))
                    drawLine(m.outline, Offset(left + 2.dp.toPx(), names), Offset(x, y - line), 0.8.dp.toPx())
                }
            }
        },
    )
}
