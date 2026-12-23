package app.ressoa.feature.factory

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.upTo
import app.ressoa.engine.factory.Knob
import kotlin.math.exp

private val shapeKnobs = listOf(Knob.ATTACK, Knob.DECAY, Knob.SUSTAIN, Knob.RELEASE)

/** O volume da nota no tempo, da tecla que desce até o silêncio. Os três pontos se arrastam. */
@Composable
internal fun EnvelopeCurve(state: FactoryState, accent: () -> Color, modifier: Modifier) {
    val design = state.design ?: return
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val places = remember(design) { FloatArray(4) { shapeKnobs[it].position(design[shapeKnobs[it]]) } }
    val springs = rememberSprings(places, follow = state.holding)
    var held by remember { mutableIntStateOf(-1) }
    val path = remember { Path() }
    val dashes = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) }
    val measurer = rememberTextMeasurer()
    val letGo = stringResource(R.string.envelope_let_go)
    val style = RessoaType.tiny.upTo(16.dp)
    val label = remember(letGo, style) { measurer.measure(letGo, style, maxLines = 1) }
    CurvePanel(4.dp + 26.dp * LocalDensity.current.fontScale.coerceAtMost(1.5f), modifier.padding(horizontal = 16.dp)) { curve ->
        Spacer(
            curve
                .fillMaxWidth()
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val now = state.design ?: return@awaitEachGesture
                        down.consume()
                        val frame = EnvelopeFrame(Size(size.width.toFloat(), size.height.toFloat()), this)
                        val start = FloatArray(4) { shapeKnobs[it].position(now[shapeKnobs[it]]) }
                        val points = frame.points(start)
                        held = points.indices.minBy { (points[it] - down.position).getDistanceSquared() }
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        // O ponto anda o quanto o dedo andou, sem saltar para baixo dele.
                        var from = down.position
                        var x = start[intArrayOf(0, 1, 3)[held]]
                        var level = start[2]
                        drag(down.id) { change ->
                            val moved = change.position - from
                            from = change.position
                            change.consume()
                            x += moved.x / frame.run(held)
                            level -= moved.y / frame.rise
                            when (held) {
                                0 -> state.set(Knob.ATTACK to Knob.ATTACK.at(x))
                                1 -> state.set(Knob.DECAY to Knob.DECAY.at(x), Knob.SUSTAIN to Knob.SUSTAIN.at(level))
                                else -> state.set(Knob.RELEASE to Knob.RELEASE.at(x))
                            }
                        }
                        held = -1
                        state.settle()
                    }
                }
                .drawBehind {
                    val frame = EnvelopeFrame(size, this)
                    val now = springs.now
                    val (peak, rest, end) = frame.points(now)
                    val off = Offset(rest.x + frame.hold, rest.y)
                    val fine = 1.dp.toPx()
                    drawLine(m.outline, Offset(0f, frame.floor), Offset(size.width, frame.floor), fine)
                    drawLine(m.outline, Offset(off.x, frame.top), Offset(off.x, frame.floor), fine, pathEffect = dashes)
                    val besides = (off.x + 5.dp.toPx()).coerceAtMost(size.width - label.size.width)
                    drawText(label, m.resting, Offset(besides, frame.top - 6.dp.toPx()))
                    path.reset()
                    path.moveTo(frame.left, frame.floor)
                    path.lineTo(peak.x, peak.y)
                    fall(path, peak, rest)
                    path.lineTo(off.x, off.y)
                    fall(path, off, end)
                    val color = accent()
                    drawTrace(m, path, color, 3.5.dp)
                    drawGrip(m, peak, color, held == 0)
                    drawGrip(m, rest, color, held == 1)
                    drawGrip(m, end, color, held == 2)
                },
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) { shapeKnobs.forEach { KnobValue(state, it, Modifier.weight(1f)) } }
    }
}

/** Queda como a de um som de verdade: depressa no começo, devagar no fim. */
private fun fall(path: Path, from: Offset, to: Offset) {
    val last = exp(-CURVE)
    for (i in 1..16) {
        val t = i / 16f
        val left = (exp(-CURVE * t) - last) / (1 - last)
        path.lineTo(from.x + (to.x - from.x) * t, to.y + (from.y - to.y) * left)
    }
}

private const val CURVE = 3.5f

/** As contas do desenho: cada trecho tem uma parte da largura e a usa conforme o controle. */
private class EnvelopeFrame(size: Size, density: Density) {
    private val margin = with(density) { 14.dp.toPx() }
    private val gap = with(density) { 22.dp.toPx() }
    val left = margin
    val top = margin
    val floor = size.height - margin
    val rise = floor - top
    private val room = size.width - margin * 2 - gap * 2
    val hold = room * 0.12f
    private val attack = room * 0.27f
    private val decay = room * 0.29f
    private val release = room * 0.32f

    /** Quanto o ponto [index] anda do começo ao fim do curso dele. */
    fun run(index: Int) = floatArrayOf(attack, decay, release)[index]

    /** O pico, o volume preso e o fim, para as posições dos quatro controles. */
    fun points(at: FloatArray): List<Offset> {
        val peak = Offset(left + attack * at[0], top)
        val rest = Offset(peak.x + gap + decay * at[1], floor - rise * at[2])
        return listOf(peak, rest, Offset(rest.x + hold + gap + release * at[3], floor))
    }
}
