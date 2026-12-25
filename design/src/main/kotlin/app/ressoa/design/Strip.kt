package app.ressoa.design

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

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

/** [count] é quantas casas há: quando uma entra ou sai, a escolhida muda de lugar. */
@Composable
fun rememberStripScroll(selected: Any?, count: Int = 0): StripScroll {
    val state = rememberScrollState()
    val strip = remember(state) { StripScroll(state) }
    LaunchedEffect(selected, count) { if (selected != null) strip.show(selected) }
    return strip
}

/** A faixa rola de lado e some aos poucos na beirada em que continua. */
fun Modifier.stripScroll(strip: StripScroll): Modifier = sideEdges(strip.state).horizontalScroll(strip.state)

/** Diz à faixa onde fica a casa [key], a mesma chave que ela recebe como escolhida. */
fun Modifier.stripPlace(strip: StripScroll, key: Any): Modifier = onGloballyPositioned { strip.place(key, it.boundsInParent()) }

/** O que continua valendo com a aba fechada: [count] grãos pousam debaixo do nome dela, e o leitor de tela diz [spoken]. */
@Immutable
data class TabMark(val count: Int, val spoken: String)

/** A marca de uma aba em que a pessoa mudou [count] coisas, ou nula se ela está como veio. */
@Composable
fun tabMark(count: Int): TabMark? =
    if (count > 0) TabMark(count, pluralStringResource(R.plurals.tab_changes, count, count)) else null

/**
 * Abas gravadas na placa: só palavras, com um risco embaixo da escolhida que corre de uma para outra. Quando não cabem, as letras se
 * estreitam; se ainda assim faltar lugar, a fileira rola e some na beirada da placa, a [margin] do texto. Em [marks], na ordem das abas,
 * vai o que cada uma tem ligado: sem isso, o que muda o som sumiria da vista ao trocar de aba. [group] é o nome da fileira para o leitor
 * de tela, quando as palavras dela não bastam.
 */
@Composable
fun PlateTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    accent: () -> Color,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    margin: Dp = 20.dp,
    marks: List<TabMark?> = emptyList(),
    group: String? = null,
) {
    val m = Ressoa.material
    // Cada aba vale pelo nome, e não pelo lugar: quando outra entra ou sai, a escolhida segue a mesma para o risco e para o leitor de tela.
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    val chosen = labels.getOrNull(selected)
    val line = bounds[chosen] ?: Rect.Zero
    val motion = spring<Float>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
    val left by animateFloatAsState(line.left, motion, label = "esquerda")
    val right by animateFloatAsState(line.right, motion, label = "direita")
    val strip = rememberStripScroll(chosen, labels.size)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth().height(height).sideEdges(strip.state)) {
        val density = LocalDensity.current
        val fit = remember(labels, maxWidth, density, measurer) {
            tabFit(
                RessoaType.tabCuts.map { cut -> labels.map { measurer.measure(it, cut, maxLines = 1).size.width / density.density } },
                maxWidth.value, margin.value,
            )
        }
        Row(
            Modifier
                .horizontalScroll(strip.state)
                .widthIn(min = maxWidth)
                .padding(horizontal = margin)
                .fillMaxHeight()
                .choiceRow(group)
                .drawBehind {
                    val y = size.height - 1.5.dp.toPx()
                    engravedLine(m, y)
                    if (right > left) drawLine(accent(), Offset(left, y), Offset(right, y), 3.dp.toPx(), StrokeCap.Round)
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { i, label ->
                key(label) {
                    val on = i == selected
                    val mark = marks.getOrNull(i)
                    // Na aba aberta o risco ocupa a linha, e o que está ligado já se vê: os grãos pousam quando ele sai.
                    val landed by animateFloatAsState(if (on || mark == null) 0f else 1f, tween(if (on) 90 else 260), label = "grãos")
                    Box(
                        Modifier
                            .padding(end = if (i == labels.lastIndex) 0.dp else fit.gap.dp)
                            .fillMaxHeight()
                            .stripPlace(strip, label)
                            .onGloballyPositioned { bounds[label] = it.boundsInParent() }
                            .selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(i) }
                            .semantics { if (mark != null) stateDescription = mark.spoken }
                            .drawBehind { if (mark != null && landed > 0f) restingGrains(mark.count, landed, accent()) }
                            .padding(horizontal = TAB_SIDE),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = RessoaType.tabCuts[fit.cut], color = if (on) m.grain else m.resting, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Grãos pousados na linha das abas. Com [landed] menor que 1, ainda caem. */
private fun DrawScope.restingGrains(count: Int, landed: Float, color: Color) {
    val radius = 2.dp.toPx()
    val step = 7.dp.toPx()
    val shown = minOf(count, MOST_GRAINS)
    val y = size.height - 2.dp.toPx() - radius - 6.dp.toPx() * (1 - landed)
    repeat(shown) { drawCircle(color, radius, Offset(center.x + (it - (shown - 1) / 2f) * step, y), alpha = landed) }
}

/** Mais que isto passaria da largura do nome mais curto. */
private const val MOST_GRAINS = 5

private val TAB_SIDE = 4.dp
private val TAB_GAP = 7.dp

/** O corte de letra e o espaço entre as abas, em dp. */
internal class TabFit(val cut: Int, val gap: Float)

/**
 * O corte mais largo em que todas as abas cabem. Se nenhuma medida couber, uma em que a beirada da tela caia no meio de uma palavra: com
 * ela caindo em um vão, nada diria que há mais abas. [widths] traz a largura de cada nome em cada corte, em dp.
 */
internal fun tabFit(widths: List<List<Float>>, room: Float, margin: Float): TabFit {
    val side = TAB_SIDE.value * 2
    val gap = TAB_GAP.value
    widths.forEachIndexed { cut, row -> if (row.sum() + (side + gap) * row.size <= room - margin * 2) return TabFit(cut, gap) }

    /** Quanto do nome cortado pela beirada aparece. */
    fun seen(row: List<Float>, gap: Float, least: Float): Float {
        var x = margin
        for (width in row) {
            if (x + side + width > room) return (room - x - side / 2).let { if (it < least) 0f else it / width }
            x += side + width + gap
        }
        return 1f
    }
    val gaps = (gap.toInt()..(gap * 3).toInt()).map { it.toFloat() }.sortedBy { abs(it - gap * 2) }
    // Umas três letras à vista, ou duas se não houver jeito: menos que isso se perde na beirada que some.
    for (least in listOf(28f, 18f)) for (cut in widths.indices) for (space in gaps) {
        if (seen(widths[cut], space, least) in 0.35f..0.75f) return TabFit(cut, space)
    }
    return TabFit(0, gap * 2)
}

/**
 * Uma casa das faixas roláveis: desenho em cima, nome embaixo. Alarga se o nome precisar. Em uma fileira de casas de largura fixa, [words]
 * traz os nomes de todas, para nenhuma sair com a letra menor que a da vizinha. O leitor de tela diz [spoken] no lugar do nome escrito.
 */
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
    words: List<String> = listOf(label),
    spoken: String? = null,
    drawing: @Composable () -> Unit,
) {
    val m = Ressoa.material
    // Por dentro do toque, para trocar o nome escrito e deixar a ação: só somado, o leitor diria os dois.
    val said = if (spoken == null) Modifier else Modifier.clearAndSetSemantics {
        contentDescription = spoken
        text = AnnotatedString(label)
    }
    Column(
        modifier
            .widthIn(min = width)
            .fillMaxHeight()
            .semantics {
                when (role) {
                    Role.Switch, Role.Checkbox -> toggleableState = ToggleableState(selected)
                    // Uma ação, como "Nova onda", não é uma escolha.
                    Role.Button -> Unit
                    else -> this.selected = selected
                }
            }
            .combinedClickable(
                remember { MutableInteractionSource() }, indication = null, role = role,
                onLongClick = onLongClick, onLongClickLabel = onLongClickLabel, onClick = onClick,
            )
            .then(said),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        drawing()
        val name = Modifier.padding(top = 4.dp, start = 5.dp, end = 5.dp)
        SnugText(label, RessoaType.tightCuts, if (selected) m.grain else m.resting, name, single = true, smallest = 9.dp, words = words)
    }
}
