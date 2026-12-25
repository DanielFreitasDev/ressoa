package app.ressoa.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Controle deslizante de mesa de som: uma peça usinada que corre em um sulco da placa. [value] vai de 0 a 1.
 *
 * Com [center], o traço cheio nasce no meio, para valores que vão para os dois lados, e o meio segura de leve. Com [large], o
 * nome tem o corpo de um título: é para quando ele é uma linha da tela, e não uma peça entre outras. Com [stacked], o valor desce para uma
 * linha embaixo do nome: com letra grande, lado a lado, sobrava ao nome um pedaço em que ele não se lia.
 */
@Composable
fun Fader(
    value: () -> Float,
    onChange: (Float) -> Unit,
    label: String,
    valueText: String,
    accent: () -> Color,
    modifier: Modifier = Modifier,
    spoken: String = label,
    center: Boolean = false,
    height: Dp = 44.dp,
    large: Boolean = false,
    stacked: Boolean = false,
    onDone: () -> Unit = {},
) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    // O gesto dura mais que uma composição: ele lê sempre o valor e as ações de agora.
    val now by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    var held by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "aperto")

    fun move(to: Float) {
        val before = now()
        var next = to.coerceIn(0f, 1f)
        if (center && abs(next - 0.5f) < 0.025f) next = 0.5f
        if (next == before) return
        // Um toque a cada décimo do curso, e outro mais firme no meio e nas pontas.
        when {
            next == 0f || next == 1f || (center && next == 0.5f) -> haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            (next * 10).toInt() != (before * 10).toInt() -> haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
        change(next)
    }

    Column(
        modifier
            .height(height)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> move(value() + 0.02f)
                    Key.DirectionLeft -> move(value() - 0.02f)
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            // Uma peça só: com o nome e o valor soltos, o leitor de tela diria "40%" sem dizer de quê e pararia em cada palavra.
            .clearAndSetSemantics {
                contentDescription = spoken
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value(), 0f..1f)
                setProgress { target -> move(target); done(); true }
            }
            .pointerInput(Unit) {
                val margin = KNOB_WIDTH.toPx() / 2
                fun at(x: Float) = (x - margin) / (size.width - margin * 2)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // Espera o dedo andar de lado: assim o controle não rouba a rolagem da lista em volta.
                    var over = 0f
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, slop -> c.consume(); over = slop }
                    held = true
                    if (drag != null) {
                        move(at(drag.position.x))
                        horizontalDrag(drag.id) { it.consume(); move(at(it.position.x)) }
                    } else if (over == 0f && currentEvent.changes.all { !it.pressed && !it.isConsumed }) {
                        move(at(down.position.x))
                    }
                    held = false
                    done()
                }
            },
    ) {
        val cuts = if (large) listOf(RessoaType.material.titleMedium.upTo(26.dp)) else RessoaType.tightCuts.map { it.upTo(18.dp) }
        val ink = if (large) m.grain else m.resting
        if (stacked) {
            // Um nome que encolheu ocupa a mesma linha: os valores de dois controles vizinhos ficam no mesmo nível.
            val line = with(LocalDensity.current) { cuts.first().lineHeight.toDp() }
            SnugText(label, cuts, ink, Modifier.heightIn(min = line), single = true, smallest = 9.dp)
            SnugText(valueText, cuts, m.grain, single = true, smallest = 9.dp)
        } else {
            Row(Modifier.fillMaxWidth()) {
                val name = Modifier.weight(1f).alignByBaseline().padding(end = 6.dp)
                SnugText(label, cuts, ink, name, single = true, smallest = 9.dp)
                Text(valueText, Modifier.alignByBaseline(), m.grain, maxLines = 1, softWrap = false, style = cuts.first())
            }
        }
        Spacer(Modifier.fillMaxWidth().weight(1f).drawBehind { drawFader(m, value(), center, press, accent()) })
    }
}

private val KNOB_WIDTH = 13.dp

private fun DrawScope.drawFader(m: Material, value: Float, center: Boolean, press: Float, accent: Color) {
    val knob = KNOB_WIDTH.toPx()
    val left = knob / 2
    val right = size.width - knob / 2
    val y = size.height / 2
    val x = left + (right - left) * value
    val groove = 4.dp.toPx()
    drawRoundRect(m.groove, Offset(left - groove / 2, y - groove / 2), Size(right - left + groove, groove), CornerRadius(groove / 2))
    drawLine(
        if (m.isDark) m.outline.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.9f),
        Offset(left, y + groove / 2 + 0.5.dp.toPx()), Offset(right, y + groove / 2 + 0.5.dp.toPx()), 1.dp.toPx(), StrokeCap.Round,
    )
    val from = if (center) (left + right) / 2 else left
    if (abs(x - from) > 1f) drawLine(accent, Offset(from, y), Offset(x, y), 2.5.dp.toPx(), StrokeCap.Round)
    if (center) drawLine(m.resting, Offset(from, y - 7.dp.toPx()), Offset(from, y - 4.dp.toPx()), 1.2.dp.toPx())

    val h = minOf(size.height, 24.dp.toPx()) * (1f - 0.06f * press)
    val body = lerp(m.raised, m.grain, if (m.isDark) 0.16f else 0f)
    val corner = CornerRadius(3.dp.toPx())
    val at = Offset(x - knob / 2, y - h / 2)
    drawRoundRect(Color.Black.copy(alpha = if (m.isDark) 0.5f else 0.18f), at + Offset(0f, 1.5.dp.toPx()), Size(knob, h), corner)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(lerp(body, Color.White, if (m.isDark) 0.12f else 0.6f), body, lerp(body, Color.Black, 0.2f)), y - h / 2, y + h / 2,
        ),
        at, Size(knob, h), corner,
    )
    drawRoundRect(lerp(body, Color.White, if (m.isDark) 0.22f else 0.8f), at, Size(knob, h), corner, style = Stroke(1.dp.toPx()))
    drawLine(
        if (m.isDark) lerp(accent, m.grain, 0.2f) else accent, Offset(x, y - h * 0.30f), Offset(x, y + h * 0.30f),
        1.8.dp.toPx(), StrokeCap.Round,
    )
}
