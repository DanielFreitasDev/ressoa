package app.ressoa.theory.vary

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.Note
import kotlin.math.roundToInt

/** Leva cada tique da música antiga para a nova, trecho por trecho. Dentro de um trecho o tempo estica por igual. */
internal class TimeWarp(private val pieces: List<Piece>) {
    class Piece(val from: Int, val fromEnd: Int, val to: Int, val toEnd: Int)

    fun map(tick: Int): Int = pieceAt(tick).map(tick)

    /** O fim da nota segue o trecho em que ela ainda soa: depois da barra, o tempo pode esticar diferente. */
    fun map(note: Note): Note {
        val start = map(note.start)
        return note.copy(start = start, length = (pieceAt(note.end - 1).map(note.end) - start).coerceAtLeast(1))
    }

    private fun pieceAt(tick: Int): Piece {
        val found = pieces.binarySearchBy(tick) { it.from }
        return pieces[if (found >= 0) found else (-found - 2).coerceAtLeast(0)]
    }

    private fun Piece.map(tick: Int): Int {
        val part = (tick - from).toDouble() / (fromEnd - from)
        return to + (part.coerceIn(0.0, 1.0) * (toEnd - to)).roundToInt()
    }

    fun map(lane: AutomationLane): AutomationLane = lane.copy(points = lane.points.map { it.copy(tick = map(it.tick)) })
}

/**
 * Divide [target] tempos novos entre [source] tempos antigos dobrando ou cortando ao meio, dos fortes para os fracos.
 * Assim colcheia continua sendo colcheia, semínima ou semicolcheia, e nunca uma fração torta: 3 em 4 vira 2+1+1.
 */
internal fun shareBeats(source: Int, target: Int): List<Double> {
    val weights = DoubleArray(source) { 1.0 }
    if (source == 1) return listOf(target.toDouble())
    val strongFirst = (0 until source).sortedBy { if (it == 0) 0 else if (source % 2 == 0 && it == source / 2) 1 else 2 + it }
    fun sum() = weights.sum()
    var turn = 0
    while (sum() < target && turn < 64) {
        val i = strongFirst[turn++ % source]
        if (sum() + weights[i] <= target) weights[i] *= 2.0
    }
    turn = 0
    while (sum() > target && turn < 64) {
        val i = strongFirst[source - 1 - turn++ % source]
        if (sum() - weights[i] / 2 >= target) weights[i] /= 2.0
    }
    // Combinações raras (5 em 3) não fecham só com metades e dobros: estica tudo por igual.
    return if (sum() == target.toDouble()) weights.toList() else List(source) { target.toDouble() / source }
}
