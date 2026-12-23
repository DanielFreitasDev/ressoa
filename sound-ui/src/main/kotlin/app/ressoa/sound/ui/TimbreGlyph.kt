package app.ressoa.sound.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.toPath
import app.ressoa.design.TimbreShape
import app.ressoa.engine.WaveKind
import app.ressoa.theory.Kit
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.Timbres

/**
 * A onda que mais lembra o som [timbre], para ele ter uma forma em [TimbreShape]. Corda de arco é uma serra e clarinete é quase uma
 * quadrada também na física; os outros seguem a família.
 */
fun timbreWave(timbre: String): WaveKind {
    when (timbre) {
        "sine", "sub", "theremin", "flute", "synth-flute", "bass-808" -> return WaveKind.SINE
        "triangle" -> return WaveKind.TRIANGLE
        "square", "clarinet", "chip-lead", "chip-bass", "chip-arp" -> return WaveKind.SQUARE
        "saw", "supersaw" -> return WaveKind.SAW_UP
        "pulse", "music-box", "toy-box" -> return WaveKind.PULSE
    }
    if (Kit.byId(timbre) != null) return WaveKind.WHITE_NOISE
    return when (Timbres[timbre]?.family) {
        TimbreFamily.WAVES, TimbreFamily.KEYS, TimbreFamily.PLUCKED -> WaveKind.TRIANGLE
        TimbreFamily.BOWED, TimbreFamily.LEADS -> WaveKind.SAW_UP
        TimbreFamily.WIND -> WaveKind.SAW_DOWN
        TimbreFamily.BELLS -> WaveKind.PULSE
        TimbreFamily.BASS -> WaveKind.HALF_SINE
        TimbreFamily.PADS -> WaveKind.BROWN_NOISE
        TimbreFamily.PERCUSSION -> WaveKind.WHITE_NOISE
        TimbreFamily.EFFECTS -> WaveKind.PINK_NOISE
        // Timbre feito pela pessoa.
        null -> WaveKind.DRAWN
    }
}

/** A forma do timbre em miniatura. [filled] mostra o escolhido. */
@Composable
fun TimbreGlyph(timbre: String, color: () -> Color, modifier: Modifier = Modifier, filled: Boolean = false) = Spacer(
    modifier.drawWithCache {
        val path = TimbreShape.of(timbreWave(timbre)).toPath().asComposePath()
        val radius = size.minDimension / 2 * 0.92f
        path.transform(Matrix().apply { translate(size.width / 2, size.height / 2); scale(radius, radius) })
        val line = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round)
        onDrawBehind {
            val ink = color()
            if (filled) drawPath(path, ink.copy(alpha = 0.28f))
            drawPath(path, ink, style = line)
        }
    },
)
