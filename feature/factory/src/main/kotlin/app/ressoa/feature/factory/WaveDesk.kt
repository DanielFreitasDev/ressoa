package app.ressoa.feature.factory

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import app.ressoa.design.Material
import app.ressoa.design.Ressoa
import app.ressoa.design.plateScroll

/** A onda do timbre, em tamanho grande, na mesma prancheta em que se desenha a da área Frequência. */
@Composable
internal fun WaveDesk(state: FactoryState, accent: () -> Color, modifier: Modifier) {
    val m = Ressoa.material
    val description = stringResource(R.string.factory_wave)
    val springs = rememberSprings(state.wave)
    val path = remember { Path() }
    Spacer(modifier.semantics { contentDescription = description }.drawBehind { drawDesk(m, springs.now, accent(), path) })
}

private fun DrawScope.drawDesk(m: Material, points: FloatArray, color: Color, path: Path) {
    val left = 20.dp.toPx()
    val w = size.width - left * 2
    val middle = size.height / 2
    // Sem altura, a onda se achata: o alcance negativo a virava de ponta-cabeça por cima das abas.
    val reach = (middle - 10.dp.toPx()).coerceAtLeast(0f)
    val fine = 1.dp.toPx()
    drawLine(m.outline, Offset(left, middle), Offset(left + w, middle), fine)
    for (i in 0..4) {
        val at = left + w * i / 4
        val tall = if (i == 0 || i == 4) reach else 6.dp.toPx()
        drawLine(m.outline, Offset(at, middle - tall), Offset(at, middle + tall), fine)
    }
    path.reset()
    // O primeiro ponto volta no fim: um ciclo termina onde o próximo começa.
    for (i in 0..points.size) {
        val x = left + w * i / points.size
        // Na passagem de uma onda para outra, a mola pode levar um ponto um pouco além da borda.
        val y = middle - points[i % points.size].coerceIn(-1.04f, 1.04f) * reach
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawTrace(m, path, color, 4.dp)
}

/** Menos que isso, e o dedo não acerta os pontos de uma curva. */
private val LEAST_CURVE = 56.dp

/**
 * Uma curva e o que a acompanha, que ocupa [around] de altura. Se a curva não couber junto, ela fica com um tamanho em que o dedo
 * trabalha, e o conjunto rola.
 */
@Composable
internal fun CurvePanel(around: Dp, modifier: Modifier, content: @Composable ColumnScope.(curve: Modifier) -> Unit) =
    BoxWithConstraints(modifier) {
        val fits = maxHeight - around >= LEAST_CURVE
        val least = (maxHeight - 32.dp).coerceIn(LEAST_CURVE, 96.dp)
        Column(Modifier.fillMaxSize().then(if (fits) Modifier else Modifier.plateScroll())) {
            content(if (fits) Modifier.weight(1f) else Modifier.height(least))
        }
    }

/** Traço em relevo sobre a placa: um sulco embaixo e a cor por cima. */
internal fun DrawScope.drawTrace(m: Material, path: Path, color: Color, width: Dp) {
    val line = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    translate(0f, 2.dp.toPx()) { drawPath(path, m.groove, style = line) }
    drawPath(path, color, style = line)
}

/** A peça redonda que o dedo leva por cima de uma curva. */
internal fun DrawScope.drawGrip(m: Material, at: Offset, color: Color, held: Boolean) {
    val radius = (if (held) 10.dp else 8.dp).toPx()
    drawCircle(m.groove, radius + 2.dp.toPx(), at + Offset(0f, 1.5.dp.toPx()))
    drawCircle(m.raised, radius, at)
    drawCircle(color, radius, at, style = Stroke(2.5.dp.toPx()))
    drawCircle(color, 2.5.dp.toPx(), at)
}
