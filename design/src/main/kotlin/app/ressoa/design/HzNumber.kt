package app.ressoa.design

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt

/**
 * O número de Hz. No grave ele fica largo e pesado; no agudo, estreito e fino. Os algarismos têm todos a mesma largura, então
 * o número não treme enquanto muda.
 *
 * [onWidth] recebe a largura desenhada, em pixels, sempre que ela muda: quem está em volta se ajeita sem medir a tela de novo.
 */
@Composable
fun HzNumber(
    text: () -> String, hz: () -> Double, color: State<Color>, unit: Color, modifier: Modifier = Modifier, height: Dp = 84.dp,
    onWidth: (Float) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val faces = remember(context) { FlexFaces(requireNotNull(ResourcesCompat.getFont(context, R.font.roboto_flex))) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG) }
    val unitPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG) }
    val reported = remember { floatArrayOf(-1f) }
    Spacer(
        modifier.fillMaxWidth().height(height).drawBehind {
            val value = text()
            val body = (log2(hz().coerceIn(16.0, 20_000.0) / 16.0) / log2(20_000.0 / 16.0)).toFloat()
            paint.typeface = faces.at(body)
            unitPaint.typeface = faces.at(0.42f)
            unitPaint.textSize = with(density) { 22.dp.toPx() }
            unitPaint.color = unit.toArgb()
            paint.color = color.value.toArgb()
            paint.letterSpacing = -0.025f
            val gap = with(density) { 8.dp.toPx() }
            val room = size.width - unitPaint.measureText("Hz") - gap
            paint.textSize = size.height * 1.18f
            val wide = paint.measureText(value)
            if (wide > room) paint.textSize *= room / wide
            val baseline = size.height * 0.5f + 0.355f * paint.textSize
            drawIntoCanvas {
                it.nativeCanvas.drawText(value, -paint.textSize * 0.035f, baseline, paint)
                it.nativeCanvas.drawText("Hz", paint.measureText(value) + gap, baseline, unitPaint)
            }
            val used = paint.measureText(value) + gap + unitPaint.measureText("Hz")
            if (abs(used - reported[0]) > 2f) {
                reported[0] = used
                onWidth(used)
            }
        },
    )
}

/**
 * Corpos da Roboto Flex, do mais largo ao mais estreito. Criar um corpo novo custa caro para se fazer a cada quadro, então são
 * poucos degraus, pequenos o bastante para o olho não perceber, criados uma vez cada.
 */
internal class FlexFaces(private val base: Typeface) {
    private val made = arrayOfNulls<Typeface>(STEPS + 1)

    fun at(body: Float): Typeface {
        val step = (body.coerceIn(0f, 1f) * STEPS).roundToInt()
        return made[step] ?: build(step / STEPS.toFloat()).also { made[step] = it }
    }

    private fun build(t: Float): Typeface {
        val paint = Paint()
        paint.typeface = base
        val width = 151f + (38f - 151f) * t
        val weight = 880f + (330f - 880f) * t
        paint.setFontVariationSettings("'wdth' $width, 'wght' $weight, 'opsz' 120")
        return paint.typeface
    }

    private companion object {
        const val STEPS = 72
    }
}
