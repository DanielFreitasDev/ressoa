package app.ressoa.design

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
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

/** Cobre com a cor da placa as beiradas em que ainda há o que rolar. */
@Composable
fun Modifier.softEdges(state: ScrollableState): Modifier {
    val plate = Ressoa.material.plate
    val clear = plate.copy(alpha = 0f)
    return drawWithContent {
        drawContent()
        val depth = minOf(28.dp.toPx(), size.height / 4)
        val band = Size(size.width, depth)
        if (state.canScrollBackward) drawRect(Brush.verticalGradient(listOf(plate, clear), endY = depth), size = band)
        if (state.canScrollForward) translate(top = size.height - depth) { drawRect(Brush.verticalGradient(listOf(clear, plate), endY = depth), size = band) }
    }
}
