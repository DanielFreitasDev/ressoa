package app.ressoa.feature.create

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.theory.Drum
import app.ressoa.theory.compose.DrumWriter
import app.ressoa.theory.compose.Grid
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Part
import app.ressoa.theory.compose.Style
import kotlin.math.roundToInt

/** Uma volta da levada em pontos: [steps] colunas no tempo e quatro alturas, do grave embaixo ao agudo em cima. */
@Immutable
internal class Beat(
    val steps: Int,
    /** Quanto tempo o desenho cobre. */
    val ticks: Int,
    val column: IntArray, val row: IntArray, val force: FloatArray,
) {
    companion object {
        const val ROWS = 4
        private const val MOST_STEPS = 16

        fun of(style: Style): Beat = style.feels.firstNotNullOfOrNull { it.groove }
            ?.let { main ->
                val grooves = listOf(main) + style.layers.mapNotNull { it.groove }
                of(style, grooves.flatMap { it.lines }.map { (drum, text) -> height(drum) to text })
            }
            ?: accompaniment(style)

        /** Estilo sem bateria: o desenho é o do acompanhamento, cada voz na sua altura. */
        private fun accompaniment(style: Style): Beat {
            val comp = style.layers.firstNotNullOfOrNull { it.part as? Part.Comp } ?: return Beat(
                1, style.cellTicks, IntArray(0), IntArray(0), FloatArray(0),
            )
            val text = Grid.cell(comp.patterns.first(), 0)
            val lines = (0 until comp.voices).map { voice ->
                val own = text.map { if (!it.isDigit()) it else if (it.digitToInt() == voice) 'x' else '.' }
                voice * (ROWS - 1) / (comp.voices - 1).coerceAtLeast(1) to own.joinToString("")
            }
            return of(style, lines)
        }

        private fun of(style: Style, lines: List<Pair<Int, String>>): Beat {
            val texts = lines.map { (row, text) -> row to Grid.cell(text, 0) }
            val full = texts.maxOf { it.second.length }
            // Célula de dois compassos: o primeiro basta para reconhecer.
            val shown = if (full > MOST_STEPS && full % 2 == 0) full / 2 else full
            val force = Array(ROWS) { FloatArray(shown) }
            for ((row, text) in texts) text.forEachIndexed { i, c ->
                // Cada linha pode ter a sua grade.
                val at = i * full / text.length
                if (at < shown) force[row][at] = maxOf(force[row][at], weight(c))
            }
            val hits = (0 until ROWS).flatMap { row -> (0 until shown).filter { force[row][it] > 0 }.map { row to it } }
            return Beat(
                shown, style.cellTicks * shown / full, IntArray(hits.size) { hits[it].second }, IntArray(hits.size) { hits[it].first },
                FloatArray(hits.size) { force[hits[it].first][hits[it].second] },
            )
        }

        private fun weight(c: Char) = when (c) { 'X' -> 1f; 'x' -> 0.78f; 'o' -> 0.62f; ',' -> 0.48f; else -> 0f }

        private fun height(drum: Drum): Int = when {
            drum.midi in DrumWriter.KICKS -> 0
            drum in LOW -> 1
            drum in HIGH -> 3
            else -> 2
        }

        private val LOW = setOf(Drum.TOM_LOW, Drum.TOM_MID, Drum.TOM_HIGH, Drum.CONGA_LOW, Drum.CONGA_OPEN, Drum.CONGA_MUTE)
        private val HIGH = setOf(
            Drum.HAT_CLOSED, Drum.HAT_OPEN, Drum.HAT_PEDAL, Drum.RIDE, Drum.CRASH, Drum.SHAKER, Drum.TAMBOURINE, Drum.AGOGO_HIGH,
            Drum.AGOGO_LOW, Drum.GUIRO,
        )
    }
}

/** A levada de um estilo. Com a música dele tocando, a coluna de agora cresce: [tick] é lido na hora de desenhar. */
@Composable
internal fun BeatGlyph(beat: Beat, color: () -> Color, modifier: Modifier = Modifier, tick: (() -> Double)? = null) = Spacer(
    modifier.drawBehind {
        val most = (size.width / beat.steps * 0.62f).coerceIn(1.8.dp.toPx(), 2.6.dp.toPx())
        val now = tick?.let { ((it() % beat.ticks) / beat.ticks * beat.steps).toInt() } ?: -1
        val ink = color()
        for (i in beat.column.indices) {
            val x = (beat.column[i] + 0.5f) * size.width / beat.steps
            val y = most + (Beat.ROWS - 1 - beat.row[i]) * (size.height - most * 2) / (Beat.ROWS - 1)
            drawCircle(ink, most * beat.force[i] * if (beat.column[i] == now) 1.5f else 1f, Offset(x, y))
        }
    },
)

/** Um clima, desenhado pelo que ele faz com a melodia: quantas notas, se sobem ou descem, quanto saltam e quão soltas são. */
@Composable
internal fun MoodGlyph(mood: Mood, color: () -> Color, modifier: Modifier = Modifier, stroke: Dp = 2.2.dp) {
    val heights = remember(mood) {
        val count = 5 + ((mood.density + 1) * 2).roundToInt()
        val raw = FloatArray(count) { i ->
            SHAPE[i % SHAPE.size] * (0.25f + mood.leap.toFloat() * 0.75f) + mood.brightness.toFloat() * 0.7f * i / (count - 1)
        }
        val low = raw.min()
        val spread = maxOf(raw.max() - low, 1f)
        // Registro grave desenha embaixo; agudo, em cima.
        val lift = (1 - (raw.max() - low) / spread) * (mood.register + 4) / 8f
        FloatArray(count) { (raw[it] - low) / spread + lift }
    }
    Spacer(
        modifier.drawBehind {
            val line = stroke.toPx() * (1f + mood.force / 30f)
            val slot = size.width / heights.size
            for (i in heights.indices) {
                val x = slot * i + line / 2
                val y = line / 2 + (1 - heights[i]) * (size.height - line)
                drawLine(
                    color(), Offset(x, y), Offset(maxOf(x + 0.1f, x + slot * mood.gate.toFloat() - line * 1.4f), y), line, StrokeCap.Round,
                )
            }
        },
    )
}

private val SHAPE = floatArrayOf(0f, 0.45f, 0.2f, 1f, 0.6f, 0.8f, 0.3f, 0.5f)
