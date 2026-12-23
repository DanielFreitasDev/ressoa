package app.ressoa.theory.compose

import app.ressoa.theory.Chord
import app.ressoa.theory.Note
import app.ressoa.theory.ScaleKind
import kotlin.math.abs

/** Transforma um desenho de baixo (veja [Feel]) em notas que seguem a harmonia e caminham de um acorde ao outro. */
class BassWriter(
    private val chords: ChordLine,
    private val low: Int,
    private val high: Int,
    private val kind: ScaleKind,
    /** A fundamental não passa daqui; o que sobra até [high] é para a oitava e a quinta. */
    private val top: Int = high,
) {
    private var lastRoot = -1

    fun write(pattern: String, start: Int, cell: Int, tonic: Int, velocity: Int): List<Note> =
        Grid.parse(pattern, cell).flatMap { hit -> split(hit, start) }.map { hit ->
            val chord = chords.at(hit.start)
            val root = root(chord.bass)
            lastRoot = root
            val pitch = when (hit.symbol) {
                '5' -> reachable(fifth(chord, root), root)
                '8' -> if (root + 12 <= high) root + 12 else root
                '3' -> reachable(within(root + chord.quality.intervals[1]), root)
                '7' -> reachable(within(root + (chord.quality.intervals.getOrNull(3)?.takeIf { it in 9..11 } ?: 12)), root)
                'a' -> approach(hit.start, hit.length, chord, tonic)
                else -> root
            }
            Note(hit.start, hit.length, pitch, velocity - if (hit.symbol in "r5a37") 7 else 0)
        }

    /** Uma nota segurada não pode atravessar a troca de acorde: recomeça na nova fundamental. */
    private fun split(hit: Hit, start: Int): List<Hit> {
        val from = start + hit.start
        val change = chords.nextChange(from, Int.MAX_VALUE)
        if (change >= from + hit.length) return listOf(hit.copy(start = from))
        return listOf(Hit(from, change - from, hit.symbol), Hit(change, from + hit.length - change, 'R'))
    }

    private fun root(pitchClass: Int): Int {
        val options = (low..top).filter { it.mod(12) == pitchClass.mod(12) }
        val center = low + (top - low) * 0.4
        return options.minBy { abs(it - center) + if (lastRoot >= 0) 0.6 * abs(it - lastRoot) else 0.0 }
    }

    private fun fifth(chord: Chord, root: Int): Int {
        val size = chord.quality.intervals.first { it in 6..8 } - (chord.bass - chord.root).mod(12)
        val below = root + size - 12
        return if (below >= low) below else within(root + size)
    }

    /** Faixa menor que uma oitava não tem todas as notas: na falta, repete a fundamental. */
    private fun reachable(pitch: Int, root: Int): Int = if (pitch in low..high) pitch else root

    private fun within(pitch: Int): Int = if (pitch > high) pitch - 12 else if (pitch < low) pitch + 12 else pitch

    private fun approach(at: Int, length: Int, chord: Chord, tonic: Int): Int {
        val next = chords.at(at + length)
        val target = root(next.bass)
        val scale = LocalScale.of(tonic, kind, chord)
        return listOf(target - 1, target - 2, target + 2, target + 1)
            .firstOrNull { it in low..high && it.mod(12) in scale && it.mod(12) != chord.bass } ?: root(chord.bass)
    }
}
