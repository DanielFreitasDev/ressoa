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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Contour
import app.ressoa.design.Outline
import app.ressoa.design.Ressoa
import app.ressoa.design.hasChanged
import app.ressoa.songs.ToneKind
import app.ressoa.sound.ui.MiniBar
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.theory.Song

/** A lista de músicas. Tocar em uma faz a lista descer e o tocador subir no lugar dela, com o palco à vista. */
@Composable
fun SongsScreen(
    state: SongsState, glow: State<Color>, onFullScreen: () -> Unit, onShare: (Song) -> Unit, onRingtone: (Song, ToneKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = Ressoa.reduced
    val english = Ressoa.english
    LaunchedEffect(Unit) { state.recall(english) }
    BackHandler(state.open) { state.open = false }
    val moved = hasChanged(state.open)
    AnimatedContent(
        state.open, modifier.fillMaxSize(),
        transitionSpec = {
            val move = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 420f)
            if (reduced) fadeIn(tween(180)) togetherWith fadeOut(tween(120))
            else (slideInVertically(move) { it / 5 } + fadeIn(tween(200, 40))) togetherWith
                (slideOutVertically(move) { it / 4 } + fadeOut(tween(140)))
        },
        label = "lista ou tocador",
    ) { open ->
        // O lado que está saindo também vê a mudança, e pediria a leitura para si: vale a de quando ele nasceu.
        val from = remember { moved }
        if (open) Player(state, glow, from, onFullScreen, onShare) else SongList(state, glow, from, onRingtone)
    }
}

/** O tocador pequeno, para quando a música segue tocando e a pessoa está em outra tela. */
@Composable
fun MiniPlayer(state: SongsState, glow: State<Color>, onOpen: () -> Unit, modifier: Modifier = Modifier, onTop: Boolean = false) {
    val front = state.front
    if (front === state.files) {
        val deck by state.files.state.collectAsStateWithLifecycle()
        val cue = deck.cue ?: return
        val progress = { if (cue.seconds > 0) (deck.seconds / cue.seconds).toFloat() else 0f }
        MiniBar(front, cue.title, cue.artist, progress, glow, onOpen, modifier, onTop)
        return
    }
    val deck by state.deck.state.collectAsStateWithLifecycle()
    val cue = deck.cue ?: return
    val listed = state.find(cue.id)
    val outline = remember(listed, deck.original) { listed?.contour() ?: deck.original?.let { Outline.of(it) } }
    val progress = rememberDeckProgress(state.deck)
    MiniBar(front, listed?.title?.get(Ressoa.english) ?: cue.title, cue.artist, progress, glow, onOpen, modifier, onTop) {
        if (outline != null) Contour(outline, Modifier.padding(end = 14.dp).size(56.dp, 26.dp), 2.dp, progress)
    }
}
