package app.ressoa.design

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp

/**
 * Texto de uma linha que encolhe até caber na peça, em vez de ser cortado. Com letra grande no celular, é o que mantém as teclas
 * legíveis. [smallest] é um tamanho de verdade na tela: não cresce com a letra do sistema.
 */
@Composable
fun FitText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified, smallest: Dp = 9.dp) {
    val low = with(LocalDensity.current) { min(smallest, style.fontSize.toDp()).toSp() }
    val size = remember(style, low) { TextAutoSize.StepBased(low, style.fontSize, 0.25.sp) }
    Text(text, modifier, color, autoSize = size, style = style, textAlign = align, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}

/** A letra cresce com a do sistema só até [largest]: em peças de tamanho fixo e iguais, mantém todas com o mesmo corpo. */
@Composable
fun TextStyle.upTo(largest: Dp): TextStyle = with(LocalDensity.current) {
    val now = fontSize.toDp()
    if (now <= largest) this@upTo else copy(fontSize = largest.toSp(), lineHeight = if (lineHeight.isSp) lineHeight * (largest / now) else lineHeight)
}
