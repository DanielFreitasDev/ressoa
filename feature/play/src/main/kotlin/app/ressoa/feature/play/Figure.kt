package app.ressoa.feature.play

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Em que placa um grão existe. O claro e o escuro trocam de lugar entre os dois temas, e nem todo desenho aguenta a troca. */
internal enum class On {
    BOTH, LIGHT, DARK;

    fun shows(dark: Boolean) = this == BOTH || (this == DARK) == dark
}

/** Um desenho feito de grãos, em unidades próprias em volta da origem. Cada grão pertence a uma parte, que pode se mexer sozinha. */
internal class Figure(val x: FloatArray, val y: FloatArray, val part: IntArray, val weight: FloatArray, val on: Array<On>) {
    val count: Int get() = x.size
}

/**
 * Risca uma figura com areia: linhas viram fileiras de grãos, mais juntos no traço e alguns fora dele. [step] é a distância entre
 * dois grãos vizinhos e [spread] é a grossura do traço, nas unidades da figura.
 */
internal class FigureBuilder(private val dice: Dice, private val step: Float, private val spread: Float) {
    private var x = FloatArray(256)
    private var y = FloatArray(256)
    private var parts = IntArray(256)
    private var weights = FloatArray(256)
    private val plates = ArrayList<On>()
    private var count = 0

    /** Parte a que pertencem os próximos traços. */
    var part = 0

    /** Brilho dos próximos grãos, de 0 a 1. */
    var weight = 1f

    /** Em que placa os próximos grãos aparecem. */
    var on = On.BOTH

    fun grain(px: Float, py: Float, strength: Float = weight) {
        if (count == x.size) {
            x = x.copyOf(count * 2)
            y = y.copyOf(count * 2)
            parts = parts.copyOf(count * 2)
            weights = weights.copyOf(count * 2)
        }
        x[count] = px
        y[count] = py
        parts[count] = part
        weights[count] = strength
        plates += on
        count++
    }

    /** Uma curva qualquer, por pontos de 0 a 1. */
    inline fun curve(samples: Int = 64, at: (Float) -> Pair<Float, Float>) {
        val points = List(samples + 1) { at(it / samples.toFloat()) }
        path(points)
    }

    fun path(points: List<Pair<Float, Float>>) {
        var left = 0f
        for (i in 1 until points.size) {
            val (ax, ay) = points[i - 1]
            val (bx, by) = points[i]
            val length = hypot(bx - ax, by - ay)
            if (length == 0f) continue
            var at = left
            while (at < length) {
                val t = at / length
                val off = dice.bell() * spread
                grain(ax + (bx - ax) * t - (by - ay) / length * off, ay + (by - ay) * t + (bx - ax) / length * off)
                at += step * dice.between(0.6f, 1.4f)
            }
            left = at - length
        }
    }

    fun line(x0: Float, y0: Float, x1: Float, y1: Float) = path(listOf(x0 to y0, x1 to y1))

    /** Curva de Bézier com dois pontos de controle. */
    fun bend(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = curve {
        val u = 1 - it
        val a = u * u * u
        val b = 3 * u * u * it
        val c = 3 * u * it * it
        val d = it * it * it
        (a * x0 + b * x1 + c * x2 + d * x3) to (a * y0 + b * y1 + c * y2 + d * y3)
    }

    /** Arco de elipse em graus, com 0 à direita e 90 embaixo, girado por [turn]. */
    fun arc(cx: Float, cy: Float, rx: Float, ry: Float, from: Float = 0f, to: Float = 360f, turn: Float = 0f) {
        val c = cos(turn * RAD)
        val s = sin(turn * RAD)
        curve {
            val a = (from + (to - from) * it) * RAD
            val px = rx * cos(a)
            val py = ry * sin(a)
            (cx + px * c - py * s) to (cy + px * s + py * c)
        }
    }

    /** Uma mancha: [cover] é quanto dela fica coberto de grãos, de 0 a 1. Onde [hole] diz que sim, a placa fica limpa. */
    fun fill(
        cx: Float, cy: Float, rx: Float, ry: Float, cover: Float, turn: Float = 0f, hole: (Float, Float) -> Boolean = { _, _ -> false },
    ) {
        val c = cos(turn * RAD)
        val s = sin(turn * RAD)
        repeat((PI.toFloat() * rx * ry / (step * step) * cover).roundToInt()) {
            val a = dice.next() * 2 * PI.toFloat()
            val r = sqrt(dice.next())
            val px = rx * r * cos(a)
            val py = ry * r * sin(a)
            val gx = cx + px * c - py * s
            val gy = cy + px * s + py * c
            if (!hole(gx, gy)) grain(gx, gy)
        }
    }

    /**
     * Um olho que olha para a criança nas duas placas. Na clara, a pupila é de limalha escura, com um brilho aberto nela. Na escura a
     * areia é clara, e uma pupila cheia pareceria acesa: ali a areia faz o branco do olho, a pupila é a placa vazia e o brilho é de
     * areia. [px] e [py] são os raios da pupila; [ix] e [iy], os do branco.
     */
    fun eye(cx: Float, cy: Float, px: Float, py: Float, ix: Float = px * 1.55f, iy: Float = py * 1.5f) {
        val shine = min(px, py) * 0.36f
        val sx = cx + px * 0.32f
        val sy = cy - py * 0.36f
        val before = on
        on = On.LIGHT
        fill(cx, cy, px, py, 4.5f) { x, y -> hypot(x - sx, y - sy) < shine }
        on = On.DARK
        fill(cx, cy, ix, iy, 3.4f) { x, y -> hypot((x - cx) / px, (y - cy) / py) < 1f }
        fill(sx, sy, shine * 0.8f, shine * 0.8f, 5f)
        on = before
    }

    fun build() = Figure(x.copyOf(count), y.copyOf(count), parts.copyOf(count), weights.copyOf(count), plates.toTypedArray())

    private companion object {
        const val RAD = (PI / 180).toFloat()
    }
}

internal fun figure(seed: Int, step: Float, spread: Float = step * 0.45f, build: FigureBuilder.() -> Unit): Figure =
    FigureBuilder(Dice(seed), step, spread).apply(build).build()

/** Como uma parte da figura está agora: gira e estica em volta do pivô, depois anda. */
internal class Pose {
    var pivotX = 0f
    var pivotY = 0f
    var dx = 0f
    var dy = 0f
    var stretchX = 1f
    var stretchY = 1f
    var turn = 0f
}

/**
 * Uma figura viva na tela. Os grãos não ficam colados no desenho: cada um corre atrás do seu lugar com um atraso próprio, e é
 * isso que faz a figura parecer areia quando ela pula.
 */
internal class SandBody(val figure: Figure, seed: Int, parts: Int = 1) {
    val poses = Array(parts) { Pose() }
    var x = 0f
    var y = 0f

    /** Pixels por unidade da figura. */
    var scale = 1f
    var stretchX = 1f
    var stretchY = 1f
    var turn = 0f

    /** Tremor dos grãos em pixels, enquanto soa. */
    var shiver = 0f

    val px = FloatArray(figure.count)
    val py = FloatArray(figure.count)
    private val dice = Dice(seed)
    private val lag = FloatArray(figure.count) { dice.between(0.012f, 0.055f) }
    private val grain = FloatArray(figure.count) { dice.between(0.75f, 1.3f) }

    /** Põe todos os grãos no lugar. */
    fun settle() = follow(1f)

    fun follow(dt: Float) {
        val c = cos(turn)
        val s = sin(turn)
        for (i in px.indices) {
            val pose = poses[figure.part[i]]
            var u = (figure.x[i] - pose.pivotX) * pose.stretchX
            var v = (figure.y[i] - pose.pivotY) * pose.stretchY
            if (pose.turn != 0f) {
                val pc = cos(pose.turn)
                val ps = sin(pose.turn)
                val t = u * pc - v * ps
                v = u * ps + v * pc
                u = t
            }
            u = (u + pose.pivotX + pose.dx) * stretchX * scale
            v = (v + pose.pivotY + pose.dy) * stretchY * scale
            val tx = x + u * c - v * s
            val ty = y + u * s + v * c
            val k = if (dt >= 1f) 1f else (dt / lag[i]).coerceAtMost(1f)
            px[i] += (tx - px[i]) * k
            py[i] += (ty - py[i]) * k
            if (shiver > 0f) {
                px[i] += dice.signed() * shiver
                py[i] += dice.signed() * shiver
            }
        }
    }

    fun draw(mesh: GrainMesh, argb: Int, size: Float, dark: Boolean, alpha: Float = 1f) {
        for (i in px.indices) if (figure.on[i].shows(dark)) mesh.dot(px[i], py[i], size * grain[i], fade(argb, figure.weight[i] * alpha))
    }
}

/** Distância do centro à borda de um polígono, por ângulo: serve para abrir um fogo ou encher uma forma na silhueta do timbre. */
internal class Silhouette(points: FloatArray, soften: Int = 0) {
    private val radius: FloatArray

    init {
        var made = FloatArray(STEPS) { reach(points, it * 2 * PI.toFloat() / STEPS) }
        repeat(soften) { made = FloatArray(STEPS) { (made[(it + STEPS - 1) % STEPS] + made[it] * 2 + made[(it + 1) % STEPS]) / 4 } }
        val largest = made.max()
        radius = FloatArray(STEPS) { made[it] / largest }
    }

    fun at(angle: Float): Float {
        val turns = angle / (2 * PI.toFloat())
        val at = (turns - kotlin.math.floor(turns)) * STEPS
        val i = at.toInt() % STEPS
        return lerp(radius[i], radius[(i + 1) % STEPS], at - at.toInt())
    }

    private fun reach(points: FloatArray, angle: Float): Float {
        val dx = cos(angle)
        val dy = sin(angle)
        var best = 0f
        val n = points.size / 2
        for (i in 0 until n) {
            val ax = points[i * 2]
            val ay = points[i * 2 + 1]
            val ex = points[(i + 1) % n * 2] - ax
            val ey = points[(i + 1) % n * 2 + 1] - ay
            val cross = dx * ey - dy * ex
            if (abs(cross) < 1e-6f) continue
            val along = (ax * ey - ay * ex) / cross
            val side = (ax * dy - ay * dx) / cross
            if (along > best && side in -1e-4f..1.0001f) best = along
        }
        return best
    }

    companion object {
        private const val STEPS = 256

        private fun star(points: Int, start: Float, radius: (Int) -> Float) = FloatArray(points * 2) {
            val a = (start + 360f * (it / 2) / points) * PI.toFloat() / 180
            radius(it / 2) * if (it % 2 == 0) cos(a) else sin(a)
        }

        /** Na ordem de [Shape]: seno, triângulo, quadrada, serra, pulso e um sino. */
        val all: List<Silhouette> = listOf(
            Silhouette(star(64, 0f) { 1f }),
            Silhouette(star(3, -90f) { 1f }, soften = 60),
            Silhouette(star(4, -45f) { 1f }, soften = 4),
            Silhouette(
                FloatArray(9 * 4) {
                    val tooth = it / 4
                    val tip = it / 2 % 2 == 1
                    val a = (tooth + if (tip) 0.88f else 0f) * 2 * PI.toFloat() / 9
                    (if (tip) 1f else 0.7f) * if (it % 2 == 0) cos(a) else sin(a)
                },
            ),
            Silhouette(floatArrayOf(
                .42f, -1f, .42f, -.42f, 1f, -.42f, 1f, .42f, .42f, .42f, .42f, 1f, -.42f, 1f, -.42f, .42f, -1f, .42f, -1f, -.42f, -.42f,
                -.42f, -.42f, -1f,
            ), soften = 6),
            Silhouette(star(10, -90f) { if (it % 2 == 0) 1f else 0.56f }, soften = 14),
        )
    }
}

/** As formas do app. Forma é timbre: a redonda soa como seno, a de lâminas como serra. */
internal enum class Shape {
    ROUND, TRIANGLE, SQUARE, BLADE, CROSS, STAR;

    /** Um círculo e um triângulo do mesmo raio não parecem do mesmo tamanho: isto os iguala no olho. */
    val fit: Float get() = if (this == ROUND) 0.92f else if (this == TRIANGLE) 1.12f else 1.02f

    val silhouette: Silhouette get() = Silhouette.all[ordinal]
}
