package app.ressoa.design

import android.graphics.Matrix
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

/**
 * Botão de tocar. A forma é a do timbre escolhido e uma se transforma na outra; a cor é a da nota que está soando. Em silêncio
 * ele é só uma peça de metal.
 */
@Composable
fun PlayDisc(
    playing: Boolean,
    shape: RoundedPolygon,
    noteColor: State<Color>,
    description: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    /** Volta contínua, em graus, lida só na hora de desenhar. */
    turn: () -> Float = { 0f },
) {
    val icon = remember { Path() }
    ShapeDisc(playing, shape, noteColor, description, onToggle, modifier, size, turn) { lit, reach, ink ->
        drawPlayIcon(icon, lit, reach, ink)
    }
}

/**
 * O disco de [PlayDisc] com outro desenho no meio. [mark] recebe o quanto ele está aceso, de 0 a 1, o alcance do desenho a partir do
 * centro e a cor.
 */
@Composable
fun ShapeDisc(
    on: Boolean,
    shape: RoundedPolygon,
    noteColor: State<Color>,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    turn: () -> Float = { 0f },
    mark: DrawScope.(lit: Float, reach: Float, ink: Color) -> Unit,
) {
    val material = Ressoa.material
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val lit by animateFloatAsState(if (on) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "aceso")
    val press by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.45f, stiffness = 900f), label = "aperto")
    var from by remember { mutableStateOf(shape) }
    var morph by remember { mutableStateOf(Morph(shape, shape)) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(shape) {
        if (shape == from) return@LaunchedEffect
        morph = Morph(from, shape)
        progress.snapTo(0f)
        from = shape
        progress.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 320f))
    }
    val outline = remember { Path() }
    val matrix = remember { Matrix() }
    Spacer(
        modifier
            .size(size)
            .clickable(touch, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .drawBehind {
                val radius = this.size.minDimension / 2 * 0.90f * press
                val body = morph.toPath(progress.value, outline.asAndroidPath())
                matrix.reset()
                matrix.postRotate(turn())
                matrix.postScale(radius, radius)
                body.transform(matrix)
                drawDisc(body.asComposePath(), radius, lit, noteColor.value, material)
                mark(lit, radius * 0.40f, lerp(material.grain, material.onNote, lit))
            },
    )
}

private fun DrawScope.drawDisc(path: Path, radius: Float, lit: Float, note: Color, m: Material) {
    val middle = Offset(size.width / 2, size.height / 2)
    translate(middle.x, middle.y + radius * 0.07f) { drawPath(path, Color.Black.copy(alpha = if (m.isDark) 0.55f else 0.16f)) }
    translate(middle.x, middle.y) {
        val body = lerp(m.raised, note, lit)
        // A luz vem de cima e um pouco da esquerda, igual na placa inteira.
        val top = lerp(body, Color.White, if (m.isDark) 0.10f else 0.42f)
        val bottom = lerp(body, Color.Black, if (m.isDark) 0.26f else 0.10f)
        drawPath(path, Brush.linearGradient(listOf(top, body, bottom), Offset(-radius * 0.45f, -radius), Offset(radius * 0.45f, radius)))
        drawPath(
            path,
            Brush.linearGradient(
                listOf(lerp(body, Color.White, 0.38f), lerp(m.outline, note, lit * 0.6f)),
                Offset(-radius * 0.4f, -radius), Offset(radius * 0.3f, radius),
            ),
            style = Stroke(1.2.dp.toPx()),
        )
    }
}

/** Triângulo que se abre em duas barras. */
private fun DrawScope.drawPlayIcon(path: Path, pause: Float, reach: Float, color: Color) {
    val cx = size.width / 2
    val cy = size.height / 2
    val h = reach * 0.92f
    val shift = reach * 0.10f * (1f - pause)
    fun mix(a: Float, b: Float) = a + (b - a) * pause
    path.reset()
    // Metade esquerda e metade direita do triângulo, que viram uma barra cada.
    path.moveTo(cx + mix(-0.62f, -0.66f) * reach + shift, cy - h * mix(0.98f, 0.92f))
    path.lineTo(cx + mix(0.12f, -0.20f) * reach + shift, cy - h * mix(0.51f, 0.92f))
    path.lineTo(cx + mix(0.12f, -0.20f) * reach + shift, cy + h * mix(0.51f, 0.92f))
    path.lineTo(cx + mix(-0.62f, -0.66f) * reach + shift, cy + h * mix(0.98f, 0.92f))
    path.close()
    path.moveTo(cx + mix(0.11f, 0.20f) * reach + shift, cy - h * mix(0.52f, 0.92f))
    path.lineTo(cx + mix(0.92f, 0.66f) * reach + shift, cy - h * mix(0f, 0.92f))
    path.lineTo(cx + mix(0.92f, 0.66f) * reach + shift, cy + h * mix(0f, 0.92f))
    path.lineTo(cx + mix(0.11f, 0.20f) * reach + shift, cy + h * mix(0.52f, 0.92f))
    path.close()
    drawPath(path, color)
}
