package app.ressoa.design

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.engine.WaveKind
import kotlin.math.abs

/** Símbolo de uma onda, desenhado com os mesmos valores que o motor transforma em som. */
@Composable
fun WaveGlyph(
    wave: WaveKind,
    color: () -> Color,
    modifier: Modifier = Modifier,
    width: Float = 0.25f,
    drawing: List<Float>? = null,
    cycles: Float = 1.5f,
    stroke: Dp = 2.2.dp,
) {
    val cycle = remember(wave, width, drawing) { if (wave == WaveKind.DRAWN) drawing?.toFloatArray() ?: sketch else wave.cycle(192, width) }
    Spacer(
        modifier.drawWithCache {
            val path = wavePath(cycle, size.width, size.height, if (wave.isNoise) 1f else cycles, stroke.toPx())
            val style = Stroke(stroke.toPx(), cap = StrokeCap.Round, join = if (wave.isSoft) StrokeJoin.Round else StrokeJoin.Miter)
            onDrawBehind { drawPath(path, color(), style = style) }
        },
    )
}

/** Exemplo de risco à mão, enquanto o usuário não desenha a onda dele. */
private val sketch = floatArrayOf(
    0f, .35f, .8f, .95f, .7f, .2f, .05f, .3f, .45f, .2f, -.3f, -.75f, -.6f, -.35f, -.5f, -.9f, -.85f, -.4f, 0f,
)

private val WaveKind.isSoft
    get() = this == WaveKind.SINE || this == WaveKind.HALF_SINE || this == WaveKind.DRAWN || this == WaveKind.BROWN_NOISE

/** Traço de [cycles] ciclos dentro de um retângulo. Os degraus continuam verticais, sem rampa inventada. */
fun wavePath(cycle: FloatArray, width: Float, height: Float, cycles: Float, stroke: Float): Path {
    val path = Path()
    val inset = stroke
    val w = width - inset * 2
    val middle = height / 2
    val reach = (height - inset * 2) / 2
    val total = (cycle.size * cycles).toInt()
    var previous = 0f
    for (i in 0..total) {
        val v = cycle[i % cycle.size]
        val x = inset + w * i / total
        val y = middle - v * reach
        if (i == 0) path.moveTo(x, y) else {
            // Salto grande entre pontos vizinhos é degrau da onda, não uma ladeira.
            if (cycle.size >= 64 && abs(v - previous) > 0.45f) path.lineTo(x, middle - previous * reach)
            path.lineTo(x, y)
        }
        previous = v
    }
    return path
}
