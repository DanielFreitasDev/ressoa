package app.ressoa.feature.speaker

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import app.ressoa.data.CurvePoint
import app.ressoa.design.Material
import app.ressoa.design.Ressoa
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** A instrução de achar o ponto: a caixinha de frente, com a tela de tecido em grãos, e o celular deitado em cima dela. */
@Composable
internal fun PhoneOnSpeaker(modifier: Modifier = Modifier, phone: Boolean = true) {
    val m = Ressoa.material
    Spacer(
        modifier.drawWithCache {
            // Baixo, tudo encolhe junto e desce, para a seta caber em cima do celular em vez de sair do desenho.
            val room = if (phone) (size.height - 34.dp.toPx()) / 0.434f else size.height * 1.9f
            val wide = min(min(size.width * 0.74f, 340.dp.toPx()), min(size.height * 1.9f, room)).coerceAtLeast(0f)
            val tall = wide * 0.40f
            val left = (size.width - wide) / 2
            val middle = (size.height - tall) / 2 + (if (phone) wide * 0.05f else 0f)
            val top = if (phone) max(middle, min(size.height - tall - 6.dp.toPx(), wide * 0.034f + 49.dp.toPx())) else middle
            val round = tall * 0.44f
            val cloth = cloth(left, top, wide, tall, round, 5.2.dp.toPx())
            onDrawBehind {
                val line = Stroke(2.dp.toPx())
                drawPoints(cloth, PointMode.Points, lerp(m.plate, m.resting, 0.75f), 1.7.dp.toPx(), StrokeCap.Round)
                drawRoundRect(m.resting, Offset(left, top), Size(wide, tall), CornerRadius(round), style = line)
                // Os pés, para se ver que ela está de pé na mesa.
                for (side in listOf(0.24f, 0.76f)) {
                    val foot = Offset(left + wide * side, top + tall + 3.dp.toPx())
                    drawLine(m.resting, foot - Offset(wide * 0.05f, 0f), foot + Offset(wide * 0.05f, 0f), 3.dp.toPx(), StrokeCap.Round)
                }
                if (phone) phone(m, left + wide * 0.17f, top - 1.dp.toPx(), wide * 0.66f)
            }
        },
    )
}

/** Furos do tecido em fileiras desencontradas, só os que caem dentro da forma. */
private fun cloth(left: Float, top: Float, wide: Float, tall: Float, round: Float, gap: Float): List<Offset> = buildList {
    val margin = gap * 1.6f
    var row = 0
    var y = top + margin
    while (y < top + tall - margin / 2) {
        var x = left + margin + if (row % 2 == 0) 0f else gap / 2
        while (x < left + wide - margin / 2) {
            val dx = max(max(left + round - x, x - (left + wide - round)), 0f)
            val dy = max(max(top + round - y, y - (top + tall - round)), 0f)
            if (dx * dx + dy * dy < (round - margin).pow(2)) add(Offset(x, y))
            x += gap
        }
        y += gap * 0.87f
        row++
    }
}

/** O celular visto de lado: uma lâmina com a câmera aparecendo embaixo e a tela para cima. */
private fun DrawScope.phone(m: Material, left: Float, floor: Float, wide: Float) {
    val thick = wide * 0.052f
    val corner = CornerRadius(thick * 0.42f)
    val at = Offset(left, floor - thick - 2.dp.toPx())
    drawRoundRect(lerp(m.plate, m.grain, 0.16f), at, Size(wide, thick), corner)
    drawRoundRect(m.grain, at, Size(wide, thick), corner, style = Stroke(2.dp.toPx()))
    drawLine(m.grain, at + Offset(wide * 0.62f, thick / 2), at + Offset(wide * 0.76f, thick / 2), 1.6.dp.toPx(), StrokeCap.Round)
    // A seta que pousa o celular.
    val x = left + wide / 2
    val tip = at.y - 12.dp.toPx()
    val head = 7.dp.toPx()
    val shaft = min(34.dp.toPx(), tip - 1.dp.toPx())
    if (shaft < head * 1.5f) return
    drawLine(m.resting, Offset(x, tip - shaft), Offset(x, tip), 2.dp.toPx(), StrokeCap.Round)
    drawLine(m.resting, Offset(x - head, tip - head), Offset(x, tip), 2.dp.toPx(), StrokeCap.Round)
    drawLine(m.resting, Offset(x + head, tip - head), Offset(x, tip), 2.dp.toPx(), StrokeCap.Round)
}

/** O relevo de uma caixinha guardada, em miniatura: é o retrato dela na lista. */
@Composable
internal fun TinyRelief(curve: List<CurvePoint>, spotHz: Float?, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    Spacer(
        modifier.drawWithCache {
            val line = 1.6.dp.toPx()
            val top = curve.maxOfOrNull { it.level }?.takeIf { it > 0 } ?: 1f
            val bars = 22
            val gap = size.width / bars
            fun height(place: Float) = curve.getOrNull((place * (curve.size - 1)).toInt())?.let { it.level / top } ?: 0f
            onDrawBehind {
                for (i in 0 until bars) {
                    val x = gap * (i + 0.5f)
                    val y = (size.height - line) * (1 - 0.94f * height((i + 0.5f) / bars)) + line
                    drawLine(m.resting, Offset(x, size.height - line), Offset(x, y), line, StrokeCap.Round)
                }
                if (spotHz != null) {
                    val x = size.width * Tremor.place(spotHz.toDouble()).coerceIn(0f, 1f)
                    drawLine(m.grain, Offset(x, size.height - line), Offset(x, line), line * 1.5f, StrokeCap.Round)
                }
            }
        },
    )
}

/**
 * A palma que se vê: uma bola que cai e bate na placa no instante do som, com um clarão curto. Com efeitos reduzidos, só a bola se
 * mexe. [since] diz há quantos segundos a última palma chegou ao ouvido.
 */
@Composable
internal fun ClapPlate(since: (Long) -> Float, on: Boolean, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val reduced = Ressoa.reduced
    val burst = remember { Burst() }
    var frame by remember { mutableIntStateOf(0) }
    var age by remember { mutableIntStateOf(IDLE) }
    LaunchedEffect(on) {
        while (on) withFrameNanos { now ->
            age = since(now).let { if (it.isInfinite()) IDLE else (it * 1000).toInt() }
            frame++
        }
        age = IDLE
    }
    Spacer(
        modifier.drawBehind {
            frame
            val seconds = age / 1000f
            val floor = size.height * 0.86f
            val flash = if (reduced || age == IDLE) 0f else (1f - seconds / FLASH_SECONDS).coerceIn(0f, 1f).pow(2)
            // A placa inteira troca de cor: branco sobre o alumínio claro quase não se veria.
            if (flash > 0f) drawRect(m.grain.copy(alpha = 0.9f * flash))
            val ink = if (flash > 0.4f) m.plate else m.grain
            drawLine(ink, Offset(size.width * 0.12f, floor), Offset(size.width * 0.88f, floor), 3.dp.toPx(), StrokeCap.Round)
            if (!reduced && age != IDLE) burst.draw(this, seconds, floor, ink)
            val radius = min(15.dp.toPx(), size.height * 0.07f)
            val swing = if (age == IDLE) 0.5f else (seconds / PERIOD).coerceIn(0f, 1f)
            val lift = (floor - radius * 4) * 4 * swing * (1 - swing)
            drawCircle(ink, radius, Offset(size.width / 2, floor - 1.5.dp.toPx() - radius - lift))
        },
    )
}

/** Grãos que saltam da placa com a batida e caem de volta. */
private class Burst {
    private val random = Random(5)
    private val angle = FloatArray(GRAINS) { (0.12f + 0.76f * random.nextFloat()) * PI.toFloat() }
    private val speed = FloatArray(GRAINS) { 0.35f + 0.65f * random.nextFloat() }

    fun draw(scope: DrawScope, seconds: Float, floor: Float, color: Color) = with(scope) {
        val reach = 230.dp.toPx()
        for (i in 0 until GRAINS) {
            val x = size.width / 2 + cos(angle[i]) * speed[i] * reach * seconds
            val y = floor - 3.dp.toPx() - (sin(angle[i]) * speed[i] * reach * 1.5f * seconds - 420.dp.toPx() * seconds * seconds)
            if (y < floor) drawCircle(color, 1.4.dp.toPx(), Offset(x, y))
        }
    }

    private companion object {
        const val GRAINS = 90
    }
}

private const val IDLE = Int.MAX_VALUE
private const val PERIOD = Claps.PERIOD_MILLIS / 1000f

/** Um clarão curto marca o instante melhor que um longo. Com uma palma por segundo, fica bem abaixo de três por segundo. */
private const val FLASH_SECONDS = 0.16f
