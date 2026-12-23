package app.ressoa.feature.play

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Função de Bessel J de ordem inteira: a forma, do centro para a borda, de uma pele redonda vibrando. */
internal fun bessel(order: Int, x: Double): Double {
    // Integral de Bessel pela regra do trapézio, que é exata para funções periódicas assim que há pontos suficientes.
    val steps = 48
    var sum = 0.5 * (1 + cos(order * PI))
    for (i in 1 until steps) {
        val t = PI * i / steps
        sum += cos(order * t - x * sin(t))
    }
    return sum / steps
}

/**
 * Um modo da membrana presa pela borda: [diameters] diâmetros e [circles] círculos parados, contando a própria borda. [zero] é
 * onde a função de Bessel se anula, e a frequência do modo é proporcional a ele.
 */
internal class DrumMode(val diameters: Int, val circles: Int, val zero: Double) {
    /** Quantas vezes mais agudo que o modo fundamental. */
    val ratio: Float get() = (zero / FUNDAMENTAL).toFloat()
    private val radial = FloatArray(TABLE + 1) { bessel(diameters, zero * it / TABLE).toFloat() }

    /** Deslocamento da pele a [r] do centro (1 é a borda), na linha de maior movimento. */
    fun reach(r: Float): Float {
        val at = (r * TABLE).coerceIn(0f, TABLE - 0.001f)
        val i = at.toInt()
        return lerp(radial[i], radial[i + 1], at - i)
    }

    companion object {
        const val FUNDAMENTAL = 2.404825557695773
        private const val TABLE = 96

        /** Os primeiros modos, do mais grave ao mais agudo. */
        val all = listOf(
            DrumMode(0, 1, FUNDAMENTAL), DrumMode(1, 1, 3.8317059702), DrumMode(2, 1, 5.1356223018), DrumMode(0, 2, 5.5200781103),
            DrumMode(3, 1, 6.3801618960), DrumMode(1, 2, 7.0155866698), DrumMode(4, 1, 7.5883424345), DrumMode(2, 2, 8.4172441404),
            DrumMode(0, 3, 8.6537279129), DrumMode(5, 1, 8.7714838160), DrumMode(3, 2, 9.7610231300), DrumMode(1, 3, 10.1734681351),
        )
    }
}

/**
 * Quanto uma placa ou uma pele se mexe em cada ponto, em uma grade de [columns] por [rows]. A areia pula onde o movimento é grande
 * e só para onde ele é zero: por isso o desenho das linhas paradas aparece sozinho.
 *
 * A grade guarda o movimento com sinal. Guardar só o tamanho furaria as linhas: entre dois pontos de sinais opostos, a conta não
 * passaria mais por zero.
 */
internal class NodalField(val columns: Int, val rows: Int) {
    private val motion = FloatArray(columns * rows)

    /** [displacement] dá o movimento em cada ponto, com coluna e linha de 0 a 1. */
    inline fun shape(displacement: (Float, Float) -> Float) {
        var largest = 1e-6f
        for (r in 0 until rows) for (c in 0 until columns) {
            val u = displacement(c / (columns - 1f), r / (rows - 1f))
            store(r * columns + c, u)
            largest = max(largest, abs(u))
        }
        scale(1 / largest)
    }

    fun store(at: Int, value: Float) {
        motion[at] = value
    }

    fun scale(k: Float) {
        for (i in motion.indices) motion[i] *= k
    }

    /** Movimento de 0 a 1 em um ponto com coordenadas de 0 a 1. */
    fun at(u: Float, v: Float): Float {
        val c = (u * (columns - 1)).coerceIn(0f, columns - 1.001f)
        val r = (v * (rows - 1)).coerceIn(0f, rows - 1.001f)
        val i = c.toInt()
        val j = r.toInt()
        val fc = c - i
        val k = j * columns + i
        return abs(lerp(lerp(motion[k], motion[k + 1], fc), lerp(motion[k + columns], motion[k + columns + 1], fc), r - j))
    }
}
