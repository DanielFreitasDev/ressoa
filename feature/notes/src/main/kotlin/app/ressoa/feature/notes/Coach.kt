package app.ressoa.feature.notes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.theory.Chord
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Scale
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.record.PlayedNote
import app.ressoa.theory.record.Take
import app.ressoa.theory.suggest.ChordSuggestion
import app.ressoa.theory.suggest.Suggester
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Escuta a frase que está sendo tocada e diz o que combina depois. Pensa fora da thread da tela. */
@Stable
internal class Coach(private val scope: CoroutineScope, private val now: () -> Double) {
    /** As próximas notas. Vazio até alguém tocar. */
    var hints by mutableStateOf<Set<Int>>(emptySet())
        private set

    var chords by mutableStateOf<List<ChordSuggestion>>(emptyList())
        private set

    /** Já há frase para completar. */
    var ready by mutableStateOf(false)
        private set

    /** A escala da Grade. No Teclado é nula, e o tom é descoberto pelo que se toca. */
    var scale: Scale? = null
        set(value) {
            if (field == value) return
            field = value
            think()
        }

    private class Held(val velocity: Int, val start: Double)

    private val done = ArrayDeque<PlayedNote>()
    private val held = HashMap<Int, Held>()
    private var chord: Chord? = null
    private var lastSound = Double.NEGATIVE_INFINITY
    private var thinking: Job? = null

    /** [chord] é o acorde sugerido que a pessoa tocou, se a nota veio dele. */
    fun on(midi: Int, force: Float, chord: Chord? = null) {
        val at = now()
        if (held.isEmpty() && at - lastSound > PAUSE_SECONDS) {
            done.clear()
            this.chord = null
        }
        end(midi, at)
        held[midi] = Held((force * 127).roundToInt().coerceIn(1, 127), at)
        if (chord != null) this.chord = chord
        lastSound = at
        ready = true
        think()
    }

    fun off(midi: Int) = end(midi, now())

    private fun end(midi: Int, at: Double) {
        val on = held.remove(midi) ?: return
        done.addLast(PlayedNote(midi, on.velocity, on.start, maxOf(at, on.start + 0.03)))
        if (done.size > MOST_NOTES) done.removeFirst()
        lastSound = at
    }

    private fun phrase(): List<PlayedNote> {
        val at = now()
        return (done + held.map { (midi, on) -> PlayedNote(midi, on.velocity, on.start, maxOf(at, on.start + 0.03)) })
            .sortedWith(compareBy({ it.start }, { it.pitch }))
    }

    /** Só o pedido mais novo interessa: quem toca depressa não espera pelas respostas das notas que já passaram. */
    fun think() {
        thinking?.cancel()
        val played = phrase()
        val suggester = Suggester(scale = scale)
        val current = chord
        thinking = scope.launch {
            val notes = played.map {
                Note((it.start * TICKS).toInt(), ((it.end - it.start) * TICKS).toInt().coerceAtLeast(1), it.pitch, it.velocity)
            }
            if (notes.isNotEmpty()) {
                hints = withContext(Dispatchers.Default) { suggester.nextNotes(notes, limit = 5).mapTo(LinkedHashSet()) { it.pitch } }
                // Os acordes trocados a cada nota piscariam: eles esperam a mão respirar.
                delay(CHORD_DELAY)
            }
            chords = withContext(Dispatchers.Default) { suggester.chords(notes, current) }
        }
    }

    /** A frase com mais quatro compassos, e o tique em que eles começam. Demora um pouco: fora da thread da tela. */
    suspend fun complete(id: String, title: String, timbre: String): Pair<Song, Int>? {
        val take = Take(phrase())
        if (take.notes.isEmpty()) return null
        val suggester = Suggester(scale = scale)
        return withContext(Dispatchers.Default) {
            val groove = take.groove()
            val played = take.toNotes(groove, strength = 0.7f)
            val more = suggester.complete(played)
            val chords = more.chords.flatMapIndexed { i, mark ->
                val end = more.chords.getOrNull(i + 1)?.tick ?: more.end
                close(mark.chord).map { Note(mark.tick, end - mark.tick, it, 64) }
            }
            // Notas ainda presas não passam por cima da continuação.
            val before = played.filter { it.start < more.start }
                .map { if (it.end > more.start) it.copy(length = more.start - it.start) else it }
            songOf(
                id, title, groove,
                listOf(Track(Role.MELODY, timbre, before + more.notes),
                    Track(Role.HARMONY, timbre, chords, sound = TrackSound(gainDb = -8f))),
            ) to more.start
        }
    }

    /** O baixo e, por cima, as notas do acorde dentro de uma oitava só: de um para o outro, a mão quase não anda. */
    private fun close(chord: Chord): List<Int> =
        listOf(36 + chord.bass.mod(12)) + chord.pitchClasses.map { 52 + (it - 52).mod(12) }.sorted()

    private companion object {
        /** Depois de tanto silêncio, a próxima nota começa outra frase. */
        const val PAUSE_SECONDS = 5.0
        const val MOST_NOTES = 64
        const val CHORD_DELAY = 260L

        /** Tiques em um segundo, a 120 batidas. Para sugerir, o andamento exato não faz diferença. */
        const val TICKS = Song.PPQ * 2
    }
}
