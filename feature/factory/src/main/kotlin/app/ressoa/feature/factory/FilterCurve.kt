package app.ressoa.feature.factory

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.design.Ressoa
import app.ressoa.design.StripCell
import app.ressoa.engine.factory.FilterStyle
import app.ressoa.engine.factory.Knob
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * O que o filtro deixa passar, do grave ao agudo, com os harmônicos do timbre embaixo da curva: os que ficam fora dela se apagam. O
 * ponto anda nos dois sentidos, para os lados o corte e para cima o assobio.
 */
@Composable
internal fun FilterPanel(state: FactoryState, accent: () -> Color, cells: Dp, modifier: Modifier) {
    val design = state.design ?: return
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val on = design.filter != FilterStyle.OFF
    val springs = rememberSprings(
        remember(design) { floatArrayOf(Knob.CUT.position(design[Knob.CUT]), design[Knob.RESONANCE], if (on) 1f else 0f) },
        follow = state.holding && on,
    )
    // Ao desligar, a curva se deita com a forma que tinha.
    val style = remember { arrayOf(FilterStyle.LOW) }.also { if (on) it[0] = design.filter }[0]
    var held by remember { mutableStateOf(false) }
    val path = remember { Path() }
    val english = Ressoa.english
    val names = FilterStyle.entries.map { if (english) it.en else it.pt }
    CurvePanel(cells + CURVE_FOOT + pairHeight * 2, modifier) { curve ->
        Row(Modifier.fillMaxWidth().height(cells).padding(horizontal = 12.dp).selectableGroup()) {
            for (each in FilterStyle.entries) {
                val chosen = each == design.filter
                StripCell(names[each.ordinal], chosen, { state.set(each) }, Modifier.weight(1f), words = names) {
                    FilterGlyph(each, { if (chosen) accent() else m.resting }, chosen)
                }
            }
        }
        Spacer(
            curve
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val now = state.design ?: return@awaitEachGesture
                        down.consume()
                        val frame = FilterFrame(Size(size.width.toFloat(), size.height.toFloat()), this)
                        held = true
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        var from = down.position
                        var x = Knob.CUT.position(now[Knob.CUT])
                        var resonance = now[Knob.RESONANCE]
                        // Longe do ponto, ele vem até o dedo; perto, só acompanha, para o ajuste fino não dar um salto.
                        val grip = Offset(frame.x(x), frame.y(peakDb(resonance)))
                        if (now.filter == FilterStyle.OFF || (grip - down.position).getDistance() > 40.dp.toPx()) {
                            x = frame.position(down.position.x)
                            state.setCut(Knob.CUT.at(x), resonance)
                        }
                        drag(down.id) { change ->
                            val moved = change.position - from
                            from = change.position
                            change.consume()
                            x += moved.x / frame.width
                            resonance -= moved.y * frame.dbPerPixel / DB_PER_RESONANCE
                            state.setCut(Knob.CUT.at(x), Knob.RESONANCE.fit(resonance))
                        }
                        held = false
                        state.settle()
                    }
                }
                .clipToBounds()
                .drawBehind {
                    val frame = FilterFrame(size, this)
                    val now = springs.now
                    val cut = Knob.CUT.at(now[0])
                    val amount = now[2].coerceIn(0f, 1f)
                    val color = accent()
                    drawLine(m.outline, Offset(0f, frame.y(0f)), Offset(size.width, frame.y(0f)), 1.dp.toPx())
                    fun db(hz: Float) = responseDb(style, hz / cut, now[1]) * amount
                    for (i in design.bars.indices) {
                        if (design.bars[i] <= 0f) continue
                        val hz = MIDDLE_C_HZ * (i + 1)
                        val x = frame.x(Knob.CUT.position(hz))
                        val passes = db(hz)
                        val tall = (frame.y(FLOOR_DB) - frame.y(0f)) * levelOf(design.bars[i]) * 10f.pow(passes / 40).coerceAtMost(1.25f)
                        val ink = lerp(m.outline, m.resting, ((passes + 24) / 24).coerceIn(0f, 1f))
                        drawLine(ink, Offset(x, size.height), Offset(x, size.height - tall), 2.dp.toPx(), StrokeCap.Round)
                    }
                    path.reset()
                    val step = 3.dp.toPx()
                    var x = 0f
                    while (x <= size.width + step) {
                        val y = frame.y(db(Knob.CUT.low * (Knob.CUT.high / Knob.CUT.low).pow((x - frame.margin) / frame.width)))
                        if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                        x += step
                    }
                    drawTrace(m, path, color, 3.5.dp)
                    if (amount > 0.5f) drawGrip(m, Offset(frame.x(now[0]), frame.y(peakDb(now[1]) * amount)), color, held)
                },
        )
        // A curva vai até o chão do desenho: sem folga, ela encosta nos nomes de baixo.
        Spacer(Modifier.height(CURVE_FOOT))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 1.dp), Arrangement.spacedBy(20.dp),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                KnobValue(state, Knob.CUT, enabled = on, line = true)
                KnobValue(state, Knob.RESONANCE, enabled = on, line = true)
            }
            KnobFader(state, Knob.FOLLOW, accent, Modifier.weight(1f), stackedKnobs)
        }
        PairOf(state, Knob.SWEEP, Knob.SWEEP_TIME, accent, Modifier.padding(horizontal = 20.dp))
    }
}

private const val MIDDLE_C_HZ = 261.63f
private const val TOP_DB = 25f

/** Bem abaixo do que se ouve: é o que põe o traço no terço de cima do desenho, com lugar só para o ponto subir. */
private const val FLOOR_DB = -40f
private val CURVE_FOOT = 8.dp

/** O amortecimento do filtro do motor é √2 × 50^(-assobio): cada passo do assobio sobe o pico o mesmo tanto em decibéis. */
private val DB_PER_RESONANCE = 20 * log10(50f)
private fun peakDb(resonance: Float) = -3.01f + DB_PER_RESONANCE * resonance

/**
 * Ganho do filtro do motor em [ratio] vezes a frequência do corte. O do meio aparece com o pico subindo: no motor ele fica mais
 * estreito e o timbre é igualado em volume depois, o que dá no mesmo.
 */
internal fun responseDb(style: FilterStyle, ratio: Float, resonance: Float): Float {
    val damp = sqrt(2f) * 50f.pow(-resonance)
    val r2 = ratio * ratio
    fun stage(damp: Float) = 1 / sqrt((1 - r2) * (1 - r2) + damp * damp * r2)
    val gain = when (style) {
        FilterStyle.OFF -> 1f
        // Dois filtros em fila, o segundo com a ressonância, como em `DesignSound`.
        FilterStyle.LOW -> stage(1 / 0.5412f) * stage(damp / (1.3066f * sqrt(2f)))
        FilterStyle.HIGH -> r2 * stage(damp)
        FilterStyle.BAND -> ratio * stage(damp)
    }
    return 20 * log10(gain.coerceAtLeast(1e-6f))
}

private class FilterFrame(size: Size, density: Density) {
    val margin = with(density) { 12.dp.toPx() }
    val width = size.width - margin * 2
    private val head = margin
    private val tall = size.height - head
    val dbPerPixel = (TOP_DB - FLOOR_DB) / tall

    fun x(position: Float) = margin + width * position
    fun position(x: Float) = ((x - margin) / width).coerceIn(0f, 1f)
    fun y(db: Float) = head + (TOP_DB - db) / dbPerPixel
}

@Composable
private fun FilterGlyph(style: FilterStyle, color: () -> Color, on: Boolean) {
    Spacer(
        Modifier.size(48.dp, 20.dp).drawWithCache {
            val path = Path()
            val inset = 2.dp.toPx()
            for (i in 0..40) {
                val t = i / 40f
                val db = responseDb(style, 100f.pow(t * 1.2f - 0.6f), 0.2f).coerceIn(-26f, 8f)
                val x = inset + (size.width - inset * 2) * t
                val y = inset + (size.height - inset * 2) * (8 - db) / 34
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val line = Stroke((if (on) 2.6.dp else 1.6.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind { drawPath(path, color(), style = line) }
        },
    )
}
