package app.ressoa.sound.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.ShellSizes
import app.ressoa.design.engravedLine
import app.ressoa.playback.Deck

/**
 * O tocador pequeno, para quando o som segue e a pessoa está em outra tela. Com o celular em pé, fica logo acima da barra das áreas. Com
 * ela de lado, vai para o alto ([onTop]): embaixo, tomaria das teclas a altura que falta a uma tela deitada.
 */
@Composable
fun MiniBar(
    deck: Deck, title: String, artist: String, progress: () -> Float, glow: State<Color>, onOpen: () -> Unit, modifier: Modifier = Modifier,
    onTop: Boolean = false, drawing: @Composable () -> Unit = {},
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val m = Ressoa.material
    val playing by deck.playing.collectAsStateWithLifecycle()
    val now by deck.now.collectAsStateWithLifecycle()
    val roomy = !onTop || maxWidth >= 300.dp
    val place = if (onTop) {
        Modifier.height(ShellSizes.top).padding(start = 12.dp)
    } else {
        Modifier.heightIn(min = 56.dp).padding(start = 20.dp, end = 8.dp)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                // O risco do que já tocou corre do lado do miolo da tela.
                val y = if (onTop) size.height - 1.dp.toPx() else 1.dp.toPx()
                if (!onTop) drawRect(m.plate)
                engravedLine(m, if (onTop) y else 0f)
                drawLine(glow.value, Offset(0f, y), Offset(size.width * progress(), y), 2.dp.toPx())
            }
            .clickable(onClickLabel = stringResource(R.string.mini_open), role = Role.Button, onClick = onOpen)
            .then(place),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (roomy) drawing()
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(title, style = RessoaType.material.titleSmall, color = m.grain, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Com letra grande, a segunda linha não cabe na faixa do alto.
            if (artist.isNotEmpty() && !(onTop && LocalDensity.current.fontScale > 1.2f)) {
                Text(artist, style = RessoaType.material.bodySmall, color = m.resting, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(deck::toggle) {
            Icon(
                if (playing) RessoaIcons.Pause else RessoaIcons.Play,
                stringResource(if (playing) R.string.mini_pause else R.string.mini_play), Modifier.size(24.dp), tint = m.grain,
            )
        }
        if (now?.canSkip == true) {
            IconButton(deck::next) { Icon(RessoaIcons.Next, stringResource(R.string.mini_next), Modifier.size(24.dp), tint = m.grain) }
        }
    }
}
