package app.ressoa.feature.editor

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import app.ressoa.theory.Drum
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A peça vista de cima, em um traço só, dentro de um quadrado de lado [side] com o meio em [middle]. */
internal fun DrawScope.drawDrum(drum: Drum, middle: Offset, side: Float, color: Color) {
    val pen = DrumPen(this, middle, side / 24f, color)
    when (drum) {
        Drum.KICK -> pen.run { ring(10.4f); ring(8f, 0.9f); disc(3.4f) }
        Drum.KICK_SOFT -> pen.run { ring(10.4f); ring(8f, 0.9f); ring(3.4f) }
        Drum.SNARE -> pen.run { ring(9.4f); wires(3) }
        Drum.SNARE_ALT -> pen.run { ring(9.4f); ring(7f, 0.9f); wires(2) }
        Drum.RIM -> pen.run { ring(8.6f); line(-10.6f, 6.4f, 9.8f, -6.8f, 2.4f) }
        Drum.CLAP -> pen.run { hand(-3.2f, -16f); hand(3.2f, 16f) }
        Drum.TOM_LOW -> pen.run { ring(9.8f); lugs(9.8f, 8) }
        Drum.TOM_MID -> pen.run { ring(8f); lugs(8f, 6) }
        Drum.TOM_HIGH -> pen.run { ring(6.2f); lugs(6.2f, 6) }
        Drum.HAT_CLOSED -> pen.run { ring(9.2f); ring(5.6f, 0.9f); disc(1.8f) }
        Drum.HAT_OPEN -> pen.run { ring(8f, dx = -2.2f, dy = 1.6f); ring(8f, dx = 2.2f, dy = -1.6f); disc(1.6f) }
        Drum.HAT_PEDAL -> pen.run { ring(6.8f, dy = -3f); disc(1.6f, dy = -3f); line(-5f, 9.4f, 5f, 9.4f, 2.6f) }
        Drum.CRASH -> pen.run { ring(10.4f); disc(2f); rays(4.4f, 8f, 8) }
        Drum.RIDE -> pen.run { ring(10.4f); ring(7.4f, 0.9f); disc(3f) }
        Drum.TAMBOURINE -> pen.run { ring(9.4f); jingles(9.4f, 5) }
        Drum.TAMBORIM -> pen.run { ring(6.6f); line(3.4f, 4.6f, 10.4f, 10f, 1.6f) }
        Drum.COWBELL -> pen.run { shape(-4.4f, -8f, 4.4f, -8f, 7.6f, 8f, -7.6f, 8f); line(-2.4f, -10.4f, 2.4f, -10.4f, 1.8f) }
        Drum.AGOGO_HIGH -> pen.run { cone(-5f, 5.4f, filled = true); cone(5f, 7f, filled = false) }
        Drum.AGOGO_LOW -> pen.run { cone(-5f, 5.4f, filled = false); cone(5f, 7f, filled = true) }
        Drum.CONGA_OPEN -> pen.run { ring(9f, 3f) }
        Drum.CONGA_LOW -> pen.run { ring(9f, 3f); disc(2.4f) }
        Drum.CONGA_MUTE -> pen.run { ring(9f, 3f); line(-5f, 0f, 5f, 0f, 3.4f) }
        Drum.SHAKER -> pen.run { bar(-9.6f, -4.4f, 9.6f, 4.4f, 4.4f); disc(1.1f, dx = -5f); disc(1.1f, dy = -1f); disc(1.1f, dx = 5f) }
        Drum.GUIRO -> pen.run { bar(-10f, -4f, 10f, 4f, 4f); for (x in -2..2) line(x * 3f, -2.4f, x * 3f, 2.4f, 1.1f) }
        Drum.CLAVES -> pen.run { line(-8.4f, 6f, 8.4f, -6f, 3.4f); line(-8.4f, -6f, 8.4f, 6f, 3.4f) }
        Drum.WOODBLOCK -> pen.run { bar(-9.6f, -6f, 9.6f, 6f, 1.6f); line(-6f, 1.4f, 6f, 1.4f, 2.2f) }
        Drum.CUICA_LOW -> pen.run { ring(9f); disc(1.8f); line(0f, 0f, 0f, 10f, 1.4f) }
        Drum.CUICA_HIGH -> pen.run { ring(6.8f); disc(1.8f); line(0f, 0f, 0f, -10f, 1.4f) }
        Drum.TRIANGLE_OPEN -> pen.run { open(-9f, 7.4f, 0f, -8.6f, 9f, 7.4f, -5.4f, 7.4f) }
        Drum.TRIANGLE_MUTE -> pen.run { open(-9f, 7.4f, 0f, -8.6f, 9f, 7.4f, -5.4f, 7.4f); disc(2.4f, dy = 2.4f) }
        Drum.SURDO -> pen.run { ring(10.4f); ring(7.6f, 0.9f) }
        Drum.SURDO_MUTE -> pen.run { ring(10.4f); ring(7.6f, 0.9f); line(-4.4f, 0f, 4.4f, 0f, 3.4f) }
    }
}

/** Desenha em uma prancheta de 24 por 24, com o zero no meio. */
private class DrumPen(private val scope: DrawScope, private val o: Offset, private val u: Float, private val color: Color) {
    private fun at(x: Float, y: Float) = Offset(o.x + x * u, o.y + y * u)

    fun ring(radius: Float, width: Float = 1.7f, dx: Float = 0f, dy: Float = 0f) =
        scope.drawCircle(color, radius * u, at(dx, dy), style = Stroke(width * u))
    fun disc(radius: Float, dx: Float = 0f, dy: Float = 0f) = scope.drawCircle(color, radius * u, at(dx, dy))
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float) =
        scope.drawLine(color, at(x1, y1), at(x2, y2), width * u, StrokeCap.Round)

    fun bar(x1: Float, y1: Float, x2: Float, y2: Float, corner: Float) =
        scope.drawRoundRect(color, at(x1, y1), Size((x2 - x1) * u, (y2 - y1) * u), CornerRadius(corner * u), style = Stroke(1.7f * u))

    /** A esteira da caixa. */
    fun wires(count: Int) {
        for (i in 0 until count) (i - (count - 1) / 2f).let { line(-4.6f, it * 3f, 4.6f, it * 3f, 1.1f) }
    }

    private inline fun around(count: Int, each: (Float, Float) -> Unit) {
        for (i in 0 until count) (2 * PI * (i + 0.5) / count).let { each(cos(it).toFloat(), sin(it).toFloat()) }
    }

    /** Os parafusos em volta do aro. */
    fun lugs(radius: Float, count: Int) = rays(radius + 0.6f, radius + 1.6f, count, 2f)
    fun rays(from: Float, to: Float, count: Int, width: Float = 0.9f) =
        around(count) { x, y -> line(x * from, y * from, x * to, y * to, width) }
    fun jingles(radius: Float, count: Int) = around(count) { x, y -> scope.drawCircle(color, 2.1f * u, at(x * radius, y * radius)) }

    /** Uma mão aberta, resumida à palma e aos dedos juntos. */
    fun hand(dx: Float, degrees: Float) = scope.drawContext.run {
        canvas.save()
        val pivot = at(dx, 6f)
        canvas.translate(pivot.x, pivot.y)
        canvas.rotate(degrees)
        canvas.translate(-pivot.x, -pivot.y)
        bar(dx - 3f, -9.6f, dx + 3f, 7.6f, 3f)
        canvas.restore()
    }

    fun cone(dx: Float, half: Float, filled: Boolean) {
        val path = Path().apply {
            at(dx, -half).let { moveTo(it.x, it.y) }
            at(dx + half * 0.68f, half).let { lineTo(it.x, it.y) }
            at(dx - half * 0.68f, half).let { lineTo(it.x, it.y) }
            close()
        }
        if (filled) scope.drawPath(path, color)
        scope.drawPath(path, color, style = joined)
    }

    fun shape(vararg points: Float) = scope.drawPath(path(points).apply { close() }, color, style = joined)
    fun open(vararg points: Float) = scope.drawPath(path(points), color, style = joined)

    private val joined get() = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

    private fun path(points: FloatArray) = Path().apply {
        for (i in points.indices step 2) at(points[i], points[i + 1]).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
    }
}
