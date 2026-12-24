package app.ressoa.feature.factory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.ressoa.data.UserTimbre
import app.ressoa.design.PlateRow
import app.ressoa.design.PlateSheet
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.softEdges
import app.ressoa.design.upTo
import app.ressoa.design.wavePath

/** Os timbres que a pessoa guardou. Tocar em um o põe na bancada e o deixa ouvir; o que está aberto mostra o que dá para fazer com ele. */
@Composable
internal fun MyTimbres(
    state: FactoryState, visible: Boolean, accent: () -> Color,
    onRename: (UserTimbre) -> Unit, onDismiss: () -> Unit,
) {
    val m = Ressoa.material
    PlateSheet(visible, stringResource(R.string.mine_title), onDismiss, share = 0.58f) {
        val erased = state.erased
        AnimatedVisibility(erased != null, enter = unfold, exit = fold) {
            val notice = when {
                erased == null -> ""
                erased.songs == 0 -> stringResource(R.string.mine_erased, erased.timbre.name)
                else -> pluralStringResource(R.plurals.mine_erased_used, erased.songs, erased.timbre.name, erased.songs)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp)) {
                val text = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                val style = RessoaType.material.bodyMedium
                // Com letra grande, o botão ao lado espremia o aviso em uma coluna estreita, e o fim dele se perdia.
                if (LocalDensity.current.fontScale > 1.3f && maxHeight > 300.dp) {
                    Column {
                        Text(notice, text, color = m.resting, style = style)
                        QuietAction(stringResource(R.string.timbre_undo), RessoaIcons.Undo, state::restore, Modifier.align(Alignment.End))
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            notice, text.weight(1f), color = m.resting, style = style.upTo(20.dp), maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        QuietAction(stringResource(R.string.timbre_undo), RessoaIcons.Undo, state::restore)
                    }
                }
            }
        }
        if (state.shelf.isEmpty()) {
            Text(
                stringResource(R.string.mine_empty), Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                color = m.resting, style = RessoaType.material.bodyLarge,
            )
            return@PlateSheet
        }
        val list = rememberLazyListState()
        LazyColumn(Modifier.softEdges(list), list) {
            items(state.shelf, { it.timbre.id }) { item ->
                Column(Modifier.animateItem()) { ShelfRow(state, item, item.timbre.id == state.bench.id, accent, onRename) }
            }
        }
    }
}

private val unfold = fadeIn(tween(180)) + expandVertically()
private val fold = fadeOut(tween(90)) + shrinkVertically()

@Composable
private fun ShelfRow(state: FactoryState, item: ShelfItem, open: Boolean, accent: () -> Color, onRename: (UserTimbre) -> Unit) {
    val m = Ressoa.material
    val timbre = item.timbre
    PlateRow(
        timbre.name,
        Modifier.semantics { selected = open }.drawBehind {
            val x = 1.5.dp.toPx()
            if (open) drawLine(accent(), Offset(x, size.height * 0.24f), Offset(x, size.height * 0.76f), x * 2, StrokeCap.Round)
        },
        detail = if (item.craft == null) stringResource(R.string.mine_newer) else null,
        onClick = if (item.craft == null) null else ({ state.open(timbre.id, listen = true) }),
        last = open,
    ) {
        Spacer(
            Modifier.size(72.dp, 30.dp).drawWithCache {
                val width = (if (open) 2.6.dp else 1.8.dp).toPx()
                val path = wavePath(item.wave, size.width, size.height, 2f, width)
                val line = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind { drawPath(path, if (open) accent() else m.resting, style = line) }
            },
        )
    }
    // Um timbre de outra versão não abre, mas ainda pode ser apagado.
    AnimatedVisibility(open || item.craft == null, enter = unfold, exit = fold) {
        FlowRow(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 6.dp)) {
            if (item.craft != null) {
                val apart = Modifier.padding(end = 10.dp)
                QuietAction(stringResource(R.string.mine_rename), RessoaIcons.Draw, { onRename(timbre) }, apart)
                QuietAction(stringResource(R.string.mine_duplicate), RessoaIcons.Add, { state.duplicate(timbre) }, apart)
            }
            QuietAction(stringResource(R.string.mine_erase), RessoaIcons.Delete, { state.erase(timbre) })
        }
    }
}
