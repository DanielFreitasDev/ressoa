package app.ressoa.visual.lab

import app.ressoa.visual.PlateModes
import java.io.File
import java.util.Locale
import kotlin.math.hypot

/**
 * Desenha o ícone do app: as linhas paradas do modo 3,2 da placa, pela mesma fórmula do efeito Placa. Entre os modos simples, é o
 * que continua legível no tamanho de uma notificação.
 *
 * Uso: `icone pasta-res`, que grava os desenhos vetoriais do ícone colorido e do monocromático.
 */
object IconMain {
    private const val GRID = 220
    private const val VIEW = 108f

    @JvmStatic
    fun main(args: Array<String>) {
        val res = File(args.firstOrNull() ?: error("informe a pasta res do app"))
        // A máscara do lançador mostra 72 dos 108 pontos do desenho; a placa inteira cabe neles.
        val lines = outlines(span = 108.0 / 72.0)
        val path = lines.joinToString(" ") { smooth(it) }
        File(res, "drawable/ic_figure.xml").writeText(vector(path, "#ECE7DC", 3.4f))
        File(res, "drawable/ic_figure_mono.xml").writeText(vector(path, "#000000", 3.6f))
        File(res, "drawable/ic_splash.xml").writeText(vector(path, "@color/figure", 2.6f))
        // Na barra de status cabem 24 pontos: a placa inteira, com menos detalhe e traço mais grosso. O nome é o que o Media3 procura.
        val small = outlines(span = 1.0).joinToString(" ") { smooth(it, points = 16) }
        File(res, "drawable/media3_notification_small_icon.xml").writeText(vector(small, "#FFFFFF", 8f, size = 24, margin = 7f))
        println("ícone com ${lines.size} linhas e ${path.length} caracteres")
    }

    /** Linhas onde a placa não se move, por quadrados marchantes. A tela do ícone mostra de -[span] a [span]. */
    private fun outlines(span: Double): List<List<FloatArray>> {
        // O pequeno desvio evita que as diagonais, que são linhas paradas, passem exatamente em cima dos pontos da malha.
        fun place(step: Double) = (step * 2.0 / GRID - 1) * span
        val u = Array(GRID + 1) { y -> DoubleArray(GRID + 1) { x -> PlateModes.mode(3f, 2f, -1f, place(x.toDouble()), place(y + 0.37)) } }
        val pieces = ArrayList<Pair<FloatArray, FloatArray>>()
        fun cut(x0: Int, y0: Int, x1: Int, y1: Int): FloatArray {
            val a = u[y0][x0]
            val b = u[y1][x1]
            val t = a / (a - b)
            return floatArrayOf(((x0 + (x1 - x0) * t) * VIEW / GRID).toFloat(), ((y0 + (y1 - y0) * t) * VIEW / GRID).toFloat())
        }
        for (y in 0 until GRID) for (x in 0 until GRID) {
            val corners = arrayOf(x to y, x + 1 to y, x + 1 to y + 1, x to y + 1)
            val hits = ArrayList<FloatArray>()
            for (k in 0 until 4) {
                val (ax, ay) = corners[k]
                val (bx, by) = corners[(k + 1) % 4]
                if ((u[ay][ax] < 0) != (u[by][bx] < 0)) hits += cut(ax, ay, bx, by)
            }
            for (k in 0 until hits.size / 2) pieces += hits[k * 2] to hits[k * 2 + 1]
        }
        return join(pieces)
    }

    private fun join(pieces: MutableList<Pair<FloatArray, FloatArray>>): List<List<FloatArray>> {
        fun near(a: FloatArray, b: FloatArray) = hypot(a[0] - b[0], a[1] - b[1]) < 0.02f
        val lines = ArrayList<List<FloatArray>>()
        while (pieces.isNotEmpty()) {
            val (a, b) = pieces.removeAt(pieces.lastIndex)
            val line = ArrayDeque(listOf(a, b))
            var grew = true
            while (grew) {
                grew = false
                val it = pieces.iterator()
                while (it.hasNext()) {
                    val (p, q) = it.next()
                    when {
                        near(line.last(), p) -> line.addLast(q)
                        near(line.last(), q) -> line.addLast(p)
                        near(line.first(), p) -> line.addFirst(q)
                        near(line.first(), q) -> line.addFirst(p)
                        else -> continue
                    }
                    it.remove()
                    grew = true
                }
            }
            if (line.size > 8) lines += line
        }
        return lines
    }

    /** Poucos pontos por linha, ligados por curvas de Bézier que passam por eles. */
    private fun smooth(line: List<FloatArray>, points: Int = 48): String {
        val closed = hypot(line.first()[0] - line.last()[0], line.first()[1] - line.last()[1]) < 0.05f
        val step = (line.size / points).coerceAtLeast(3)
        val p = line.filterIndexed { i, _ -> i % step == 0 }.toMutableList()
        if (!closed) p += line.last()
        fun at(i: Int) = if (closed) p[i.mod(p.size)] else p[i.coerceIn(0, p.size - 1)]
        fun n(v: Float) = String.format(Locale.ROOT, "%.2f", v)
        val out = StringBuilder("M${n(p[0][0])},${n(p[0][1])}")
        for (i in 0 until if (closed) p.size else p.size - 1) {
            val a = at(i - 1); val b = at(i); val c = at(i + 1); val d = at(i + 2)
            out.append("C${n(b[0] + (c[0] - a[0]) / 6)},${n(b[1] + (c[1] - a[1]) / 6)} ")
            out.append("${n(c[0] - (d[0] - b[0]) / 6)},${n(c[1] - (d[1] - b[1]) / 6)} ${n(c[0])},${n(c[1])}")
        }
        if (closed) out.append("Z")
        return out.toString()
    }

    private fun vector(path: String, color: String, stroke: Float, size: Int = 108, margin: Float = 0f): String {
        val view = (VIEW + 2 * margin).toInt()
        val round = """android:strokeLineCap="round" android:strokeLineJoin="round""""
        val line = """<path android:pathData="$path" android:strokeColor="$color" android:strokeWidth="$stroke" $round />"""
        val box = """android:width="${size}dp" android:height="${size}dp" android:viewportWidth="$view" android:viewportHeight="$view""""
        val drawn = if (margin == 0f) line else """<group android:translateX="$margin" android:translateY="$margin">$line</group>"""
        return """<?xml version="1.0" encoding="utf-8"?>
<!-- Gerado por visual-lab (IconMain) com o modo 3,2 da fórmula da placa. Não edite à mão. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" $box>
    $drawn
</vector>
"""
    }
}
