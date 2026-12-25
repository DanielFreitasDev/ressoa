package app.ressoa.visual.lab

import java.awt.image.BufferedImage
import kotlin.math.pow

/**
 * Conta clarões como as normas de acessibilidade: um quarto da tela que sobe 10% de luz ou mais e volta. Cada pedaço da tela é
 * acompanhado sozinho, e os que sobem quase juntos contam como um clarão só.
 */
internal class LightWatch {
    private val low = DoubleArray(CELLS) { 1.0 }
    private val high = DoubleArray(CELLS)
    private val rising = BooleanArray(CELLS)
    private val rose = DoubleArray(CELLS) { -9.0 }

    /** O segundo de cada clarão. */
    val flashes = ArrayList<Double>()

    /** O maior número de clarões em um segundo qualquer. */
    val worst get() = flashes.maxOfOrNull { start -> flashes.count { it >= start && it < start + 1.0 } } ?: 0

    fun see(image: BufferedImage, at: Double) {
        for (cell in 0 until CELLS) {
            val v = light(image, cell % COLUMNS, cell / COLUMNS)
            if (rising[cell]) {
                high[cell] = maxOf(high[cell], v)
                if (v <= high[cell] - 0.1) { rising[cell] = false; low[cell] = v }
            } else {
                low[cell] = minOf(low[cell], v)
                if (v >= low[cell] + 0.1) { rising[cell] = true; high[cell] = v; rose[cell] = at }
            }
        }
        val together = rose.count { at - it < 0.1 }
        if (together >= CELLS / 4 && (flashes.isEmpty() || at - flashes.last() > 0.1)) flashes += at
    }

    private fun light(image: BufferedImage, column: Int, row: Int): Double {
        val w = image.width / COLUMNS
        val h = image.height / ROWS
        var sum = 0.0
        var n = 0
        for (y in row * h until (row + 1) * h step 3) for (x in column * w until (column + 1) * w step 3) {
            val c = image.getRGB(x, y)
            sum += 0.2126 * LINEAR[c shr 16 and 0xFF] + 0.7152 * LINEAR[c shr 8 and 0xFF] + 0.0722 * LINEAR[c and 0xFF]
            n++
        }
        return sum / n
    }

    private companion object {
        const val COLUMNS = 4
        const val ROWS = 8
        const val CELLS = COLUMNS * ROWS
        val LINEAR = DoubleArray(256) { (it / 255.0).let { v -> if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) } }
    }
}
