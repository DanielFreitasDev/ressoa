package app.ressoa.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import app.ressoa.data.ThemeSetting
import app.ressoa.design.Material
import app.ressoa.design.Ressoa
import app.ressoa.visual.StageTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random

private val light = Material(StageTheme.LIGHT)
private val dark = Material(StageTheme.DARK)

/** Plaquinha de um tema, com a figura de areia que uma placa quadrada faz ao vibrar. O tema do sistema é metade de cada. */
@Composable
internal fun SandPlate(theme: ThemeSetting, selected: Boolean, modifier: Modifier = Modifier) {
    val here = Ressoa.material
    Spacer(
        modifier.drawWithCache {
            val grains = grains(size)
            val half = Path().apply {
                moveTo(size.width * 0.62f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(size.width * 0.38f, size.height)
                close()
            }
            val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(7.dp.toPx()))) }
            onDrawBehind {
                clipPath(shape) {
                    plate(if (theme == ThemeSetting.DARK) dark else light, grains)
                    if (theme == ThemeSetting.SYSTEM) clipPath(half) { plate(dark, grains) }
                }
                val line = if (selected) 2.5.dp.toPx() else 1.dp.toPx()
                drawPath(shape, if (selected) here.grain else here.outline, style = Stroke(line))
            }
        },
    )
}

private fun DrawScope.plate(m: Material, grains: List<Offset>) {
    drawRect(Brush.verticalGradient(listOf(lerp(m.plate, Color.White, if (m.isDark) 0.05f else 0.35f), m.plate)))
    drawPoints(grains, PointMode.Points, m.grain, 1.3.dp.toPx(), StrokeCap.Round)
}

/** Areia parada nas linhas em que a placa não se move, na conta de Chladni para os modos 3 e 5. */
private fun grains(size: Size): List<Offset> {
    val random = Random(7)
    val side = maxOf(size.width, size.height)
    return buildList {
        while (this.size < 620) {
            val x = random.nextFloat() * size.width
            val y = random.nextFloat() * size.height
            val a = (x - size.width / 2) / side + 0.5f
            val b = (y - size.height / 2) / side + 0.5f
            val move = cos(3 * PI * a) * cos(5 * PI * b) - cos(5 * PI * a) * cos(3 * PI * b)
            if (abs(move) < 0.10 * (0.4 + random.nextFloat())) add(Offset(x, y))
        }
    }
}
