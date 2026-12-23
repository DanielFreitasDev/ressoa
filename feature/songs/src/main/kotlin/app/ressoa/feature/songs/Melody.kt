package app.ressoa.feature.songs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Ressoa
import app.ressoa.sound.ui.rememberDeckGlow

/**
 * A cor da nota da melodia que se ouve agora. Em silêncio, a do grão. Um arquivo do celular não tem partitura: [heardNote] é a nota que o
 * palco escuta nele, ou nulo.
 */
@Composable
fun rememberSongGlow(state: SongsState, heardNote: () -> Int?): State<Color> {
    val m = Ressoa.material
    val melody = rememberDeckGlow(state.deck)
    val file by state.files.playing.collectAsStateWithLifecycle()
    if (!file) return melody
    val note = heardNote()
    return animateColorAsState(if (note != null) m.note(note) else m.grain, tween(140), label = "cor do arquivo")
}
