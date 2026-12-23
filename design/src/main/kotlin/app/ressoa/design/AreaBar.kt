package app.ressoa.design

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class AreaTab(val label: String, val icon: ImageVector)

/**
 * As áreas do app, gravadas na placa. O marcador corre de uma para outra com mola e toma a cor da nota que está soando.
 */
@Composable
fun AreaBar(tabs: List<AreaTab>, selected: Int, onSelect: (Int) -> Unit, accent: State<Color>, modifier: Modifier = Modifier, vertical: Boolean = false) {
    val m = Ressoa.material
    val at by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "marcador")
    val content: @Composable (Modifier) -> Unit = { cell ->
        tabs.forEachIndexed { i, tab ->
            val on = i == selected
            Column(
                cell.selectable(on, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 44.dp), role = Role.Tab) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(tab.icon, null, Modifier.size(24.dp), tint = if (on) m.grain else m.resting)
                Text(
                    tab.label, style = RessoaType.material.labelSmall, color = if (on) m.grain else m.resting,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
    if (vertical) {
        Column(
            modifier.width(84.dp).fillMaxHeight().selectableGroup().drawBehind {
                val step = size.height / tabs.size
                val y = step * (at + 0.5f)
                drawLine(accent.value, Offset(2.dp.toPx(), y - 14.dp.toPx()), Offset(2.dp.toPx(), y + 14.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            },
        ) { content(Modifier.weight(1f).fillMaxWidth()) }
    } else {
        Row(
            modifier.fillMaxWidth().height(62.dp).selectableGroup().drawBehind {
                engravedLine(m, 0f)
                val step = size.width / tabs.size
                val x = step * (at + 0.5f)
                drawLine(accent.value, Offset(x - 16.dp.toPx(), 1.5.dp.toPx()), Offset(x + 16.dp.toPx(), 1.5.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) { content(Modifier.weight(1f).fillMaxHeight()) }
    }
}
