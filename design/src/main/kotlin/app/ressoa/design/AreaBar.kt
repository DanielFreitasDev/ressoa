package app.ressoa.design

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.StageEdge
import app.ressoa.visual.android.stageClear

data class AreaTab(val label: String, val icon: ImageVector)

/** O que o app toma da janela em volta de cada área: o alto e a barra das áreas, embaixo ou de lado. */
object ShellSizes {
    val top = 52.dp
    val bottom = 58.dp
    val side = 84.dp
}

/**
 * As áreas do app, gravadas na placa. O marcador corre de uma para outra com mola e toma a cor da nota que está soando.
 */
@Composable
fun AreaBar(
    tabs: List<AreaTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    accent: State<Color>,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
) {
    val m = Ressoa.material
    val at by animateFloatAsState(
        selected.toFloat(), spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "marcador",
    )
    val content: @Composable (Modifier, TextStyle) -> Unit = { cell, letter ->
        tabs.forEachIndexed { i, tab ->
            val on = i == selected
            Column(
                cell.selectable(on, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 44.dp), role = Role.Tab) {
                    onSelect(i)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(tab.icon, null, Modifier.size(24.dp), tint = if (on) m.grain else m.resting)
                Text(
                    tab.label, Modifier.padding(top = 3.dp), if (on) m.grain else m.resting,
                    style = letter, maxLines = 1, softWrap = false,
                )
            }
        }
    }
    val labels = tabs.map { it.label }
    if (vertical) {
        Column(
            modifier
                // De lado, ela fica por cima do palco, e a areia passaria por trás dos nomes.
                .stageClear(LocalStage.current, StageEdge.START, StageEdge.TOP, StageEdge.BOTTOM)
                .width(ShellSizes.side)
                .fillMaxHeight()
                .selectableGroup()
                .drawBehind {
                    val step = size.height / tabs.size
                    val y = step * (at + 0.5f)
                    drawLine(
                        accent.value, Offset(2.dp.toPx(), y - 14.dp.toPx()), Offset(2.dp.toPx(), y + 14.dp.toPx()),
                        3.dp.toPx(), StrokeCap.Round,
                    )
                },
        ) { content(Modifier.weight(1f).fillMaxWidth(), letterFor(labels, ShellSizes.side - SIDE * 2)) }
    } else {
        BoxWithConstraints(modifier.fillMaxWidth().height(ShellSizes.bottom)) {
            val letter = letterFor(labels, maxWidth / tabs.size - SIDE * 2)
            Row(
                Modifier.fillMaxSize().selectableGroup().drawBehind {
                    engravedLine(m, 0f)
                    val step = size.width / tabs.size
                    val x = step * (at + 0.5f)
                    drawLine(
                        accent.value, Offset(x - 16.dp.toPx(), 1.5.dp.toPx()), Offset(x + 16.dp.toPx(), 1.5.dp.toPx()),
                        3.dp.toPx(), StrokeCap.Round,
                    )
                },
                verticalAlignment = Alignment.CenterVertically,
            ) { content(Modifier.weight(1f).fillMaxHeight(), letter) }
        }
    }
}

private val SIDE = 3.dp

/** A mesma letra para todos os nomes: a mais larga em que o maior deles cabe em [room]. Só encolhe se nem a mais estreita couber. */
@Composable
private fun letterFor(labels: List<String>, room: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, room, density, measurer) {
        val most = with(density) { room.toPx() }
        fun widest(cut: TextStyle) = labels.maxOf { measurer.measure(it, cut, maxLines = 1, softWrap = false).size.width }
        RessoaType.labelCuts.firstOrNull { widest(it) <= most }
            ?: RessoaType.labelCuts.last().let { it.copy(fontSize = it.fontSize * (most / widest(it))) }
    }
}
