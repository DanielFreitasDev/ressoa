package app.ressoa.feature.create

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.data.SongInfo
import app.ressoa.data.SongOrigin
import app.ressoa.design.Contour
import app.ressoa.design.Outline
import app.ressoa.design.PlateKey
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.SnugText
import app.ressoa.design.StripCell
import app.ressoa.design.engravedLine
import app.ressoa.design.softEdges
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.theory.Song
import app.ressoa.theory.compose.Styles
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** O risco colorido na borda da linha que está aberta. */
internal fun DrawScope.currentMark(color: Color) {
    val x = 1.5.dp.toPx()
    drawLine(color, Offset(x, size.height * 0.24f), Offset(x, size.height * 0.76f), 3.dp.toPx(), StrokeCap.Round)
}

/** O que se faz com uma música da lista e que sai desta área. */
internal class SongActions(val rename: (SongInfo) -> Unit, val edit: (String) -> Unit, val share: (Song) -> Unit)

@Composable
internal fun LibraryPanel(state: CreateState, accent: State<Color>, actions: SongActions) {
    val library by state.library.collectAsStateWithLifecycle()
    val songs = library ?: return
    val removed = state.removed
    if (songs.isEmpty() && removed == null) return EmptyLibrary(state)
    val progress = rememberDeckProgress(state.deck)
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    // A apagada guarda o lugar dela na lista até a pessoa seguir em frente.
    val rows = remember(songs, removed) {
        buildList<SongInfo?> {
            addAll(songs.filter { it.id != removed?.info?.id })
            if (removed != null) add(removed.index.coerceAtMost(size), null)
        }
    }
    val slide = if (Ressoa.reduced) null else SLIDE
    val list = rememberLazyListState()
    LaunchedEffect(opened) { opened?.let { list.follow(it) } }
    // As ações de uma linha aberta ficam nítidas até a beirada: esmaecer vale só para o que vem depois delas.
    val sharpTo = { list.layoutInfo.visibleItemsInfo.find { it.key == opened }?.let { (it.offset + it.size).toFloat() } ?: 0f }
    LazyColumn(Modifier.fillMaxSize().softEdges(list, sharpTo), list) {
        items(rows, { it?.id ?: "apagada" }, contentType = { if (it == null) "apagada" else "música" }) { info ->
            if (info == null) {
                removed?.let { RemovedRow(it.info.title, state::undoDelete, Modifier.animateItem(APPEAR, slide, VANISH)) }
            } else {
                val current = info.id == state.song?.id
                SongRow(
                    state, info, current, if (current) progress else NOWHERE, { accent.value }, info.id == opened,
                    { opened = info.id.takeIf { it != opened } }, actions, Modifier.animateItem(APPEAR, slide, VANISH),
                )
            }
        }
    }
}

private val NOWHERE = { 0f }

// A que sai some depressa: a apagada dá lugar ao "Desfazer" no mesmo ponto, e os dois textos não podem se misturar.
private val APPEAR = tween<Float>(180, delayMillis = 60)
private val VANISH = tween<Float>(90)
private val SLIDE = spring(dampingRatio = 0.86f, stiffness = 600f, visibilityThreshold = IntOffset.VisibilityThreshold)

/** Sobe a lista junto com a linha que se abre, para as ações não nascerem escondidas. O dedo na lista interrompe. */
private suspend fun LazyListState.follow(id: String) {
    withTimeoutOrNull(OPENING_MS) {
        snapshotFlow {
            val row = layoutInfo.visibleItemsInfo.find { it.key == id } ?: return@snapshotFlow 0
            // Sem passar do começo da própria linha.
            minOf(row.offset + row.size - layoutInfo.viewportEndOffset, row.offset)
        }.collect { hidden -> if (hidden > 0) scrollBy(hidden.toFloat()) }
    }
}

private const val OPENING_MS = 800L

@Composable
private fun SongRow(
    state: CreateState, info: SongInfo, current: Boolean, progress: () -> Float, accent: () -> Color, open: Boolean, onOpen: () -> Unit,
    actions: SongActions,
    modifier: Modifier,
) {
    val m = Ressoa.material
    val big = LocalDensity.current.fontScale > 1.4f
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val outline by produceState<Outline?>(null, info.id, info.updatedAt) { value = state.outline(info) }
    Column(
        modifier.fillMaxWidth().drawBehind {
            if (down) drawRect(m.raised.copy(alpha = 0.6f))
            engravedLine(m, size.height - 1.dp.toPx())
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .drawBehind { if (current) currentMark(accent()) }
                .clickable(touch, indication = null, role = Role.Button) { state.settleRemoved(); state.play(info.id) }
                .semantics { selected = current }
                .heightIn(min = 66.dp)
                .padding(start = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A melodia é a capa: é por ela que a pessoa reconhece a música que fez.
            Box(Modifier.size(if (big) 72.dp else 104.dp, 44.dp)) { outline?.let { Contour(it, Modifier.fillMaxSize(), 2.6.dp, progress) } }
            Column(Modifier.weight(1f).padding(start = 16.dp, top = 8.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (big) {
                        Text(
                            info.title, Modifier.weight(1f, fill = false), style = RessoaType.material.titleMedium, color = m.grain,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        SnugText(info.title, RessoaType.titleCuts, m.grain, Modifier.weight(1f, fill = false))
                    }
                    if (info.liked) Icon(
                        RessoaIcons.StarFilled, stringResource(R.string.like), Modifier.padding(start = 6.dp).size(14.dp), tint = m.resting,
                    )
                }
                if (big) {
                    Text(
                        detail(info), style = RessoaType.material.bodySmall, color = m.resting, maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    SnugText(detail(info), RessoaType.detailCuts, m.resting)
                }
            }
            IconButton(onOpen) {
                Icon(
                    if (open) RessoaIcons.Close else RessoaIcons.More,
                    if (open) stringResource(R.string.library_less) else stringResource(R.string.library_more, info.title),
                    Modifier.size(22.dp), tint = m.resting,
                )
            }
        }
        val resize = if (Ressoa.reduced) snap() else spring<IntSize>(dampingRatio = 0.86f, stiffness = 600f)
        AnimatedVisibility(
            open, enter = expandVertically(resize) + fadeIn(tween(180)), exit = shrinkVertically(resize) + fadeOut(tween(90)),
        ) {
            RowActions(state, info, actions, onOpen)
        }
    }
}

@Composable
private fun RowActions(state: CreateState, info: SongInfo, actions: SongActions, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val copy = freeTitle(stringResource(R.string.copy_name, info.title), state.library.value.orEmpty().map { it.title })
    val names = listOf(R.string.rename, R.string.duplicate, R.string.edit, R.string.share, R.string.delete).map { stringResource(it) }
    val cells = listOf<@Composable (Modifier) -> Unit>(
        { ActionCell(names, 0, RessoaIcons.Draw, it) { onDone(); actions.rename(info) } },
        {
            ActionCell(names, 1, RessoaIcons.Copy, it) {
                onDone()
                state.settleRemoved()
                state.duplicate(info.id, copy)
            }
        },
        { ActionCell(names, 2, RessoaIcons.Create, it) { onDone(); actions.edit(info.id) } },
        { ActionCell(names, 3, RessoaIcons.Share, it) { scope.launch { state.load(info.id)?.let(actions.share) } } },
        { ActionCell(names, 4, RessoaIcons.Delete, it) { onDone(); state.delete(info) } },
    )
    val density = LocalDensity.current
    // Com letra grande, cinco nomes não cabem lado a lado: três e dois, no maior tamanho em que o mais comprido entra.
    val perRow = if (density.fontScale > 1.4f) 3 else cells.size
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(ACTION_SCALE))) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            cells.chunked(perRow).forEach { line ->
                Row(Modifier.fillMaxWidth().height(44.dp + 14.dp * LocalDensity.current.fontScale)) {
                    line.forEach { it(Modifier.weight(1f)) }
                    repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val ACTION_SCALE = 1.5f

@Composable
private fun ActionCell(names: List<String>, at: Int, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) =
    StripCell(names[at], false, onClick, modifier, 48.dp, Role.Button, words = names) {
        Icon(icon, null, Modifier.size(22.dp), tint = Ressoa.material.grain)
    }

@Composable
private fun RemovedRow(title: String, onUndo: () -> Unit, modifier: Modifier) {
    val m = Ressoa.material
    Row(
        modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.heightIn(min = 60.dp)
            .padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.library_deleted, title),
            Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = RessoaType.material.bodyMedium, color = m.resting, maxLines = 5, overflow = TextOverflow.Ellipsis,
        )
        QuietAction(stringResource(R.string.library_undo), RessoaIcons.Undo, onUndo)
    }
}

@Composable
private fun EmptyLibrary(state: CreateState) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.library_empty), style = RessoaType.material.bodyLarge, color = Ressoa.material.resting,
            textAlign = TextAlign.Center,
        )
        PlateKey(
            stringResource(R.string.library_empty_action), { state.panel = CreatePanel.COMPOSE; state.compose() }, Modifier.height(48.dp),
            icon = RessoaIcons.Create,
        )
    }
}

/** Estilo, de onde veio e quando. */
@Composable
private fun detail(info: SongInfo): String {
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(info.createdAt, locale) {
        DateFormat.format(DateFormat.getBestDateTimePattern(locale, "dMMM"), info.createdAt).toString()
    }
    val origin = originName(info.origin)
    val style = info.style?.let { Styles[it] }?.label(Ressoa.english)
    if (style == null) return stringResource(R.string.library_detail, origin, date)
    return stringResource(R.string.library_detail_style, style, origin, date)
}

/** De onde a música veio, em uma palavra. */
@Composable
internal fun originName(origin: SongOrigin) = stringResource(
    when (origin) {
        SongOrigin.COMPOSED -> R.string.origin_composed
        SongOrigin.RECORDED -> R.string.origin_recorded
        SongOrigin.EDITED -> R.string.origin_edited
        SongOrigin.VARIATION -> R.string.origin_variation
        SongOrigin.IMPORTED -> R.string.origin_imported
    },
)

/** O nome com um número no fim, se já houver outra música com ele. */
internal fun freeTitle(title: String, taken: Collection<String>): String =
    if (title !in taken) title else generateSequence(2) { it + 1 }.map { "$title $it" }.first { it !in taken }
