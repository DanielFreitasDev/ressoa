package app.ressoa.feature.frequency

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.design.Material
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.engine.ToneSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin

/**
 * Roda de frequência: a borda de um cilindro de metal com uma escala logarítmica gravada, como a de uma régua de cálculo. Cada
 * oitava ocupa sempre o mesmo espaço, então o grave e o agudo ficam igualmente fáceis de acertar.
 */
@Composable
fun FrequencyWheel(
    hz: () -> Double,
    onChange: (Double) -> Unit,
    accent: State<Color>,
    description: String,
    value: String,
    modifier: Modifier = Modifier,
    height: Dp = 74.dp,
    octaveWidth: Dp = 210.dp,
    /** Altura que o som tem agora, quando ele anda sozinho: a roda gira junto. Nulo com o som parado em uma frequência. */
    live: () -> Double? = { null },
) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer(64)
    val change by rememberUpdatedState(onChange)
    var position by remember { mutableDoubleStateOf(log2(hz())) }
    var held by remember { mutableStateOf(false) }
    var motion by remember { mutableStateOf<Job?>(null) }
    val top = log2(ToneSettings.MAX_HZ)
    val octavePixels = with(LocalDensity.current) { octaveWidth.toPx() }

    // O último número que a roda pôs ou alcançou. Qualquer outro veio dos botões, do teclado ou de uma brincadeira, e ela gira até lá.
    val known = remember { doubleArrayOf(hz()) }
    val outside = hz()
    LaunchedEffect(outside) {
        if (held || outside == known[0]) return@LaunchedEffect
        known[0] = outside
        motion?.cancel()
        val target = log2(outside)
        if (abs(target - position) < 1e-4) return@LaunchedEffect
        AnimationState(position.toFloat()).animateTo(target.toFloat(), spring(dampingRatio = 0.75f, stiffness = 260f)) {
            position = this.value.toDouble()
        }
        position = target
    }

    fun turn(to: Double) {
        val next = to.coerceIn(0.0, top)
        if (tickBetween(position, next)) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        val asked = roundForWheel(octavesToHz(next)).coerceIn(ToneSettings.MIN_HZ, ToneSettings.MAX_HZ)
        change(asked)
        known[0] = hz()
        // Uma brincadeira alcança menos que a roda: ela para onde o som para.
        position = if (abs(known[0] - asked) < 0.01) next else log2(known[0])
    }

    val scroll by rememberUpdatedState { notches: Float ->
        motion?.cancel()
        turn(position - notches / 12)
    }

    Spacer(
        modifier
            .fillMaxWidth()
            .height(height)
            .mouseWheel { scroll(it) }
            .semantics {
                contentDescription = description
                stateDescription = value
                progressBarRangeInfo = ProgressBarRangeInfo(position.toFloat(), 0f..top.toFloat(), 0)
                setProgress { target -> turn(target.toDouble()); true }
            }
            .draggable(
                orientation = Orientation.Horizontal,
                startDragImmediately = motion?.isActive == true,
                state = rememberDraggableState { dx -> turn(position - dx / octavePixels) },
                onDragStarted = { motion?.cancel(); held = true; live()?.let { position = log2(it) } },
                onDragStopped = { velocity ->
                    held = false
                    motion = scope.launch {
                        val perSecond = -velocity / octavePixels
                        val decay = exponentialDecay<Float>(frictionMultiplier = 1.5f, absVelocityThreshold = 0.02f)
                        AnimationState(position.toFloat(), perSecond).animateDecay(decay) {
                            // Outro número escolhido durante o impulso manda: a roda larga o embalo.
                            if (hz() != known[0]) return@animateDecay cancelAnimation()
                            turn(this.value.toDouble())
                            if (this.value <= 0f || this.value >= top) cancelAnimation()
                        }
                    }
                },
            )
            .drawWithCache {
                val radius = size.width / 2 / sin(72 * PI.toFloat() / 180)
                val octave = octaveWidth.toPx()
                val labels = HashMap<Int, TextLayoutResult>()
                val body = Brush.horizontalGradient(
                    0f to lerp(m.plate, Color.Black, if (m.isDark) 0.35f else 0.16f),
                    0.22f to lerp(m.panel, m.plate, 0.3f),
                    0.5f to m.raised,
                    0.78f to lerp(m.panel, m.plate, 0.3f),
                    1f to lerp(m.plate, Color.Black, if (m.isDark) 0.35f else 0.16f),
                )
                val shade = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (m.isDark) 0.07f else 0.55f), 0.10f to Color.Transparent,
                    0.80f to Color.Transparent, 1f to Color.Black.copy(alpha = if (m.isDark) 0.35f else 0.10f),
                )
                val notch = Path()
                val numbers = numberLine(measurer.measure("0", RessoaType.tiny), size.height, this)
                onDrawBehind {
                    drawRect(body)
                    drawRect(shade)
                    drawLine(m.groove, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                    drawLine(m.groove, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                    val shown = if (held) position else live()?.let { log2(it.coerceAtLeast(ToneSettings.MIN_HZ)) } ?: position
                    drawScale(m, shown, radius, octave, numbers) { exponent, digit ->
                        labels.getOrPut(exponent * 10 + digit) { measurer.measure(scaleLabel(exponent, digit), RessoaType.tiny) }
                    }
                    drawNeedle(notch, accent.value, numbers)
                }
            },
    )
}

/** A rodinha do mouse e os dois dedos no trackpad: cada passo é um semitom, e para cima fica mais agudo. */
private fun Modifier.mouseWheel(onScroll: (Float) -> Unit) = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.first()
            onScroll(change.scrollDelta.y)
            change.consume()
        }
    }
}

/**
 * A linha em que os números pousam: entre o bico do ponteiro, em cima, e o traço dele, embaixo. A letra grande quase não deixa folga, e o
 * que conta é a altura do algarismo, e não a da linha de texto.
 */
private fun numberLine(digit: TextLayoutResult, height: Float, density: Density): Float = with(density) {
    val tall = digit.layoutInput.style.fontSize.toPx() * DIGIT_HEIGHT
    val easy = minOf(height * 0.24f + digit.firstBaseline, height * 0.47f)
    maxOf(easy, (NOTCH * 1.35f + 1.5.dp).toPx() + tall)
}

private inline fun DrawScope.drawScale(
    m: Material, position: Double, radius: Float, octave: Float, numbers: Float, label: (Int, Int) -> TextLayoutResult,
) {
    val reach = radius * 1.32f / octave
    val fine = 1.dp.toPx()
    val first = floor((position - reach) / LOG2_OF_10).toInt().coerceAtLeast(0)
    for (exponent in first..4) for (k in 0 until TICKS.size) {
        val tick = TICKS[k]
        val at = exponent * LOG2_OF_10 + tick.octaves
        val angle = ((at - position) * octave / radius).toFloat()
        if (angle < -1.32f) continue
        if (angle > 1.32f) return
        if (at > TOP + 1e-6) return
        val x = size.width / 2 + radius * sin(angle)
        val near = cos(angle)
        val ink = lerp(m.panel, if (tick.rank == 0) m.grain else m.resting, near.coerceIn(0f, 1f) * if (tick.rank == 2) 0.75f else 1f)
        val length = size.height * when (tick.rank) { 0 -> 0.34f; 1 -> 0.25f; else -> 0.15f }
        drawLine(ink, Offset(x, size.height - length), Offset(x, size.height - 1f), fine * if (tick.rank == 0) 1.6f else 1f)
        if (tick.rank == 0 && near > 0.35f) {
            val text = label(exponent, tick.digit)
            val shown = clearance(tick.digit, angle, octave / radius, radius) { away ->
                if (tick.digit + away == 10) label(exponent + 1, 1) else label(exponent, tick.digit + away)
            }
            if (shown == 0f) continue
            val alpha = ((near - 0.35f) / 0.4f).coerceIn(0f, 1f) * shown
            drawText(text, ink.copy(alpha = alpha), Offset(x - text.size.width / 2f, numbers - text.firstBaseline))
        }
    }
}

/**
 * Quanto o número [digit] aparece, de 0 a 1. A beirada do cilindro aperta a escala: ali cada um cede ao vizinho mais perto do meio, e some
 * aos poucos enquanto a roda gira. Quem nem no meio da roda teria folga até o de antes não aparece nunca. O 9 cede aos dois, porque o 1 da
 * década seguinte fica sempre.
 */
private inline fun clearance(digit: Int, angle: Float, turn: Float, radius: Float, label: (away: Int) -> TextLayoutResult): Float {
    if (digit == 1) return 1f
    val text = label(0).size
    val inner = if (angle > 0) -1 else 1
    var shown = 1f
    for (away in -1..1 step 2) {
        val apart = turn * log2((digit + away) / digit.toFloat())
        val words = (text.width + label(away).size.width) / 2f
        val yields = away < 0 || digit == 9
        if (yields && abs(apart) * radius - words < text.height * 0.4f) return 0f
        if (away != inner && digit != 9) continue
        // Do outro lado do cilindro não há mais nada: a conta para no horizonte.
        val seen = abs(sin((angle + apart).coerceIn(-HORIZON, HORIZON)) - sin(angle)) * radius
        shown = minOf(shown, ((seen - words) / text.height - 0.25f) / 0.15f)
    }
    return shown.coerceIn(0f, 1f)
}

private fun DrawScope.drawNeedle(notch: Path, color: Color, numbers: Float) {
    val x = size.width / 2
    val w = NOTCH.toPx()
    drawLine(color, Offset(x, maxOf(size.height * 0.50f, numbers + 2.dp.toPx())), Offset(x, size.height), 2.2.dp.toPx())
    notch.reset()
    notch.moveTo(x - w, 0f)
    notch.lineTo(x + w, 0f)
    notch.lineTo(x, w * 1.35f)
    notch.close()
    drawPath(notch, color)
    drawRect(color, Offset(x - w * 0.5f, size.height - 1.5.dp.toPx()), Size(w, 1.5.dp.toPx()))
}

/** Metade da largura do bico do ponteiro. */
private val NOTCH = 6.dp

/** Altura de um algarismo da Roboto Flex, em partes do corpo da letra. */
private const val DIGIT_HEIGHT = 0.711f
private const val HORIZON = (PI / 2).toFloat()

private class Tick(val octaves: Double, val digit: Int, val rank: Int)

private val LOG2_OF_10 = log2(10.0)
private val TOP = log2(ToneSettings.MAX_HZ)

/** Riscos de uma década: mais juntos onde a escala é mais larga. */
private val TICKS: List<Tick> = buildList {
    for (i in 20 until 200) {
        val value = i / 20.0
        val whole = i % 20 == 0
        val half = i % 10 == 0
        val shown = whole || half || (value < 2 && i % 1 == 0) || (value < 5 && i % 2 == 0) || i % 4 == 0
        if (shown) add(Tick(log2(value), if (whole) i / 20 else 0, if (whole) 0 else if (half) 1 else 2))
    }
}

private fun tickBetween(a: Double, b: Double): Boolean {
    val low = minOf(a, b) / LOG2_OF_10
    val high = maxOf(a, b) / LOG2_OF_10
    fun count(v: Double): Int {
        val decade = floor(v)
        val mantissa = 10.0.pow(v - decade)
        return decade.toInt() * 1000 + TICKS.count { it.rank <= 1 && 2.0.pow(it.octaves) <= mantissa }
    }
    return count(low) != count(high)
}

private fun scaleLabel(exponent: Int, digit: Int): String = when (exponent) {
    0 -> "$digit"
    1 -> "${digit}0"
    2 -> "${digit}00"
    3 -> "${digit}k"
    else -> "${digit}0k"
}
