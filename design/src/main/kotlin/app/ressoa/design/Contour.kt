package app.ressoa.design

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap

/** Notas prontas para desenhar: começo e fim de 0 a 1, e a altura em número MIDI. */
@Immutable
class Outline(val from: FloatArray, val to: FloatArray, val midi: IntArray) {
    val size: Int get() = midi.size

    companion object {
        /** Os primeiros [bars] compassos da melodia, que é por onde se reconhece uma música. */
        fun of(song: Song, bars: Int = 8): Outline {
            val track = song.track(Role.MELODY)
                ?: song.tracks.firstOrNull { it.role != Role.DRUMS }
                ?: return Outline(FloatArray(0), FloatArray(0), IntArray(0))
            val first = track.notes.minOfOrNull { it.start } ?: 0
            val span = (TempoMap(song).meter(0).barTicks * bars).coerceAtMost(maxOf(song.lengthTicks - first, 1))
            return of(track.notes.filter { it.start < first + span }, first, span)
        }

        fun of(notes: List<Note>, start: Int, span: Int): Outline {
            val sorted = notes.sortedBy { it.start }
            return Outline(
                FloatArray(sorted.size) { (sorted[it].start - start).toFloat() / span },
                FloatArray(sorted.size) { ((sorted[it].end - start).toFloat() / span).coerceAtMost(1f) },
                IntArray(sorted.size) { sorted[it].pitch },
            )
        }
    }
}

/**
 * O contorno de uma melodia: cada nota é um traço na altura dela, ligado ao próximo por um fio. É o que o Ressoa usa no lugar da
 * capa de um disco.
 *
 * Calada, a melodia aparece na cor do grão parado. As notas antes de [lit], de 0 a 1, ganham a cor da altura.
 */
@Composable
fun Contour(outline: Outline, modifier: Modifier = Modifier, stroke: Dp = 2.4.dp, lit: () -> Float = { 0f }) {
    val m = Ressoa.material
    val colors = remember(outline, m) { Array(outline.size) { m.note(outline.midi[it]) } }
    Spacer(
        modifier.drawWithCache {
            val line = stroke.toPx()
            val thread = 0.8.dp.toPx()
            val low = outline.midi.minOrNull() ?: 60
            // Melodia de poucas notas não pode virar um serrote: a altura nunca cobre menos de uma oitava.
            val spread = maxOf((outline.midi.maxOrNull() ?: 72) - low, 12)
            val margin = (spread - ((outline.midi.maxOrNull() ?: 72) - low)) / 2f
            val room = size.height - line
            val y = FloatArray(outline.size) { line / 2 + room * (1f - (outline.midi[it] - low + margin) / spread) }
            val left = FloatArray(outline.size) { line / 2 + outline.from[it] * (size.width - line) }
            val right = FloatArray(outline.size) { maxOf(left[it] + 0.1f, line / 2 + outline.to[it] * (size.width - line) - line * 1.3f) }
            val quiet: Color = m.resting
            onDrawBehind {
                val until = lit()
                for (i in 0 until outline.size) {
                    val color = if (outline.from[i] < until) colors[i] else quiet
                    if (i + 1 < outline.size && left[i + 1] > right[i]) {
                        drawLine(color.copy(alpha = 0.45f), Offset(right[i], y[i]), Offset(left[i + 1], y[i + 1]), thread)
                    }
                    drawLine(color, Offset(left[i], y[i]), Offset(right[i], y[i]), line, StrokeCap.Round)
                }
            }
        },
    )
}
