package app.ressoa.design

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.ressoa.theory.Pitch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** A letra dos nomes das teclas cresce com a do sistema até o nome mais largo encher a tecla. */
@Composable
private fun pianoNameStyle(measurer: TextMeasurer, keyWidth: Dp, english: Boolean): TextStyle {
    val density = LocalDensity.current
    return remember(measurer, keyWidth, density, english) {
        val style = RessoaType.tiny
        val whites = (60..71).filterNot(Keyboard::isBlack)
        val widest = whites.maxOf { measurer.measure(Pitch.name(it, english), style, maxLines = 1).size.width }
        val fit = with(density) { (keyWidth - 6.dp).toPx() } / widest
        if (fit >= 1f) style else style.copy(fontSize = style.fontSize * fit, lineHeight = style.lineHeight * fit)
    }
}

/** Contas do teclado. As teclas brancas são numeradas desde o Dó mais grave da numeração MIDI. */
internal object Keyboard {
    private val classes = intArrayOf(0, 2, 4, 5, 7, 9, 11)

    fun isBlack(midi: Int) = midi.mod(12) !in classes

    fun white(index: Int): Int = index.floorDiv(7) * 12 + classes[index.mod(7)]

    /** Número da tecla branca de [midi]; para uma preta, o da branca à esquerda dela. */
    fun index(midi: Int): Int = midi.floorDiv(12) * 7 + classes.indexOfLast { it <= midi.mod(12) }

    /** Centro da tecla preta, em larguras de tecla branca, com o deslocamento de um piano de verdade. */
    fun blackCenter(midi: Int): Float = index(midi) + 1f + when (midi.mod(12)) {
        1 -> -0.08f
        3 -> 0.08f
        6 -> -0.12f
        10 -> 0.12f
        else -> 0f
    }

    const val BLACK_WIDTH = 0.58f
    const val BLACK_HEIGHT = 0.61f

    /** De Lá0 a Dó8: as 52 teclas brancas de um piano. */
    const val FIRST = 5 + 7
    const val COUNT = 52
}

/** Que pedaço do piano está à vista. */
@Stable
class PianoState(first: Float) {
    /** Tecla branca na borda esquerda, contando desde o Lá0. Aceita meia tecla, enquanto o dedo arrasta. */
    var left by mutableFloatStateOf(first)
        private set

    var visible by mutableFloatStateOf(10f)
        internal set

    fun moveTo(left: Float) {
        this.left = left.coerceIn(0f, (Keyboard.COUNT - visible).coerceAtLeast(0f))
    }

    /** Mostra [midi] no meio, se ele estiver fora da vista. */
    fun reveal(midi: Int) {
        val at = Keyboard.index(midi) - Keyboard.FIRST + 0.5f
        if (at < left + 0.5f || at > left + visible - 0.5f) moveTo(floor(at - visible / 2))
    }

    /** Põe no meio da janela o ponto [share] da régua, de 0 a 1. */
    internal fun center(share: Float) = moveTo(share * Keyboard.COUNT - visible / 2)

    /** Quantas oitavas a janela anda de uma ponta à outra do piano. */
    internal val octaves: Int get() = (ceil((Keyboard.COUNT - visible - FIRST_C) / 7).toInt() + 1).coerceAtLeast(1)

    /** A oitava na borda esquerda, contada a partir do Lá0: com 1, a janela começa no Dó1. */
    internal val octave: Float get() = ((left - FIRST_C) / 7 + 1).coerceIn(0f, octaves.toFloat())

    internal fun showOctave(octave: Int) = moveTo(if (octave <= 0) 0f else FIRST_C + (octave - 1) * 7f)

    /** Da primeira à última tecla branca que aparece inteira. */
    internal val view: IntRange
        get() = Keyboard.white(ceil(left - 0.05f).toInt() + Keyboard.FIRST)..
            Keyboard.white((floor(left + visible + 0.05f).toInt() - 1).coerceAtMost(Keyboard.COUNT - 1) + Keyboard.FIRST)

    companion object {
        /** O Dó1 é a terceira tecla branca do piano. */
        private const val FIRST_C = 2f

        val Saver: Saver<PianoState, Float> = Saver({ it.left }, { PianoState(it) })
    }
}

/** Começa com o Dó de [octave] na borda esquerda. */
@Composable
fun rememberPianoState(octave: Int = 4): PianoState =
    rememberSaveable(saver = PianoState.Saver) { PianoState((Keyboard.index((octave + 1) * 12) - Keyboard.FIRST).toFloat()) }

/**
 * Teclado de piano para vários dedos. Mais embaixo na tecla soa mais forte, e escorregar passa de uma tecla para a outra.
 *
 * @param lit força de 0 a 1 com que a tecla acende por fora, como no Tocar junto. Lida a cada desenho.
 * @param hints notas sugeridas, marcadas com um ponto na cor delas.
 * @param names mostra o nome de todas as brancas; sem ele, só o dos Dós.
 */
@Composable
fun Piano(
    state: PianoState,
    onDown: (finger: Long, midi: Int, force: Float) -> Unit,
    onUp: (finger: Long, midi: Int) -> Unit,
    modifier: Modifier = Modifier,
    onSlide: (finger: Long, from: Int, to: Int, force: Float) -> Unit = { finger, from, to, force ->
        onUp(finger, from)
        onDown(finger, to, force)
    },
    keyWidth: Dp = 38.dp,
    lit: (Int) -> Float = { 0f },
    hints: Set<Int> = emptySet(),
    names: Boolean = false,
) {
    val m = Ressoa.material
    val english = Ressoa.english
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val nameStyle = pianoNameStyle(measurer, keyWidth, english)
    val scope = rememberCoroutineScope()
    val suggested = stringResource(R.string.key_suggested)
    val sounding = stringResource(R.string.key_sounding)
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    val slide by rememberUpdatedState(onSlide)
    // Força de cada tecla sob os dedos, e um contador que o desenho lê para saber que algo mudou.
    val held = remember { FloatArray(128) }
    var version by remember { mutableIntStateOf(0) }

    // Em bloco: a régua das oitavas aceita o toque por cima das teclas, e o leitor de tela a diria no meio delas.
    BoxWithConstraints(modifier.fillMaxWidth().clipToBounds().readTogether()) {
        val whites = (maxWidth / keyWidth).coerceIn(5f, Keyboard.COUNT.toFloat())
        state.visible = whites
        if (state.left > Keyboard.COUNT - whites) state.moveTo(state.left)
        Spacer(
            Modifier
                .fillMaxSize()
                .pointerInput(state) {
                    fun keyAt(p: Offset): Int {
                        val step = size.width / state.visible
                        val x = p.x / step + state.left + Keyboard.FIRST
                        if (p.y < size.height * Keyboard.BLACK_HEIGHT) {
                            val near = Keyboard.white(floor(x).toInt())
                            for (midi in intArrayOf(near - 1, near + 1)) {
                                val nearCenter = kotlin.math.abs(x - Keyboard.blackCenter(midi)) < Keyboard.BLACK_WIDTH / 2
                                if (Keyboard.isBlack(midi) && nearCenter) return midi
                            }
                        }
                        return Keyboard.white(floor(x).toInt()).coerceIn(21, 108)
                    }

                    fun forceAt(p: Offset, midi: Int, pen: Float?): Float {
                        val tall = size.height * if (Keyboard.isBlack(midi)) Keyboard.BLACK_HEIGHT else 1f
                        return pen ?: (0.40f + 0.60f * (p.y / tall)).coerceIn(0.40f, 1f)
                    }

                    awaitEachGesture {
                        val fingers = HashMap<Long, Int>()
                        // Onde cada dedo estava quando entrou na tecla. A régua anda por baixo de um dedo parado, e ele fica na nota dele.
                        val entered = HashMap<Long, Offset>()
                        try {
                            do {
                                val event = awaitPointerEvent()
                                for (change in event.changes) {
                                    val id = change.id.value
                                    val before = fingers[id]
                                    // A tela que sai chega com os dedos novos já tomados.
                                    if (before == null && change.isConsumed) continue
                                    val pen = if (change.type == PointerType.Stylus) change.pressure.coerceIn(0.1f, 1f) else null
                                    if (before == null && change.pressed) {
                                        val key = keyAt(change.position)
                                        val force = forceAt(change.position, key, pen)
                                        fingers[id] = key
                                        entered[id] = change.position
                                        held[key] = force
                                        haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                                        down(id, key, force)
                                    } else if (change.pressed && before != null) {
                                        val walked = (change.position - (entered[id] ?: change.position)).getDistance()
                                        val key = if (walked < STILL.toPx()) before else keyAt(change.position)
                                        if (key != before) {
                                            entered[id] = change.position
                                            val force = forceAt(change.position, key, pen)
                                            fingers[id] = key
                                            if (before !in fingers.values) held[before] = 0f
                                            held[key] = force
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                            slide(id, before, key, force)
                                        }
                                    } else if (!change.pressed && before != null) {
                                        fingers.remove(id)
                                        if (before !in fingers.values) held[before] = 0f
                                        up(id, before)
                                    }
                                    change.consume()
                                }
                                version++
                            } while (event.changes.any { it.pressed })
                        } finally {
                            // Gesto cancelado pelo sistema: nenhuma nota pode ficar presa.
                            fingers.forEach { (id, midi) -> held[midi] = 0f; up(id, midi) }
                            version++
                        }
                    }
                }
                .drawWithCache {
                    val labels = HashMap<Int, TextLayoutResult>()
                    onDrawBehind {
                        version
                        drawKeys(m, state, { midi -> maxOf(held[midi], lit(midi)) }, hints) { midi ->
                            if (names || midi.mod(12) == 0) {
                                labels.getOrPut(midi) { measurer.measure(Pitch.name(midi, english), nameStyle, maxLines = 1) }
                            } else {
                                null
                            }
                        }
                    }
                },
        )
        SideGuards(Modifier.align(Alignment.BottomStart), Modifier.align(Alignment.BottomEnd))
        // Uma caixa invisível por tecla, para o leitor de tela dizer e tocar cada uma.
        val step = maxWidth / whites
        for (index in floor(state.left).toInt()..ceil(state.left + whites).toInt().coerceAtMost(Keyboard.COUNT - 1)) {
            val white = Keyboard.white(index + Keyboard.FIRST)
            for (midi in intArrayOf(white, white + 1)) {
                if (midi == white + 1 && !Keyboard.isBlack(midi)) continue
                val black = midi != white
                val wide = if (black) Keyboard.BLACK_WIDTH else 1f
                val at = (if (black) Keyboard.blackCenter(midi) - Keyboard.FIRST - wide / 2 else index.toFloat()) - state.left
                // Uma tecla de que só a beirada aparece seria lida fora da ordem, e o dedo não a acha.
                if (minOf(at + wide, whites) - maxOf(at, 0f) < wide / 3) continue
                Box(
                    Modifier
                        .offset(step * at)
                        .size(step * wide, maxHeight * (if (black) Keyboard.BLACK_HEIGHT else 1f))
                        .semantics {
                            contentDescription = Pitch.name(midi, english)
                            role = Role.Button
                            if (lit(midi) > 0f) stateDescription = sounding else if (midi in hints) stateDescription = suggested
                            onClick {
                                scope.launch {
                                    try {
                                        down(-midi.toLong(), midi, 0.8f)
                                        delay(500)
                                    } finally {
                                        // Girar a tela no meio da nota desfaz o teclado, e a nota ficaria presa.
                                        up(-midi.toLong(), midi)
                                    }
                                }
                                true
                            }
                        },
                )
            }
        }
    }
}

/** Menos que isto é o tremor de um dedo parado. */
private val STILL = 6.dp

/**
 * Escorregar a partir da beirada da tela toca, em vez de voltar. O Android só cede 200 dp de cada lado: [start] e [end] dizem em que
 * altura eles ficam, a que a mão mais usa.
 */
@Composable
fun BoxWithConstraintsScope.SideGuards(start: Modifier, end: Modifier) {
    val place = Modifier.width(32.dp).height(minOf(maxHeight, 200.dp)).systemGestureExclusion()
    Spacer(start.then(place))
    Spacer(end.then(place))
}

/** O grão apagado da placa some na tecla branca, que é mais clara que ela, e a letra fina perde contraste no contorno. */
private val Material.keyName: Color get() = lerp(resting, grain, if (isDark) 0.9f else 0.6f)

private inline fun DrawScope.drawKeys(
    m: Material,
    state: PianoState,
    force: (Int) -> Float,
    hints: Set<Int>,
    label: (Int) -> TextLayoutResult?,
) {
    val step = size.width / state.visible
    val gap = 1.5.dp.toPx()
    val corner = CornerRadius(5.dp.toPx())
    val first = floor(state.left).toInt()
    val last = ceil(state.left + state.visible).toInt().coerceAtMost(Keyboard.COUNT - 1)
    drawRect(m.groove)
    for (i in first..last) {
        val midi = Keyboard.white(i + Keyboard.FIRST)
        val x = (i - state.left) * step + gap / 2
        val on = force(midi).coerceIn(0f, 1f)
        val body = Size(step - gap, size.height + corner.y)
        val base = if (m.isDark) lerp(m.raised, m.grain, 0.10f) else Color(0xFFF9FAFB)
        drawRoundRect(
            Brush.verticalGradient(listOf(lerp(base, Color.Black, if (m.isDark) 0.38f else 0.10f), base), 0f, size.height),
            Offset(x, -corner.y), body, corner,
        )
        if (on > 0f) {
            val color = m.note(midi)
            drawRoundRect(
                Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.30f + 0.5f * on), color.copy(alpha = 0.55f + 0.45f * on)), 0f, size.height,
                ),
                Offset(x, -corner.y), body, corner,
            )
        } else {
            // Fio de luz na borda de baixo: a tecla é uma peça de metal, com espessura.
            drawLine(
                if (m.isDark) lerp(base, Color.White, 0.16f) else Color.White,
                Offset(x + corner.x, size.height - corner.y + 1f),
                Offset(x + step - gap - corner.x, size.height - corner.y + 1f),
                1.dp.toPx(),
            )
        }
        label(midi)?.let {
            val at = Offset(x + (step - gap - it.size.width) / 2, size.height - it.size.height - 7.dp.toPx())
            // Na borda do teclado o nome some antes de ser cortado: meio nome parece outro.
            val inside = minOf(at.x + it.size.width, size.width) - maxOf(at.x, 0f)
            val seen = (inside / it.size.width * 4 - 3).coerceIn(0f, 1f)
            if (seen > 0f) drawText(it, if (on > 0.3f) m.onNote else m.keyName, at, alpha = seen)
        }
        if (midi in hints) drawCircle(m.note(midi), 4.5.dp.toPx(), Offset(x + (step - gap) / 2, size.height * 0.74f))
    }
    val tall = size.height * Keyboard.BLACK_HEIGHT
    for (i in first - 1..last) {
        val midi = Keyboard.white(i + Keyboard.FIRST) + 1
        if (!Keyboard.isBlack(midi) || midi > 108 || midi < 21) continue
        val w = step * Keyboard.BLACK_WIDTH
        val x = (Keyboard.blackCenter(midi) - Keyboard.FIRST - state.left) * step - w / 2
        val on = force(midi).coerceIn(0f, 1f)
        val base = if (m.isDark) Color(0xFF08090A) else Color(0xFF2B3036)
        drawRoundRect(m.groove.copy(alpha = 0.6f), Offset(x - gap, -corner.y), Size(w + gap * 2, tall + corner.y + gap), corner)
        drawRoundRect(
            Brush.verticalGradient(listOf(base, lerp(base, Color.White, if (m.isDark) 0.13f else 0.16f)), 0f, tall),
            Offset(x, -corner.y), Size(w, tall + corner.y), corner,
        )
        if (on > 0f) {
            val color = m.note(midi)
            drawRoundRect(
                Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.35f + 0.45f * on), color.copy(alpha = 0.6f + 0.4f * on)), 0f, tall,
                ),
                Offset(x, -corner.y), Size(w, tall + corner.y), corner,
            )
        } else {
            drawRoundRect(
                lerp(base, Color.White, if (m.isDark) 0.20f else 0.26f), Offset(x, -corner.y), Size(w, tall + corner.y), corner,
                style = Stroke(1.dp.toPx()),
            )
        }
        // As cores do tema claro são escuras, feitas para o fundo claro: na tecla preta elas sumiriam.
        if (midi in hints) {
            drawCircle(
                m.note(midi).let { if (m.isDark) it else lerp(it, Color.White, 0.5f) }, 4.5.dp.toPx(), Offset(x + w / 2, tall * 0.80f),
            )
        }
    }
}

/**
 * Régua fina com o piano inteiro. A janela marca o pedaço à vista: ela vai para onde se toca e se arrasta para outra região. O desenho é
 * fino, mas o toque vale em [TOUCH] de altura, por cima dos vizinhos. O leitor de tela a muda de oitava em oitava.
 */
@Composable
fun PianoMap(
    state: PianoState,
    accent: () -> Color,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 26.dp,
    lit: (Int) -> Float = { 0f },
) {
    val m = Ressoa.material
    val english = Ressoa.english
    Box(Modifier.zIndex(1f).then(modifier).fillMaxWidth().height(height), Alignment.Center) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .requiredHeight(maxOf(TOUCH, height))
                .semantics {
                    contentDescription = description
                    stateDescription = state.view.let { "${Pitch.name(it.first, english)} – ${Pitch.name(it.last, english)}" }
                    progressBarRangeInfo = ProgressBarRangeInfo(state.octave, 0f..state.octaves.toFloat(), state.octaves - 1)
                    setProgress { state.showOctave(it.roundToInt()); true }
                }
                .pointerInput(state) { detectTapGestures { state.center(it.x / size.width) } }
                .pointerInput(state) {
                    detectHorizontalDragGestures(onDragStart = { state.center(it.x / size.width) }) { change, _ ->
                        change.consume()
                        state.center(change.position.x / size.width)
                    }
                },
        )
        Spacer(Modifier.fillMaxSize().drawWithCache {
                val step = size.width / Keyboard.COUNT
                onDrawBehind {
                    drawRoundRect(m.groove, cornerRadius = CornerRadius(3.dp.toPx()))
                    val x = state.left * step
                    val window = Size(state.visible * step, size.height)
                    drawRoundRect(lerp(m.raised, m.grain, 0.10f), Offset(x, 0f), window, CornerRadius(3.dp.toPx()))
                    for (i in 0 until Keyboard.COUNT) {
                        val midi = Keyboard.white(i + Keyboard.FIRST)
                        val inside = i + 1 > state.left && i < state.left + state.visible
                        val ink = if (inside) m.resting else m.outline
                        if (i > 0) drawLine(ink.copy(alpha = 0.5f), Offset(i * step, 0f), Offset(i * step, size.height), 0.7.dp.toPx())
                        if (lit(midi) > 0f) drawRect(m.note(midi), Offset(i * step, size.height * 0.5f), Size(step, size.height * 0.5f))
                        val black = midi + 1
                        if (Keyboard.isBlack(black) && black <= 108) {
                            val w = step * Keyboard.BLACK_WIDTH
                            // A preta fica entre duas brancas: a que passa da janela não é dela.
                            val center = Keyboard.blackCenter(black) - Keyboard.FIRST
                            val seen = center > state.left && center < state.left + state.visible
                            val paint = if (lit(black) > 0f) m.note(black) else if (seen) m.resting else m.outline
                            drawRect(paint, Offset(center * step - w / 2, 0f), Size(w, size.height * 0.55f))
                        }
                    }
                    drawRoundRect(accent(), Offset(x, 0f), window, CornerRadius(3.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                }
            })
    }
}

private val TOUCH = 48.dp
