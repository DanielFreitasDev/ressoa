package app.ressoa.theory.record

import app.ressoa.theory.KeyMark
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.suggest.Harmony
import app.ressoa.theory.suggest.KeyFinder
import kotlinx.serialization.Serializable
import kotlin.math.floor
import kotlin.math.roundToInt

/** Nota como foi tocada, em segundos desde o começo da gravação. */
@Serializable
data class PlayedNote(val pitch: Int, val velocity: Int, val start: Double, val end: Double)

/** Junta o que é tocado ao vivo. Use sempre na mesma thread: a dos toques. */
class LiveRecorder {
    private class Held(val velocity: Int, val start: Double)

    private val held = HashMap<Int, Held>()
    private val done = mutableListOf<PlayedNote>()

    fun liveOn(pitch: Int, velocity: Int, seconds: Double) {
        // A mesma tecla tocada de novo sem ter sido solta: dois dedos nela, ou um "soltar" que se perdeu.
        liveOff(pitch, seconds)
        if (pitch in 0..127 && seconds.isFinite()) held[pitch] = Held(velocity.coerceIn(1, 127), seconds.coerceAtLeast(0.0))
    }

    fun liveOff(pitch: Int, seconds: Double) {
        val on = held.remove(pitch) ?: return
        done += PlayedNote(pitch, on.velocity, on.start, maxOf(seconds, on.start + SHORTEST))
    }

    /** Fecha o que ainda está preso e entrega a gravação. O gravador fica vazio, pronto para outra. */
    fun stop(seconds: Double): Take {
        held.keys.toList().forEach { liveOff(it, seconds) }
        val take = Take(done.sortedWith(compareBy({ it.start }, { it.pitch })))
        done.clear()
        return take
    }

    private companion object {
        const val SHORTEST = 0.02
    }
}

/** Uma gravação. Continua em segundos até alguém escolher um [Groove]: errar o andamento não estraga o que foi tocado. */
@Serializable
data class Take(val notes: List<PlayedNote>) {
    /** O andamento e a grade mais prováveis. */
    fun groove(): Groove = GrooveFinder.find(this)

    /** A grade para quem corrigiu o andamento: [tapped] quando ele veio do dedo batendo, e então [bpm] só diz a região. */
    fun groove(bpm: Double, tapped: Boolean = false): Groove = if (tapped) GrooveFinder.near(this, bpm) else GrooveFinder.at(this, bpm)

    /**
     * Passa para tiques. [strength] vai de 0 (como foi tocado) a 1 (tudo na grade). O que vem antes do primeiro tempo forte
     * entra no fim de um compasso inicial.
     */
    fun toNotes(groove: Groove, barTicks: Int = groove.meter.barTicks, strength: Float = 0f): List<Note> {
        if (notes.isEmpty()) return emptyList()
        val ticksPerSecond = groove.bpm / 60 * Song.PPQ
        val steps = groove.ticks(this)
        val pull = strength.coerceIn(0f, 1f)
        val placed = notes.mapIndexed { i, n ->
            val played = (n.start - groove.downbeat) * ticksPerSecond
            val start = played + (steps[i] - played) * pull
            val length = (n.end - n.start) * ticksPerSecond
            val even = maxOf((length / groove.grid).roundToInt(), 1) * groove.grid
            Triple(n, start, length + (even - length) * pull)
        }
        val earliest = placed.minOf { it.second }
        // Quem ataca um triz antes do primeiro tempo não está fazendo anacruse, só se adiantou.
        val lead = if (earliest < -groove.grid / 2.0) (-floor(earliest / barTicks)).toInt() * barTicks else 0
        return placed.map { (n, start, length) ->
            Note((start + lead).roundToInt().coerceAtLeast(0), length.roundToInt().coerceAtLeast(1), n.pitch, n.velocity)
        }.sortedWith(compareBy({ it.start }, { it.pitch }))
    }

    fun toTrack(role: Role, timbre: String, groove: Groove, barTicks: Int = groove.meter.barTicks, strength: Float = 0f): Track =
        Track(role, timbre, toNotes(groove, barTicks, strength))

    /** Música nova com a gravação, já com tom, cifra e compassos fechados, pronta para o editor. */
    fun toSong(
        title: String, timbre: String, role: Role = Role.MELODY, groove: Groove = groove(), meter: MeterMark = groove.meter,
        strength: Float = 0f,
    ): Song {
        val track = toTrack(role, timbre, groove, meter.barTicks, strength)
        val end = track.notes.maxOfOrNull { it.end } ?: 0
        // Soltar a última nota um pouco depois da barra não merece um compasso vazio a mais.
        val bars = maxOf((end - groove.grid / 2 + meter.barTicks - 1) / meter.barTicks, 1)
        val length = bars * meter.barTicks
        val notes = track.notes.map { if (it.end > length) it.copy(length = (length - it.start).coerceAtLeast(1)) else it }
        val key = if (role == Role.DRUMS) KeyFinder.find(emptyList()) else KeyFinder.find(notes)
        val song = Song(
            id = "gravacao", title = title, tracks = listOf(track.copy(notes = notes)), lengthTicks = length,
            tempos = listOf(TempoMark(0, groove.bpm)), meters = listOf(meter.copy(tick = 0)), keys = listOf(KeyMark(0, key)),
        )
        return song.copy(chords = Harmony.infer(song))
    }
}
