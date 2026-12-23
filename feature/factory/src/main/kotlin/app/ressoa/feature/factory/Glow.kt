package app.ressoa.feature.factory

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Ressoa
import app.ressoa.sound.ui.rememberMelody

/** A nota que se ouve na Fábrica, do dedo ou da frase, e a cor dela. Em silêncio, a do grão. */
@Stable
internal class FactoryGlow(val color: State<Color>, private val phrase: State<Int?>) {
    /** Quanto a frase acende a tecla [midi]. */
    fun lit(midi: Int): Float = if (phrase.value == midi) 1f else 0f
}

@Composable
internal fun rememberFactoryGlow(state: FactoryState): FactoryGlow {
    val m = Ressoa.material
    val line = rememberMelody(state.deck)
    val playing = state.deck.playing.collectAsStateWithLifecycle()
    val place = state.deck.place.collectAsStateWithLifecycle()
    val phrase = remember(line) { derivedStateOf { if (playing.value) line?.at(place.value.tick) else null } }
    val note by remember(phrase) { derivedStateOf { state.hand ?: phrase.value } }
    val color = animateColorAsState(note?.let(m::note) ?: m.grain, tween(140), label = "cor da nota")
    return remember(phrase) { FactoryGlow(color, phrase) }
}
