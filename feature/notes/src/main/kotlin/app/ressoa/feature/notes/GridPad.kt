package app.ressoa.feature.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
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
import kotlin.math.abs
import kotlin.math.roundToInt

/** Que nota mora em cada célula. As linhas contam de baixo para cima, e cada uma começa uma quarta acima da anterior. */
@Immutable
internal class GridMap(val scale: Scale, val columns: Int, val rows: Int, middle: Int = MIDDLE) {
    /** Uma quarta são cinco semitons: três graus em uma escala de sete notas, dois em uma de cinco. */
    val shift: Int = (scale.size * 5 / 12f).roundToInt()

    /** O canto de baixo é sempre uma tônica, a que deixa a nota do meio da grade mais perto do meio do timbre. */
    private val first: Int = (-6..6).map { it * scale.size }
        .minBy { abs(scale.pitch(it + ((rows - 1) * shift + columns - 1) / 2) - middle) }

    /** Nulo fora do piano. */
    fun midi(column: Int, row: Int): Int? = scale.pitch(first + row * shift + column).takeIf { it in 21..108 }

    fun isTonic(midi: Int) = midi.mod(12) == scale.tonic

    fun cell(at: Offset, size: IntSize): Int? {
        val column = (at.x / size.width * columns).toInt()
        val row = rows - 1 - (at.y / size.height * rows).toInt()
        return if (at.x < 0 || at.y < 0 || column >= columns || row !in 0 until rows) null else row * columns + column
    }

    companion object {
        const val MIDDLE = 64

        fun of(scale: Scale, timbre: TimbreInfo?, width: Dp, height: Dp) = GridMap(
            scale, (width / 60.dp).toInt().coerceIn(5, 12), (height / 56.dp).toInt().coerceIn(3, 8),
            timbre?.let { ((it.low + it.high) / 2).coerceIn(40, 76) } ?: MIDDLE,
        )
    }
}

/** As células riscadas por cima da areia. Vários dedos, e cada um escorrega de célula em célula. */
@Composable
internal fun GridPad(state: NotesState, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val style = RessoaType.tiny.upTo(18.dp)
    BoxWithConstraints(modifier.stageFocus(LocalStage.current).stageTouch()) {
        val map = remember(state.scale, state.timbre, maxWidth, maxHeight) {
            GridMap.of(state.scale, Timbres[state.timbre], maxWidth, maxHeight)
        }
        val force = remember(map) { FloatArray(map.columns * map.rows) }
        var version by remember { mutableIntStateOf(0) }
        val touched = remember(map, state) {
            object : Touched {
                private val cells = HashMap<Long, Int>()

                private fun strength(at: Offset, size: IntSize, pen: Float?): Float {
                    val tall = size.height.toFloat() / map.rows
                    return pen?.coerceAtLeast(0.1f) ?: (0.55f + 0.45f * (at.y % tall) / tall)
                }

                private fun leave(finger: Long) {
                    val cell = cells.remove(finger) ?: return
                    if (cell !in cells.values) force[cell] = 0f
                }

                override fun down(finger: Long, at: Offset, size: IntSize, pen: Float?, event: PointerEvent) {
                    val cell = map.cell(at, size) ?: return
                    val midi = map.midi(cell % map.columns, cell / map.columns) ?: return
                    val push = strength(at, size, pen)
                    cells[finger] = cell
                    force[cell] = push
                    haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                    state.hand.press(finger, midi, push)
                    version++
                }

                override fun move(finger: Long, at: Offset, size: IntSize, pen: Float?, event: PointerEvent) {
                    val before = cells[finger] ?: return down(finger, at, size, pen, event)
                    // Fora da grade a última nota continua: o dedo passou da beirada, mas não saiu da tela.
                    val cell = map.cell(at, size) ?: return
                    if (cell == before) return
                    val midi = map.midi(cell % map.columns, cell / map.columns) ?: return
                    val push = strength(at, size, pen)
                    leave(finger)
                    cells[finger] = cell
                    force[cell] = push
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    state.hand.slide(finger, midi, push)
                    version++
                }

                override fun up(finger: Long) {
                    leave(finger)
                    state.hand.lift(finger)
                    version++
                }
            }
        }
        Spacer(
            Modifier.fillMaxSize().fingers(map, touched).drawWithCache {
                val cell = Size(size.width / map.columns, size.height / map.rows)
                val gap = 2.dp.toPx()
                val corner = CornerRadius(6.dp.toPx())
                val names = Array(map.columns * map.rows) { i ->
                    map.midi(i % map.columns, i / map.columns)?.let { measurer.measure(Pitch.name(it, english), style, maxLines = 1) }
                }
                onDrawBehind {
                    version
                    val hints = state.coach.hints
                    val lit = state.lit
                    for (i in force.indices) {
                        val midi = map.midi(i % map.columns, i / map.columns) ?: continue
                        val tonic = map.isTonic(midi)
                        val at = Offset(i % map.columns * cell.width + gap, (map.rows - 1 - i / map.columns) * cell.height + gap)
                        val body = Size(cell.width - gap * 2, cell.height - gap * 2)
                        val on = maxOf(force[i], if (midi in lit) 0.6f else 0f)
                        // Um véu da cor da placa: o nome da nota precisa se ler por cima da areia.
                        drawRoundRect(m.plate.copy(alpha = 0.42f), at, body, corner)
                        if (on > 0f) drawRoundRect(m.note(midi).copy(alpha = 0.45f + 0.5f * on), at, body, corner)
                        val ink = if (on > 0f) m.note(midi) else if (tonic) m.resting else m.outline
                        drawRoundRect(ink, at, body, corner, style = Stroke((if (tonic) 2.4.dp else 1.dp).toPx()))
                        names[i]?.let {
                            val color = if (on > 0.3f) m.onNote else if (tonic) m.grain else m.resting
                            drawText(it, color, at + Offset(7.dp.toPx(), body.height - it.size.height - 5.dp.toPx()))
                        }
                        if (midi in hints) {
                            val corner = at + Offset(body.width - 12.dp.toPx(), 12.dp.toPx())
                            drawCircle(if (on > 0.3f) m.onNote else m.note(midi), 4.5.dp.toPx(), corner)
                        }
                    }
                }
            },
        )
        // Uma caixa invisível por célula, para o leitor de tela dizer e tocar cada uma.
        val wide = maxWidth / map.columns
        val tall = maxHeight / map.rows
        for (i in force.indices) {
            val midi = map.midi(i % map.columns, i / map.columns) ?: continue
            Box(
                Modifier.offset(wide * (i % map.columns), tall * (map.rows - 1 - i / map.columns)).size(wide, tall).semantics {
                    contentDescription = Pitch.name(midi, english)
                    role = Role.Button
                    onClick {
                        scope.launch {
                            try {
                                state.hand.press(-1L - i, midi, 0.8f)
                                delay(500)
                            } finally {
                                state.hand.lift(-1L - i)
                            }
                        }
                        true
                    }
                },
            )
        }
    }
}
