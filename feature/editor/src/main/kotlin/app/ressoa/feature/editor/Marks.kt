package app.ressoa.feature.editor

import app.ressoa.theory.Note

/** As notas de uma faixa em ordem, em vetores simples: o desenho acha as que aparecem sem olhar para as outras. */
internal class Marks(notes: List<Note>) {
    val notes: List<Note> = if (notes.isSorted()) notes else notes.sortedBy { it.start }
    val start = IntArray(notes.size) { this.notes[it].start }
    val end = IntArray(notes.size) { this.notes[it].end }
    val pitch = IntArray(notes.size) { this.notes[it].pitch }
    val velocity = IntArray(notes.size) { this.notes[it].velocity }

    /** O fim mais distante entre as notas de cada bloco e as de antes dele: diz a partir de onde olhar sem perder uma nota comprida. */
    private val reach = IntArray(notes.size / BLOCK + 1)

    init {
        var far = 0
        for (i in end.indices) {
            far = maxOf(far, end[i])
            reach[i / BLOCK] = far
        }
    }

    val size: Int get() = start.size

    /** O começo da primeira busca por notas que ainda soam em [tick]. As de antes já acabaram todas. */
    fun firstSounding(tick: Double): Int {
        var low = 0
        var high = size / BLOCK
        while (low < high) {
            val middle = (low + high) / 2
            if (reach[middle] <= tick) low = middle + 1 else high = middle
        }
        return low * BLOCK
    }

    /** Chama [each] com o índice de cada nota que aparece entre [from] e [to]. */
    inline fun between(from: Double, to: Double, each: (Int) -> Unit) {
        var i = firstSounding(from)
        while (i < size && start[i] < to) {
            if (end[i] > from) each(i)
            i++
        }
    }

    private fun List<Note>.isSorted(): Boolean = (1 until size).all { this[it - 1].start <= this[it].start }

    companion object {
        const val BLOCK = 32
        val NONE = Marks(emptyList())
    }
}
