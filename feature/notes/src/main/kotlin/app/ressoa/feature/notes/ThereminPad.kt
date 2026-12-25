package app.ressoa.feature.notes

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.SideGuards
import app.ressoa.design.noteName
import app.ressoa.design.stageTouch
import app.ressoa.design.upTo
import app.ressoa.theory.Pitch
import app.ressoa.theory.Scale
import app.ressoa.theory.TimbreInfo
import app.ressoa.theory.Timbres
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.stageFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Que altura fica em cada ponto do palco, da esquerda para a direita. */
@Immutable
internal class Span(val low: Float, val high: Float) {
    fun pitch(x: Float, width: Float): Float = low + (x / width).coerceIn(0f, 1f) * (high - low)
    fun place(pitch: Float, width: Float): Float = (pitch - low) / (high - low) * width

    companion object {
        /** A nota do meio do palco, onde o timbre canta melhor. */
        fun middle(timbre: TimbreInfo?): Int = timbre?.let { ((it.low + it.high) / 2).coerceIn(48, 72) } ?: 60

        /** Duas oitavas em pé e três deitado, a partir da tônica, na região em que o timbre canta melhor. */
        fun of(scale: Scale, timbre: TimbreInfo?, width: Dp): Span {
            val octaves = if (width > 520.dp) 3 else 2
            val start = middle(timbre) - octaves * 6
            val tonic = start - (start - scale.tonic).mod(12).let { if (it > 6) it - 12 else it }
            // Meio semitom de folga: a tônica das pontas também tem os dois lados.
            return Span(tonic - 0.75f, tonic + octaves * 12 + 0.75f)
        }
    }
}

/** O palco como instrumento: para os lados a nota, para cima o brilho. As notas da escala são riscos finos. */
@Composable
internal fun ThereminPad(state: NotesState, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val measurer = rememberTextMeasurer()
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val style = RessoaType.tiny.upTo(16.dp)
    val large = RessoaType.material.titleLarge.upTo(30.dp)
    val flats = state.scale.prefersFlats
    // Sem corte: na primeira e na última nota, o anel do dedo passa da beira do palco.
    BoxWithConstraints(modifier.stageFocus(LocalStage.current).stageTouch()) {
        val span = remember(state.scale, state.thereminTimbre, maxWidth) { Span.of(state.scale, Timbres[state.thereminTimbre], maxWidth) }
        val notes = remember(span, state.scale) { state.scale.notesBetween(span.low.toInt(), span.high.toInt()).filter { it > span.low } }
        // Onde está cada dedo: o x já é o da nota que soa, para o encaixe se ver.
        val marks = remember(span) { LinkedHashMap<Long, Offset>() }
        var version by remember { mutableIntStateOf(0) }
        val touched = remember(span, state, view) { ThereminTouch(state, span, view, marks) { version++ } }
        Spacer(
            Modifier.fillMaxSize().fingers(span, touched).drawWithCache {
                val names = notes.map { measurer.measure(noteName(Pitch.className(it, english, flats)), style, maxLines = 1) }
                val step = notes.zipWithNext { a, b -> span.place(b.toFloat(), size.width) - span.place(a.toFloat(), size.width) }
                    .minOrNull() ?: size.width
                val all = names.maxOfOrNull { it.size.width } ?: 0
                val foot = (names.firstOrNull()?.size?.height ?: 0) + 8.dp.toPx()
                val said = HashMap<Int, TextLayoutResult>()
                val ring = 34.dp.toPx()
                val gap = 6.dp.toPx()
                onDrawBehind {
                    version
                    val snap = state.snap
                    notes.forEachIndexed { i, midi ->
                        val x = span.place(midi.toFloat(), size.width)
                        val tonic = midi.mod(12) == state.scale.tonic
                        // O trecho em que a nota fica parada: quanto mais encaixe, mais largo.
                        val hold = step * snap * 0.42f
                        if (hold > 1f) drawRect(m.outline.copy(alpha = 0.22f), Offset(x - hold, 0f), Size(hold * 2, size.height - foot))
                        val thick = (if (tonic) 2.4.dp else 1.dp).toPx()
                        drawLine(if (tonic) m.resting else m.wire, Offset(x, 0f), Offset(x, size.height - foot), thick)
                        // Com nomes demais para a largura, ficam os da tônica e os da quinta.
                        val fits = all + 3.dp.toPx() < step || tonic || (midi - state.scale.tonic).mod(12) == 7
                        val left = (x - names[i].size.width / 2f).coerceIn(0f, size.width - names[i].size.width)
                        val top = size.height - names[i].size.height - 2.dp.toPx()
                        if (fits) drawText(names[i], if (tonic) m.grain else m.resting, Offset(left, top))
                    }
                    marks.values.forEach { at ->
                        val pitch = span.pitch(at.x, size.width)
                        val color = m.note(pitch.toDouble())
                        drawLine(color, Offset(at.x, 0f), Offset(at.x, size.height - foot), 3.dp.toPx())
                        // O anel cresce para fora do dedo, que esconde o que está embaixo dele.
                        drawCircle(color, ring, at, style = Stroke(3.dp.toPx()))
                        drawCircle(color.copy(alpha = 0.25f), ring, at)
                        // O nome anda acima do anel, onde a mão não o cobre; no alto do palco, vai para o lado.
                        val midi = pitch.roundToInt()
                        val name = said.getOrPut(midi) { measurer.measure(noteName(Pitch.name(midi, english, flats)), large, maxLines = 1) }
                        val above = at.y - ring - gap - name.size.height
                        val right = at.x + ring + gap
                        val place = when {
                            above >= 0 -> Offset((at.x - name.size.width / 2f).coerceIn(0f, size.width - name.size.width), above)
                            right + name.size.width <= size.width -> Offset(right, 0f)
                            else -> Offset(at.x - ring - gap - name.size.width, 0f)
                        }
                        drawOverSand(name, m.grain, m.plate, place)
                    }
                }
            },
        )
        SideGuards(Modifier.align(Alignment.CenterStart), Modifier.align(Alignment.CenterEnd))
        for (midi in notes) {
            val wide = maxWidth / notes.size
            Box(
                Modifier.offset(maxWidth * span.place(midi.toFloat(), 1f) - wide / 2).width(wide).fillMaxHeight().semantics {
                    contentDescription = Pitch.name(midi, english, flats)
                    role = Role.Button
                    onClick {
                        scope.launch {
                            try {
                                state.theremin.press(-1L - midi, midi.toFloat(), 0.5f, 1f, state.seconds())
                                delay(700)
                            } finally {
                                state.theremin.lift(-1L - midi, state.seconds())
                            }
                        }
                        true
                    }
                },
            )
        }
    }
}

private class ThereminTouch(
    private val state: NotesState, private val span: Span, private val view: View, private val marks: MutableMap<Long, Offset>,
    private val moved: () -> Unit,
) : Touched {
    private fun pitch(at: Offset, size: IntSize) = Snap.pull(span.pitch(at.x, size.width.toFloat()), state.scale, state.snap)
    private fun bright(at: Offset, size: IntSize) = 1 - (at.y / size.height).coerceIn(0f, 1f)
    private fun time(event: PointerEvent) = event.changes.maxOf { it.uptimeMillis } / 1000.0

    private fun mark(finger: Long, pitch: Float, at: Offset, size: IntSize) {
        // Um dedo a mais do que as vozes não toca, e um anel nele mentiria.
        if (!state.theremin.sounds(finger)) return
        marks[finger] = Offset(span.place(pitch, size.width.toFloat()), at.y.coerceIn(0f, size.height.toFloat()))
        moved()
    }

    override fun down(finger: Long, at: Offset, size: IntSize, pen: Float?, event: PointerEvent) {
        // Sem isto o Android segura os movimentos até o próximo quadro, e o som anda atrás da mão.
        event.motionEvent?.let(view::requestUnbufferedDispatch)
        val pitch = pitch(at, size)
        state.theremin.press(finger, pitch, bright(at, size), pen ?: 1f, time(event))
        mark(finger, pitch, at, size)
    }

    override fun move(finger: Long, at: Offset, size: IntSize, pen: Float?, event: PointerEvent) {
        val pitch = pitch(at, size)
        state.theremin.move(finger, pitch, bright(at, size), time(event))
        if (pen != null) penSamples(event, pen) { pressure, seconds, last ->
            state.theremin.press(finger, pressure.coerceIn(0f, 1f), seconds, last)
        }
        mark(finger, pitch, at, size)
    }

    override fun up(finger: Long) {
        state.theremin.lift(finger, state.seconds())
        marks.remove(finger)
        moved()
    }
}
