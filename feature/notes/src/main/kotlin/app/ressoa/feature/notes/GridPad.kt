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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.ressoa.design.Material
import app.ressoa.design.R as DesignR
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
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
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Que nota mora em cada célula. As linhas contam de baixo para cima, e cada uma começa uma quarta acima da anterior. [first] é o grau da
 * escala no canto de baixo.
 */
@Immutable
internal class GridMap(
    val scale: Scale, val columns: Int, val rows: Int, private val first: Int = corner(scale, columns, rows, MIDDLE) ?: 0,
) {
    private val shift = shift(scale)

    fun midi(column: Int, row: Int): Int = scale.pitch(first + row * shift + column)

    fun isTonic(midi: Int) = midi.mod(12) == scale.tonic

    fun cell(at: Offset, size: IntSize): Int? {
        val column = (at.x / size.width * columns).toInt()
        val row = rows - 1 - (at.y / size.height * rows).toInt()
        return if (at.x < 0 || at.y < 0 || column >= columns || row !in 0 until rows) null else row * columns + column
    }

    companion object {
        const val MIDDLE = 64
        private val PIANO = 21..108

        /** Uma quarta são cinco semitons: três graus em uma escala de sete notas, dois em uma de cinco. */
        private fun shift(scale: Scale): Int = (scale.size * 5 / 12f).roundToInt()

        /**
         * O canto de baixo que deixa a grade inteira dentro de [range] e a nota do meio dela mais perto de [middle]: uma tônica ou, sem
         * [tonic], qualquer grau. Nulo se a grade é maior que a região.
         */
        private fun corner(scale: Scale, columns: Int, rows: Int, middle: Int, range: IntRange = PIANO, tonic: Boolean = true): Int? {
            val last = (rows - 1) * shift(scale) + columns - 1
            return (-6 * scale.size..6 * scale.size step if (tonic) scale.size else 1)
                .filter { scale.pitch(it) >= range.first && scale.pitch(it + last) <= range.last }
                .minByOrNull { abs(scale.pitch(it + last / 2) - middle) }
        }

        /** Só com notas que o timbre toca: em um baixo ou em uma flauta a grade perde linhas antes de ganhar células mudas. */
        fun of(scale: Scale, timbre: TimbreInfo?, width: Dp, height: Dp): GridMap {
            val range = timbre?.let { maxOf(it.low, PIANO.first)..minOf(it.high, PIANO.last) } ?: PIANO
            val middle = timbre?.let { ((it.low + it.high) / 2).coerceIn(40, 76) } ?: MIDDLE
            val widest = (width / 60.dp).toInt().coerceIn(5, 12)
            val tallest = (height / 56.dp).toInt().coerceIn(1, 8)
            for (columns in widest downTo 3) for (rows in tallest downTo minOf(2, tallest)) {
                val loose = corner(scale, columns, rows, middle, range, tonic = false) ?: continue
                // Começar na tônica vale uma linha.
                for (r in rows downTo maxOf(rows - 1, minOf(2, rows))) {
                    corner(scale, columns, r, middle, range)?.let { return GridMap(scale, columns, r, it) }
                }
                return GridMap(scale, columns, rows, loose)
            }
            return GridMap(scale, 3, 2)
        }
    }
}

/** O contorno do que se toca por cima da areia: [Material.outline] some nela, e a célula vira só um nome solto. */
internal val Material.wire: Color get() = lerp(outline, resting, 0.65f)

/** As células riscadas por cima da areia. Vários dedos, e cada um escorrega de célula em célula. */
@Composable
internal fun GridPad(state: NotesState, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val style = RessoaType.tiny.upTo(18.dp)
    val flats = state.scale.prefersFlats
    val sounding = stringResource(DesignR.string.key_sounding)
    val suggested = stringResource(DesignR.string.key_suggested)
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
                    val midi = map.midi(cell % map.columns, cell / map.columns)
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
                    val midi = map.midi(cell % map.columns, cell / map.columns)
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
                    measurer.measure(noteName(Pitch.name(map.midi(i % map.columns, i / map.columns), english, flats)), style, maxLines = 1)
                }
                onDrawBehind {
                    version
                    val hints = state.coach.hints
                    val lit = state.lit
                    for (i in force.indices) {
                        val midi = map.midi(i % map.columns, i / map.columns)
                        val tonic = map.isTonic(midi)
                        val at = Offset(i % map.columns * cell.width + gap, (map.rows - 1 - i / map.columns) * cell.height + gap)
                        val body = Size(cell.width - gap * 2, cell.height - gap * 2)
                        val on = maxOf(force[i], if (midi in lit) 0.6f else 0f)
                        // Um véu da cor da placa: o nome da nota precisa se ler por cima da areia.
                        drawRoundRect(m.plate.copy(alpha = 0.42f), at, body, corner)
                        if (on > 0f) drawRoundRect(m.note(midi).copy(alpha = 0.45f + 0.5f * on), at, body, corner)
                        val ink = if (on > 0f) m.note(midi) else if (tonic) m.resting else m.wire
                        drawRoundRect(ink, at, body, corner, style = Stroke((if (tonic) 2.4.dp else 1.dp).toPx()))
                        val color = if (on > 0.3f) m.onNote else if (tonic) m.grain else m.resting
                        val word = at + Offset(7.dp.toPx(), body.height - names[i].size.height - 5.dp.toPx())
                        // Acesa, a célula já cobre a areia com a cor da nota.
                        if (on > 0.3f) drawText(names[i], color, word) else drawOverSand(names[i], color, m.plate, word)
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
            val midi = map.midi(i % map.columns, i / map.columns)
            Box(
                Modifier.offset(wide * (i % map.columns), tall * (map.rows - 1 - i / map.columns)).size(wide, tall).semantics {
                    contentDescription = Pitch.name(midi, english, flats)
                    if (midi in state.lit) stateDescription = sounding else if (midi in state.coach.hints) stateDescription = suggested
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
