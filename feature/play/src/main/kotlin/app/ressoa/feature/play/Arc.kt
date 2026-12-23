package app.ressoa.feature.play

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

/** Para onde a criança pode ir: seis cenas e três jogos, cada um com a sua figura. */
internal enum class Place(val label: Int, figure: String) {
    FIREWORKS(
        R.string.play_fireworks,
        "M12 8.4V3M12 15.6V21M8.4 12H3M15.6 12H21M9.4 9.4 5.6 5.6M14.6 9.4 18.4 5.6M9.4 14.6 5.6 18.4M14.6 14.6 18.4 18.4",
    ),
    SEA(
        R.string.play_sea,
        "M2.5 12c3.2-5.6 10.3-6.4 14.5 0c-4.2 6.4-11.3 5.6-14.5 0ZM17 12l4.5-3.8v7.6ZM7.2 10.8v.6M11 9.3q1.4 2.7 0 5.4",
    ),
    SPACE(
        R.string.play_space,
        "M12 6.5a5.5 5.5 0 1 1 0 11a5.5 5.5 0 1 1 0-11ZM7.1 14.5C3.7 16.8 1.8 18.7 2.3 19.5c.9 1.4 6.3-.9 12-4.7" +
            "S22.6 6 21.7 4.600c-.5-.8-2.7-.3-5.5 1.2",
    ),
    ANIMALS(
        R.string.play_animals,
        "M5 10.5V4l4.2 3.1a9 9 0 0 1 5.6 0L19 4v6.5c1.2 5-2.3 9.5-7 9.5S3.8 15.5 5 10.5Z" +
            "M9 12v.8M15 12v.8M10.3 15.6q1.7 1.5 3.4 0",
    ),
    BUBBLES(
        R.string.play_bubbles,
        "M9 8.5a5.7 5.7 0 1 1 0 11.4a5.7 5.7 0 1 1 0-11.4ZM17.5 3.2a3.1 3.1 0 1 1 0 6.2a3.1 3.1 0 1 1 0-6.2Z" +
            "M19.3 14a1.6 1.6 0 1 1 0 3.2a1.6 1.6 0 1 1 0-3.2ZM6 13.3a3.2 3.2 0 0 1 2.2-2",
    ),
    DRUMS(
        R.string.play_drums,
        "M3 8.5C3 6.5 7 5 12 5s9 1.5 9 3.5S17 12 12 12 3 10.5 3 8.5Z" +
            "M3 8.5V16c0 2 4 3.5 9 3.5s9-1.5 9-3.5V8.5M8 11.9v7.3M16 11.9v7.3",
    ),
    SEQUENCE(
        R.string.play_sequence,
        "M4.7 7.5a2.9 2.9 0 1 1 0 5.8a2.9 2.9 0 1 1 0-5.8ZM12 7.2l3.2 6H8.8ZM16.9 7.6h5.4v5.6h-5.4Z" +
            "M4.7 17.5v.1M12 17.5v.1M19.6 17.5v.1",
    ),
    HIGH_LOW(
        R.string.play_high_low,
        "M8.5 7.5a6.5 6.5 0 1 1 0 13a6.5 6.5 0 1 1 0-13ZM6.3 12.6v.6M10.7 12.6v.6M6.3 16.2q2.2 1.8 4.4 0" +
            "M19.3 3.5a2.7 2.7 0 1 1 0 5.4a2.7 2.7 0 1 1 0-5.4Z",
    ),
    FIND(
        R.string.play_find,
        "M10.5 3.3a7.2 7.2 0 1 1 0 14.4a7.2 7.2 0 1 1 0-14.4ZM15.8 15.8 21 21" +
            "M8.9 11.3a1.5 1.5 0 1 1 0 3a1.5 1.5 0 1 1 0-3ZM10.4 12.8V6.8l2.8 1.4",
    ),
    ;

    val figure: Path = PathParser().parsePathString(figure).toPath()
}

/**
 * O arco de figuras no alto. Em pé, dois arcos: as cenas por fora e os jogos por dentro; deitado, um só. Os dois cantos de cima
 * ficam livres, porque são eles que abrem a saída.
 */
internal class Arc {
    val x = FloatArray(Place.entries.size)
    val y = FloatArray(Place.entries.size)

    /** Onde a área livre começa. */
    var bottom = 0f
        private set

    /** Lado do quadrado que cada canto ocupa. */
    var corner = 0f
        private set
    private var dp = 1f

    /** Em tablet as figuras crescem junto com a mão que segura a tela. */
    private var zoom = 1f
    private var leftEdge = 0f
    private var rightEdge = 0f
    private var topEdge = 0f

    fun resize(width: Float, height: Float, dp: Float, left: Float, top: Float, right: Float) {
        this.dp = dp
        leftEdge = left
        rightEdge = width - right
        topEdge = top
        corner = 72 * dp
        zoom = (min(width, height) / (420 * dp)).coerceIn(1f, 1.4f)
        val middle = (leftEdge + rightEdge) / 2
        val room = rightEdge - leftEdge
        if (width > height) {
            row(0, 9, middle, min(72 * zoom * dp, (room - 220 * dp) / 8), top + 36 * zoom * dp, 26 * zoom * dp)
            bottom = top + 84 * zoom * dp
        } else {
            row(0, 6, middle, min(76 * zoom * dp, (room - 72 * dp) / 5), top + 36 * zoom * dp, 70 * zoom * dp)
            row(6, 3, middle, min(76 * zoom * dp, (room - 72 * dp) / 5 + 5 * dp), top + 102 * zoom * dp, 11 * zoom * dp)
            bottom = top + 146 * zoom * dp
        }
    }

    private fun row(from: Int, count: Int, middle: Float, gap: Float, top: Float, sag: Float) {
        val half = (count - 1) / 2f
        for (i in 0 until count) {
            val t = (i - half) / half
            x[from + i] = middle + (i - half) * gap
            y[from + i] = top + t * t * sag
        }
    }

    fun at(px: Float, py: Float): Place? {
        val i = x.indices.minBy { hypot(x[it] - px, y[it] - py) }
        return Place.entries[i].takeIf { hypot(x[i] - px, y[i] - py) < REACH * zoom * dp }
    }

    /** 0 é o canto da esquerda, 1 o da direita, -1 nenhum. */
    fun cornerAt(px: Float, py: Float): Int = when {
        py > topEdge + corner -> -1
        px < leftEdge + corner -> 0
        px > rightEdge - corner -> 1
        else -> -1
    }

    /** Quanto de um grão em ([px], [py]) aparece: nada em cima de uma figura, tudo longe dela. */
    fun clear(px: Float, py: Float): Float {
        if (py > bottom) return 1f
        val unit = zoom * dp
        var near = Float.MAX_VALUE
        for (i in x.indices) {
            val dx = px - x[i]
            val dy = py - y[i]
            near = min(near, dx * dx + dy * dy)
        }
        return smooth(19 * unit, 31 * unit, sqrt(near))
    }

    fun draw(scope: DrawScope, ink: Ink, chosen: Place, light: Int, glow: Float) = with(scope) {
        for (place in Place.entries) {
            val here = place == chosen
            val at = Offset(x[place.ordinal], y[place.ordinal])
            // A figura escolhida fica em um rebaixo da placa, como um botão preso.
            if (here) {
                drawCircle(Color(ink.panel), 27 * zoom * dp, at)
                drawCircle(Color(mix(ink.outline, light, glow)), 27 * zoom * dp, at, style = Stroke((1.2f + 1.3f * glow) * dp))
            }
            val color = if (here) mix(ink.grain, light, glow) else mix(ink.plate, ink.grain, 0.62f)
            val scale = 1.28f * zoom * dp
            withTransform({
                translate(at.x, at.y)
                scale(scale, scale, Offset.Zero)
                translate(-12f, -12f)
            }) { drawPath(place.figure, Color(color), style = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }

    /** O anel de cada canto: gravado bem fraco na placa, aparece com um dedo ali e se enche com os dois. */
    fun drawCorners(scope: DrawScope, ink: Ink, shown: Float, hold: Float) = with(scope) {
        val r = 20 * dp
        for (side in 0..1) {
            val at = cornerCenter(side)
            drawCircle(Color(mix(ink.plate, ink.resting, 0.35f + 0.65f * shown)), r, at, style = Stroke((1.2f + 1.8f * shown) * dp))
            drawCircle(Color(mix(ink.plate, ink.resting, 0.35f + 0.65f * shown)), (2.5f + 5 * shown) * dp, at)
            if (hold > 0f) {
                val box = Size(r * 2, r * 2)
                // Os dois enchem em espelho, de fora para dentro.
                drawArc(
                    Color(ink.grain), -90f, (if (side == 0) 360f else -360f) * hold, false, Offset(at.x - r, at.y - r), box,
                    style = Stroke(5 * dp, cap = StrokeCap.Round),
                )
            }
        }
    }

    fun cornerCenter(side: Int) = Offset(if (side == 0) leftEdge + 34 * dp else rightEdge - 34 * dp, topEdge + 34 * dp)

    private companion object {
        /** O dobro disto passa dos 56 dp que o alvo de um dedo pequeno precisa. */
        const val REACH = 33f
    }
}
