package app.ressoa.feature.factory

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.design.Fader
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.SnugText
import app.ressoa.design.StripCell
import app.ressoa.design.choiceRow
import app.ressoa.design.plateScroll
import app.ressoa.design.upTo
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.KnobScale
import app.ressoa.engine.factory.KnobUnit
import app.ressoa.engine.factory.SwayStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** O valor de um controle em palavras de gente: tempos em segundos, velocidades em vezes por segundo. [short] abrevia a unidade. */
@Composable
internal fun knobText(knob: Knob, value: Float, short: Boolean = false): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (knob.unit) {
        KnobUnit.AMOUNT -> "${(value * 100).roundToInt()}%"
        KnobUnit.SECONDS -> seconds(value, locale)
        KnobUnit.HERTZ -> when {
            knob == Knob.CUT -> String.format(locale, "%,d Hz", pretty(value))
            else -> String.format(locale, if (value < 10) "%.1f/s" else "%.0f/s", value)
        }
        KnobUnit.SEMITONES -> stringResource(
            if (short) R.string.knob_semitones_short else R.string.knob_semitones, String.format(locale, "%.1f", value),
        )
        KnobUnit.OCTAVES -> stringResource(
            if (short) R.string.knob_octaves_short else R.string.knob_octaves,
            String.format(locale, if (knob.low < 0) "%+.1f" else "%.1f", value).replace('-', '−'),
        )
        KnobUnit.COPIES -> value.roundToInt().let {
            if (it == 1) stringResource(R.string.unison_one) else stringResource(R.string.unison_many, it)
        }
    }
}

private fun seconds(value: Float, locale: Locale) = when {
    value < 0.1f -> "${(value * 1000).roundToInt()} ms"
    value < 1f -> String.format(locale, "%.2f s", value)
    else -> String.format(locale, "%.1f s", value)
}

/** Dois algarismos bastam: ninguém acerta 4.137 Hz com o dedo. */
private fun pretty(hz: Float): Int = if (hz < 1000) (hz / 10).roundToInt() * 10 else (hz / 100).roundToInt() * 100

@Composable
internal fun knobName(knob: Knob) = if (Ressoa.english) knob.en else knob.pt

/** Com letra grande, dois controles lado a lado põem o valor embaixo do nome, para os dois caberem inteiros. */
internal val stackedKnobs: Boolean @Composable get() = LocalDensity.current.fontScale > 1.3f

/** A altura de uma fileira com dois controles, contando a folga. */
internal val pairHeight: Dp @Composable get() = if (stackedKnobs) 76.dp else 50.dp

/** Um controle do timbre em um deslizante. Os que vão para os dois lados nascem no meio, mesmo com faixas desiguais. */
@Composable
internal fun KnobFader(
    state: FactoryState, knob: Knob, accent: () -> Color, modifier: Modifier = Modifier, stacked: Boolean = false, short: Boolean = false,
) {
    val value = state.design?.get(knob) ?: return
    val split = knob.low < 0
    fun place(value: Float) = when {
        !split -> knob.position(value)
        value < 0 -> 0.5f - 0.5f * value / knob.low
        else -> 0.5f + 0.5f * value / knob.high
    }
    fun at(position: Float) = when {
        !split -> knob.at(position)
        position < 0.5f -> (1 - 2 * position) * knob.low
        else -> (2 * position - 1) * knob.high
    }
    Fader(
        { place(state.design?.get(knob) ?: knob.base) }, { state.set(knob to at(it)) },
        knobName(knob), knobText(knob, value, short), accent,
        if (knob.scale == KnobScale.WHOLE) modifier.byOnes(knob, value) { state.set(knob to it); state.settle() } else modifier,
        center = split, height = if (stacked) pairHeight - 6.dp else 44.dp, stacked = stacked, onDone = state::settle,
    )
}

/** Os passos pequenos do teclado e do leitor de tela não chegam ao número seguinte de um controle que anda de um em um. */
private fun Modifier.byOnes(knob: Knob, value: Float, onChange: (Float) -> Unit) = this
    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(knob.position(value), 0f..1f, steps = (knob.high - knob.low).toInt() - 1) }
    .onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (event.key) {
            Key.DirectionRight -> onChange(value + 1)
            Key.DirectionLeft -> onChange(value - 1)
            else -> return@onPreviewKeyEvent false
        }
        true
    }

/**
 * Nome e valor de um ponto das curvas. É por aqui que o leitor de tela e o teclado mudam o que o dedo arrasta no desenho. Com [line], os
 * dois ficam nas pontas de uma linha, como nos deslizantes ao lado.
 */
@Composable
internal fun KnobValue(state: FactoryState, knob: Knob, modifier: Modifier = Modifier, enabled: Boolean = true, line: Boolean = false) {
    val m = Ressoa.material
    val value = state.design?.get(knob) ?: return
    val name = knobName(knob)
    val text = knobText(knob, value)
    fun move(position: Float) {
        state.set(knob to knob.at(position))
        state.settle()
    }
    val place = modifier
        .onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || !enabled) return@onKeyEvent false
            when (event.key) {
                Key.DirectionRight -> move(knob.position(value) + 0.02f)
                Key.DirectionLeft -> move(knob.position(value) - 0.02f)
                else -> return@onKeyEvent false
            }
            true
        }
        .focusable(enabled)
        .clearAndSetSemantics {
            contentDescription = name
            stateDescription = text
            if (enabled) {
                progressBarRangeInfo = ProgressBarRangeInfo(knob.position(value), 0f..1f)
                setProgress { move(it); true }
            }
        }
    val ink = if (enabled) m.grain else m.resting
    if (line) {
        val cuts = RessoaType.tightCuts.map { it.upTo(18.dp) }
        // Quem explora a tela com o dedo e o leitor ligado precisa achar cada linha.
        Row(place.heightIn(min = 24.dp).padding(top = 2.dp, bottom = 8.dp)) {
            SnugText(name, cuts, m.resting, Modifier.weight(1f).alignByBaseline().padding(end = 6.dp), single = true, smallest = 9.dp)
            Text(text, Modifier.alignByBaseline(), ink, maxLines = 1, softWrap = false, style = cuts.first())
        }
        return
    }
    Column(place, horizontalAlignment = Alignment.CenterHorizontally) {
        val cuts = RessoaType.tightCuts.map { it.upTo(17.dp) }
        SnugText(name, cuts, m.resting, single = true, smallest = 9.dp)
        SnugText(text, cuts, ink, single = true, smallest = 9.dp)
    }
}

/** Com a letra grande do Android, o que não couber rola. */
@Composable
internal fun MovementPanel(state: FactoryState, accent: () -> Color, cells: Dp, modifier: Modifier) {
    val design = state.design ?: return
    val m = Ressoa.material
    val sways = design[Knob.SWAY_VOLUME] > 0 || design[Knob.SWAY_BRIGHT] > 0
    Column(modifier.plateScroll().padding(horizontal = 20.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        PairOf(state, Knob.VIBRATO, Knob.VIBRATO_SPEED, accent)
        PairOf(state, Knob.SWAY_VOLUME, Knob.SWAY_BRIGHT, accent)
        KnobFader(state, Knob.SWAY_SPEED, accent, Modifier.fillMaxWidth().padding(vertical = 3.dp))
        val english = Ressoa.english
        val names = SwayStyle.entries.map { if (english) it.en else it.pt }
        Row(Modifier.fillMaxWidth().height(cells).choiceRow()) {
            for (style in SwayStyle.entries) {
                val on = style == design.sway
                StripCell(names[style.ordinal], on, { state.set(style) }, Modifier.weight(1f), words = names) {
                    SwayGlyph(style, { if (on && sways) accent() else if (on) m.grain else m.resting }, on)
                }
            }
        }
    }
}

@Composable
internal fun EffectsPanel(state: FactoryState, accent: () -> Color, modifier: Modifier) {
    Column(modifier.plateScroll().padding(horizontal = 20.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        PairOf(state, Knob.UNISON, Knob.SPREAD, accent, brief = true)
        PairOf(state, Knob.DIRT, Knob.METAL, accent, brief = true)
        PairOf(state, Knob.BREATH, Knob.CHORUS, accent, brief = true)
        PairOf(state, Knob.ROOM, Knob.ECHO, accent, brief = true)
    }
}

/** Dois controles lado a lado. Com nomes curtos ([brief]), o valor só desce para baixo do nome em uma janela estreita. */
@Composable
internal fun PairOf(
    state: FactoryState, left: Knob, right: Knob, accent: () -> Color, modifier: Modifier = Modifier, brief: Boolean = false,
) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        val slim = maxWidth < 300.dp
        val stacked = stackedKnobs && (slim || !brief)
        // Em meia tela dividida, "oitavas" por extenso tomaria o lugar do nome do controle.
        val short = slim && !stacked
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            KnobFader(state, left, accent, Modifier.weight(1f), stacked, short)
            KnobFader(state, right, accent, Modifier.weight(1f), stacked, short)
        }
    }
}

@Composable
private fun SwayGlyph(style: SwayStyle, color: () -> Color, on: Boolean) {
    Spacer(
        Modifier.size(52.dp, 22.dp).drawWithCache {
            val path = Path()
            val inset = 2.dp.toPx()
            val w = size.width - inset * 2
            val h = size.height - inset * 2
            fun point(x: Float, y: Float) {
                if (path.isEmpty) path.moveTo(inset + w * x, inset + h * y) else path.lineTo(inset + w * x, inset + h * y)
            }
            fun step(i: Int, of: Int, y: Float) {
                point(i.toFloat() / of, y)
                point((i + 1f) / of, y)
            }
            when (style) {
                SwayStyle.SMOOTH -> for (i in 0..48) point(i / 48f, (0.5 - 0.5 * sin(4 * PI * i / 48)).toFloat())
                SwayStyle.ON_OFF -> for (i in 0..3) step(i, 4, i % 2f)
                SwayStyle.STEPS -> floatArrayOf(0.55f, 0.1f, 0.75f, 0.35f, 1f, 0.2f).forEachIndexed { i, y -> step(i, 6, y) }
            }
            val line = Stroke((if (on) 2.6.dp else 1.6.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind { drawPath(path, color(), style = line) }
        },
    )
}
