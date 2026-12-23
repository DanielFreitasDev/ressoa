package app.ressoa.feature.notes

import androidx.compose.runtime.Immutable
import app.ressoa.theory.KeyMark
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.record.Groove
import app.ressoa.theory.record.LiveRecorder
import app.ressoa.theory.record.Take
import app.ressoa.theory.suggest.Harmony
import app.ressoa.theory.suggest.Suggester
import kotlin.math.roundToInt

/** De que faixa da música é uma nota gravada. Trocar de timbre no meio abre outra. */
internal data class PartKey(val role: Role, val timbre: String)

/** Guarda o que se toca nas quatro abas enquanto o disco grava. Os tempos são do relógio da tela, em segundos. */
internal class Recorder(private val start: Double) {
    private val parts = LinkedHashMap<PartKey, LiveRecorder>()

    fun on(part: PartKey, midi: Int, force: Float, seconds: Double) =
        parts.getOrPut(part, ::LiveRecorder).liveOn(midi, (force * 127).roundToInt(), seconds - start)

    fun off(part: PartKey, midi: Int, seconds: Double) {
        parts[part]?.liveOff(midi, seconds - start)
    }

    /** Nulo se ninguém tocou nada. */
    fun stop(seconds: Double): Recording? =
        parts.map { (key, recorder) -> key to recorder.stop(seconds - start) }.filter { it.second.notes.isNotEmpty() }
            .ifEmpty { null }?.let(::Recording)
}

/** O que foi gravado, em segundos. */
@Immutable
internal class Recording(private val parts: List<Pair<PartKey, Take>>) {
    /** Tudo junto, para a bateria e a melodia terem um andamento só. O número da faixa vai por cima da altura. */
    private val whole = Take(
        parts.flatMapIndexed { i, (_, take) -> take.notes.map { it.copy(pitch = it.pitch + i * PART) } }
            .sortedWith(compareBy({ it.start }, { it.pitch })),
    )

    val noteCount: Int get() = whole.notes.size

    fun groove(): Groove = whole.groove()

    /** A gravação como música, pronta para tocar e para ir para Criar. Demora: fora da thread da tela. */
    fun song(id: String, title: String, groove: Groove, strength: Float): Song {
        val placed = whole.toNotes(groove, strength = strength).groupBy({ it.pitch / PART }) { it.copy(pitch = it.pitch % PART) }
        return songOf(id, title, groove, parts.mapIndexed { i, (key, _) -> Track(key.role, key.timbre, placed[i].orEmpty()) })
    }

    private companion object {
        const val PART = 128
    }
}

/** Fecha os compassos, acha o tom e a cifra e mede o volume. */
internal fun songOf(id: String, title: String, groove: Groove, tracks: List<Track>): Song {
    val meter = MeterMark(0, 4, 4)
    val end = tracks.maxOf { track -> track.notes.maxOfOrNull(Note::end) ?: 0 }
    // Soltar a última nota um pouco depois da barra não merece um compasso vazio a mais.
    val length = maxOf((end - groove.grid / 2 + meter.barTicks - 1) / meter.barTicks, 1) * meter.barTicks
    val whole = tracks.map { track ->
        track.copy(notes = track.notes.map { if (it.end > length) it.copy(length = (length - it.start).coerceAtLeast(1)) else it })
    }
    val pitched = whole.filter { it.role != Role.DRUMS }.flatMap { it.notes }.sortedBy { it.start }
    val song = Song(
        id = id, title = title, tracks = whole, lengthTicks = length, tempos = listOf(TempoMark(0, groove.bpm)), meters = listOf(meter),
        keys = listOf(KeyMark(0, Suggester().keyOf(pitched))),
    )
    val named = if (pitched.isEmpty()) song else song.copy(chords = Harmony.infer(song))
    return named.copy(master = named.master.copy(gainDb = AutoMix.level(named)))
}
