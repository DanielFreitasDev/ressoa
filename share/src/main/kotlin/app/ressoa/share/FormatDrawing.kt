package app.ressoa.share

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.ressoa.design.Material
import app.ressoa.design.Outline
import app.ressoa.design.Ressoa
import app.ressoa.theory.Song
import app.ressoa.visual.StarMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** O que cada formato guarda desta música, pronto para desenhar. Calcule uma vez por música. */
@Immutable
internal class SongShapes(song: Song) {
    val melody = Outline.of(song, bars = 4)

    /** Força do som ao longo da música, de 0 a 1. */
    val strength: FloatArray = FloatArray(FINE).also { out ->
        val step = maxOf(song.lengthTicks, 1).toFloat() / FINE
        for (track in song.tracks) for (note in track.notes) {
            for (i in (note.start / step).toInt()..((note.end - 1) / step).toInt()) if (i in out.indices) out[i] += note.velocity.toFloat()
        }
        val top = out.max().coerceAtLeast(1f)
        for (i in out.indices) out[i] /= top
    }

    /** Areia nas linhas em que a placa não se move, com os modos do tom da música: cada tom tem a figura dele. */
    val sand: List<Offset> = run {
        val random = Random(song.key.tonic)
        val a = 1 + song.key.tonic % 2
        val b = a + 1 + song.key.tonic % 3
        buildList {
            while (size < GRAINS) {
                val x = random.nextDouble()
                val y = random.nextDouble()
                val move = cos(a * PI * x) * cos(b * PI * y * TALL) - cos(b * PI * x) * cos(a * PI * y * TALL)
                if (abs(move) < 0.11) add(Offset(x.toFloat(), y.toFloat()))
            }
        }
    }

    companion object {
        const val FINE = 24
        const val GRAINS = 230

        /** Um celular em pé. */
        const val TALL = 16.0 / 9.0
    }
}

/** O desenho de um formato, feito com a própria música: é por ele que se escolhe. */
@Composable
internal fun FormatDrawing(format: ShareFormat, shapes: SongShapes, stars: StarMap?, selected: Boolean, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val ink = if (selected) m.grain else m.resting
    Spacer(
        modifier.drawWithCache {
            onDrawBehind {
                when (format) {
                    ShareFormat.AUDIO -> wave(shapes.strength, 12, 2.6.dp.toPx(), ink)
                    ShareFormat.WAV -> wave(shapes.strength, SongShapes.FINE, 1.2.dp.toPx(), ink)
                    ShareFormat.VIDEO -> phone(shapes.sand, m, ink)
                    ShareFormat.PICTURE -> if (stars != null && !stars.isBare) sky(stars, ink, 0.6.dp.toPx(), 0.5.dp.toPx()) { ink }
                    ShareFormat.MIDI -> roll(shapes.melody, m, ink)
                    ShareFormat.RESSOA -> ring(shapes.melody, m, ink)
                }
            }
        },
    )
}

private fun DrawScope.wave(strength: FloatArray, count: Int, line: Float, ink: Color) {
    val each = strength.size / count
    for (i in 0 until count) {
        var top = 0f
        for (k in i * each until (i + 1) * each) top = maxOf(top, strength[k])
        val x = line / 2 + i * (size.width - line) / (count - 1)
        val half = maxOf((size.height - line) / 2 * (0.10f + 0.90f * top), 0.1f)
        drawLine(ink, Offset(x, center.y - half), Offset(x, center.y + half), line, StrokeCap.Round)
    }
}

private fun DrawScope.phone(sand: List<Offset>, m: Material, ink: Color) {
    val wide = size.height * 9 / 16
    val left = center.x - wide / 2
    val line = 1.2.dp.toPx()
    drawRoundRect(m.groove, Offset(left, 0f), Size(wide, size.height), CornerRadius(3.dp.toPx()))
    val body = Size(wide - line, size.height - line)
    drawRoundRect(ink, Offset(left + line / 2, line / 2), body, CornerRadius(3.dp.toPx()), style = Stroke(line))
    val room = 3.dp.toPx()
    val grains = sand.map { Offset(left + room + it.x * (wide - 2 * room), room + it.y * (size.height - 2 * room)) }
    // No tema claro, o sulco é cinza-médio: a limalha escura aparece do mesmo jeito.
    drawPoints(grains, PointMode.Points, ink, 1.1.dp.toPx(), StrokeCap.Round)
}

/** A constelação da música, do tamanho que couber. [least] é o raio da menor estrela. */
internal fun DrawScope.sky(stars: StarMap, thread: Color, least: Float, line: Float, star: (Int) -> Color) {
    val scale = minOf((size.width / 2 - 4 * least) / stars.halfWidth, (size.height / 2 - 4 * least) / stars.halfHeight)
    fun at(i: Int) = Offset(center.x + stars.x[i] * scale, center.y + stars.y[i] * scale)
    for (k in stars.from.indices) drawLine(thread.copy(alpha = 0.5f), at(stars.from[k]), at(stars.to[k]), line)
    for (i in 0 until stars.size) drawCircle(star(i), least * (1 + 2.6f * stars.light[i] * stars.light[i]), at(i))
}

/** A grade de um editor de notas, com a melodia em blocos. */
private fun DrawScope.roll(melody: Outline, m: Material, ink: Color) {
    val line = 1.dp.toPx()
    for (i in 0..4) {
        val x = line / 2 + i * (size.width - line) / 4
        drawLine(m.outline, Offset(x, 0f), Offset(x, size.height), line)
    }
    val block = size.height / ROWS
    val least = if (melody.beat) line * 3 else line
    for (i in 0 until melody.size) {
        val from = melody.from[i] * size.width
        val to = maxOf(melody.to[i] * size.width - line, from + least)
        drawRect(ink, Offset(from, melody.height(i) * (size.height - block)), Size(to - from, block * 0.86f))
    }
}

/** A melodia enrolada em um disco: a música inteira, que continua viva em outro Ressoa. */
private fun DrawScope.ring(melody: Outline, m: Material, ink: Color) {
    val outer = size.minDimension / 2
    val line = 1.dp.toPx()
    drawCircle(m.outline, outer - line / 2, style = Stroke(line))
    drawCircle(ink, 1.6.dp.toPx())
    val thick = 2.2.dp.toPx()
    for (i in 0 until melody.size) {
        val radius = outer * (0.88f - 0.52f * melody.height(i))
        val from = melody.from[i] * 360f - 90f
        val sweep = maxOf((melody.to[i] - melody.from[i]) * 360f - 8f, 1f)
        if (sweep <= 1f) {
            val angle = from / 180f * PI.toFloat()
            drawCircle(ink, thick / 2, center + Offset(cos(angle), sin(angle)) * radius)
        } else {
            val corner = center - Offset(radius, radius)
            drawArc(ink, from, sweep, false, corner, Size(radius * 2, radius * 2), style = Stroke(thick, cap = StrokeCap.Round))
        }
    }
}

/** De 0, a nota mais aguda, a 1, a mais grave. */
private fun Outline.height(i: Int): Float {
    val low = midi.min()
    val high = midi.max()
    return if (high == low) 0.5f else (high - midi[i]).toFloat() / (high - low)
}

private const val ROWS = 7
