package app.ressoa.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Superfície de peça usinada: um degrau acima da placa, com a quina de cima pegando luz. */
fun Modifier.machined(m: Material, corner: Dp = 7.dp, pressed: () -> Float = { 0f }, tint: () -> Color = { Color.Unspecified }) = drawBehind {
    val r = CornerRadius(corner.toPx())
    val p = pressed()
    val base = tint().let { if (it == Color.Unspecified) m.raised else it }
    val sink = 1.5.dp.toPx() * (1f - p)
    drawRoundRect(Color.Black.copy(alpha = if (m.isDark) 0.50f else 0.13f), Offset(0f, sink), size, r)
    val top = lerp(base, Color.White, (if (m.isDark) 0.055f else 0.40f) * (1f - p))
    val bottom = lerp(base, Color.Black, if (m.isDark) 0.18f else 0.045f + 0.05f * p)
    drawRoundRect(Brush.verticalGradient(listOf(top, bottom)), Offset.Zero, size, r)
    val line = 1.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(lerp(base, Color.White, if (m.isDark) 0.20f else 0.80f), m.outline)),
        Offset(line / 2, line / 2), Size(size.width - line, size.height - line), r, style = Stroke(line),
    )
}

/**
 * Tecla que age ao tocar e, segurada, repete cada vez mais depressa: serve para andar 0,1 Hz de cada vez ou correr.
 */
@Composable
fun RepeatKey(
    label: String,
    description: String,
    onStep: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = RessoaType.key,
    icon: ImageVector? = null,
) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    var down by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 1400f), label = "tecla")
    Box(
        modifier
            .defaultMinSize(48.dp, 44.dp)
            .graphicsLayer { translationY = press * 1.5.dp.toPx() }
            .machined(m, pressed = { press })
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick { step(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    down = true
                    step()
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    val job = scope.launch {
                        delay(420)
                        var wait = 110L
                        while (true) {
                            step()
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            delay(wait)
                            wait = (wait * 0.94).toLong().coerceAtLeast(28)
                        }
                    }
                    waitForUpOrCancellation()
                    job.cancel()
                    down = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, tint = m.grain) else Text(label, style = style, color = m.grain, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** Risco gravado na placa: um sulco escuro com a borda de baixo pegando luz. */
fun DrawScope.engravedLine(m: Material, y: Float = size.height / 2) {
    val line = 1.dp.toPx()
    drawLine(m.groove, Offset(0f, y), Offset(size.width, y), line)
    drawLine(if (m.isDark) m.outline.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.8f), Offset(0f, y + line), Offset(size.width, y + line), line)
}
