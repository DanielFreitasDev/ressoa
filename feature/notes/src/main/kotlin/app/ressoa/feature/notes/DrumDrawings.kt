package app.ressoa.feature.notes

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** As doze peças de cada conjunto, de cima para baixo: as que se batem mais ficam embaixo, perto dos polegares. */
internal fun pieces(kit: Kit): List<Drum> = when (kit) {
    Kit.BRAZIL -> listOf(
        Drum.AGOGO_HIGH, Drum.AGOGO_LOW, Drum.TRIANGLE_OPEN, Drum.GUIRO, Drum.CUICA_HIGH, Drum.CUICA_LOW,
        Drum.CONGA_OPEN, Drum.CONGA_LOW, Drum.SURDO,
        Drum.TAMBORIM, Drum.TAMBOURINE, Drum.SHAKER,
    )
    Kit.ORCHESTRA -> listOf(
        Drum.CRASH, Drum.RIDE, Drum.TRIANGLE_OPEN, Drum.TAMBOURINE, Drum.TOM_HIGH, Drum.TOM_LOW, Drum.WOODBLOCK, Drum.GUIRO,
        Drum.KICK, Drum.SNARE,
        Drum.RIM, Drum.CLAVES,
    )
    Kit.TAMBORZAO -> listOf(
        Drum.SURDO, Drum.COWBELL, Drum.SHAKER, Drum.HAT_OPEN, Drum.CONGA_OPEN, Drum.CONGA_LOW, Drum.CONGA_MUTE, Drum.TAMBOURINE,
        Drum.KICK, Drum.SNARE,
        Drum.CLAP, Drum.HAT_CLOSED,
    )
    else -> listOf(
        Drum.CRASH, Drum.RIDE, Drum.COWBELL, Drum.HAT_OPEN, Drum.TOM_HIGH, Drum.TOM_MID, Drum.TOM_LOW, Drum.CLAP,
        Drum.KICK, Drum.SNARE, Drum.RIM,
        Drum.HAT_CLOSED,
    )
}

/**
 * A peça vista de cima, como quem está sentado à bateria. [reach] é o raio do lugar que ela tem, e [glow], de 0 a 1, o quanto ela ainda
 * balança da última batida.
 */
internal fun DrawScope.drawDrum(drum: Drum, center: Offset, reach: Float, ink: Color, body: Color, glow: Float) {
    val thin = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thick = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val soft = ink.copy(alpha = 0.55f)
    fun ring(share: Float, stroke: Stroke = thin, color: Color = ink) = drawCircle(color, reach * share, center, style = stroke)
    fun spots(count: Int, share: Float, size: Float, turn: Double = 0.0, color: Color = ink) = repeat(count) {
        val a = turn + 2 * PI * it / count
        drawCircle(color, reach * size, center + Offset((cos(a) * reach * share).toFloat(), (sin(a) * reach * share).toFloat()))
    }

    /** Tambor: aro, pele e tarraxas. */
    fun skin(size: Float, lugs: Int) {
        drawCircle(body, reach * size, center)
        ring(size, thick)
        ring(size - 0.12f, thin, soft)
        spots(lugs, size, 0.055f, PI / lugs)
    }

    /** Prato: sulcos finos e a cúpula no meio. O balanço o entorta um pouco. */
    fun plate(size: Float, grooves: Int) = rotate(glow * 9f, center) {
        val tilt = 1 - glow * 0.10f
        fun oval(share: Float, stroke: Stroke, color: Color) = drawOval(
            color, center - Offset(reach * share, reach * share * tilt), Size(reach * share * 2, reach * share * 2 * tilt), style = stroke,
        )
        drawCircle(body, reach * size, center)
        oval(size, thick, ink)
        repeat(grooves) { oval(size * (0.82f - 0.15f * it), thin, soft) }
        drawCircle(ink, reach * 0.11f, center)
    }

    fun bar(width: Float, height: Float, at: Offset = center, round: Float = 0.12f, stroke: Stroke = thick) {
        val box = Size(reach * width * 2, reach * height * 2)
        val corner = CornerRadius(reach * round)
        drawRoundRect(body, at - Offset(box.width / 2, box.height / 2), box, corner)
        drawRoundRect(ink, at - Offset(box.width / 2, box.height / 2), box, corner, style = stroke)
    }

    when (drum) {
        Drum.KICK, Drum.KICK_SOFT -> {
            skin(1f, 8)
            // O batedor no meio da pele.
            bar(0.16f, 0.24f, round = 0.1f)
        }
        Drum.SURDO, Drum.SURDO_MUTE -> {
            skin(0.96f, 10)
            ring(0.34f, thin, soft)
        }
        Drum.SNARE, Drum.SNARE_ALT -> {
            skin(0.80f, 8)
            // A esteira, que se vê através da pele.
            for (i in -2..2) {
                val y = center.y + i * reach * 0.09f
                drawLine(soft, Offset(center.x - reach * 0.46f, y), Offset(center.x + reach * 0.46f, y), 1.dp.toPx())
            }
        }
        Drum.RIM -> {
            skin(0.80f, 8)
            val tip = center + Offset(reach * 0.55f, -reach * 0.75f)
            drawLine(ink, center + Offset(-reach * 0.95f, reach * 0.35f), tip, 4.dp.toPx(), StrokeCap.Round)
        }
        Drum.TOM_HIGH -> skin(0.66f, 6)
        Drum.TOM_MID -> skin(0.78f, 6)
        Drum.TOM_LOW -> skin(0.92f, 8)
        Drum.CONGA_OPEN, Drum.CONGA_LOW, Drum.CONGA_MUTE -> {
            val size = if (drum == Drum.CONGA_LOW) 0.86f else 0.74f
            skin(size, 5)
            ring(size * 0.45f, if (drum == Drum.CONGA_MUTE) thick else thin, soft)
        }
        Drum.TAMBORIM -> skin(0.56f, 6)
        Drum.CUICA_HIGH, Drum.CUICA_LOW -> {
            skin(if (drum == Drum.CUICA_LOW) 0.84f else 0.70f, 6)
            // A vareta presa no meio da pele.
            drawCircle(ink, reach * 0.10f, center)
            drawLine(ink, center, center + Offset(reach * 0.62f, reach * 0.62f), 3.dp.toPx(), StrokeCap.Round)
        }
        Drum.TAMBOURINE -> {
            drawCircle(body, reach * 0.84f, center)
            ring(0.84f, thick)
            ring(0.62f, thin, soft)
            // Cinco pares de platinelas no aro.
            repeat(5) {
                rotate(72f * it + glow * 14f, center) { bar(0.17f, 0.06f, center - Offset(0f, reach * 0.73f), 0.06f, thin) }
            }
        }
        Drum.CRASH -> plate(1f, 3)
        Drum.RIDE -> plate(0.96f, 4)
        Drum.HAT_CLOSED, Drum.HAT_PEDAL -> {
            plate(0.72f, 2)
        }
        Drum.HAT_OPEN -> {
            // Os dois pratos separados.
            drawCircle(soft, reach * 0.72f, center + Offset(reach * 0.13f, reach * 0.13f), style = thin)
            plate(0.72f, 2)
        }
        Drum.CLAP -> {
            // Duas mãos que se encontram.
            for (side in listOf(-1f, 1f)) rotate(side * (24f - glow * 14f), center) {
                val palm = center + Offset(side * reach * (0.30f - glow * 0.10f), reach * 0.12f)
                bar(0.24f, 0.34f, palm, 0.16f)
                for (i in 0..3) {
                    val x = palm.x + (i - 1.5f) * reach * 0.125f
                    val long = if (i == 0 || i == 3) 0.60f else 0.72f
                    drawLine(ink, Offset(x, palm.y - reach * 0.36f), Offset(x, palm.y - reach * long), 3.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        Drum.COWBELL -> {
            val bell = Path().apply {
                moveTo(center.x - reach * 0.34f, center.y - reach * 0.66f)
                lineTo(center.x + reach * 0.34f, center.y - reach * 0.66f)
                lineTo(center.x + reach * 0.62f, center.y + reach * 0.62f)
                lineTo(center.x - reach * 0.62f, center.y + reach * 0.62f)
                close()
            }
            drawPath(bell, body)
            drawPath(bell, ink, style = thick)
            drawLine(soft, center + Offset(-reach * 0.52f, reach * 0.42f), center + Offset(reach * 0.52f, reach * 0.42f), 1.3.dp.toPx())
        }
        Drum.AGOGO_HIGH, Drum.AGOGO_LOW -> {
            // As duas campânulas na haste; a que toca é a cheia.
            for (side in listOf(-1f, 1f)) {
                val low = side > 0
                val size = if (low) 0.40f else 0.29f
                val at = center + Offset(side * reach * 0.42f, reach * 0.18f)
                val cone = Path().apply {
                    moveTo(at.x, at.y - reach * 0.75f)
                    lineTo(at.x + reach * size, at.y + reach * 0.45f)
                    lineTo(at.x - reach * size, at.y + reach * 0.45f)
                    close()
                }
                val sounds = low == (drum == Drum.AGOGO_LOW)
                drawPath(cone, if (sounds) ink.copy(alpha = 0.5f) else body)
                drawPath(cone, if (sounds) ink else soft, style = if (sounds) thick else thin)
            }
        }
        Drum.SHAKER -> {
            rotate(-24f + glow * 18f, center) {
                bar(0.86f, 0.32f, round = 0.32f)
                for (i in -3..3) {
                    drawCircle(soft, reach * 0.05f, center + Offset(i * reach * 0.21f, reach * if (i % 2 == 0) 0.10f else -0.10f))
                }
            }
        }
        Drum.GUIRO -> {
            rotate(-24f, center) {
                bar(0.92f, 0.30f, round = 0.28f)
                for (i in -4..4) {
                    val x = center.x + i * reach * 0.15f
                    drawLine(soft, Offset(x, center.y - reach * 0.20f), Offset(x, center.y + reach * 0.20f), 1.3.dp.toPx())
                }
            }
        }
        Drum.CLAVES -> {
            rotate(-32f, center) { bar(0.86f, 0.12f, center - Offset(0f, reach * 0.16f), 0.12f) }
            rotate(28f, center) { bar(0.86f, 0.12f, center + Offset(0f, reach * 0.16f), 0.12f) }
        }
        Drum.WOODBLOCK -> {
            bar(0.86f, 0.46f, round = 0.10f)
            bar(0.62f, 0.09f, center + Offset(0f, reach * 0.12f), 0.08f, thin)
        }
        Drum.TRIANGLE_OPEN, Drum.TRIANGLE_MUTE -> {
            rotate(glow * 10f, center - Offset(0f, reach * 0.8f)) {
                val side = Path().apply {
                    moveTo(center.x + reach * 0.42f, center.y + reach * 0.56f)
                    lineTo(center.x - reach * 0.78f, center.y + reach * 0.56f)
                    lineTo(center.x, center.y - reach * 0.76f)
                    lineTo(center.x + reach * 0.72f, center.y + reach * 0.44f)
                }
                drawPath(side, ink, style = Stroke(3.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
