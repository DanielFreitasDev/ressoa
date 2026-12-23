package app.ressoa.feature.songs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.Color
import app.ressoa.sound.ui.rememberDeckGlow

/** A cor da nota da melodia que se ouve agora. Em silêncio, a do grão. */
@Composable
fun rememberSongGlow(state: SongsState): State<Color> = rememberDeckGlow(state.deck)
