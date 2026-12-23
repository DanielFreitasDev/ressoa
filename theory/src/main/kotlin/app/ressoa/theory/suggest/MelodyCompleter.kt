package app.ressoa.theory.suggest

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.Key
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Scale
import app.ressoa.theory.Song
import kotlin.math.abs
import kotlin.random.Random

/** Escreve a resposta da frase: motivo transposto, sequência, preparação na dominante e repouso. */
internal class MelodyCompleter(
    private val key: Key, private val palette: ScaleChords?, meter: MeterMark, private val random: Random,
) {
    private val scale: Scale? = palette?.scale
    private val bar = meter.barTicks
    private val pulse = Pulse.of(meter)

    /** Um compasso da resposta sobre um dos acordes possíveis, e o quanto ele soa mal. */
    private class Answer(val chord: Chord, val notes: List<Note>, val cost: Double)

    fun complete(line: List<Note>, current: Chord, bars: Int): Completion {
        val end = line.maxOfOrNull { it.end } ?: 0
        // Dedo que solta um pouco depois da barra não empurra a continuação para o compasso seguinte.
        val start = (end - Song.PPQ / 4 + bar - 1).coerceAtLeast(0) / bar * bar
        val motif = motif(line)
        val velocity = line.map { it.velocity }.average().takeIf { !it.isNaN() }?.toInt() ?: 90
        val center = line.map { it.pitch }.average().takeIf { !it.isNaN() } ?: 67.0
        val out = mutableListOf<Note>()
        val chords = mutableListOf<Chord>()
        var previous = line.lastOrNull()?.pitch ?: Scale(key.tonic, key.scale.kind).pitch(0, 72)
        for (b in 0 until bars - 1) {
            val shape = motif[b % motif.size]
            val avoid = out.takeLast(shape.size).map { it.pitch }
            // A melodia escolhe o acorde junto: entre os que a harmonia aceita, o que a deixa cair melhor.
            val best = options(b, bars, chords.lastOrNull() ?: current).mapIndexed { rank, chord ->
                val placed = place(shape, chord, previous, center, avoid).let { if (b == bars - 2) leanToTonic(it, chord) else it }
                val clash = placed.filter { chord.rubs(it.pitch) }.sumOf { it.length.toDouble() / bar }
                Answer(chord, settle(placed, chord, keepLast = b == bars - 2), 3 * clash + 0.2 * rank + 0.5 * random.nextDouble())
            }.minBy { it.cost }
            chords += best.chord
            out += best.notes.map { it.copy(start = it.start + start + b * bar) }
            previous = best.notes.last().pitch
        }
        chords += palette?.home ?: Degrees.chord(key, 0)
        val home = listOf(previous - 12, previous, previous + 12).map { it - (it - key.tonic).mod(12) }.minBy { abs(it - previous) }
        out += Note(start + (bars - 1) * bar, bar, home, velocity)
        return Completion(start, start + bars * bar, out, chords.mapIndexed { i, c -> ChordMark(start + i * bar, c) }, key)
    }

    /**
     * Os acordes que servem no compasso [b], do mais esperado ao menos: a frase sai de [before], passa pela região que prepara e vai à
     * dominante.
     */
    private fun options(b: Int, bars: Int, before: Chord): List<Chord> {
        val fresh = { chord: Chord -> chord.root != before.root }
        if (palette != null) {
            val away = palette.away.ifEmpty { listOf(palette.home) }
            if (b == bars - 2) {
                val tense = palette.all.filter { it.root != key.tonic && fresh(it) }.ifEmpty { away }
                return tense.sortedByDescending { palette.pull(it) }.take(5)
            }
            return away.filter(fresh).ifEmpty { away }.sortedBy { palette.pull(it) }
        }
        if (b == bars - 2) return listOf(Degrees.chord(key, 4, seventh = true))
        val now = Degrees.degree(key, before)
        val degrees = when {
            b == bars - 3 -> listOf(3, 1)
            b == 0 -> if (now == 4 || now == 6) listOf(0, 5) else listOf(5, 3, 0, 2)
            else -> listOf(5, 3, 1, 2)
        }
        return degrees.map { Degrees.chord(key, it) }.filter(fresh)
    }

    /** Um ou dois compassos do começo do que foi tocado, que é onde a ideia aparece. Sem ideia, um arco simples: sobe e volta. */
    private fun motif(line: List<Note>): List<List<Note>> {
        val byBar = line.groupBy { it.start / bar }.toSortedMap().values
            .map { notes -> notes.map { it.copy(start = it.start % bar, length = minOf(it.length, bar - it.start % bar)) } }
        val rich = byBar.filter { it.size >= 2 }
        if (rich.isNotEmpty()) return rich.take(2)
        val base = line.firstOrNull() ?: Note(0, 0, 67, 90)
        val path = scale ?: key.scale
        val degree = path.degree(path.snap(base.pitch))!!
        val p = pulse.ticks
        return listOf((0 until pulse.count).map { Note(it * p, p, path.pitch(degree + minOf(it, pulse.count - it)), base.velocity) })
    }

    /** Escolhe a transposição do motivo que cai nas notas do acorde e continua de onde a melodia parou. */
    private fun place(shape: List<Note>, chord: Chord, previous: Int, center: Double, avoid: List<Int>): List<Note> {
        val path = scale ?: key.scaleOver(chord)
        val degrees = shape.map { path.degree(path.snap(it.pitch))!! }
        val best = (-9..9).map { shift -> degrees.map { path.pitch(it + shift) } }.minBy { pitches ->
            val clash = shape.indices.filter { isStrong(shape[it]) && pitches[it] !in chord }.sumOf { shape[it].length.toDouble() / bar }
            val leap = abs(pitches.first() - previous)
            4 * clash + 0.25 * (leap - 2).coerceAtLeast(0) + (leap - 7).coerceAtLeast(0) + 0.35 * abs(pitches.average() - center) +
                2 * shape.indices.filter { chord.rubs(pitches[it]) }.sumOf { shape[it].length.toDouble() / bar } +
                if (pitches == avoid) 1.0 else 0.0
        }
        return shape.mapIndexed { i, n ->
            val p = best[i]
            val settled = if (isStrong(n) && p !in chord) chord.nearest(p).takeIf { it in path } ?: p else p
            n.copy(pitch = settled)
        }
    }

    /**
     * Nota de passagem é bem-vinda, mas a meio tom de uma nota do acorde ela arranha: o que passar de um décimo do compasso muda para a
     * vizinha que não arranha.
     */
    private fun settle(notes: List<Note>, chord: Chord, keepLast: Boolean): List<Note> {
        val path = scale ?: key.scaleOver(chord)
        val out = notes.toMutableList()
        var rubbing = out.filter { chord.rubs(it.pitch) }.sumOf { it.length }
        val movable = out.indices.filter { chord.rubs(out[it].pitch) && !(keepLast && it == out.lastIndex) }
            .sortedByDescending { out[it].length }
        for (i in movable) {
            if (rubbing <= bar / 10) break
            val pitch = out[i].pitch
            val beside = listOfNotNull(out.getOrNull(i - 1)?.pitch, out.getOrNull(i + 1)?.pitch)
            val calm = (pitch - 4..pitch + 4).filter { it in path && !chord.rubs(it) }
                .minByOrNull { abs(it - pitch) + if (it in beside) 1.5 else 0.0 }
            if (calm != null) {
                rubbing -= out[i].length
                out[i] = out[i].copy(pitch = calm)
            }
        }
        return out
    }

    /** A última nota antes do fim encosta na tônica: um grau acima ou a sensível, a que estiver mais perto. */
    private fun leanToTonic(notes: List<Note>, chord: Chord): List<Note> {
        val path = scale ?: key.scaleOver(chord)
        val last = notes.last()
        val home = (last.pitch - 7..last.pitch + 7).filter { it.mod(12) == key.tonic }.minBy { abs(it - last.pitch) }
        val degree = path.degree(home) ?: return notes
        val before = notes.getOrNull(notes.size - 2)?.pitch
        val lean = listOf(path.pitch(degree + 1), path.pitch(degree - 1)).filter { it != before }
            .minBy { abs(it - last.pitch) + if (chord.rubs(it)) 6 else 0 }
        return notes.dropLast(1) + last.copy(pitch = lean)
    }

    private fun isStrong(n: Note): Boolean =
        n.start % pulse.ticks == 0 && (pulse.strength(n.start / pulse.ticks) > 0 || n.length >= pulse.ticks * 2)
}

/** A nota não é do acorde e fica a meio tom de uma nota dele: é o choque que o ouvido estranha. */
internal fun Chord.rubs(pitch: Int): Boolean = pitch !in this && pitchClasses.any { (pitch - it).mod(12) in setOf(1, 11) }
