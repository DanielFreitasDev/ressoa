package app.ressoa.theory.edit

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Track
import kotlin.math.roundToInt

/** Traz o tique para perto da grade. Com [strength] 0,5 ele anda metade do caminho e guarda parte do jeito de quem tocou. */
internal fun quantized(tick: Int, grid: Int, strength: Float): Int {
    val target = (tick.toDouble() / grid).roundToInt() * grid
    return tick + ((target - tick) * strength.coerceIn(0f, 1f)).roundToInt()
}

internal val noteOrder = compareBy<Note>({ it.start }, { it.pitch }, { it.length }, { it.velocity })

internal fun Song.withTrack(index: Int, change: (Track) -> Track): Song {
    val track = tracks.getOrNull(index) ?: return this
    val changed = change(track)
    return if (changed == track) this else copy(tracks = tracks.toMutableList().also { it[index] = changed })
}

/** A música cresce em compassos inteiros quando uma nota passa do fim. */
internal fun Song.grownToFit(): Song {
    val end = tracks.maxOfOrNull { t -> t.notes.maxOfOrNull { it.end } ?: 0 } ?: 0
    if (end <= lengthTicks) return this
    val at = TempoMap(this).bar(end)
    return copy(lengthTicks = if (at.tickInBar == 0) end else end - at.tickInBar + at.meter.barTicks)
}

/** Repete o trecho de [from] a [to] logo depois dele. Tudo o que vinha em seguida vai mais para a frente. */
internal fun Song.withRangeRepeated(from: Int, to: Int): Song {
    val gap = to - from
    // As marcas valem até a próxima. Depois da cópia é preciso repor as que valiam em [to], se a cópia as mudou.
    fun <T> marks(list: List<T>, tick: (T) -> Int, move: (T, Int) -> T): List<T> {
        val before = list.filter { tick(it) < to }
        val copied = list.filter { tick(it) in from until to }.map { move(it, tick(it) + gap) }
        val entering = list.lastOrNull { tick(it) <= from }
        val changedInside = entering != null && before.last() != entering && copied.none { tick(it) == to }
        val restart = if (entering != null && changedInside) listOf(move(entering, to)) else emptyList()
        return before + restart + copied + list.filter { tick(it) >= to }.map { move(it, tick(it) + gap) }
    }
    return copy(
        lengthTicks = lengthTicks + gap,
        tracks = tracks.map { t ->
            val (first, rest) = t.notes.partition { it.start < to }
            val copies = first.filter { it.start >= from }.map { it.copy(start = it.start + gap, length = minOf(it.length, to - it.start)) }
            // Nota do trecho que passa da barra soaria por cima da cópia, então para ali. A que já vinha de antes segura tudo.
            val cut = first.map {
                if (it.end <= to) it else if (it.start < from) it.copy(length = it.length + gap) else it.copy(length = to - it.start)
            }
            // A última repetição devolve a nota inteira, porque é depois dela que a música original continua.
            val last = first.filter { it.start >= from && it.end > to }.associateBy { it.start + gap to it.pitch }
            t.copy(
                notes = (cut + copies.map { c -> last[c.start to c.pitch]?.let { c.copy(length = it.length) } ?: c } +
                    rest.map { it.copy(start = it.start + gap) }).sortedWith(noteOrder),
                automation = t.automation.map { it.withRangeRepeated(from, to) },
            )
        },
        tempos = marks(tempos, { it.tick }) { m, t -> m.copy(tick = t) },
        meters = marks(meters, { it.tick }) { m, t -> m.copy(tick = t) },
        keys = marks(keys, { it.tick }) { m, t -> m.copy(tick = t) },
        chords = marks(chords, { it.tick }) { m, t -> m.copy(tick = t) },
        // Repetir a marca de seção faria o visual trocar de cena no meio dela.
        sections = sections.map { if (it.tick >= to) it.copy(tick = it.tick + gap) else it },
    )
}

private fun AutomationLane.withRangeRepeated(from: Int, to: Int): AutomationLane {
    val gap = to - from
    val copied = points.filter { it.tick in from until to }.map { it.copy(tick = it.tick + gap) }
    return copy(points = points.filter { it.tick < to } + copied + points.filter { it.tick >= to }.map { it.copy(tick = it.tick + gap) })
}

internal fun Song.barRange(bar: Int): IntRange? {
    val starts = TempoMap(this).barStarts(lengthTicks)
    val start = starts.getOrNull(bar) ?: return null
    return start until (starts.getOrNull(bar + 1) ?: lengthTicks)
}

/** Anda [semitones] em tudo o que tem altura. Se a música encostar no limite do teclado, a nota troca de oitava, e não some. */
internal fun Song.transposed(semitones: Int): Song {
    if (semitones == 0) return this
    fun move(pitch: Int): Int {
        val p = pitch + semitones
        return if (p > 127) p - 12 * ((p - 127 + 11) / 12) else if (p < 0) p + 12 * ((-p + 11) / 12) else p
    }
    return copy(
        tracks = tracks.map { t -> if (t.role == Role.DRUMS) t else t.copy(notes = t.notes.map { it.copy(pitch = move(it.pitch)) }) },
        chords = chords.map { it.copy(chord = it.chord.transpose(semitones)) },
        keys = keys.map { it.copy(key = it.key.copy(tonic = (it.key.tonic + semitones).mod(12))) },
    )
}

