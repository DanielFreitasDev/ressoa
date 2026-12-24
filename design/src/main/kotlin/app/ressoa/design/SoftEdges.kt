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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/** Rolagem vertical que some aos poucos onde a lista continua: uma linha de texto cortada ao meio parece defeito. */
@Composable
fun Modifier.plateScroll(state: ScrollState = rememberScrollState()): Modifier = softEdges(state).verticalScroll(state)

/**
 * Apaga as beiradas em que ainda há o que rolar. Perto do fim a faixa se estreita junto com o que falta, senão uma sobra de um pixel de
 * arredondamento apagaria a última tecla.
 *
 * @param sharpTo até onde, em pixels a partir do alto, o fim da lista não esmaece: o pé de algo que precisa ser lido por inteiro.
 */
fun Modifier.softEdges(state: ScrollableState, sharpTo: () -> Float = { 0f }): Modifier =
    fadingEnds(state, 28.dp, sideways = false, sharpTo)

/** O mesmo para uma fileira que rola de lado. */
fun Modifier.sideEdges(state: ScrollableState): Modifier = fadingEnds(state, 24.dp, sideways = true)

/**
 * O conteúdo fica transparente, em vez de ganhar a cor da placa por cima: atrás dele pode haver metal escovado, que tem outro tom. A
 * transparência pede uma camada separada, que é só do tamanho da beirada: uma da lista inteira pesaria a cada quadro da rolagem.
 */
private fun Modifier.fadingEnds(state: ScrollableState, reach: Dp, sideways: Boolean, sharpTo: () -> Float = { 0f }) = drawWithContent {
    val length = if (sideways) size.width else size.height
    val deepest = minOf(reach.toPx(), length / 4)
    // Em pixels inteiros: com a emenda no meio de um, apareceria um risco entre a beirada e o resto.
    val before = ceil(minOf(deepest, state.hiddenAbove()))
    val after = ceil(minOf(deepest, state.hiddenBelow(), length - sharpTo()).coerceAtLeast(0f))
    if (before == 0f && after == 0f) {
        drawContent()
        return@drawWithContent
    }
    // Só o sentido da rolagem é recortado: no outro, uma peça pode passar um pouco da fileira.
    val spill = 32.dp.toPx()
    fun part(from: Float, to: Float) =
        if (sideways) Rect(from, -spill, to, size.height + spill) else Rect(-spill, from, size.width + spill, to)

    fun fade(from: Float, to: Float, colors: List<Color>) {
        val edge = part(from, to)
        val ramp = if (sideways) Brush.horizontalGradient(colors, from, to) else Brush.verticalGradient(colors, from, to)
        clipRect(edge.left, edge.top, edge.right, edge.bottom) {
            drawContext.canvas.saveLayer(edge, Paint())
            this@drawWithContent.drawContent()
            drawRect(ramp, edge.topLeft, edge.size, blendMode = BlendMode.DstIn)
            drawContext.canvas.restore()
        }
    }
    val middle = part(before, length - after)
    clipRect(middle.left, middle.top, middle.right, middle.bottom) { this@drawWithContent.drawContent() }
    if (before > 0) fade(0f, before, listOf(Color.Transparent, Color.Black))
    if (after > 0) fade(length - after, length, listOf(Color.Black, Color.Transparent))
}

/** Pixels que já saíram pelo começo da lista; sem conta exata, o bastante para a faixa inteira. */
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
