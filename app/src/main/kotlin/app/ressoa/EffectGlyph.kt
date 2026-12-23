package app.ressoa

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.graphics.shapes.toPath
import app.ressoa.design.TimbreShape
import app.ressoa.engine.WaveKind
import app.ressoa.visual.EffectId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** O desenho de cada efeito em poucos traços, feito com a mesma conta que o move no palco. */
@Composable
internal fun EffectGlyph(effect: EffectId, color: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier.drawWithCache {
            val sketch = Sketch(size).also { it.draw(effect) }
            onDrawBehind { sketch.paint(this, color) }
        },
    )
}

/** Traços e grãos em um quadro que vai de -1 a 1. */
private class Sketch(size: Size) {
    private class Line(val path: Path, val width: Float, val alpha: Float)
    private class Grains(val points: List<Offset>, val width: Float, val alpha: Float)

    private val half = size.minDimension / 2
    private val center = Offset(size.width / 2, size.height / 2)
    private val lines = ArrayList<Line>()
    private val grains = ArrayList<Grains>()

    /** A espessura acompanha o tamanho: 1 é o traço dos outros ícones do app. */
    private val thick = half * 0.105f

    private fun at(x: Float, y: Float) = Offset(center.x + x * half, center.y + y * half)

    private fun line(width: Float = 1f, alpha: Float = 1f, build: Path.() -> Unit) {
        lines += Line(Path().apply(build), width * thick, alpha)
    }

    /** Uma curva de [steps] pontos; onde [point] devolve nulo, o traço se interrompe. */
    private fun curve(width: Float = 1f, alpha: Float = 1f, steps: Int = 72, point: (Float) -> Offset?) = line(width, alpha) {
        var drawing = false
        for (i in 0..steps) {
            val p = point(i / steps.toFloat())
            if (p != null) at(p.x, p.y).let { if (drawing) lineTo(it.x, it.y) else moveTo(it.x, it.y) }
            drawing = p != null
        }
    }

    private fun dots(width: Float, alpha: Float, points: List<Offset>) {
        grains += Grains(points.map { at(it.x, it.y) }, width * thick, alpha)
    }

    fun draw(effect: EffectId) = when (effect) {
        EffectId.PLATE -> plate()
        EffectId.SCOPE -> scope()
        EffectId.WATER -> water()
        EffectId.SPEAKER -> speaker()
        EffectId.LISSAJOUS -> curve(steps = 160) { Offset(0.86f * sin(it * TAU * 3 + 0.5f), 0.86f * sin(it * TAU * 2)) }
        EffectId.STRINGS -> strings()
        EffectId.SHAPES -> shapes()
        EffectId.RIVER -> river()
        EffectId.AURORA -> aurora()
        EffectId.DUNES -> dunes()
        EffectId.CONSTELLATION -> constellation()
        EffectId.FIREWORKS -> fireworks()
    }

    /** Areia nas linhas paradas de uma placa quadrada, onde a figura de Chladni troca de sinal. */
    private fun plate() {
        fun move(x: Float, y: Float): Float {
            val u = (x + 1) / 2 * PI.toFloat()
            val v = (y + 1) / 2 * PI.toFloat()
            return cos(2 * u) * cos(4 * v) + cos(4 * u) * cos(2 * v)
        }
        val found = ArrayList<Offset>()
        val cells = 34
        val step = 1.84f / cells
        for (i in 0..cells) for (j in 0 until cells) {
            val fixed = -0.92f + i * step
            val from = -0.92f + j * step
            for (across in listOf(true, false)) {
                val a = if (across) move(from, fixed) else move(fixed, from)
                val b = if (across) move(from + step, fixed) else move(fixed, from + step)
                if (a * b >= 0) continue
                val zero = from + step * a / (a - b)
                found += if (across) Offset(zero, fixed) else Offset(fixed, zero)
            }
        }
        dots(0.72f, 1f, found)
    }

    private fun scope() {
        for ((phase, width, alpha) in listOf(Triple(-0.75f, 0.8f, 0.22f), Triple(-0.38f, 0.9f, 0.45f), Triple(0f, 1.15f, 1f))) {
            curve(width, alpha) { Offset(-0.95f + 1.9f * it, 0.62f * sin(it * TAU * 1.5f + phase) * (0.75f + 0.25f * sin(it * TAU / 2))) }
        }
    }

    private fun water() {
        for ((side, alpha) in listOf(-1f to 1f, 1f to 0.6f)) for (ring in 0..3) {
            val r = 0.14f + ring * 0.29f
            curve(0.85f, alpha) { t ->
                val p = Offset(side * 0.36f + r * cos(t * TAU), r * sin(t * TAU))
                p.takeIf { hypot(it.x, it.y) < 0.95f }
            }
        }
    }

    private fun speaker() {
        for ((r, alpha) in listOf(0.94f to 1f, 0.72f to 0.55f)) {
            curve(1f, alpha) { Offset(r * cos(it * TAU), 0.36f + r * 0.52f * sin(it * TAU)) }
        }
        curve { Offset(0.28f * cos(it * TAU), 0.40f + 0.15f * sin(it * TAU)) }
        dots(
            1.3f, 1f,
            listOf(Offset(-0.30f, -0.34f), Offset(0.08f, -0.72f), Offset(0.40f, -0.44f), Offset(-0.06f, -0.12f), Offset(0.24f, -0.02f)),
        )
    }

    private fun strings() {
        for (n in 1..4) for (side in listOf(-1f, 1f)) {
            curve(0.85f, if (side < 0) 1f else 0.55f) {
                Offset(-0.92f + 1.84f * it, -1.05f + n * 0.42f + side * 0.17f * sin(it * PI.toFloat() * n))
            }
        }
    }

    /** As quatro ondas do app: redonda, de pontas suaves, de cantos e de lâminas. */
    private fun shapes() {
        val waves = listOf(WaveKind.SINE, WaveKind.TRIANGLE, WaveKind.SQUARE, WaveKind.SAW_UP)
        waves.forEachIndexed { i, wave ->
            val path = TimbreShape.of(wave).toPath().asComposePath()
            val place = at(if (i % 2 == 0) -0.5f else 0.5f, if (i < 2) -0.5f else 0.5f)
            path.transform(
                Matrix().apply {
                    translate(place.x, place.y)
                    scale(half * 0.38f, half * 0.38f)
                },
            )
            lines += Line(path, thick, 1f)
        }
    }

    private fun river() {
        val notes = listOf(
            Triple(-0.62f, -0.92f, -0.30f), Triple(-0.62f, 0.02f, 0.72f), Triple(-0.20f, -0.55f, 0.34f), Triple(0.22f, -0.92f, -0.62f),
            Triple(0.22f, 0.44f, 0.92f), Triple(0.64f, -0.36f, 0.10f), Triple(0.64f, 0.60f, 0.92f),
        )
        for ((y, from, to) in notes) line(2.1f, if (to < NOW) 0.45f else 1f) {
            val a = at(from, y)
            val b = at(to, y)
            moveTo(a.x, a.y)
            lineTo(b.x, b.y)
        }
        curve(0.8f, 0.8f, steps = 1) { Offset(NOW, -0.95f + 1.9f * it) }
    }

    private fun aurora() {
        fun hem(x: Float) = 0.42f + 0.24f * sin(x * 3.4f + 0.5f) + 0.10f * sin(x * 7f)
        for (i in 0..10) {
            val x = -0.9f + i * 0.18f
            val top = -0.62f + 0.24f * sin(x * 2.6f + 2.2f)
            curve(0.85f, if (i % 2 == 0) 0.9f else 0.45f, steps = 1) { Offset(x, top + (hem(x) - top) * it) }
        }
        curve(1.1f) { Offset(-0.9f + 1.8f * it, hem(-0.9f + 1.8f * it)) }
    }

    /** O vento empilha a areia devagar de um lado e ela despenca do outro. */
    private fun dunes() {
        fun ridge(x: Float): Float {
            val t = x - floor(x)
            return if (t < 0.72f) sin(t / 0.72f * PI.toFloat() / 2) else cos((t - 0.72f) / 0.28f * PI.toFloat() / 2)
        }
        for ((i, shift) in listOf(0.40f, 0.85f, 0.15f, 0.62f).withIndex()) {
            curve(0.75f + i * 0.15f, 0.4f + i * 0.2f, steps = 160) {
                Offset(-0.95f + 1.9f * it, -0.42f + i * 0.43f - (0.20f + i * 0.08f) * ridge(it * (2.0f - i * 0.25f) + shift))
            }
        }
    }

    private fun constellation() {
        val stars = listOf(
            Offset(-0.86f, 0.34f), Offset(-0.46f, -0.20f), Offset(-0.10f, 0.12f),
            Offset(0.22f, -0.66f), Offset(0.52f, -0.04f), Offset(0.86f, -0.34f),
        )
        line(0.7f, 0.6f) { stars.map { at(it.x, it.y) }.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        dots(2.6f, 1f, stars.filterIndexed { i, _ -> i % 2 == 1 })
        dots(1.8f, 1f, stars.filterIndexed { i, _ -> i % 2 == 0 })
        dots(
            0.9f, 0.55f,
            listOf(Offset(-0.7f, -0.7f), Offset(0.1f, 0.68f), Offset(0.7f, 0.56f), Offset(-0.34f, 0.72f), Offset(0.72f, -0.82f)),
        )
    }

    /** Doze fagulhas que saem do centro e já começam a cair. */
    private fun fireworks() {
        for ((reach, width) in listOf(0.34f to 1f, 0.58f to 1.25f, 0.80f to 1.5f)) {
            val sparks = List(12) { it / 12f * TAU + 0.13f }
            dots(width, 0.4f + reach * 0.75f, sparks.map { Offset(reach * cos(it), -0.14f + reach * sin(it) + 0.2f * reach * reach) })
        }
        dots(1.2f, 1f, listOf(Offset(0f, -0.14f)))
    }

    fun paint(on: DrawScope, color: Color) = with(on) {
        for (l in lines) drawPath(l.path, color, l.alpha, Stroke(l.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (g in grains) drawPoints(g.points, PointMode.Points, color, g.width * 1.2f, StrokeCap.Round, alpha = g.alpha)
    }

    private companion object {
        const val TAU = (2 * PI).toFloat()

        /** Onde fica a linha do agora no desenho do Rio de notas. */
        const val NOW = 0.4f
    }
}
