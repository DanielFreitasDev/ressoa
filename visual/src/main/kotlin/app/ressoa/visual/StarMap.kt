package app.ressoa.visual

import app.ressoa.engine.SongScore
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * O céu de uma música: um caminho de estrelas que a melodia percorre, sempre o mesmo.
 *
 * Uma estrela é uma nota no contexto dela, ou seja, com as notas que vieram antes. Por isso uma frase que volta passa pelas mesmas
 * estrelas. Cada estrela nova nasce da anterior: o intervalo diz para que lado, e a duração, a que distância. A figura fica centrada
 * pelo peso visual, com a maior medida de -1 a 1.
 */
class StarMap(score: SongScore) {
    /** Número de cada nota da melodia na partitura, na ordem do tempo, e a estrela em que ela cai. */
    val note: IntArray = topLine(score)
    val star: IntArray

    /** Quantas estrelas há. Os vetores abaixo têm um lugar para cada uma. */
    val size: Int
    val x: FloatArray
    val y: FloatArray
    val pitch: IntArray

    /** Quando ela soa pela primeira vez, de 0 a 1 ao longo da música. */
    val time: FloatArray

    /** Brilho, de 0 a 1. Poucas são grandes, e a maioria é quase um ponto, como no céu. */
    val light: FloatArray

    /** Os fios que ficam no retrato: de onde, para onde, e quando a melodia sai de uma ponta e chega à outra. */
    val from: IntArray
    val to: IntArray
    val leaves: FloatArray
    val arrives: FloatArray

    /** Metade da largura e da altura da figura, a partir do centro. A maior das duas é 1. */
    var halfWidth = 1f
        private set
    var halfHeight = 1f
        private set

    init {
        val length = max(1, score.lengthTicks).toFloat()
        val pitches = List(note.size) { score.pitch[note[it]] }
        val steps = FloatArray(note.size) { i ->
            val next = if (i + 1 < note.size) score.start[note[i + 1]] else score.end[note[i]]
            (next - score.start[note[i]]).coerceIn(SHORTEST, LONGEST) / BEAT
        }
        star = recognize(pitches)
        size = (star.maxOrNull() ?: -1) + 1
        val first = IntArray(size) { star.indexOf(it) }
        pitch = IntArray(size) { pitches[first[it]] }
        time = FloatArray(size) { score.start[note[first[it]]] / length }
        light = brightness(steps, score)
        val field = draw(first, pitches, steps)
        x = field.x
        y = field.y
        if (size > 0) center()

        val returns = shortReturns(field)
        val links = (1 until size).map { field.parent[it] to it } + returns
        from = IntArray(links.size) { links[it].first }
        to = IntArray(links.size) { links[it].second }
        leaves = FloatArray(links.size)
        arrives = FloatArray(links.size)
        for (k in links.indices) {
            val i = (1 until note.size).first { star[it - 1] == from[k] && star[it] == to[k] }
            leaves[k] = score.start[note[i - 1]] / length
            arrives[k] = score.start[note[i]] / length
        }
    }

    /** Quando duas notas da melodia batem juntas, quem canta é a de cima. */
    private fun topLine(score: SongScore): IntArray {
        val out = IntArray(score.melody.size)
        var n = 0
        for (i in score.melody) {
            if (n > 0 && score.start[i] - score.start[out[n - 1]] < TOGETHER) {
                if (score.pitch[i] > score.pitch[out[n - 1]]) out[n - 1] = i
            } else {
                out[n++] = i
            }
        }
        return out.copyOf(n)
    }

    /**
     * Dá uma estrela a cada nota. O contexto cresce uma nota por vez até a música ter estrelas bastantes para uma figura. Se passar do
     * limite, os contextos mais raros usam a última estrela da mesma altura, ou da mais próxima quando o céu já está cheio.
     */
    private fun recognize(pitches: List<Int>): IntArray {
        var keys = pitches.map { listOf(it) }
        for (depth in 1..DEEPEST) {
            if (keys.toSet().size >= FEWEST) break
            keys = pitches.indices.map { pitches.subList(max(0, it - depth), it + 1) }
        }
        val uses = LinkedHashMap<List<Int>, Int>()
        for (k in keys) uses[k] = (uses[k] ?: 0) + 1
        val kept = uses.keys.sortedByDescending { uses[it] }.take(MOST).toSet()
        val numbers = HashMap<List<Int>, Int>()
        val latest = HashMap<Int, Int>()
        var spare = STARS - MOST
        return IntArray(pitches.size) { i ->
            val pitch = pitches[i]
            val fresh = keys[i] !in kept && pitch !in latest
            val s = when {
                keys[i] in kept || fresh && spare > 0 -> numbers.getOrPut(keys[i]) { numbers.size }
                fresh -> latest.getValue(latest.keys.minBy { abs(it - pitch) })
                else -> latest.getValue(pitch)
            }
            if (fresh) spare--
            latest[pitch] = s
            s
        }
    }

    /** O mesmo caminho pode virar mais ou menos a cada semitom. Fica o que fecha a melhor figura; a conta é sempre a mesma. */
    private fun draw(first: IntArray, pitches: List<Int>, steps: FloatArray): StarField {
        var best = StarField(size)
        if (size == 0) return best
        var record = -Float.MAX_VALUE
        val reach = 0.62f * sqrt(size.toFloat())
        for (gain in GAINS) {
            val field = StarField(size)
            val heading = FloatArray(size)
            field.put(0, -1, 0f, 0f)
            heading[0] = -PI.toFloat() / 2f
            var sumX = 0f
            var sumY = 0f
            for (s in 1 until size) {
                val i = first[s]
                val before = star[i - 1]
                val way = heading[before] + (pitches[i] - pitches[i - 1]).coerceIn(-7, 7) * gain * (PI / 180).toFloat()
                val far = 0.75f + 0.45f * min(steps[i - 1], 2f).pow(0.7f)
                val middleX = sumX / s
                val middleY = sumY / s
                field.grow(s, before, way, far, ROOM) { px, py ->
                    0.8f * max(0f, hypot((px - middleX) / UPRIGHT, py - middleY) - reach)
                }
                heading[s] = atan2(field.y[s] - field.y[before], field.x[s] - field.x[before])
                sumX += field.x[s]
                sumY += field.y[s]
            }
            val quality = stand(field) - 0.15f * field.crossings()
            if (quality > record) {
                record = quality
                best = field
            }
        }
        return best
    }

    /** Gira a figura até ela ficar um pouco mais alta do que larga, e devolve o quanto conseguiu: zero é a medida exata. */
    private fun stand(field: StarField): Float {
        var best = -Float.MAX_VALUE
        var turn = 0f
        for (step in 0 until 18) {
            val angle = step * (PI / 18).toFloat()
            val wide = extent(field, cos(angle), -sin(angle))
            val high = extent(field, sin(angle), cos(angle))
            val fit = -abs(ln(max(wide, 0.01f) / max(high, 0.01f) / UPRIGHT))
            if (fit > best) {
                best = fit
                turn = angle
            }
        }
        val c = cos(turn)
        val s = sin(turn)
        for (i in 0 until size) {
            val a = field.x[i]
            field.x[i] = c * a - s * field.y[i]
            field.y[i] = s * a + c * field.y[i]
        }
        return best
    }

    private fun extent(field: StarField, a: Float, b: Float): Float {
        var low = Float.MAX_VALUE
        var high = -Float.MAX_VALUE
        for (i in 0 until size) {
            val v = a * field.x[i] + b * field.y[i]
            low = min(low, v)
            high = max(high, v)
        }
        return high - low
    }

    /** O centro fica entre o meio da caixa e o peso das estrelas grandes: só a caixa deixaria torta uma figura com uma ponta comprida. */
    private fun center() {
        val total = max(light.sum(), 1e-6f)
        val heavyX = (0 until size).sumOf { (x[it] * light[it]).toDouble() }.toFloat() / total
        val heavyY = (0 until size).sumOf { (y[it] * light[it]).toDouble() }.toFloat() / total
        val middleX = 0.6f * (x.min() + x.max()) / 2f + 0.4f * heavyX
        val middleY = 0.6f * (y.min() + y.max()) / 2f + 0.4f * heavyY
        val wide = x.maxOf { abs(it - middleX) }
        val high = y.maxOf { abs(it - middleY) }
        val scale = 1f / max(max(wide, high), 1e-4f)
        for (i in 0 until size) {
            x[i] = (x[i] - middleX) * scale
            y[i] = (y[i] - middleY) * scale
        }
        halfWidth = max(wide * scale, 0.05f)
        halfHeight = max(high * scale, 0.05f)
    }

    /** Nota longa ou forte, e a que mais volta, é estrela de primeira grandeza; são no máximo doze. As outras caem depressa. */
    private fun brightness(steps: FloatArray, score: SongScore): FloatArray {
        val weight = FloatArray(size)
        val visits = IntArray(size)
        for (i in note.indices) {
            weight[star[i]] = max(weight[star[i]], steps[i].pow(0.8f) * score.velocity[note[i]])
            visits[star[i]]++
        }
        val order = (0 until size).sortedByDescending { weight[it] * (1f + 0.15f * log2(visits[it].toFloat())) }
        val great = (size / 5).coerceIn(min(3, size), 12)
        val out = FloatArray(size)
        for ((rank, s) in order.withIndex()) {
            out[s] = if (rank < great) 1f - 0.45f * rank / great else 0.42f * (1f - (rank - great).toFloat() / (size - great)).pow(1.6f)
        }
        return out
    }

    /**
     * Quando a melodia volta a uma estrela antiga, ela atravessa a figura. No retrato ficam só as voltas curtas e mais repetidas, que
     * fecham desenhos sem cruzar o caminho; as outras se veem na hora em que a nota soa.
     */
    private fun shortReturns(field: StarField): List<Pair<Int, Int>> {
        val uses = LinkedHashMap<Pair<Int, Int>, Int>()
        for (i in 1 until star.size) {
            val a = star[i - 1]
            val b = star[i]
            if (a == b || field.parent[a] == b || field.parent[b] == a) continue
            val way = if (b to a in uses) b to a else a to b
            uses[way] = (uses[way] ?: 0) + 1
        }
        var typical = 0f
        for (s in 1 until size) typical += hypot(x[s] - x[field.parent[s]], y[s] - y[field.parent[s]]) / (size - 1)
        val kept = ArrayList<Pair<Int, Int>>()
        for (way in uses.keys.sortedByDescending { uses[it] }) {
            if (kept.size >= size / 4) break
            val (a, b) = way
            if (hypot(x[a] - x[b], y[a] - y[b]) < typical * 1.9f && field.isClear(a, b, typical * 0.3f) &&
                kept.none { (c, d) -> field.cross(a, b, c, d) }
            ) {
                kept += way
            }
        }
        return kept
    }

    companion object {
        /** O mais que um céu tem de estrelas e de fios. Quem o desenha reserva lugar para eles. */
        const val STARS = 80
        const val LINKS = STARS * 5 / 4

        private const val TOGETHER = 20
        private const val SHORTEST = 30
        private const val LONGEST = 1920
        private const val BEAT = 480f
        private const val FEWEST = 28

        /** Quantos contextos ganham estrela por serem os mais repetidos. O resto de [STARS] é das alturas que só aparecem fora deles. */
        private const val MOST = 60
        private const val DEEPEST = 6

        /** Distância que cada estrela pede das outras, na escala em que um passo curto vale 0,75. */
        private const val ROOM = 0.95f

        /** Largura da figura para cada unidade de altura: a da área livre de um celular em pé, com folga. */
        private const val UPRIGHT = 0.86f

        /** Graus que o caminho vira por semitom. */
        private val GAINS = floatArrayOf(14f, 22f, 32f, -18f, -27f)
    }
}

/** Quanto custa pôr uma estrela em um lugar, além da falta de espaço. */
internal fun interface PlaceCost {
    fun at(x: Float, y: Float): Float
}

/** Estrelas que nascem uma da outra. Cada nova procura, em volta da anterior, o lugar com espaço mais perto da direção pedida. */
internal class StarField(private val capacity: Int) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)

    /** De que estrela cada uma nasceu; -1 é a primeira. */
    val parent = IntArray(capacity) { -1 }
    val alive = BooleanArray(capacity)

    fun put(slot: Int, from: Int, px: Float, py: Float) {
        x[slot] = px
        y[slot] = py
        parent[slot] = from
        alive[slot] = true
    }

    fun grow(slot: Int, from: Int, heading: Float, far: Float, room: Float, extra: PlaceCost) {
        var best = Float.MAX_VALUE
        var bestX = 0f
        var bestY = 0f
        alive[slot] = false
        for (k in 0 until WAYS) {
            val swerve = (if (k % 2 == 0) k / 2 else -(k + 1) / 2) * (2 * PI / WAYS).toFloat()
            for (stretch in 0..1) {
                val reach = far * (1f + 0.5f * stretch)
                val px = x[from] + reach * cos(heading + swerve)
                val py = y[from] + reach * sin(heading + swerve)
                val cost = crowding(from, px, py, room, best, abs(swerve) * 0.30f + 0.4f * stretch + extra.at(px, py))
                if (cost < best) {
                    best = cost
                    bestX = px
                    bestY = py
                }
            }
        }
        put(slot, from, bestX, bestY)
    }

    /** Soma a [start] o que incomoda: estrela perto, fio no caminho e, bem mais caro, fio cruzado. Desiste ao passar de [limit]. */
    private fun crowding(from: Int, px: Float, py: Float, room: Float, limit: Float, start: Float): Float {
        var cost = start
        for (s in 0 until capacity) {
            if (cost >= limit) return cost
            if (!alive[s]) continue
            cost += 4.75f * max(0f, 1f - hypot(px - x[s], py - y[s]) / room)
            if (s != from) cost += 2f * max(0f, 1f - away(x[s], y[s], x[from], y[from], px, py) / (room * 0.53f))
            val p = parent[s]
            if (p < 0 || !alive[p] || s == from || p == from) continue
            cost += 2.2f * max(0f, 1f - away(px, py, x[s], y[s], x[p], y[p]) / (room * 0.58f))
            if (cross(x[from], y[from], px, py, x[s], y[s], x[p], y[p])) cost += 6f
        }
        return cost
    }

    fun crossings(): Int {
        var n = 0
        for (a in 1 until capacity) for (b in a + 1 until capacity) if (cross(parent[a], a, parent[b], b)) n++
        return n
    }

    /** Se o fio de [a] a [b] não cruza nenhum outro nem passa a menos de [room] de uma estrela. */
    fun isClear(a: Int, b: Int, room: Float): Boolean {
        for (s in 0 until capacity) {
            if (s != a && s != b && away(x[s], y[s], x[a], y[a], x[b], y[b]) < room) return false
            if (parent[s] >= 0 && cross(a, b, parent[s], s)) return false
        }
        return true
    }

    fun cross(a: Int, b: Int, c: Int, d: Int) =
        a != c && a != d && b != c && b != d && cross(x[a], y[a], x[b], y[b], x[c], y[c], x[d], y[d])

    private fun cross(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float) =
        side(ax, ay, bx, by, cx, cy) * side(ax, ay, bx, by, dx, dy) < 0f && side(cx, cy, dx, dy, ax, ay) * side(cx, cy, dx, dy, bx, by) < 0f

    private fun side(ax: Float, ay: Float, bx: Float, by: Float, px: Float, py: Float) = (bx - ax) * (py - ay) - (by - ay) * (px - ax)

    /** Distância de um ponto a um fio. */
    private fun away(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val t = (((px - ax) * dx + (py - ay) * dy) / max(dx * dx + dy * dy, 1e-9f)).coerceIn(0f, 1f)
        return hypot(px - ax - dx * t, py - ay - dy * t)
    }

    private companion object {
        const val WAYS = 28
    }
}
