package app.ressoa.share

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.ressoa.theory.Song

/** A escolha do formato e do destino de [song]. Nula, a folha está fechada. */
@Composable
fun ShareSheet(song: Song?, onDismiss: () -> Unit, modifier: Modifier = Modifier) = Unit
