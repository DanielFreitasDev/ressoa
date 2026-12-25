package app.ressoa.feature.factory

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.toPath
import app.ressoa.design.FitText
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.TimbreShape
import app.ressoa.design.choiceAt
import app.ressoa.design.choiceGrid
import app.ressoa.engine.WaveKind

/** Os quatro parentes, cada um com a forma da onda dele, como a do disco. Soam assim que o dedo encosta. */
@Composable
internal fun Relatives(state: FactoryState, accent: () -> Color, modifier: Modifier) {
    val group = stringResource(R.string.vary_group)
    val font = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.padding(horizontal = 16.dp).choiceGrid(4, group)) {
        // Baixo demais para duas fileiras de nome e desenho, os quatro ficam lado a lado.
        val across = if (maxHeight <= 60.dp + 36.dp * font) 4 else 2
        Column(Modifier.fillMaxSize()) {
            for (row in 0 until 4 / across) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    for (index in row * across until (row + 1) * across) {
                        RelativeCell(state, index, accent, Modifier.weight(1f).fillMaxHeight().choiceAt(index))
                    }
                }
            }
        }
    }
}

@Composable
private fun RelativeCell(state: FactoryState, index: Int, accent: () -> Color, modifier: Modifier) {
    val m = Ressoa.material
    val relative = state.relatives.getOrNull(index)
    val chosen = relative != null && state.chosen == index
    val name = relative?.bench?.name?.get(Ressoa.english)
    val haptic = LocalHapticFeedback.current
    var down by remember { mutableStateOf(false) }
    val reach = if (relative == null) 0.7f else if (down) 0.92f else 1f
    val press by animateFloatAsState(reach, spring(dampingRatio = 0.6f, stiffness = 600f), label = "aperto")
    val fill by animateFloatAsState(if (chosen) 1f else 0f, tween(160), label = "escolhido")
    val ink by animateColorAsState(if (relative == null) m.outline else m.resting, tween(200), label = "traço")
    // Enquanto o inventor trabalha, os lugares deles já aparecem, redondos.
    val shape = remember(relative) {
        if (relative == null) TimbreShape.of(WaveKind.SINE) else TimbreShape.of(WaveKind.DRAWN, relative.wave.toList())
    }
    Column(
        modifier
            .focusable(relative != null)
            .clearAndSetSemantics {
                if (name == null) return@clearAndSetSemantics
                contentDescription = name
                role = Role.RadioButton
                selected = chosen
                onClick { state.choose(index); true }
            }
            .pointerInput(relative) {
                if (relative == null) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown().consume()
                    down = true
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    state.choose(index)
                    waitForUpOrCancellation()
                    down = false
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(
            Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp).drawWithCache {
                val radius = size.minDimension / 2 - 3.dp.toPx()
                val path = shape.toPath().asComposePath()
                onDrawBehind {
                    val color = accent()
                    translate(size.width / 2, size.height / 2) {
                        scale(radius * press, radius * press, Offset.Zero) {
                            drawPath(path, lerp(m.raised, color, fill))
                            drawPath(path, lerp(ink, color, fill), style = Stroke(2.5.dp.toPx() / radius, join = StrokeJoin.Round))
                        }
                    }
                }
            },
        )
        FitText(
            name ?: " ", RessoaType.material.labelLarge, if (chosen) m.grain else m.resting,
            Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}
