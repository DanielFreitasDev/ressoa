package app.ressoa.feature.songs

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.design.wavePath
import app.ressoa.theory.Song
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.Ornament
import app.ressoa.theory.vary.RhythmChange
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sin

/** Uma roupagem, desenhada pela onda que ela faz soar. */
@Composable
internal fun SkinGlyph(skin: Skin, color: () -> Color, modifier: Modifier = Modifier, stroke: Dp = 1.8.dp) {
    val wave = remember(skin) { FloatArray(POINTS) { skin.wave(it / (POINTS - 1f)) } }
    Spacer(
        modifier.drawWithCache {
            val line = stroke.toPx() * if (skin == Skin.SPEAKER_SHAKER) 1.7f else 1f
            val path = wavePath(wave, size.width, size.height, 1f, line)
            val style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind { drawPath(path, color(), style = style) }
        },
    )
}

private const val POINTS = 240

/** [x] vai de 0 a 1 no desenho inteiro. */
private fun Skin.wave(x: Float): Float {
    fun s(cycles: Float, phase: Float = 0f) = sin((x * cycles + phase) * 2 * PI.toFloat())
    return when (this) {
        // Corda tangida: ataque cheio de harmônicos, que somem primeiro.
        Skin.INSTRUMENTS -> exp(-2.6f * x) * (0.62f * s(6f) + 0.34f * s(12f, 0.1f) + 0.30f * exp(-3f * x) * s(18f, 0.2f)) * 1.05f
        Skin.PURE_WAVES -> s(2f) * 0.95f
        Skin.CHIPTUNE -> if (x < 0.5f) sign(s(5f, 0.001f)) * 0.8f else ((x * 6 % 1f) * 4).toInt() / 3f * 1.6f - 0.8f
        // Duas lâminas tocadas uma depois da outra.
        Skin.MUSIC_BOX -> (exp(-7f * (x % 0.5f) * 2) * s(if (x < 0.5f) 16f else 22f)) * 0.95f
        Skin.ELECTRONIC -> ((x * 3.5f % 1f) * 2 - 1) * 0.78f + 0.2f * ((x * 7.3f % 1f) * 2 - 1)
        Skin.SPEAKER_SHAKER -> s(1.5f) * 0.92f
    }
}

/** Um desenho de poucos pontos: lugar de 0 a 1, da esquerda para a direita e de baixo para cima, e tamanho de cada um. */
@Immutable
internal class Dots(vararg val at: Triple<Float, Float, Float>, val linked: Boolean = false)

@Composable
internal fun DotGlyph(dots: Dots, color: () -> Color, modifier: Modifier = Modifier) = Spacer(
    modifier.drawBehind {
        val unit = 3.4.dp.toPx()
        val room = size.height - unit * 2
        val wide = size.width - unit * 2
        fun place(i: Int) = Offset(unit + dots.at[i].first * wide, unit + (1 - dots.at[i].second) * room)
        if (dots.linked) for (i in 1 until dots.at.size) drawLine(color().copy(alpha = 0.55f), place(i - 1), place(i), 1.4.dp.toPx(), StrokeCap.Round)
        for (i in dots.at.indices) drawCircle(color(), unit * dots.at[i].third, place(i))
    },
)

private fun dot(x: Float, y: Float = 0.5f, size: Float = 0.7f) = Triple(x, y, size)

/** A levada de cada ritmo: onde caem os baixos, maiores e embaixo, e os acordes. */
internal val RhythmChange.dots: Dots
    get() = when (this) {
        RhythmChange.KEEP -> Dots()
        RhythmChange.COMMON_TIME -> Dots(dot(0f, 0f, 1f), dot(0.33f, 0.8f), dot(0.67f, 0f, 1f), dot(1f, 0.8f))
        RhythmChange.WALTZ -> Dots(dot(0f, 0f, 1f), dot(0.5f, 0.8f), dot(1f, 0.8f))
        RhythmChange.SAMBA -> Dots(
            dot(0f, 0f, 0.8f), dot(0.12f, 0.9f, 0.6f), dot(0.31f, 0.9f, 0.6f), dot(0.44f, 0.9f, 0.6f), dot(0.5f, 0f, 1.1f), dot(0.69f, 0.9f, 0.6f), dot(1f, 0.9f, 0.6f),
        )
        RhythmChange.BALLAD -> Dots(dot(0f, 0f, 0.9f), dot(0.25f, 0.35f, 0.6f), dot(0.5f, 0.7f, 0.6f), dot(0.75f, 1f, 0.6f), dot(1f, 0.7f, 0.6f), linked = true)
        RhythmChange.SYNCOPATED -> Dots(dot(0f), dot(0.18f, 0.5f, 1f), dot(0.5f), dot(0.68f, 0.5f, 1f), dot(1f))
    }

internal val Ornament.dots: Dots
    get() = when (this) {
        Ornament.MORDENT -> Dots(dot(0.3f, 0.35f, 0.5f), dot(0.42f, 0.85f, 0.5f), dot(0.54f, 0.35f, 1f), linked = true)
        Ornament.PASSING -> Dots(dot(0.1f, 0f, 1f), dot(0.37f, 0.33f, 0.5f), dot(0.63f, 0.66f, 0.5f), dot(0.9f, 1f, 1f), linked = true)
        Ornament.NEIGHBOR -> Dots(dot(0.1f, 0.3f, 1f), dot(0.5f, 0.8f, 0.6f), dot(0.9f, 0.3f, 1f), linked = true)
        Ornament.ARPEGGIO -> Dots(dot(0.2f, 0f, 0.8f), dot(0.4f, 0.33f, 0.8f), dot(0.6f, 0.66f, 0.8f), dot(0.8f, 1f, 0.8f))
    }

/** Tríade: a nota do meio, mais alta no modo maior e mais baixa no menor, é a que muda a cor da música. */
internal fun modeDots(minor: Boolean) = Dots(dot(0.5f, 0f, 0.9f), dot(0.5f, if (minor) 0.36f else 0.64f, 1.1f), dot(0.5f, 1f, 0.9f))

/** As notas de uma camada em um trecho curto da música: começo, fim e altura, tudo de 0 a 1. */
@Immutable
internal class LayerMarks(val from: FloatArray, val to: FloatArray, val height: FloatArray, val midi: IntArray)

internal fun layerMarks(song: Song, tracks: List<Int>, bars: Int = 2): LayerMarks {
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

/** Uma camada da música, pelas notas dela. Desligada, um risco corta o desenho. */
@Composable
internal fun LayerGlyph(marks: LayerMarks, on: Boolean, percussion: Boolean, color: (midi: Int) -> Color, off: Color, modifier: Modifier = Modifier) = Spacer(
    modifier.drawBehind {
        val line = 2.2.dp.toPx()
        val room = size.height - line
        for (i in marks.midi.indices) {
            val x = line / 2 + marks.from[i] * (size.width - line)
            val y = line / 2 + (1 - marks.height[i]) * room
            val until = if (percussion) x + 0.1f else maxOf(x + 0.1f, line / 2 + marks.to[i] * (size.width - line) - line * 1.2f)
            drawLine(if (on) color(marks.midi[i]) else off.copy(alpha = 0.45f), Offset(x, y), Offset(until, y), line, StrokeCap.Round)
        }
        if (!on) drawLine(off, Offset(size.width * 0.12f, size.height * 0.94f), Offset(size.width * 0.88f, size.height * 0.06f), 1.6.dp.toPx(), StrokeCap.Round)
    },
)
