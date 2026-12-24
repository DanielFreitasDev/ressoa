package app.ressoa.sound.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ressoa.playback.Layer
import app.ressoa.theory.Song

/** As notas de uma camada em um trecho curto da música: começo, fim e altura, tudo de 0 a 1. */
@Immutable
class LayerMarks(val from: FloatArray, val to: FloatArray, val height: FloatArray, val midi: IntArray)

fun layerMarks(song: Song, tracks: List<Int>, bars: Int = 2): LayerMarks {
    val notes = tracks.flatMap { song.tracks[it].notes }.sortedBy { it.start }
    val bar = song.meters.last().barTicks
    val first = (notes.firstOrNull()?.start ?: 0) / bar * bar
    val span = bar * bars
    val shown = notes.takeWhile { it.start < first + span }
    val low = shown.minOfOrNull { it.pitch } ?: 60
    val spread = maxOf((shown.maxOfOrNull { it.pitch } ?: 72) - low, 7)
    return LayerMarks(
        FloatArray(shown.size) { (shown[it].start - first).toFloat() / span },
        FloatArray(shown.size) { ((shown[it].end - first).toFloat() / span).coerceAtMost(1f) },
        FloatArray(shown.size) { (shown[it].pitch - low).toFloat() / spread },
        IntArray(shown.size) { shown[it].pitch },
    )
}

@Composable
fun layerName(layer: Layer): String = stringResource(
    when (layer) {
        Layer.MELODY -> R.string.layer_melody
        Layer.CHORDS -> R.string.layer_chords
        Layer.BASS -> R.string.layer_bass
        Layer.DRUMS -> R.string.layer_drums
        Layer.EXTRAS -> R.string.layer_extras
    },
)

/** Uma camada da música, pelas notas dela. Desligada, um risco corta o desenho. */
@Composable
fun LayerGlyph(
    marks: LayerMarks, on: Boolean, percussion: Boolean, color: (midi: Int) -> Color, off: Color, modifier: Modifier = Modifier,
) = Spacer(
    modifier.drawBehind {
        val line = 2.2.dp.toPx()
        val room = size.height - line
        for (i in marks.midi.indices) {
            val x = line / 2 + marks.from[i] * (size.width - line)
            val y = line / 2 + (1 - marks.height[i]) * room
            val until = if (percussion) x + 0.1f else maxOf(x + 0.1f, line / 2 + marks.to[i] * (size.width - line) - line * 1.2f)
            drawLine(if (on) color(marks.midi[i]) else off.copy(alpha = 0.45f), Offset(x, y), Offset(until, y), line, StrokeCap.Round)
        }
        if (!on) drawLine(
            off, Offset(size.width * 0.12f, size.height * 0.94f), Offset(size.width * 0.88f, size.height * 0.06f), 1.6.dp.toPx(),
            StrokeCap.Round,
        )
    },
)
