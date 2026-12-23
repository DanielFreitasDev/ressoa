package app.ressoa.theory.midi

import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.math.roundToInt

/**
 * Leva um tique escrito reto para o tique em que ele soa com o suingue da música.
 *
 * O tempo é esticado na primeira metade de cada par e apertado na segunda. Assim nenhuma nota passa por cima da outra,
 * e o fim do par, do tempo e do compasso fica no lugar. Os pares contam a partir do começo do compasso.
 */
class Swing(song: Song) {
    private val amount = song.swing.coerceIn(0f, 1f)
    private val grid = song.swingGrid
    private val map = TempoMap(song)

    fun apply(tick: Int): Int {
        if (amount == 0f || grid <= 0) return tick
        val at = map.bar(tick)
        val pair = grid * 2
        val pairStart = at.tickInBar - at.tickInBar % pair
        // Em compasso que não fecha em pares (3/8 com grão de colcheia), a sobra fica reta para não empurrar a barra.
        if (pairStart + pair > at.meter.barTicks) return tick
        val inside = at.tickInBar - pairStart
        val middle = grid * (1 + amount / 3.0)
        val moved = if (inside <= grid) inside * middle / grid else middle + (inside - grid) * (pair - middle) / grid
        return tick - inside + moved.roundToInt()
    }
}
