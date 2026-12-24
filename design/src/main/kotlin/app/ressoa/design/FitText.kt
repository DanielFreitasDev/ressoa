package app.ressoa.design

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Texto de uma linha que encolhe até caber na peça, em vez de ser cortado. Com letra grande no celular, é o que mantém as teclas
 * legíveis. [smallest] é um tamanho de verdade na tela: não cresce com a letra do sistema.
 */
@Composable
fun FitText(
    text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified,
    smallest: Dp = 9.dp,
) = FitText(AnnotatedString(text), style, color, modifier, align, smallest)

@Composable
fun FitText(
    text: AnnotatedString, style: TextStyle, color: Color, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified,
    smallest: Dp = 9.dp,
) {
    val low = with(LocalDensity.current) { min(smallest, style.fontSize.toDp()).toSp() }
    val size = remember(style, low) { TextAutoSize.StepBased(low, style.fontSize, 0.25.sp) }
    Text(
        text, modifier, color, autoSize = size, style = style, textAlign = align, maxLines = 1, softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Texto que se estreita antes de quebrar: usa o corte mais largo de [cuts] que couber em uma linha e, se nem o mais estreito couber,
 * passa para duas. A altura das letras não muda, então uma lista de nomes curtos e compridos continua alinhada. Com [single], fica em uma
 * linha: o corte mais estreito encolhe até caber, sem passar de [smallest].
 *
 * @param words os nomes das peças iguais e vizinhas: todas saem na letra em que o mais comprido cabe.
 */
@Composable
fun SnugText(
    text: String, cuts: List<TextStyle>, color: Color, modifier: Modifier = Modifier, single: Boolean = false, smallest: Dp? = null,
    words: List<String> = listOf(text),
) {
    val measurer = rememberTextMeasurer(cuts.size * words.size + 1)
    var shown by remember { mutableStateOf<TextLayoutResult?>(null) }
    val spoken = Modifier.semantics {
        this.text = AnnotatedString(text)
        getTextLayoutResult { found -> shown?.let(found::add) ?: false }
    }
    Layout({}, modifier.then(spoken).drawBehind { shown?.let { drawText(it, color) } }) { _, room ->
        val cut = cuts.firstOrNull { measurer.widest(words, it) <= room.maxWidth }
        val best = when {
            cut != null -> measurer.measure(noteName(text), cut, maxLines = 1, softWrap = false)
            single -> {
                val last = cuts.last()
                val least = smallest?.let { min(it, last.fontSize.toDp()).toSp() } ?: (last.fontSize * 0.6f)
                measurer.alike(text, words, last, last.copy(fontSize = least), room.maxWidth)
            }
            else -> {
                val line = Constraints(maxWidth = room.maxWidth)
                measurer.measure(noteName(text), cuts[cuts.lastIndex / 2], TextOverflow.Ellipsis, maxLines = 2, constraints = line)
            }
        }
        shown = best
        val first = best.firstBaseline.roundToInt()
        val lines = mapOf<AlignmentLine, Int>(FirstBaseline to first, LastBaseline to best.lastBaseline.roundToInt())
        layout(best.size.width.coerceAtLeast(room.minWidth), best.size.height.coerceAtLeast(room.minHeight), lines) {}
    }
}

/** A largura da mais comprida das [words] em uma linha. */
internal fun TextMeasurer.widest(words: List<String>, style: TextStyle): Int =
    words.maxOf { measure(noteName(it), style, maxLines = 1, softWrap = false).size.width }

/** [text] na maior letra em que qualquer das [words] cabe em [room] pixels, entre [smallest] e [style]. */
internal fun TextMeasurer.alike(text: String, words: List<String>, style: TextStyle, smallest: TextStyle, room: Int): TextLayoutResult {
    var size = style.fontSize.value
    // Com a letra do sistema em 200%, o Android aumenta mais as letras pequenas: metade do tamanho não dá metade da largura. A conta se
    // repete até a palavra caber.
    while (size > smallest.fontSize.value) {
        val wide = widest(words, style.copy(fontSize = size.sp))
        if (wide <= room) break
        size = (size * 0.985f * room / wide).coerceAtLeast(smallest.fontSize.value)
    }
    val line = Constraints(maxWidth = room)
    val shown = noteName(text)
    return measure(shown, style.copy(fontSize = size.sp), TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = line)
}

/**
 * O nome de uma nota ou de um acorde com o sustenido e o bemol na altura da letra. A Roboto Flex não tem os dois sinais, e os da fonte
 * que o Android põe no lugar descem abaixo da linha.
 */
fun noteName(text: String): AnnotatedString = buildAnnotatedString {
    text.forEachIndexed { i, letter ->
        when {
            letter == '♯' -> withStyle(SHARP) { append(letter) }
            letter == '♭' -> withStyle(FLAT) { append(letter) }
            text.getOrNull(i + 1) == '♭' -> withStyle(BEFORE_FLAT) { append(letter) }
            else -> append(letter)
        }
    }
}

private val SHARP = SpanStyle(fontSize = 0.96.em, baselineShift = BaselineShift(0.16f))

// Na mesma medida, o bemol daquela fonte sai com metade da altura e encosta na letra de trás.
private val FLAT = SpanStyle(fontSize = 1.3.em, baselineShift = BaselineShift(0.13f))
private val BEFORE_FLAT = SpanStyle(letterSpacing = 0.07.em)

/** A letra cresce com a do sistema só até [largest]: em peças de tamanho fixo e iguais, mantém todas com o mesmo corpo. */
@Composable
fun TextStyle.upTo(largest: Dp): TextStyle = with(LocalDensity.current) {
    val now = fontSize.toDp()
    if (now <= largest) {
        this@upTo
    } else {
        copy(fontSize = largest.toSp(), lineHeight = if (lineHeight.isSp) lineHeight * (largest / now) else lineHeight)
    }
}

/**
 * O tamanho de um título que encolhe até caber em [room] de altura. O ajuste do Compose, com reticências no fim, só olha a largura: em menos
 * altura do que uma linha, o pé das letras ficaria de fora.
 */
@Composable
fun rememberTitleSize(style: TextStyle, room: Dp, smallest: Dp = 17.dp): TextAutoSize {
    val density = LocalDensity.current
    return remember(style, room, smallest, density) {
        with(density) {
            val largest = minOf(style.fontSize.toDp(), room / style.lineHeight.value)
            TextAutoSize.StepBased(minOf(smallest, largest).toSp(), largest.toSp(), 0.5.sp)
        }
    }
}
