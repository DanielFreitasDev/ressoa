package app.ressoa.feature.editor

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.theory.Song
import kotlin.math.abs
import kotlin.math.exp

/**
 * Onde a agulha está, em tiques escritos, a cada quadro. O tocador conta a posição umas trinta vezes por segundo; entre uma e outra
 * ela anda pelo andamento, para deslizar a 120 quadros por segundo. Enquanto toca, a placa a acompanha, se ninguém a prendeu.
 */
@Composable
internal fun rememberNeedle(state: EditorState): State<Double> {
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val place by state.deck.place.collectAsStateWithLifecycle()
    val needle = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(playing) {
        if (playing) state.view.following = true
        var told = state.deck.place.value
        var toldAt = 0L
        var before = 0L
        // Quanto a placa ainda está longe de onde devia: some aos poucos, e a agulha nunca dá um tranco.
        var behind = state.view.left - goal(state, state.straight.written(told.tick))
        while (playing) withInfiniteAnimationFrameNanos { now ->
            val latest = state.deck.place.value
            if (latest !== told || toldAt == 0L) {
                told = latest
                toldAt = now
            }
            val since = ((now - toldAt) / 1e9).coerceIn(0.0, 0.12)
            // Contado como o motor conta e nunca para trás, a não ser quando a música salta.
            val heard = state.straight.written(told.tick + since * told.bpm / 60 * Song.PPQ)
            val jump = heard - needle.doubleValue
            needle.doubleValue = if (jump < 0 && jump > -Song.PPQ / 4) needle.doubleValue else heard
            if (state.view.following) {
                val goal = goal(state, needle.doubleValue)
                if (abs(jump) > Song.PPQ) behind = state.view.left - goal
                behind *= exp(-(now - before).coerceIn(0, 50_000_000) / 1e9 * 9)
                state.view.moveTo(goal + behind)
            } else {
                behind = state.view.left - goal(state, needle.doubleValue)
            }
            before = now
        }
    }
    // Parada, ela fica exatamente onde o tocador diz.
    LaunchedEffect(playing, place, state.song) { if (!playing) needle.doubleValue = state.straight.written(place.tick) }
    return needle
}

/** A borda esquerda que deixa a agulha a dois quintos da tela, que é onde sobra mais do que vem do que do que passou. */
private fun goal(state: EditorState, needle: Double): Double = (needle - state.view.width / state.view.scale * 0.4).coerceAtLeast(0.0)
