package app.ressoa.feature.songs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Contour
import app.ressoa.design.Outline
import app.ressoa.design.PlateTabs
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.SnugText
import app.ressoa.design.engravedLine
import app.ressoa.design.readFrom
import app.ressoa.design.softEdges
import app.ressoa.songs.CatalogSong
import app.ressoa.songs.SongCategory
import app.ressoa.songs.ToneKind
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.theory.Note
import app.ressoa.theory.Song
import kotlinx.coroutines.delay

/**
 * A lista gravada na placa: uma aba por família de músicas e uma linha por música, com o contorno do tema no lugar da capa. Com [back], a
 * pessoa acabou de voltar do tocador.
 */
@Composable
internal fun SongList(
    state: SongsState, glow: State<Color>, back: Boolean, onRingtone: (Song, ToneKind) -> Unit, modifier: Modifier = Modifier,
) {
    val english = Ressoa.english
    val favorites by state.favorites.collectAsStateWithLifecycle()
    val deck by state.deck.state.collectAsStateWithLifecycle()
    val shelves = remember(state.songs, state.tones, favorites) { Shelf.entries.filter { state.shows(it, favorites) } }
    if (state.songs.isEmpty()) return
    // A última favorita saiu: a aba dela some, e a lista volta para a primeira.
    LaunchedEffect(shelves) { if (state.shelf !in shelves) state.shelf = shelves.first() }
    val shelf = state.shelf.takeIf { it in shelves } ?: shelves.first()
    val progress = rememberDeckProgress(state.deck)
    // O leitor de tela continua na linha da que está aberta. Só ao voltar: depois, rolar a lista o puxaria para lá.
    var returning by remember { mutableStateOf(back) }
    LaunchedEffect(Unit) {
        delay(BACK_MS)
        returning = false
    }
    Column(modifier.fillMaxSize()) {
        PlateTabs(
            shelves.map { shelfName(it) }, shelves.indexOf(shelf), { state.shelf = shelves[it] }, { glow.value },
            height = maxOf(44.dp, 26.dp * LocalDensity.current.fontScale),
        )
        if (shelf == Shelf.PHONE) return@Column PhoneShelf(state, glow, returning)
        if (shelf == Shelf.TONES) return@Column ToneShelf(state, onRingtone)
        val list = remember(state.songs, favorites, shelf) { state.on(shelf, favorites) }
        key(shelf) {
            val scroll = state.scroll.getValue(shelf)
            ListGrid(scroll) { columns ->
                var category: SongCategory? = null
                var first = 0
                list.forEachIndexed { i, song ->
                    if (shelf.categories.size > 1 && song.category != category) {
                        category = song.category
                        first = i
                        item(song.category, { GridItemSpan(maxLineSpan) }) { Heading(categoryName(song.category)) }
                    }
                    val lined = i - first >= columns
                    item(song.id, contentType = "música") {
                        val current = deck.cue?.id == song.id
                        SongRow(
                            i + 1, song, english, current, song.id in favorites, lined, if (current) progress else NOWHERE, { glow.value },
                            onPlay = { state.play(list, i, english) }, onFavorite = { state.toggleFavorite(song.id) },
                            if (current) Modifier.readFrom(returning) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

/** A lista em uma ou mais colunas. [content] recebe quantas são, para saber quais linhas são as primeiras de cada coluna. */
@Composable
internal fun ListGrid(scroll: LazyGridState, content: LazyGridScope.(columns: Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val columns = columnsIn(maxWidth)
    LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize().softEdges(scroll), scroll) { content(columns) }
}

internal fun columnsIn(width: Dp): Int = (width / 340.dp).toInt().coerceAtLeast(1)

internal val NOWHERE = { 0f }

/** O bastante para a linha aparecer e o leitor de tela chegar nela. */
private const val BACK_MS = 1_000L

/** O título de cada parte, nas abas que juntam mais de uma. */
@Composable
private fun categoryName(category: SongCategory): String = stringResource(
    when (category) {
        SongCategory.CHILDREN -> R.string.songs_nursery
        SongCategory.BRAZIL -> R.string.songs_salon
        SongCategory.WORLD_CHILDREN -> R.string.songs_world_children
        else -> R.string.songs_world
    },
)

@Composable
private fun shelfName(shelf: Shelf): String = stringResource(
    when (shelf) {
        Shelf.FAVORITES -> R.string.shelf_favorites
        Shelf.CLASSICAL -> R.string.shelf_classical
        Shelf.CHRISTMAS -> R.string.shelf_christmas
        Shelf.BRAZIL -> R.string.shelf_brazil
        Shelf.WORLD -> R.string.shelf_world
        Shelf.ELECTRONIC -> R.string.shelf_electronic
        Shelf.TONES -> R.string.shelf_tones
        Shelf.PHONE -> R.string.shelf_phone
    },
)

@Composable
internal fun Heading(text: String) {
    Text(
        text, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp).semantics { heading() },
        style = RessoaType.material.titleSmall, color = Ressoa.material.resting,
    )
}

/** Uma música. O risco na borda e o contorno colorido marcam a que está aberta. */
@Composable
private fun SongRow(
    number: Int, song: CatalogSong, english: Boolean, current: Boolean, favorite: Boolean, lined: Boolean, progress: () -> Float,
    accent: () -> Color, onPlay: () -> Unit, onFavorite: () -> Unit, modifier: Modifier,
) {
    val big = LocalDensity.current.fontScale > 1.4f
    ListRow(current, lined, accent, onPlay, modifier) {
        Text(
            number.toString(), Modifier.padding(start = 10.dp).widthIn(min = 30.dp), style = RessoaType.narrow,
            color = Ressoa.material.resting,
            textAlign = TextAlign.End, maxLines = 1,
        )
        TwoLines(song.title.get(english), detail(song, english), Modifier.weight(1f).padding(start = 12.dp, end = 10.dp))
        Contour(remember(song) { song.contour() }, Modifier.size(if (big) 56.dp else 84.dp, 28.dp), 2.2.dp, progress)
        FavoriteStar(favorite, onFavorite)
    }
}

/**
 * Uma linha da lista, com o risco colorido na borda quando é a que está aberta. O sulco fica em cima, e não embaixo: duas vizinhas de
 * alturas diferentes começam juntas, e os sulcos delas se encontram.
 */
@Composable
internal fun ListRow(
    current: Boolean, lined: Boolean, accent: () -> Color, onClick: () -> Unit, modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val m = Ressoa.material
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                if (down) drawRect(m.raised.copy(alpha = 0.6f))
                if (lined) engravedLine(m, 0f)
                if (current) {
                    drawLine(
                        accent(), Offset(1.5.dp.toPx(), size.height * 0.24f), Offset(1.5.dp.toPx(), size.height * 0.76f),
                        3.dp.toPx(), StrokeCap.Round,
                    )
                }
            }
            .clickable(touch, indication = null, role = Role.Button, onClick = onClick)
            .semantics { if (current) selected = true }
            .heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Nome e detalhe de uma linha da lista. Com a letra grande do Android, ganham mais linhas em vez de encolher. */
@Composable
internal fun TwoLines(title: String, detail: String, modifier: Modifier) {
    val m = Ressoa.material
    val big = LocalDensity.current.fontScale > 1.4f
    Column(modifier.padding(vertical = 8.dp)) {
        if (big) {
            Text(title, style = RessoaType.material.titleMedium, color = m.grain, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(detail, style = RessoaType.material.bodySmall, color = m.resting, maxLines = 2, overflow = TextOverflow.Ellipsis)
        } else {
            SnugText(title, RessoaType.titleCuts, m.grain)
            SnugText(detail, RessoaType.detailCuts, m.resting)
        }
    }
}

/** Autor, país e ano; nas eletrônicas, também o andamento, que é como quem dança escolhe. */
@Composable
internal fun detail(song: CatalogSong, english: Boolean): String =
    if (song.bpm > 0) stringResource(R.string.songs_detail_electronic, song.composer.get(english), styleName(song.style), song.bpm)
    else song.credit(english)

@Composable
internal fun FavoriteStar(on: Boolean, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val description = stringResource(R.string.songs_favorite)
    Icon(
        if (on) RessoaIcons.StarFilled else RessoaIcons.Star, null,
        modifier
            .toggleable(on, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 24.dp), role = Role.Checkbox) {
                onChange()
            }
            .semantics { contentDescription = description }
            .padding(14.dp)
            .size(20.dp),
        tint = if (on) m.grain else m.resting,
    )
}

/** O contorno que vem no catálogo, pronto para desenhar. */
internal fun CatalogSong.contour(): Outline = contour(outline)

/** Início, duração e altura de cada nota, em sequência. */
internal fun contour(outline: List<Int>): Outline {
    val notes = outline.chunked(3).map { (start, length, pitch) -> Note(start, length, pitch, 100) }
    return Outline.of(notes, 0, notes.maxOfOrNull { it.end } ?: 1)
}
