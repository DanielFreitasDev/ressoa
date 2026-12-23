package app.ressoa.design

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

/** Rolagem vertical que some aos poucos onde a lista continua: uma linha de texto cortada ao meio parece defeito. */
@Composable
fun Modifier.plateScroll(state: ScrollState = rememberScrollState()): Modifier = softEdges(state).verticalScroll(state)

/**
 * Cobre com a cor da placa as beiradas em que ainda há o que rolar. Perto do fim a faixa se estreita junto com o que falta, senão uma
 * sobra de um pixel de arredondamento apagaria a última tecla.
 */
@Composable
fun Modifier.softEdges(state: ScrollableState): Modifier {
    val plate = Ressoa.material.plate
    val clear = plate.copy(alpha = 0f)
    return drawWithContent {
        drawContent()
        val deepest = minOf(28.dp.toPx(), size.height / 4)
        val above = minOf(deepest, state.hiddenAbove())
        val below = minOf(deepest, state.hiddenBelow())
        if (above > 0) drawRect(Brush.verticalGradient(listOf(plate, clear), endY = above), size = Size(size.width, above))
        if (below > 0) {
            translate(top = size.height - below) {
                drawRect(Brush.verticalGradient(listOf(clear, plate), endY = below), size = Size(size.width, below))
            }
        }
    }
}

/** O mesmo para uma fileira que rola de lado. */
@Composable
fun Modifier.sideEdges(state: ScrollState): Modifier {
    val plate = Ressoa.material.plate
    val clear = plate.copy(alpha = 0f)
    return drawWithContent {
        drawContent()
        val deepest = minOf(24.dp.toPx(), size.width / 4)
        val before = minOf(deepest, state.value.toFloat())
        val after = minOf(deepest, (state.maxValue - state.value).toFloat())
        if (before > 0) drawRect(Brush.horizontalGradient(listOf(plate, clear), endX = before), size = Size(before, size.height))
        if (after > 0) {
            translate(left = size.width - after) {
                drawRect(Brush.horizontalGradient(listOf(clear, plate), endX = after), size = Size(after, size.height))
            }
        }
    }
}

/** Pixels da lista que já subiram; sem conta exata, o bastante para a faixa inteira. */
private fun ScrollableState.hiddenAbove(): Float = when {
    !canScrollBackward -> 0f
    this is ScrollState -> value.toFloat()
    this is LazyListState && firstVisibleItemIndex == 0 -> firstVisibleItemScrollOffset.toFloat()
    this is LazyGridState && firstVisibleItemIndex == 0 -> firstVisibleItemScrollOffset.toFloat()
    else -> Float.MAX_VALUE
}

private fun ScrollableState.hiddenBelow(): Float {
    if (!canScrollForward) return 0f
    val left = when (this) {
        is ScrollState -> maxValue - value
        is LazyListState -> layoutInfo.below()
        is LazyGridState -> layoutInfo.below()
        else -> null
    }
    return left?.toFloat() ?: Float.MAX_VALUE
}

/** Quanto falta da última linha, ou nulo enquanto ela nem apareceu. */
private fun LazyListLayoutInfo.below(): Int? {
    val last = visibleItemsInfo.lastOrNull()?.takeIf { it.index == totalItemsCount - 1 } ?: return null
    return last.offset + last.size + afterContentPadding - viewportEndOffset
}

private fun LazyGridLayoutInfo.below(): Int? {
    val last = visibleItemsInfo.lastOrNull()?.takeIf { it.index == totalItemsCount - 1 } ?: return null
    return last.offset.y + last.size.height + afterContentPadding - viewportEndOffset
}
