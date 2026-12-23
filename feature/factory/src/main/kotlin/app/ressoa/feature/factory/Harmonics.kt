package app.ressoa.feature.factory

import android.graphics.Paint
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.upTo
import app.ressoa.engine.factory.TimbreDesign
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Altura do monte de areia de uma barra. O ouvido percebe bem as fracas: a raiz dá a elas mais curso. */
internal fun levelOf(bar: Float): Float = sqrt(bar.coerceIn(0f, 1f))
internal fun barOf(level: Float): Float = level.coerceIn(0f, 1f).let { if (it < 0.03f) 0f else it * it }

/** Risca as barras de um ponto a outro do gesto, sem pular nenhuma no caminho. [from] e [to] contam barras. */
internal fun rake(bars: List<Float>, from: Float, fromLevel: Float, to: Float, toLevel: Float): List<Float> {
    val a = from.toInt().coerceIn(0, bars.lastIndex)
    val b = to.toInt().coerceIn(0, bars.lastIndex)
    if (a == b) return bars.toMutableList().also { it[b] = barOf(toLevel) }
    return bars.mapIndexed { i, bar ->
        if (i in minOf(a, b)..maxOf(a, b)) barOf(fromLevel + (toLevel - fromLevel) * abs(i - a) / abs(b - a)) else bar
    }
}

/** Os 32 harmônicos como montes de areia em trilhos. O dedo passa por cima e molda; dois toques em um deles o apagam. */
@Composable
internal fun Harmonics(state: FactoryState, accent: () -> Color, modifier: Modifier) {
    val design = state.design ?: return
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val levels = remember(design.bars) { FloatArray(TimbreDesign.BARS) { levelOf(design.bars[it]) } }
    val springs = rememberSprings(levels, follow = state.holding)
    // A barra sob o dedo ou sob as setas do teclado; -1 é nenhuma.
    var held by remember { mutableIntStateOf(-1) }
    var focused by remember { mutableStateOf(false) }
    var cursor by remember { mutableIntStateOf(0) }
    val measurer = rememberTextMeasurer()
    val small = RessoaType.tiny.upTo(16.dp)
    val shown = if (held >= 0) held else if (focused) cursor else -1

    Box(
        modifier
            .padding(horizontal = 16.dp)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val bars = state.design?.bars ?: return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> cursor = (cursor + 1).coerceAtMost(bars.lastIndex)
                    Key.DirectionLeft -> cursor = (cursor - 1).coerceAtLeast(0)
                    Key.DirectionUp -> state.setBar(cursor, barOf(levelOf(bars[cursor]) + 0.05f))
                    Key.DirectionDown -> state.setBar(cursor, barOf(levelOf(bars[cursor]) - 0.05f))
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable(),
    ) {
        val foot = 20.dp
        Spacer(
            Modifier
                .fillMaxSize()
                .pointerInput(state) {
                    val top = TOP.toPx()
                    fun barAt(p: Offset) = (p.x / size.width * TimbreDesign.BARS).coerceIn(0f, TimbreDesign.BARS - 0.01f)
                    // O tamanho se lê a cada toque: redimensionar a janela não recomeça este bloco.
                    fun levelAt(p: Offset) = (size.height - foot.toPx()).let { low -> (low - p.y) / (low - top) }.coerceIn(0f, 1f)
                    var tapped = -1
                    var tappedAt = 0L
                    var settling: Job? = null
                    awaitEachGesture {
                        val first = awaitFirstDown()
                        first.consume()
                        val bars = state.design?.bars ?: return@awaitEachGesture
                        var last = first.position
                        held = barAt(last).toInt()
                        val again = held == tapped && first.uptimeMillis - tappedAt < viewConfiguration.doubleTapTimeoutMillis
                        settling?.cancel()
                        // Os dois toques que apagam uma barra são um passo só do desfazer.
                        if (!again) state.settle()
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        val bar = barAt(last)
                        state.setBars(
                            if (again) bars.toMutableList().also { it[held] = 0f } else rake(bars, bar, levelAt(last), bar, levelAt(last)),
                        )
                        var moved = false
                        val still = if (again) viewConfiguration.touchSlop else 1f
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            // O tremor do segundo toque não pode devolver o que ele acabou de apagar.
                            if (!moved && (change.position - first.position).getDistance() < still) {
                                change.consume()
                                if (!change.pressed) break
                                continue
                            }
                            moved = true
                            var next = state.design?.bars ?: break
                            for (i in 0..change.historical.size) {
                                val at = change.historical.getOrNull(i)?.position ?: change.position
                                next = rake(next, barAt(last), levelAt(last), barAt(at), levelAt(at))
                                last = at
                            }
                            change.consume()
                            state.setBars(next)
                            if (barAt(last).toInt() != held) {
                                held = barAt(last).toInt()
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            }
                            if (!change.pressed) break
                        }
                        tapped = if (moved || again) -1 else held
                        tappedAt = first.uptimeMillis
                        held = -1
                        if (tapped < 0) state.settle() else settling = scope.launch {
                            delay(viewConfiguration.doubleTapTimeoutMillis)
                            state.settle()
                        }
                    }
                }
                .drawWithCache {
                    val low = size.height - foot.toPx()
                    val top = TOP.toPx()
                    val step = size.width / TimbreDesign.BARS
                    val grain = minOf(2.2.dp.toPx(), step * 0.24f)
                    val sand = Sand(step, low - top, grain)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeWidth = grain }
                    // Os Dós da série: cada um é uma oitava da nota.
                    val names = listOf(1, 2, 4, 8, 16, 32).map { it to measurer.measure(it.toString(), small, maxLines = 1) }
                    onDrawBehind {
                        val now = springs.now
                        val color = accent()
                        val fine = 1.dp.toPx()
                        paint.color = color.toArgb()
                        for (i in now.indices) {
                            val x = step * (i + 0.5f)
                            drawLine(m.groove, Offset(x, top), Offset(x, low), 3.dp.toPx(), StrokeCap.Round)
                            val edge = x + 2.dp.toPx()
                            if (m.isDark) drawLine(m.outline.copy(alpha = 0.6f), Offset(edge, top), Offset(edge, low), fine)
                            val level = now[i].coerceIn(0f, 1f)
                            if (level <= 0.004f) continue
                            drawIntoCanvas {
                                it.nativeCanvas.save()
                                it.nativeCanvas.translate(step * i, low)
                                it.nativeCanvas.drawPoints(sand.grains[i], 0, sand.below(i, level) * 2, paint)
                                it.nativeCanvas.restore()
                            }
                            val y = low - level * (low - top)
                            drawLine(color, Offset(x - step * 0.36f, y), Offset(x + step * 0.36f, y), 2.5.dp.toPx(), StrokeCap.Round)
                        }
                        drawLine(m.outline, Offset(0f, low + 2.dp.toPx()), Offset(size.width, low + 2.dp.toPx()), fine)
                        if (shown < 0) {
                            var taken = Float.NEGATIVE_INFINITY
                            for ((n, text) in names) {
                                val x = (step * (n - 0.5f) - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
                                // Com a letra grande em pouca largura, "1" e "2" encostados se leriam "12".
                                if (x <= taken) continue
                                drawText(text, m.resting, Offset(x, size.height - text.size.height))
                                taken = x + text.size.width
                            }
                        }
                    }
                },
        )
        if (shown >= 0) {
            Text(
                stringResource(R.string.harmonic_now, shown + 1, (design.bars[shown] * 100).roundToInt()),
                Modifier.align(Alignment.BottomCenter), color = m.grain, style = small, maxLines = 1,
            )
        }
        // Uma casa invisível por barra: o leitor de tela diz e muda cada uma.
        Row(Modifier.fillMaxSize()) {
            design.bars.forEachIndexed { i, bar ->
                val name = stringResource(R.string.harmonic, i + 1)
                Box(
                    Modifier.weight(1f).fillMaxHeight().semantics {
                        contentDescription = name
                        stateDescription = "${(bar * 100).roundToInt()}%"
                        progressBarRangeInfo = ProgressBarRangeInfo(levelOf(bar), 0f..1f)
                        setProgress { state.setBar(i, barOf(it)); state.settle(); true }
                    },
                )
            }
        }
    }
}

private val TOP = 8.dp

/** Os grãos de cada trilho, do chão para cima, sorteados uma vez só: subir uma barra só mostra mais deles. */
private class Sand(step: Float, private val tall: Float, size: Float) {
    private val each = (tall / (size * 0.3f)).toInt().coerceAtLeast(1)
    val grains: Array<FloatArray> = Random(7).let { random ->
        Array(TimbreDesign.BARS) {
            FloatArray(each * 2) { k ->
                if (k % 2 == 0) step * (0.14f + 0.72f * random.nextFloat()) else -tall * ((k / 2 + random.nextFloat() * 0.8f) / each)
            }
        }
    }

    /** Quantos grãos do trilho [index] ficam abaixo de [level]. */
    fun below(index: Int, level: Float): Int {
        var count = (level * each).toInt().coerceIn(0, each)
        val roof = -tall * level
        while (count > 0 && grains[index][count * 2 - 1] < roof) count--
        return count
    }
}
