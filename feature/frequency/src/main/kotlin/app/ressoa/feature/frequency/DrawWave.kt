package app.ressoa.feature.frequency

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ressoa.design.Material
import app.ressoa.design.PlateKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.engine.WaveKind
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.StageEdge
import app.ressoa.visual.android.stageClear
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * O palco vira prancheta: a areia sai do caminho e o dedo ou a caneta risca um ciclo da onda, que soa na mesma hora. Riscar um
 * pedaço muda só aquele pedaço.
 */
@Composable
internal fun WaveBoard(state: FrequencyState, accent: State<Color>, modifier: Modifier) {
    val m = Ressoa.material
    val board = stringResource(R.string.draw_board)
    var points by remember { mutableStateOf(state.voice.drawing?.toFloatArray() ?: WaveKind.SINE.cycle(FrequencyState.DRAWN_POINTS)) }

    fun put(next: FloatArray) {
        points = next
        state.draw(next.toList())
    }

    BackHandler(onBack = state::stopDrawing)
    Column(modifier.stageClear(LocalStage.current, StageEdge.START, StageEdge.END, StageEdge.TOP)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.draw_hint), Modifier.weight(1f), style = RessoaType.material.bodySmall, color = m.resting)
            PlateKey(stringResource(R.string.draw_smooth), { put(smooth(points)) })
            PlateKey(stringResource(R.string.draw_done), state::stopDrawing)
        }
        val path = remember { Path() }
        Spacer(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .semantics { contentDescription = board }
                .pointerInput(Unit) {
                    val margin = MARGIN.toPx()
                    fun x(p: Offset) = (p.x - margin) / (size.width - margin * 2)
                    fun y(p: Offset) = ((size.height / 2 - p.y) / (size.height / 2 - margin)).coerceIn(-1f, 1f)
                    awaitEachGesture {
                        val first = awaitFirstDown()
                        first.consume()
                        var last = first.position
                        put(scratch(points, x(last), y(last), x(last), y(last)))
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            var next = points
                            // Os pontos que o sistema juntou entre dois quadros também contam: a caneta manda 240 por segundo.
                            for (at in change.historical.map { it.position } + change.position) {
                                next = scratch(next, x(last), y(last), x(at), y(at))
                                last = at
                            }
                            change.consume()
                            put(next)
                            if (!change.pressed) break
                        }
                    }
                }
                .drawBehind { drawBoard(m, points, accent.value, path) },
        )
    }
}

private fun DrawScope.drawBoard(m: Material, points: FloatArray, color: Color, path: Path) {
    val margin = MARGIN.toPx()
    val w = size.width - margin * 2
    val middle = size.height / 2
    val reach = middle - margin
    val fine = 1.dp.toPx()
    // Riscos de régua: o meio, as pontas do ciclo e os quartos.
    drawLine(m.outline, Offset(margin, middle), Offset(margin + w, middle), fine)
    for (i in 0..4) {
        val at = margin + w * i / 4
        val tall = if (i == 0 || i == 4) reach else 6.dp.toPx()
        drawLine(m.outline, Offset(at, middle - tall), Offset(at, middle + tall), fine)
    }
    path.reset()
    points.forEachIndexed { i, v ->
        val px = margin + w * i / (points.size - 1)
        if (i == 0) path.moveTo(px, middle - v * reach) else path.lineTo(px, middle - v * reach)
    }
    val line = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    translate(0f, 2.dp.toPx()) { drawPath(path, m.groove, style = line) }
    drawPath(path, color, style = line)
}

private val MARGIN = 24.dp

/** Risca de um ponto a outro. Ida e volta do dedo valem igual. */
internal fun scratch(points: FloatArray, x0: Float, y0: Float, x1: Float, y1: Float): FloatArray {
    val next = points.copyOf()
    val top = points.lastIndex
    val a = (x0 * top).roundToInt().coerceIn(0, top)
    val b = (x1 * top).roundToInt().coerceIn(0, top)
    if (a == b) {
        next[b] = y1
        return next
    }
    val step = if (b > a) 1 else -1
    var i = a
    while (true) {
        next[i] = y0 + (y1 - y0) * abs(i - a) / abs(b - a)
        if (i == b) break
        i += step
    }
    return next
}

/** Média com os vizinhos, dando a volta no fim do ciclo: tira o tremor da mão e deixa o som mais redondo. */
internal fun smooth(points: FloatArray): FloatArray {
    val n = points.size
    val reach = n / 32
    return FloatArray(n) { i ->
        var sum = 0f
        for (k in -reach..reach) sum += points[(i + k + n) % n]
        sum / (reach * 2 + 1)
    }
}
