package app.ressoa.feature.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.stageTouch
import app.ressoa.design.upTo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.hypot

private const val COLUMNS = 4
private const val ROWS = 3

/** As doze peças do conjunto. Mais forte no meio da pele, mais fraco na beirada; o dedo que fica faz a rajada. */
@Composable
internal fun DrumPads(state: NotesState, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val drums = remember(state.kit) { pieces(state.kit) }
    val swing = remember(drums) { FloatArray(drums.size) }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(drums) {
        snapshotFlow { state.hits }.collectLatest {
            var before = withFrameNanos { it }
            do {
                val now = withFrameNanos { it }
                var moving = false
                for (i in swing.indices) {
                    // A batida nova entra inteira e some em um terço de segundo.
                    val hit = state.takeHit(drums[i])
                    swing[i] = if (hit > 0f) hit else (swing[i] - (now - before) / 330e6f).coerceAtLeast(0f)
                    moving = moving || swing[i] > 0f
                }
                before = now
                frame++
            } while (moving)
        }
    }
    val touched = remember(drums, state) {
        object : Touched {
            override fun down(finger: Long, at: Offset, size: IntSize, pen: Float?, event: PointerEvent) {
                val wide = size.width.toFloat() / COLUMNS
                val tall = size.height.toFloat() / ROWS
                val column = (at.x / wide).toInt().coerceIn(0, COLUMNS - 1)
                val row = (at.y / tall).toInt().coerceIn(0, ROWS - 1)
                val away = hypot(at.x / wide - column - 0.5f, at.y / tall - row - 0.5f) * 2
                haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                state.hit(finger, drums[row * COLUMNS + column], pen?.coerceAtLeast(0.15f) ?: (1.05f - 0.55f * away).coerceIn(0.45f, 1f))
            }

            override fun move(finger: Long, at: Offset, size: IntSize, pen: Float?, event: PointerEvent) = Unit
            override fun up(finger: Long) = state.beats.lift(finger)
        }
    }
    BoxWithConstraints(modifier.stageTouch()) {
        val style = RessoaType.tiny.upTo(17.dp)
        Spacer(
            Modifier.fillMaxSize().fingers(drums, touched).drawWithCache {
                val wide = size.width / COLUMNS
                val tall = size.height / ROWS
                // Em uma faixa estreita e alta sobra altura embaixo do desenho, e os nomes compridos usam duas linhas.
                val spare = tall - wide >= style.lineHeight.toPx() * 2
                val names = measurer.fit(drums.map { if (english) it.en else it.pt }, style, (wide - 6.dp.toPx()).toInt(), spare)
                val foot = names.maxOf { it.size.height } + 3.dp.toPx()
                val reach = minOf(wide / 2 - 6.dp.toPx(), (tall - foot) / 2 - 4.dp.toPx())
                onDrawBehind {
                    frame
                    drums.forEachIndexed { i, drum ->
                        val middle = Offset((i % COLUMNS + 0.5f) * wide, i / COLUMNS * tall + (tall - foot) / 2)
                        val color = m.note(drum.midi)
                        val glow = swing[i]
                        val body = lerp(m.raised, color, glow * 0.7f)
                        val ink = lerp(m.resting, if (m.isDark) lerp(color, m.grain, 0.3f) else color, glow)
                        drawDrum(drum, middle, reach * (1 - glow * 0.05f), ink, body, glow)
                        val name = names[i]
                        val corner = Offset(middle.x - name.size.width / 2f, (i / COLUMNS + 1) * tall - foot)
                        drawText(name, lerp(m.resting, m.grain, glow), corner)
                    }
                }
            },
        )
        drums.forEachIndexed { i, drum ->
            Box(
                Modifier.offset(maxWidth / COLUMNS * (i % COLUMNS), maxHeight / ROWS * (i / COLUMNS))
                    .size(maxWidth / COLUMNS, maxHeight / ROWS).semantics {
                    contentDescription = if (english) drum.en else drum.pt
                    role = Role.Button
                    onClick {
                        scope.launch {
                            try {
                                state.hit(-1L - i, drum, 0.8f)
                                delay(120)
                            } finally {
                                state.beats.lift(-1L - i)
                            }
                        }
                        true
                    }
                },
            )
        }
    }
}

/**
 * Os nomes inteiros, porque um nome cortado não diz qual é a peça. A letra se estreita e, se ainda não couber, o nome passa para duas
 * linhas, com [spare], ou diminui. Quando um diminui, os outros o acompanham até [LEAST]: lado a lado, letra de dois tamanhos parece erro.
 */
private fun TextMeasurer.fit(names: List<String>, style: TextStyle, width: Int, spare: Boolean): List<TextLayoutResult> {
    val cuts = listOf(style) + RessoaType.detailCuts.drop(1).map { it.copy(fontSize = style.fontSize, lineHeight = style.lineHeight) }
    fun whole(name: String): TextLayoutResult? {
        cuts.firstNotNullOfOrNull { cut -> measure(name, cut, maxLines = 1).takeIf { it.size.width <= width } }?.let { return it }
        if (!spare) return null
        val cut = cuts.firstOrNull { cut -> name.split(' ').all { measure(it, cut).size.width <= width } } ?: return null
        return measure(name, cut.copy(textAlign = TextAlign.Center), maxLines = 2, constraints = Constraints(maxWidth = width))
    }

    val shown = names.map(::whole)
    if (null !in shown) return shown.filterNotNull()
    val narrow = names.map { width * 0.98f / measure(it, cuts.last(), maxLines = 1).size.width }
    val common = narrow.min().coerceAtLeast(LEAST)
    return names.mapIndexed { i, name ->
        cuts.map { it.copy(fontSize = style.fontSize * common, lineHeight = style.lineHeight * common) }
            .firstNotNullOfOrNull { cut -> measure(name, cut, maxLines = 1).takeIf { it.size.width <= width } }
            ?: measure(name, cuts.last().copy(fontSize = style.fontSize * narrow[i]), overflow = TextOverflow.Ellipsis, maxLines = 1)
    }
}

private const val LEAST = 0.8f
