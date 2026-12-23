package app.ressoa.design

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.math.abs
import kotlin.math.sqrt

/** A forma de uma música inteira: onde cada compasso começa, o quanto ele é cheio e onde as seções trocam. Tudo de 0 a 1. */
@Immutable
class SongShape(val bars: FloatArray, val fullness: FloatArray, val sections: List<Section>) {
    @Immutable
    class Section(val label: String, val from: Float, val to: Float)

    /** O começo de compasso mais perto de [at]. */
    fun nearestBar(at: Float): Float = bars.minByOrNull { abs(it - at) } ?: at

    companion object {
        fun of(song: Song, english: Boolean = false): SongShape {
            val map = TempoMap(song)
            val total = map.seconds(song.lengthTicks).coerceAtLeast(0.001)
            fun part(tick: Int) = (map.seconds(tick) / total).toFloat().coerceIn(0f, 1f)
            val starts = map.barStarts(song.lengthTicks)
            // Cheio é ter muita nota forte ao mesmo tempo: soma a força de cada nota pelo tempo que ela ocupa o compasso.
            val weight = FloatArray(starts.size)
            for (track in song.tracks) for (note in track.notes) {
                val bar = starts.binarySearch(note.start).let { if (it >= 0) it else -it - 2 }.coerceIn(starts.indices)
                val length = if (track.role == Role.DRUMS) Song.PPQ / 4 else note.length
                weight[bar] += note.velocity / 127f * sqrt(length.toFloat() / Song.PPQ)
            }
            val top = weight.maxOrNull()?.takeIf { it > 0 } ?: 1f
            val marks = song.sections.sortedBy { it.tick }
            return SongShape(
                FloatArray(starts.size) { part(starts[it]) },
                FloatArray(starts.size) { sqrt(weight[it] / top) },
                marks.mapIndexed { i, mark ->
                    val end = marks.getOrNull(i + 1)?.let { part(it.tick) } ?: 1f
                    Section(if (english || mark.label.isEmpty()) mark.kind.title(english) else mark.label, part(mark.tick), end)
                },
            )
        }
    }
}

/** O nome da seção quando a música não traz um próprio, que é sempre em português. */
private fun SectionKind.title(english: Boolean): String = when (this) {
    SectionKind.INTRO -> "Intro"
    SectionKind.A -> "A"
    SectionKind.B -> "B"
    SectionKind.C -> "C"
    SectionKind.BRIDGE -> if (english) "Bridge" else "Ponte"
    SectionKind.BUILD -> if (english) "Build" else "Subida"
    SectionKind.DROP -> "Drop"
    SectionKind.BREAK -> if (english) "Break" else "Pausa"
    SectionKind.OUTRO -> if (english) "Ending" else "Final"
}

/**
 * A fita da música: um risco por compasso, da altura do que toca nele, com as seções marcadas e a agulha do agora. Tocar ou arrastar
 * leva a música para aquele ponto, encaixando no compasso.
 *
 * Com [loop], o trecho repetido fica entre dois limites, que [onLoop] deixa arrastar.
 */
@Composable
fun Ribbon(
    shape: SongShape,
    position: () -> Float,
    onSeek: (Float) -> Unit,
    accent: () -> Color,
    description: String,
    timeText: String,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    loop: ClosedFloatingPointRange<Float>? = null,
    onLoop: ((ClosedFloatingPointRange<Float>) -> Unit)? = null,
) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val text = rememberTextMeasurer()
    val style = RessoaType.tiny
    val seek by rememberUpdatedState(onSeek)
    val reloop by rememberUpdatedState(onLoop)
    val range by rememberUpdatedState(loop)
    val current = remember { floatArrayOf(-1f) }

    fun tick(bar: Float) {
        if (bar != current[0]) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        current[0] = bar
    }

    Spacer(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = description
                stateDescription = timeText
                progressBarRangeInfo = ProgressBarRangeInfo(position().coerceIn(0f, 1f), 0f..1f)
                setProgress { onSeek(shape.nearestBar(it)); true }
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val at = shape.bars.indexOfLast { it <= position() + 1e-4f }.coerceAtLeast(0)
                when (event.key) {
                    Key.DirectionRight -> onSeek(shape.bars[(at + 1).coerceAtMost(shape.bars.lastIndex)])
                    Key.DirectionLeft -> onSeek(shape.bars[(at - 1).coerceAtLeast(0)])
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .pointerInput(shape) {
                fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val held = range
                    val change = reloop
                    val reach = 24.dp.toPx() / size.width
                    val x = at(down.position.x)
                    if (held != null && change != null && minOf(abs(x - held.start), abs(x - held.endInclusive)) < reach) {
                        // Pegou uma das pontas do trecho: ela anda de compasso em compasso e não cruza a outra.
                        val first = abs(x - held.start) <= abs(x - held.endInclusive)
                        horizontalDrag(down.id) {
                            it.consume()
                            val bar = shape.nearestBar(at(it.position.x))
                            val now = range ?: held
                            val next = if (first) bar..now.endInclusive else now.start..bar
                            if (next.start < next.endInclusive) {
                                tick(bar)
                                change(next)
                            }
                        }
                    } else {
                        shape.nearestBar(x).let { tick(it); seek(it) }
                        horizontalDrag(down.id) { drag -> drag.consume(); shape.nearestBar(at(drag.position.x)).let { if (it != current[0]) { tick(it); seek(it) } } }
                    }
                    current[0] = -1f
                }
            }
            .drawWithCache {
                val labels = shape.sections.map { text.measure(it.label, style.copy(color = m.resting), maxLines = 1) }
                val under = labels.maxOfOrNull { it.size.height }?.plus(2.dp.toPx()) ?: 0f
                val bottom = size.height - under
                val tall = bottom - 6.dp.toPx()
                val step = if (shape.bars.size > 1) size.width / shape.bars.size else size.width
                val thick = (step * 0.42f).coerceIn(1.dp.toPx(), 4.dp.toPx())
                val fine = 1.dp.toPx()
                onDrawBehind {
                    val now = position().coerceIn(0f, 1f)
                    val color = accent()
                    val inside = loop
                    engravedLine(m, bottom + fine)
                    if (inside != null) {
                        drawRect(color.copy(alpha = 0.12f), Offset(inside.start * size.width, 0f), Size((inside.endInclusive - inside.start) * size.width, bottom))
                    }
                    shape.bars.forEachIndexed { i, from ->
                        val x = from * size.width + step / 2
                        val h = maxOf(tall * shape.fullness[i], fine * 2)
                        drawLine(if (from <= now) color else m.outline, Offset(x, bottom - fine), Offset(x, bottom - h), thick)
                    }
                    shape.sections.forEachIndexed { i, section ->
                        val x = section.from * size.width
                        if (i > 0) drawLine(m.resting, Offset(x, bottom - 8.dp.toPx()), Offset(x, bottom + 3.dp.toPx()), fine)
                        val label = labels[i]
                        // O nome só aparece se couber no trecho dele.
                        if (label.size.width + 6.dp.toPx() <= (section.to - section.from) * size.width) {
                            drawText(label, if (now >= section.from && now < section.to) m.grain else m.resting, Offset(x + 3.dp.toPx(), bottom + 2.dp.toPx()))
                        }
                    }
                    if (inside != null) {
                        for (edge in listOf(inside.start, inside.endInclusive)) {
                            val x = (edge * size.width).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                            drawRoundRect(color, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), bottom), CornerRadius(2.dp.toPx()))
                        }
                    }
                    val x = (now * size.width).coerceIn(fine, size.width - fine)
                    drawLine(m.grain, Offset(x, 0f), Offset(x, bottom), 2.dp.toPx(), StrokeCap.Round)
                }
            },
    )
}
