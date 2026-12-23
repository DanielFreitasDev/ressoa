package app.ressoa.sound.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Ressoa
import app.ressoa.engine.CompiledSong
import app.ressoa.engine.SongPosition
import app.ressoa.playback.SongDeck
import app.ressoa.theory.Role
import app.ressoa.theory.Song

/** A melodia como o motor a toca, em ordem, para achar depressa o que soa em um tique. */
@Immutable
class MelodyLine(private val from: IntArray, private val to: IntArray, private val pitch: IntArray) {
    val range: IntRange get() = if (pitch.isEmpty()) 60..72 else pitch.min()..pitch.max()

    /** A nota que soa em [tick] ou, no silêncio entre duas, a última. Nula antes da primeira. */
    fun at(tick: Double): Int? {
        val i = from.binarySearch(tick.toInt()).let { if (it >= 0) it else -it - 2 }
        return pitch.getOrNull(i)
    }

    /**
     * Quanto cada tecla acende em [tick]: clareia durante os [ahead] tiques antes da nota e fica cheia enquanto ela soa. Apaga um
     * pouco antes do fim, para uma nota repetida piscar em vez de parecer uma só.
     */
    fun lights(tick: Double, ahead: Double, shift: Int): FloatArray {
        val out = FloatArray(128)
        for (i in from.indices) {
            if (from[i] > tick + ahead) break
            if (to[i] <= tick) continue
            val key = (pitch[i] + shift).coerceIn(0, 127)
            val gap = minOf((to[i] - from[i]) / 4, Song.PPQ / 8)
            val light = when {
                tick < from[i] -> 0.12f + 0.43f * (1f - ((from[i] - tick) / ahead).toFloat())
                tick < to[i] - gap -> 1f
                else -> 0f
            }
            out[key] = maxOf(out[key], light)
        }
        return out
    }

    companion object {
        fun of(song: Song, compiled: CompiledSong): MelodyLine {
            val track = song.tracks.indexOfFirst { it.role == Role.MELODY }.takeIf { it >= 0 }
                ?: song.tracks.indexOfFirst { it.role != Role.DRUMS }
            val notes = compiled.notes
            val mine = (0 until notes.size / NUMBERS).filter { notes[it * NUMBERS + 2] == track }
                .sortedWith(compareBy({ notes[it * NUMBERS] }, { notes[it * NUMBERS + 3] }))
            fun column(shift: Int) = IntArray(mine.size) { notes[mine[it] * NUMBERS + shift] }
            val start = column(0)
            val length = column(1)
            return MelodyLine(start, IntArray(mine.size) { start[it] + length[it] }, column(3))
        }

        /** Tique, duração, faixa, altura e força. */
        private const val NUMBERS = 5
    }
}

/** A melodia da música aberta em [deck], ou nula sem música. */
@Composable
fun rememberMelody(deck: SongDeck): MelodyLine? {
    val state by deck.state.collectAsStateWithLifecycle()
    return remember(state.compiled) { state.song?.let { song -> state.compiled?.let { MelodyLine.of(song, it) } } }
}

/** A cor da nota da melodia que se ouve agora em [deck]. Em silêncio, a do grão. */
@Composable
fun rememberDeckGlow(deck: SongDeck): State<Color> {
    val m = Ressoa.material
    val line = rememberMelody(deck)
    val playing by deck.playing.collectAsStateWithLifecycle()
    val transport by deck.transport.collectAsStateWithLifecycle()
    val place = deck.place.collectAsStateWithLifecycle()
    val pitch by remember(line) { derivedStateOf { line?.at(place.value.tick) } }
    val note = pitch?.takeIf { playing }?.let { it + transport.transpose }
    return animateColorAsState(if (note != null) m.note(note) else m.grain, tween(140), label = "cor da nota")
}

/** Quanto da música aberta em [deck] já passou, de 0 a 1. */
@Composable
fun rememberDeckProgress(deck: SongDeck): () -> Float {
    val place = deck.place.collectAsStateWithLifecycle()
    val state by deck.state.collectAsStateWithLifecycle()
    val total = remember(state.song) { state.song?.seconds ?: 0.0 }
    return remember(total) { { if (total > 0) (place.value.seconds / total).toFloat().coerceIn(0f, 1f) else 0f } }
}

/** Tiques que passam em [seconds] segundos no andamento de agora. */
fun SongPosition.ticksIn(seconds: Double): Double = seconds * bpm.coerceAtLeast(20.0) / 60 * Song.PPQ
