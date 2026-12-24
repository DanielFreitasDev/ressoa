package app.ressoa.feature.notes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

/** Escreve por cima da areia: um contorno da cor da placa separa a letra dos grãos, como o nome de um rio em um mapa. */
internal fun DrawScope.drawOverSand(text: TextLayoutResult, color: Color, plate: Color, at: Offset) {
    drawText(text, plate.copy(alpha = 0.85f), at, drawStyle = Stroke(5.dp.toPx(), join = StrokeJoin.Round))
    // O texto guarda o estilo do último desenho: sem pedir o preenchimento, a letra também sairia em contorno.
    drawText(text, color, at, drawStyle = Fill)
}
