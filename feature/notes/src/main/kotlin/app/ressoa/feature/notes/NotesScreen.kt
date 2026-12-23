package app.ressoa.feature.notes

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.ressoa.design.Ressoa

/** Teclado, Grade, Teremim e Bateria. [onToCreate] recebe o id da gravação que vai para a área Criar. */
@Composable
fun NotesScreen(
    state: NotesState, glow: State<Color>, onFullScreen: () -> Unit, onToCreate: (String) -> Unit, onFactory: () -> Unit, modifier: Modifier = Modifier,
) {
    Spacer(modifier.fillMaxSize())
}

/** A cor da última nota tocada. Em silêncio, a do grão. */
@Composable
fun rememberNotesGlow(state: NotesState): State<Color> = rememberUpdatedState(Ressoa.material.grain)
