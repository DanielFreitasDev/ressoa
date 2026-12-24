package app.ressoa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import app.ressoa.design.Outline
import app.ressoa.engine.ToneSettings
import app.ressoa.theory.Song
import app.ressoa.visual.PlateModes
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageTheme
import java.io.ByteArrayOutputStream
import java.util.Random
import kotlin.math.exp

/**
 * Desenhos parados em areia, para onde o palco não chega: a tela bloqueada e o widget. São milhares de grãos: chame fora da thread
 * da interface.
 */
object SandPicture {
    private const val COVER = 400
    private const val GRID = 160

    /**
     * Capa de uma música: o começo da melodia, cada nota na cor dela, ou a batida de quem só gravou a bateria. A tela bloqueada não segue o
     * tema do app: a placa é a escura.
     */
    fun cover(song: Song): ByteArray = cover(song.id.hashCode()) { sand ->
        val outline = Outline.of(song)
        val low = outline.midi.minOrNull() ?: 60
        val high = outline.midi.maxOrNull() ?: 72
        val margin = 46f
        val room = COVER - 2 * margin
        fun x(at: Float) = margin + at * room
        fun y(midi: Int) = COVER / 2f - (midi - (low + high) / 2f) / maxOf(high - low, 12) * room * 0.72f
        for (i in 0 until outline.size) {
            val color = if (outline.beat) StageTheme.DARK.grain else StageTheme.DARK.note(outline.midi[i].toDouble()).toArgb()
            val from = x(outline.from[i])
            val to = maxOf(x(outline.to[i]) - 4f, from + 3f)
            val at = y(outline.midi[i])
            repeat((90 + (to - from) * 16).toInt()) { sand.grain(from + sand.random.nextFloat() * (to - from), at, 2.6f, color, 1f) }
            if (outline.beat || i + 1 == outline.size) continue
            // Poucos grãos marcam o caminho até a próxima nota.
            val nextX = x(outline.from[i + 1])
            val nextY = y(outline.midi[i + 1])
            repeat(26) {
                val t = sand.random.nextFloat()
                sand.grain(to + t * (nextX - to), at + t * (nextY - at), 1.6f, color, 0.55f)
            }
        }
    }

    /** Capa de uma frequência: a figura que ela desenha na placa. */
    fun cover(tone: ToneSettings): ByteArray = cover(tone.hashCode()) { sand ->
        figure(tone, COVER, COVER, 15_000, sand.random) { x, y ->
            sand.grain(x, y, 0f, StageTheme.DARK.frequency(tone.main.hz).toArgb(), 1f)
        }
    }

    /** A figura de uma frequência sem cor nenhuma: só a força de cada ponto, para o widget pintar com a cor do tema do celular. */
    fun mask(tone: ToneSettings, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        val sand = Sand(Canvas(bitmap), Random(tone.hashCode().toLong()), size = minOf(width, height) / COVER.toFloat())
        figure(tone, width, height, (15_000L * width * height / maxOf(width, height) / maxOf(width, height)).toInt(), sand.random) { x, y ->
            sand.grain(x, y, 0f, Color.BLACK, 1f)
        }
        return bitmap
    }

    private fun cover(seed: Int, draw: (Sand) -> Unit): ByteArray {
        val bitmap = Bitmap.createBitmap(COVER, COVER, Bitmap.Config.ARGB_8888)
        val sand = Sand(Canvas(bitmap).apply { drawColor(StageTheme.DARK.plate) }, Random(seed.toLong()), size = 1f)
        // Grãos parados, espalhados pela placa.
        repeat(1_400) {
            sand.grain(sand.random.nextFloat() * COVER, sand.random.nextFloat() * COVER, 0f, StageTheme.DARK.grainResting, 0.3f)
        }
        draw(sand)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }

    /**
     * Pousa [grains] grãos onde a placa quase não se move, pela mesma conta do efeito Placa. O lado maior mostra a placa inteira, e
     * o menor corta o resto.
     */
    private fun figure(tone: ToneSettings, width: Int, height: Int, grains: Int, random: Random, place: (x: Float, y: Float) -> Unit) {
        val modes = PlateModes()
        val frame = SoundFrame().apply {
            voiceCount = 0
            idleHz = tone.main.hz
        }
        modes.update(frame)
        val longest = maxOf(width, height)
        val grid = Array(GRID + 1) { row ->
            FloatArray(GRID + 1) { modes.displacement(it * 2.0 / GRID - 1, row * 2.0 / GRID - 1).toFloat() }
        }
        // Quanto mais fino o desenho, mais perto da linha parada os grãos precisam ficar para ele não borrar.
        val tight = 0.16f
        var placed = 0
        var tries = 0
        while (placed < grains && tries++ < grains * 40) {
            val px = random.nextFloat() * width
            val py = random.nextFloat() * height
            val gx = (px - width / 2f + longest / 2f) / longest * GRID
            val gy = (py - height / 2f + longest / 2f) / longest * GRID
            val column = gx.toInt().coerceIn(0, GRID - 1)
            val row = gy.toInt().coerceIn(0, GRID - 1)
            val fx = gx - column
            val fy = gy - row
            val top = grid[row][column] * (1 - fx) + grid[row][column + 1] * fx
            val bottom = grid[row + 1][column] * (1 - fx) + grid[row + 1][column + 1] * fx
            val still = (top * (1 - fy) + bottom * fy) / tight
            if (random.nextFloat() > exp(-still * still)) continue
            place(px, py)
            placed++
        }
    }

    private class Sand(private val canvas: Canvas, val random: Random, private val size: Float) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

        fun grain(x: Float, y: Float, loose: Float, color: Int, strength: Float) {
            paint.color = color
            paint.alpha = ((0.35f + 0.65f * random.nextFloat()) * strength * 255).toInt()
            paint.strokeWidth = maxOf((1.3f + 1.5f * random.nextFloat()) * size, 1f)
            canvas.drawPoint(x + random.nextGaussian().toFloat() * loose, y + random.nextGaussian().toFloat() * loose, paint)
        }
    }
}
