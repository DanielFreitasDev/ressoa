package app.ressoa.sound.ui

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.Ribbon
import app.ressoa.design.SongShape
import app.ressoa.design.UNREAD
import app.ressoa.playback.SongDeck

/** A fita da música aberta em [deck], com o tempo dos dois lados. */
@Composable
fun DeckTape(deck: SongDeck, glow: State<Color>, modifier: Modifier = Modifier) {
    val english = Ressoa.english
    val state by deck.state.collectAsStateWithLifecycle()
    // Mexer no volume troca a música, mas não as notas: a fita só muda quando ela é compilada de novo.
    val shape = remember(state.compiled, english) { state.song?.let { SongShape.of(it, english) } ?: SongShape.NONE }
    val total = remember(state.compiled) { state.song?.seconds ?: 0.0 }
    val place = deck.place.collectAsStateWithLifecycle()
    Tape(shape, { place.value.seconds }, total, deck::seek, glow, modifier)
}

/** A fita de [shape] com o tempo dos dois lados. Quem chama passa [seconds] como função: só o relógio recompõe enquanto ela anda. */
@Composable
fun Tape(
    shape: SongShape, seconds: () -> Double, total: Double, onSeek: (seconds: Double) -> Unit, glow: State<Color>,
    modifier: Modifier = Modifier,
    loop: ClosedFloatingPointRange<Float>? = null, onLoop: ((ClosedFloatingPointRange<Float>) -> Unit)? = null,
) {
    val second = { whole(seconds().coerceIn(0.0, total)) }
    val resources = LocalResources.current
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Clock(second)
        Ribbon(
            shape, { if (total > 0) (seconds() / total).toFloat() else 0f }, { onSeek(it * total) }, { glow.value },
            stringResource(R.string.tape_ribbon),
            { resources.placeOf(it * total, total) },
            Modifier.weight(1f),
            loop = loop, onLoop = onLoop,
        )
        Text(clock(whole(total)), UNREAD, style = RessoaType.narrow, color = Ressoa.material.resting, maxLines = 1)
    }
}

/** Só este texto recompõe a cada segundo. */
@Composable
private fun Clock(seconds: () -> Int) =
    Text(clock(seconds()), UNREAD, style = RessoaType.narrow, color = Ressoa.material.grain, maxLines = 1)

/** Um lugar na música, por extenso: "1:05 de 2:48". */
fun Resources.placeOf(seconds: Double, total: Double): String = getString(R.string.tape_time, clock(whole(seconds)), clock(whole(total)))

/** Os segundos inteiros. Na ida e volta das contas, um compasso que começa aos 28 s chega aqui como 27,9999. */
private fun whole(seconds: Double): Int = (seconds + 0.01).toInt()

/** Minutos e segundos: 1:05. */
fun clock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
