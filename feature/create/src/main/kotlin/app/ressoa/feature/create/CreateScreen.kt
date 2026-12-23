package app.ressoa.feature.create

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Contour
import app.ressoa.design.Outline
import app.ressoa.sound.ui.MiniBar
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.theory.Song

/** Compor, Camadas e Minhas músicas. [onEdit] recebe o id da música que vai para o editor. */
@Composable
fun CreateScreen(
    state: CreateState, glow: State<Color>, onFullScreen: () -> Unit, onEdit: (String) -> Unit, onShare: (Song) -> Unit, modifier: Modifier = Modifier,
) {
    Spacer(modifier.fillMaxSize())
}

/** O tocador pequeno, para quando a música segue tocando e a pessoa está em outra tela. */
@Composable
fun CreateMini(state: CreateState, glow: State<Color>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val deck by state.deck.state.collectAsStateWithLifecycle()
    val cue = deck.cue ?: return
    val outline = remember(deck.original) { deck.original?.let { Outline.of(it) } }
    val progress = rememberDeckProgress(state.deck)
    MiniBar(state.deck, cue.title, cue.artist, progress, glow, onOpen, modifier) {
        if (outline != null) Contour(outline, Modifier.padding(end = 14.dp).size(56.dp, 26.dp), 2.dp, progress)
    }
}
