package app.ressoa.feature.songs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Contour
import app.ressoa.design.Outline
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.engravedLine
import app.ressoa.playback.Deck

/** A lista de músicas. Tocar em uma faz a lista descer e o tocador subir no lugar dela, com o palco à vista. */
@Composable
fun SongsScreen(state: SongsState, glow: State<Color>, onFullScreen: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = Ressoa.reduced
    BackHandler(state.open) { state.open = false }
    AnimatedContent(
        state.open, modifier.fillMaxSize(),
        transitionSpec = {
            val move = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 420f)
            if (reduced) fadeIn(tween(180)) togetherWith fadeOut(tween(120))
            else (slideInVertically(move) { it / 5 } + fadeIn(tween(200, 40))) togetherWith (slideOutVertically(move) { it / 4 } + fadeOut(tween(140)))
        },
        label = "lista ou tocador",
    ) { open -> if (open) Player(state, glow, onFullScreen) else SongList(state, glow) }
}

/** O tocador pequeno, acima das áreas, para quando a música segue tocando e a pessoa está em outra tela. */
@Composable
fun MiniPlayer(state: SongsState, glow: State<Color>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val front = state.front
    val playing by front.playing.collectAsStateWithLifecycle()
    if (front === state.files) {
        val deck by state.files.state.collectAsStateWithLifecycle()
        val cue = deck.cue ?: return
        MiniFrame(front, playing, cue.title, cue.artist, { if (cue.seconds > 0) (deck.seconds / cue.seconds).toFloat() else 0f }, glow, onOpen, modifier) {}
        return
    }
    val deck by state.deck.state.collectAsStateWithLifecycle()
    val cue = deck.cue ?: return
    val listed = state.find(cue.id)
    val outline = remember(listed, deck.original) { listed?.contour() ?: deck.original?.let { Outline.of(it) } }
    val progress = songProgress(state)
    MiniFrame(front, playing, listed?.title?.get(Ressoa.english) ?: cue.title, cue.artist, progress, glow, onOpen, modifier) {
        if (outline != null) Contour(outline, Modifier.padding(end = 14.dp).size(56.dp, 26.dp), 2.dp, progress)
    }
}

@Composable
private fun MiniFrame(
    deck: Deck, playing: Boolean, title: String, artist: String, progress: () -> Float, glow: State<Color>, onOpen: () -> Unit, modifier: Modifier,
    drawing: @Composable () -> Unit,
) {
    val m = Ressoa.material
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(m.plate)
                engravedLine(m, 0f)
                drawLine(glow.value, Offset(0f, 1.dp.toPx()), Offset(size.width * progress(), 1.dp.toPx()), 2.dp.toPx())
            }
            .clickable(onClickLabel = stringResource(R.string.mini_open), role = Role.Button, onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        drawing()
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(title, style = RessoaType.material.titleSmall, color = m.grain, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (artist.isNotEmpty()) Text(artist, style = RessoaType.material.bodySmall, color = m.resting, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(deck::toggle) {
            Icon(if (playing) RessoaIcons.Pause else RessoaIcons.Play, stringResource(if (playing) R.string.player_pause else R.string.player_play), Modifier.size(24.dp), tint = m.grain)
        }
        IconButton(deck::next) { Icon(RessoaIcons.Next, stringResource(R.string.player_next), Modifier.size(24.dp), tint = m.grain) }
    }
}
