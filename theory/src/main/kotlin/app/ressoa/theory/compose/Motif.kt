package app.ressoa.theory.compose

import kotlin.math.abs
import kotlin.math.sign

/** Nota do motivo: altura em graus da escala, contados a partir da primeira nota. */
data class MotifNote(val start: Int, val length: Int, val degree: Int)

/** Ideia curta que a música repete transformada. [length] é o tamanho da célula em tiques. */
data class Motif(val length: Int, val notes: List<MotifNote>) {
    fun transpose(steps: Int): Motif = copy(notes = notes.map { it.copy(degree = it.degree + steps) })

    fun invert(): Motif {
        val axis = notes.first().degree
        return copy(notes = notes.map { it.copy(degree = 2 * axis - it.degree) })
    }

    /** Primeira metade tocada com o dobro da duração: ocupa a mesma célula, com notas mais longas. */
    fun augmentHead(): Motif = copy(notes = head().map { MotifNote(it.start * 2, it.length * 2, it.degree) })

    /** Primeira metade dita duas vezes, a segunda [steps] graus acima ou abaixo. */
    fun fragment(steps: Int): Motif {
        val head = head()
        return copy(notes = head + head.map { it.copy(start = it.start + length / 2, degree = it.degree + steps) })
    }

    fun withEnding(tail: List<MotifNote>): Motif = copy(notes = head() + tail.filter { it.start >= length / 2 })

    private fun head(): List<MotifNote> = notes.filter { it.start < length / 2 }
        .map { it.copy(length = minOf(it.length, length / 2 - it.start)) }

    val headSize: Int get() = notes.count { it.start < length / 2 }

    /**
     * Quanto a ideia gruda, de fora a fora: poucas alturas, passos vizinhos com um salto que dá identidade, direção clara
     * e nada de zigue-zague. Serve para escolher entre muitos candidatos, não para julgar a música pronta.
     */
    fun appeal(): Double {
        val degrees = notes.map { it.degree }
        val moves = degrees.zipWithNext { a, b -> b - a }
        if (moves.isEmpty()) return -10.0
        val span = degrees.max() - degrees.min()
        val leaps = moves.count { abs(it) >= 2 }
        val repeats = moves.count { it == 0 }
        val turns = moves.filter { it != 0 }.zipWithNext().count { (a, b) -> a.sign != b.sign }
        var score = 0.0
        score -= when {
            span < 2 -> 3.0
            span in 3..5 -> 0.0
            span > 7 -> 1.5 * (span - 7)
            else -> 0.6
        }
        score -= when (leaps) { 0 -> 1.2; 1 -> 0.0; 2 -> 0.3; else -> 0.9 * (leaps - 1) }
        score -= 0.7 * maxOf(0, turns - 2)
        score -= 0.8 * maxOf(0, repeats - 2) + (if (repeats == moves.size) 4.0 else 0.0)
        score -= if (moves.count { abs(it) >= 4 } > 1) 2.0 else 0.0
        moves.zipWithNext().forEach { (a, b) -> if (abs(a) >= 3 && a.sign == b.sign && abs(b) >= 2) score -= 0.8 }
        return score
    }
}
