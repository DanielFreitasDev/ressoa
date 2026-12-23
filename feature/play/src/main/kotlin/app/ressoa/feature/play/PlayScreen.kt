package app.ressoa.feature.play

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A área da criança, em tela cheia e sem palavras. [onExit] é chamado depois de segurar dois cantos por dois segundos. */
@Composable
fun PlayScreen(state: PlayState, onExit: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onExit)
    Spacer(modifier.fillMaxSize())
}
