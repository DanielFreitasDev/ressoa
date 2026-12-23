package app.ressoa.design

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Rolagem de uma faixa que anda sozinha até deixar a casa escolhida à vista, com espaço para uma vizinha de cada lado. */
@Stable
class StripScroll internal constructor(val state: ScrollState) {
    private val places = HashMap<Any, Rect>()

    internal fun place(key: Any, bounds: Rect) {
        places[key] = bounds
    }

    internal suspend fun show(key: Any) {
        withFrameNanos { } // no primeiro quadro as casas ainda não foram medidas
        val place = places[key] ?: return
        val view = state.viewportSize
        if (place.left - place.width < state.value || place.right + place.width > state.value + view) {
            state.animateScrollTo((place.center.x - view / 2).toInt().coerceAtLeast(0))
        }
    }
}

@Composable
fun rememberStripScroll(selected: Any?): StripScroll {
    val state = rememberScrollState()
    val strip = remember(state) { StripScroll(state) }
    LaunchedEffect(selected) { if (selected != null) strip.show(selected) }
    return strip
}

/** Diz à faixa onde fica a casa [key], a mesma chave que ela recebe como escolhida. */
fun Modifier.stripPlace(strip: StripScroll, key: Any): Modifier = onGloballyPositioned { strip.place(key, it.boundsInParent()) }

/**
 * Abas gravadas na placa: só palavras, com um risco embaixo da escolhida que corre de uma para outra. Quando não cabem, as letras se
 * estreitam; se ainda assim faltar lugar, a fileira rola e some na beirada da placa, a [margin] do texto.
 */
@Composable
fun PlateTabs(
    labels: List<String>, selected: Int, onSelect: (Int) -> Unit, accent: () -> Color, modifier: Modifier = Modifier, height: Dp = 40.dp, margin: Dp = 20.dp,
) {
    val m = Ressoa.material
    val bounds = remember(labels.size) { mutableStateListOf<Rect>().apply { repeat(labels.size) { add(Rect.Zero) } } }
    val motion = spring<Float>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
    val left by animateFloatAsState(bounds.getOrElse(selected) { Rect.Zero }.left, motion, label = "esquerda")
    val right by animateFloatAsState(bounds.getOrElse(selected) { Rect.Zero }.right, motion, label = "direita")
    val strip = rememberStripScroll(selected)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        val room = with(LocalDensity.current) { (maxWidth - margin * 2 - (TAB_SIDE * 2 + TAB_GAP) * labels.size).toPx() }
        val snug = remember(labels, room, measurer) {
            RessoaType.tabCuts.firstOrNull { cut -> labels.sumOf { measurer.measure(it, cut, maxLines = 1).size.width } <= room }
        }
        Row(
            Modifier
                .horizontalScroll(strip.state)
                .widthIn(min = maxWidth)
                .padding(horizontal = margin)
                .fillMaxHeight()
                .selectableGroup()
                .drawBehind {
                    val y = size.height - 1.5.dp.toPx()
                    engravedLine(m, y)
                    if (right > left) drawLine(accent(), Offset(left, y), Offset(right, y), 3.dp.toPx(), StrokeCap.Round)
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                Box(
                    Modifier
                        .padding(end = if (i == labels.lastIndex) 0.dp else if (snug != null) TAB_GAP else TAB_GAP * 2)
                        .fillMaxHeight()
                        .stripPlace(strip, i)
                        .onGloballyPositioned { bounds[i] = it.boundsInParent() }
                        .selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(i) }
                        .padding(horizontal = TAB_SIDE),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = snug ?: RessoaType.tabCuts.first(), color = if (on) m.grain else m.resting, maxLines = 1)
                }
            }
        }
    }
}

private val TAB_SIDE = 4.dp
private val TAB_GAP = 7.dp

/** Uma casa das faixas roláveis: desenho em cima, nome embaixo. Alarga se o nome precisar. */
@Composable
fun StripCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 72.dp,
    role: Role = Role.RadioButton,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    drawing: @Composable () -> Unit,
) {
    val m = Ressoa.material
    Column(
        modifier
            .widthIn(min = width)
            .fillMaxHeight()
            .semantics { this.selected = selected }
            .combinedClickable(
                remember { MutableInteractionSource() }, indication = null, role = role,
                onLongClick = onLongClick, onLongClickLabel = onLongClickLabel, onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        drawing()
        FitText(label, RessoaType.tiny, if (selected) m.grain else m.resting, Modifier.padding(top = 4.dp, start = 5.dp, end = 5.dp))
    }
}
