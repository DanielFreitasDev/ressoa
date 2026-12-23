package app.ressoa.design

import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import app.ressoa.engine.WaveKind
import app.ressoa.engine.toys.ToyPortrait
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A forma de cada timbre: seno é redondo, triângulo tem pontas suaves, quadrada tem cantos, serra tem lâminas. Todas cabem em
 * um círculo de raio 1 em volta da origem.
 */
object TimbreShape {
    private val made = arrayOfNulls<RoundedPolygon>(WaveKind.entries.size)

    fun of(wave: WaveKind, drawing: List<Float>? = null): RoundedPolygon {
        if (wave == WaveKind.DRAWN) return drawn(drawing)
        return made[wave.ordinal] ?: build(wave).also { made[wave.ordinal] = it }
    }

    /** Uma volta do som em redor do disco: onde ele é forte a borda sai, onde cala ela entra. */
    fun of(portrait: ToyPortrait): RoundedPolygon {
        val loud = FloatArray(ToyPortrait.COLUMNS) { c -> (0 until ToyPortrait.BANDS).sumOf { portrait[c, it].toDouble() }.toFloat() }
        val low = loud.min()
        val span = (loud.max() - low).coerceAtLeast(0.15f * loud.max()).coerceAtLeast(1e-6f)
        return polar(loud.size, start = -90.0) { i -> (0.8f + 0.2f * (loud[i] - low) / span) to CornerRounding(0.04f, 0.5f) }
    }

    private fun build(wave: WaveKind): RoundedPolygon = when (wave) {
        WaveKind.SINE -> RoundedPolygon.circle(numVertices = 10, radius = 0.94f)
        WaveKind.TRIANGLE -> polar(3, start = -90.0) { 1.08f to CornerRounding(0.30f, 0.6f) }
        WaveKind.SQUARE -> RoundedPolygon.rectangle(1.66f, 1.66f, CornerRounding(0.07f))
        WaveKind.SAW_UP -> blades(clockwise = true)
        WaveKind.SAW_DOWN -> blades(clockwise = false)
        WaveKind.PULSE -> cross()
        WaveKind.HALF_SINE -> dome()
        WaveKind.STAIRS -> stairs()
        WaveKind.WHITE_NOISE -> rough(points = 22, low = 0.70f, corner = 0.02f, seed = 3)
        WaveKind.PINK_NOISE -> rough(points = 14, low = 0.72f, corner = 0.10f, seed = 8)
        WaveKind.BROWN_NOISE -> rough(points = 8, low = 0.78f, corner = 0.34f, seed = 21)
        WaveKind.DRAWN -> drawn(null)
    }

    private inline fun polar(count: Int, start: Double = 0.0, at: (Int) -> Pair<Float, CornerRounding>): RoundedPolygon {
        val points = FloatArray(count * 2)
        val corners = ArrayList<CornerRounding>(count)
        for (i in 0 until count) {
            val (radius, corner) = at(i)
            val angle = (start + 360.0 * i / count) * PI / 180
            points[i * 2] = (radius * cos(angle)).toFloat()
            points[i * 2 + 1] = (radius * sin(angle)).toFloat()
            corners += corner
        }
        return RoundedPolygon(points, perVertexRounding = corners, centerX = 0f, centerY = 0f)
    }

    /** Disco de serra: sobe devagar e cai de uma vez, como a onda. */
    private fun blades(clockwise: Boolean): RoundedPolygon {
        val teeth = 9
        val points = FloatArray(teeth * 4)
        val corners = ArrayList<CornerRounding>()
        for (i in 0 until teeth) {
            val turn = 2 * PI * i / teeth
            val tip = turn + 2 * PI / teeth * 0.86
            points[i * 4] = (0.76 * cos(turn)).toFloat()
            points[i * 4 + 1] = (0.76 * sin(turn)).toFloat() * if (clockwise) 1 else -1
            points[i * 4 + 2] = (1.02 * cos(tip)).toFloat()
            points[i * 4 + 3] = (1.02 * sin(tip)).toFloat() * if (clockwise) 1 else -1
            corners += CornerRounding(0.05f)
            corners += CornerRounding(0.015f)
        }
        return RoundedPolygon(
            if (clockwise) points else reversed(points), perVertexRounding = if (clockwise) corners else corners.reversed(),
            centerX = 0f, centerY = 0f,
        )
    }

    private fun cross(): RoundedPolygon {
        val a = 0.40f
        val b = 0.96f
        val p = floatArrayOf(a, -b, a, -a, b, -a, b, a, a, a, a, b, -a, b, -a, a, -b, a, -b, -a, -a, -a, -a, -b)
        return RoundedPolygon(p, CornerRounding(0.05f), centerX = 0f, centerY = 0f)
    }

    private fun dome(): RoundedPolygon {
        val steps = 9
        val points = ArrayList<Float>()
        val corners = ArrayList<CornerRounding>()
        for (i in 0..steps) {
            val angle = PI + PI * i / steps
            points += (1.0 * cos(angle)).toFloat()
            points += (1.0 * sin(angle) + 0.42).toFloat()
            corners += if (i == 0 || i == steps) CornerRounding(0.10f) else CornerRounding(0.42f)
        }
        return RoundedPolygon(points.toFloatArray(), perVertexRounding = corners, centerX = 0f, centerY = 0f)
    }

    private fun stairs(): RoundedPolygon {
        val s = floatArrayOf(0.34f, 0.66f, 0.96f)
        val quarter = floatArrayOf(s[0], -s[2], s[0], -s[1], s[1], -s[1], s[1], -s[0], s[2], -s[0])
        val points = ArrayList<Float>()
        repeat(4) { turn ->
            for (i in 0 until quarter.size / 2) {
                var x = quarter[i * 2]
                var y = quarter[i * 2 + 1]
                repeat(turn) { val t = x; x = -y; y = t }
                points += x
                points += y
            }
        }
        return RoundedPolygon(points.toFloatArray(), CornerRounding(0.03f), centerX = 0f, centerY = 0f)
    }

    private fun rough(points: Int, low: Float, corner: Float, seed: Int): RoundedPolygon {
        val random = Random(seed)
        return polar(points) { i ->
            (if (i % 2 == 0) 0.93f + 0.09f * random.nextFloat() else low + 0.12f * random.nextFloat()) to CornerRounding(corner, 0.4f)
        }
    }

    /** A onda do usuário enrolada em um círculo. Dá três voltas, para o peso da forma ficar sempre no centro do botão. */
    private fun drawn(wave: List<Float>?): RoundedPolygon {
        if (wave.isNullOrEmpty()) {
            return RoundedPolygon.star(numVerticesPerRadius = 5, radius = 1f, innerRadius = 0.72f, rounding = CornerRounding(0.18f))
        }
        val lap = 14
        return polar(lap * 3, start = -90.0) { i ->
            (0.82f + 0.18f * wave[i % lap * wave.size / lap].coerceIn(-1f, 1f)) to CornerRounding(0.05f, 0.5f)
        }
    }

    private fun reversed(points: FloatArray): FloatArray {
        val n = points.size / 2
        return FloatArray(points.size) { k -> points[(n - 1 - k / 2) * 2 + k % 2] }
    }
}
