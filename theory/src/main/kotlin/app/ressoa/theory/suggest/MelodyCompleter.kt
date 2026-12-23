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
internal class MelodyCompleter(private val key: Key, private val scale: Scale?, meter: MeterMark, private val random: Random) {
    private val bar = meter.barTicks
    private val pulse = Pulse.of(meter)

    fun complete(line: List<Note>, current: Chord?, bars: Int): Completion {
        val end = line.maxOfOrNull { it.end } ?: 0
        // Dedo que solta um pouco depois da barra não empurra a continuação para o compasso seguinte.
        val start = (end - Song.PPQ / 4 + bar - 1).coerceAtLeast(0) / bar * bar
        val chords = progression(current ?: Degrees.chord(key, 0), bars)
        val motif = motif(line)
        val velocity = line.map { it.velocity }.average().takeIf { !it.isNaN() }?.toInt() ?: 90
        val center = line.map { it.pitch }.average().takeIf { !it.isNaN() } ?: 67.0
        val out = mutableListOf<Note>()
        var previous = line.lastOrNull()?.pitch ?: Scale(key.tonic, key.scale.kind).pitch(0, 72)
        for (b in 0 until bars - 1) {
            val shape = motif[b % motif.size]
            val notes = place(shape, chords[b], previous, center, avoid = out.takeLast(shape.size).map { it.pitch })
            val ready = if (b == bars - 2) leanToTonic(notes, chords[b]) else notes
            out += ready.map { it.copy(start = it.start + start + b * bar) }
            previous = ready.last().pitch
        }
        val home = listOf(previous - 12, previous, previous + 12).map { it - (it - key.tonic).mod(12) }.minBy { abs(it - previous) }
        out += Note(start + (bars - 1) * bar, bar, home, velocity)
        return Completion(start, start + bars * bar, out, chords.mapIndexed { i, c -> ChordMark(start + i * bar, c) }, key)
    }

    /** Sai do acorde atual, passa pela região que prepara e termina em dominante e tônica. */
    private fun progression(current: Chord, bars: Int): List<Chord> {
        val now = Degrees.degree(key, current)
        val openings = if (now == 4 || now == 6) listOf(0, 5) else listOf(5, 3, 0, 2)
        val middle = mutableListOf<Int>()
        for (i in 0 until bars - 2) {
            val before = middle.lastOrNull() ?: now
            val options = if (i == bars - 3) listOf(3, 1) else if (i == 0) openings else listOf(5, 3, 1, 2)
            middle += options.filter { it != before }.let { it[random.nextInt(minOf(2, it.size))] }
        }
        return middle.map { Degrees.chord(key, it) } + Degrees.chord(key, 4, seventh = true) + Degrees.chord(key, 0)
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
                if (pitches == avoid) 1.0 else 0.0
        }
        return shape.mapIndexed { i, n ->
            val p = best[i]
            val settled = if (isStrong(n) && p !in chord) chord.nearest(p).takeIf { it in path } ?: p else p
            n.copy(pitch = settled)
        }
    }

    /** A última nota antes do fim encosta na tônica: um grau acima ou a sensível, a que estiver mais perto. */
    private fun leanToTonic(notes: List<Note>, chord: Chord): List<Note> {
        val path = scale ?: key.scaleOver(chord)
        val last = notes.last()
        val home = (last.pitch - 7..last.pitch + 7).filter { it.mod(12) == key.tonic }.minBy { abs(it - last.pitch) }
        val degree = path.degree(home) ?: return notes
        val before = notes.getOrNull(notes.size - 2)?.pitch
        val lean = listOf(path.pitch(degree + 1), path.pitch(degree - 1)).filter { it != before }.minBy { abs(it - last.pitch) }
        return notes.dropLast(1) + last.copy(pitch = lean)
    }

    private fun isStrong(n: Note): Boolean =
        n.start % pulse.ticks == 0 && (pulse.strength(n.start / pulse.ticks) > 0 || n.length >= pulse.ticks * 2)
}
