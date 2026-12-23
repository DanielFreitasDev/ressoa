package app.ressoa.feature.play

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Milhares de grãos em um ou dois desenhos. Cada grão é um quadradinho com um ponto macio dentro; todos vão juntos para a placa de
 * vídeo em uma malha, e nada é alocado por quadro.
 */
internal class GrainMesh(private val capacity: Int = MAX) {
    private val places = FloatArray(capacity * 8)
    private val tints = IntArray(capacity * 4)
    private val sprite = FloatArray(capacity * 8)
    private val order = ShortArray(BATCH * 6)
    private val round = BitmapShader(dot(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        .apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
    private val paint = Paint().apply { shader = round }

    /** No metal claro a areia é limalha: cada grão vira uma lasca, virada conforme o lugar em que está. */
    var filings = false

    /** A areia abre espaço em volta das figuras do alto: por cima delas, um fogo ou uma bolha esconderia o caminho. */
    var arc: Arc? = null

    var count = 0
        private set

    init {
        for (i in 0 until capacity) {
            val at = i * 8
            sprite[at + 2] = SIDE
            sprite[at + 4] = SIDE
            sprite[at + 5] = SIDE
            sprite[at + 7] = SIDE
        }
        for (i in 0 until BATCH) {
            val v = i * 4
            intArrayOf(v, v + 1, v + 2, v, v + 2, v + 3).forEachIndexed { k, corner -> order[i * 6 + k] = corner.toShort() }
        }
    }

    fun clear() {
        count = 0
    }

    /** Um grão redondo de raio [r]. */
    fun dot(x: Float, y: Float, r: Float, argb: Int) {
        if (!filings) return disc(x, y, r, argb)
        // A conta é contínua: ao andar, a lasca gira aos poucos em vez de piscar.
        val at = ((x * 0.37f + y * 0.23f) * TURNS / 6.2832f).toInt() and TURNS - 1
        val ax = COS[at] * r * 1.45f
        val ay = SIN[at] * r * 1.45f
        val bx = -SIN[at] * r * 0.72f
        val by = COS[at] * r * 0.72f
        put(x - ax - bx, y - ay - by, x + ax - bx, y + ay - by, x + ax + bx, y + ay + by, x - ax + bx, y - ay + by, argb)
    }

    /** Um disco grande, que tapa o que está atrás. */
    fun disc(x: Float, y: Float, r: Float, argb: Int) = put(x - r, y - r, x + r, y - r, x + r, y + r, x - r, y + r, argb)

    /** Um grão esticado na direção ([dx], [dy]), que não precisa ter tamanho 1: limalha, faísca ou rastro. */
    fun streak(x: Float, y: Float, dx: Float, dy: Float, long: Float, thin: Float, argb: Int) {
        val size = sqrt(dx * dx + dy * dy)
        if (size < 1e-4f || long <= thin) return disc(x, y, thin, argb)
        val ax = dx / size * long
        val ay = dy / size * long
        val bx = -dy / size * thin
        val by = dx / size * thin
        put(x - ax - bx, y - ay - by, x + ax - bx, y + ay - by, x + ax + bx, y + ay + by, x - ax + bx, y - ay + by, argb)
    }

    private fun put(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, argb: Int) {
        if (count == capacity || argb ushr 24 == 0) return
        val clear = arc?.clear((x0 + x2) / 2, (y0 + y2) / 2) ?: 1f
        if (clear <= 0f) return
        val tint = if (clear < 1f) fade(argb, (argb ushr 24) / 255f * clear) else argb
        val at = count * 8
        places[at] = x0
        places[at + 1] = y0
        places[at + 2] = x1
        places[at + 3] = y1
        places[at + 4] = x2
        places[at + 5] = y2
        places[at + 6] = x3
        places[at + 7] = y3
        tints.fill(tint, count * 4, count * 4 + 4)
        count++
    }

    fun draw(canvas: Canvas) {
        var from = 0
        while (from < count) {
            val some = min(count - from, BATCH)
            canvas.drawVertices(
                Canvas.VertexMode.TRIANGLES, some * 8, places, from * 8, sprite, from * 8, tints, from * 4, order, 0, some * 6, paint,
            )
            from += some
        }
    }

    companion object {
        const val MAX = 24_000

        /** Quatro cantos por grão em índices de 16 bits: é o que cabe em um desenho só. */
        private const val BATCH = 16_383
        private const val SIDE = 16f
        private const val TURNS = 256
        private val COS = FloatArray(TURNS) { cos(it * 2 * PI / TURNS).toFloat() }
        private val SIN = FloatArray(TURNS) { sin(it * 2 * PI / TURNS).toFloat() }

        /** Miolo cheio e borda macia: é ela que tira o serrilhado, porque uma malha não tem outro. */
        private fun dot(): Bitmap {
            val side = SIDE.toInt()
            val pixels = IntArray(side * side) { i ->
                val x = i % side + 0.5f - side / 2f
                val y = i / side + 0.5f - side / 2f
                fade(0xFFFFFF, 1f - smooth(side * 0.24f, side * 0.5f, sqrt(x * x + y * y)))
            }
            return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
        }
    }
}
