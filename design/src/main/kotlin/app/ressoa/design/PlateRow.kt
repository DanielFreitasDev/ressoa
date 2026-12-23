package app.ressoa.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Alto de uma tela que se abre por cima das áreas: voltar e o nome dela. */
@Composable
fun PlateHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    val m = Ressoa.material
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(RessoaIcons.Back, stringResource(R.string.go_back), Modifier.size(24.dp), tint = m.grain) }
        Text(
            title, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
            style = RessoaType.wordmark, color = m.grain, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** Linha de uma lista gravada na placa: um risco embaixo separa da próxima. Sem [onClick], é só leitura. */
@Composable
fun PlateRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    last: Boolean = false,
    end: @Composable RowScope.() -> Unit = { if (onClick != null) Icon(RessoaIcons.Forward, null, Modifier.size(20.dp), tint = Ressoa.material.resting) },
) {
    val m = Ressoa.material
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                if (down) drawRect(m.raised.copy(alpha = 0.6f))
                if (!last) engravedLine(m, size.height - 1.dp.toPx())
            }
            .then(if (onClick != null) Modifier.clickable(touch, indication = null, role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowTexts(title, detail, icon)
        end()
    }
}

/** Linha que liga e desliga. O alvo de toque é a linha inteira. */
@Composable
fun PlateToggle(
    title: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, detail: String? = null, icon: ImageVector? = null, last: Boolean = false,
) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val place by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 700f), label = "chave")
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind { if (!last) engravedLine(m, size.height - 1.dp.toPx()) }
            .toggleable(on, remember { MutableInteractionSource() }, indication = null, role = Role.Switch) {
                haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onChange(it)
            }
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowTexts(title, detail, icon)
        Spacer(Modifier.size(46.dp, 26.dp).drawBehind { drawSwitch(m, place) })
    }
}

@Composable
private fun RowScope.RowTexts(title: String, detail: String?, icon: ImageVector?) {
    val m = Ressoa.material
    if (icon != null) {
        Icon(icon, null, Modifier.size(24.dp), tint = m.resting)
        Spacer(Modifier.width(14.dp))
    }
    Column(Modifier.weight(1f).padding(end = 14.dp)) {
        Text(title, style = RessoaType.material.titleMedium, color = m.grain)
        if (detail != null) Text(detail, style = RessoaType.material.bodyMedium, color = m.resting)
    }
}

/** Chave de metal: a peça corre no sulco, e do lado ligado aparece o risco em pé que marca "ligado" nos aparelhos. */
private fun DrawScope.drawSwitch(m: Material, on: Float) {
    val h = size.height
    val corner = CornerRadius(7.dp.toPx())
    val knob = h - 4.dp.toPx()
    drawRoundRect(m.groove, cornerRadius = corner)
    drawRoundRect(if (m.isDark) m.outline else Color.White.copy(alpha = 0.8f), cornerRadius = corner, style = Stroke(1.dp.toPx()))
    val x = 2.dp.toPx() + (size.width - knob * 1.2f - 4.dp.toPx()) * on
    val width = knob * 1.2f
    if (on > 0.05f) {
        val at = 1.dp.toPx() + x / 2
        drawLine(m.grain.copy(alpha = on), Offset(at, h * 0.32f), Offset(at, h * 0.68f), 2.dp.toPx(), StrokeCap.Round)
    }
    val body = lerp(m.raised, m.grain, 0.10f + 0.45f * on)
    val inner = CornerRadius(5.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(x, 3.5.dp.toPx()), Size(width, knob), inner)
    drawRoundRect(
        Brush.verticalGradient(listOf(lerp(body, Color.White, 0.25f), body, lerp(body, Color.Black, 0.18f)), 2.dp.toPx(), 2.dp.toPx() + knob),
        Offset(x, 2.dp.toPx()), Size(width, knob), inner,
    )
    // Três riscos de pega, como em uma chave de equipamento.
    for (i in -1..1) {
        val at = x + width / 2 + i * 3.5.dp.toPx()
        drawLine(lerp(body, Color.Black, 0.35f), Offset(at, h * 0.36f), Offset(at, h * 0.64f), 1.dp.toPx())
    }
}
