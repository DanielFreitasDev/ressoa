package app.ressoa.design

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Superfície de peça usinada: um degrau acima da placa, com a quina de cima pegando luz. */
fun Modifier.machined(
    m: Material,
    corner: Dp = 7.dp,
    pressed: () -> Float = { 0f },
    tint: () -> Color = { Color.Unspecified },
) = drawBehind {
    val r = CornerRadius(corner.toPx())
    val p = pressed()
    val base = tint().let { if (it == Color.Unspecified) m.raised else it }
    val sink = 1.5.dp.toPx() * (1f - p)
    drawRoundRect(Color.Black.copy(alpha = if (m.isDark) 0.50f else 0.13f), Offset(0f, sink), size, r)
    val top = lerp(base, Color.White, (if (m.isDark) 0.055f else 0.40f) * (1f - p))
    val bottom = lerp(base, Color.Black, if (m.isDark) 0.18f else 0.045f + 0.05f * p)
    drawRoundRect(Brush.verticalGradient(listOf(top, bottom)), Offset.Zero, size, r)
    val line = 1.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(lerp(base, Color.White, if (m.isDark) 0.20f else 0.80f), m.outline)),
        Offset(line / 2, line / 2), Size(size.width - line, size.height - line), r, style = Stroke(line),
    )
}

/**
 * Tecla que age ao tocar e, segurada, repete cada vez mais depressa: serve para andar 0,1 Hz de cada vez ou correr. Quem a aciona pelo
 * leitor de tela não vê o número mudar: [result] é o que ele diz em resposta.
 */
@Composable
fun RepeatKey(
    label: String,
    description: String,
    onStep: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = RessoaType.key,
    icon: ImageVector? = null,
    result: (() -> String)? = null,
) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val step by rememberUpdatedState(onStep)
    var answer by rememberAnswer()
    val scope = rememberCoroutineScope()
    var down by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 1400f), label = "tecla")
    Box(
        modifier
            .defaultMinSize(48.dp, 44.dp)
            .graphicsLayer { translationY = press * 1.5.dp.toPx() }
            .machined(m, pressed = { press })
            // Uma peça só para o leitor de tela: sem isto, o nome dela e a letra desenhada seriam dois botões.
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = description
                if (answer.isNotEmpty()) stateDescription = answer
                onClick {
                    step()
                    if (result != null) answer = result()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    down = true
                    step()
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    val job = scope.launch {
                        delay(420)
                        var wait = 110L
                        while (true) {
                            step()
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            delay(wait)
                            wait = (wait * 0.94).toLong().coerceAtLeast(28)
                        }
                    }
                    waitForUpOrCancellation()
                    job.cancel()
                    down = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = m.grain)
        } else {
            FitText(label, style.upTo(KEY_LETTER), m.grain, Modifier.padding(horizontal = 5.dp))
        }
    }
}

/**
 * Tecla de uma ação só. Com [marked], ganha um risco na cor da nota, como as abas.
 *
 * @param selected para a tecla que é uma entre opções ou que liga e desliga: o leitor de tela diz se ela está escolhida. Nulo nas
 * outras, para ele não chamar de "não selecionado" o que nunca se escolhe.
 */
@Composable
fun PlateKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = label,
    icon: ImageVector? = null,
    selected: Boolean? = null,
    enabled: Boolean = true,
    accent: () -> Color = { Color.Unspecified },
    style: TextStyle = RessoaType.material.labelLarge,
    marked: Boolean = selected == true,
) {
    val m = Ressoa.material
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val press by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 1400f), label = "tecla")
    val measurer = rememberTextMeasurer()
    val letters = style.upTo(KEY_LETTER)
    val smallest = with(LocalDensity.current) { letters.copy(fontSize = 9.5.dp.toSp()) }
    val words = LocalKeyWords.current + label
    var word by remember { mutableStateOf<Pair<TextLayoutResult, Offset>?>(null) }
    Layout(
        { if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = m.grain) },
        modifier
            .defaultMinSize(48.dp, 44.dp)
            .graphicsLayer { translationY = press * 1.5.dp.toPx(); alpha = if (enabled) 1f else 0.4f }
            .machined(m, pressed = { press })
            .drawBehind {
                if (!marked) return@drawBehind
                val color = accent().let { if (it == Color.Unspecified) m.grain else it }
                val y = size.height - 4.dp.toPx()
                drawLine(color, Offset(size.width * 0.3f, y), Offset(size.width * 0.7f, y), 3.dp.toPx(), StrokeCap.Round)
            }
            .clickable(touch, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                if (label.isNotEmpty()) {
                    text = AnnotatedString(label)
                    getTextLayoutResult { found -> word?.let { found.add(it.first) } ?: false }
                }
                if (selected != null) this.selected = selected
            }
            .padding(horizontal = 10.dp)
            .drawBehind { word?.let { (letters, at) -> drawText(letters, m.grain, at) } },
    ) { parts, room ->
        val gap = 6.dp.roundToPx()
        var drawing = parts.firstOrNull()?.measure(room.copy(minWidth = 0, minHeight = 0))
        // Em uma tecla estreita, a palavra inteira vale mais que o desenho com metade dela.
        if (drawing != null && label.isNotEmpty() && drawing.width + gap + measurer.widest(words, smallest) > room.maxWidth) drawing = null
        val taken = if (drawing != null && label.isNotEmpty()) drawing.width + gap else drawing?.width ?: 0
        val written = if (label.isNotEmpty()) {
            measurer.alike(label, words, letters, smallest, (room.maxWidth - taken).coerceAtLeast(0))
        } else {
            null
        }
        val used = taken + (written?.size?.width ?: 0)
        val width = used.coerceIn(room.minWidth, room.maxWidth)
        val height = maxOf(drawing?.height ?: 0, written?.size?.height ?: 0).coerceIn(room.minHeight, room.maxHeight)
        val start = (width - used) / 2
        word = written?.let { it to Offset((start + taken).toFloat(), ((height - it.size.height) / 2).toFloat()) }
        layout(width, height) { drawing?.placeRelative(start, (height - drawing.height) / 2) }
    }
}

private val LocalKeyWords = compositionLocalOf<List<String>> { emptyList() }

/**
 * Teclas de mesma largura que aparecem juntas, com as palavras que elas usam. Com letra grande, cada uma acharia o tamanho que serve à
 * palavra dela, e as vizinhas sairiam com letras diferentes. Aqui todas usam a maior letra em que qualquer das palavras cabe.
 */
@Composable
fun KeyGroup(@StringRes vararg words: Int, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalKeyWords provides words.map { stringResource(it) }, content = content)

/** Ação de apoio, sem relevo: ícone e palavra direto na placa. Sem lugar para a palavra ([bare]), só o ícone, e o leitor de tela a diz. */
@Composable
fun QuietAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bare: Boolean = false,
    tint: () -> Color = { Color.Unspecified },
) {
    val m = Ressoa.material
    val color = tint().let { if (it == Color.Unspecified) m.grain else it }
    Row(
        modifier
            .defaultMinSize(48.dp, 40.dp)
            .clickable(
                remember { MutableInteractionSource() }, ripple(bounded = false, radius = 48.dp), role = Role.Button, onClick = onClick,
            )
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, if (bare) label else null, Modifier.size(if (bare) 28.dp else 20.dp), tint = color)
        if (!bare) {
            Spacer(Modifier.width(5.dp))
            Text(label, style = RessoaType.material.labelLarge.upTo(KEY_LETTER), color = color, maxLines = 1)
        }
    }
}

/** Risco gravado na placa: um sulco escuro com a borda de baixo pegando luz. */
fun DrawScope.engravedLine(m: Material, y: Float = size.height / 2) {
    val line = 1.dp.toPx()
    drawLine(m.groove, Offset(0f, y), Offset(size.width, y), line)
    drawLine(
        if (m.isDark) m.outline.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.8f),
        Offset(0f, y + line), Offset(size.width, y + line), line,
    )
}

/** Maior letra das teclas: acima disto, "−0,1" não cabe na menor delas. */
private val KEY_LETTER = 21.dp
