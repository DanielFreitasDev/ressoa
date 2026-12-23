package app.ressoa.feature.speaker

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Varredura que sobe de [fromHz] a [toHz] em [seconds] e desce no mesmo tempo, com a mesma conta do motor. Passa um pouco dos 200 Hz
 * que interessam: um ponto perto do fim só é pico depois que se vê a curva descer do outro lado.
 */
internal class SweepPlan(val fromHz: Double = 30.0, val toHz: Double = 220.0, val seconds: Double = 21.0) {
    private val rate = ln(toHz / fromHz) / seconds
    val total: Double get() = seconds * 2

    fun hz(at: Double): Double = at.coerceIn(0.0, total).let { fromHz * exp(rate * if (it <= seconds) it else total - it) }

    /** Voltas da onda desde o começo: a integral de [hz]. */
    fun cycles(at: Double): Double {
        val t = at.coerceIn(0.0, total)
        return if (t <= seconds) (hz(t) - fromHz) / rate else (2 * toHz - fromHz - hz(t)) / rate
    }
}

/** O que o acelerômetro contou, em m/s². Os tempos são segundos desde o instante em que a varredura começou a ser ouvida. */
internal class TremorTrack(val time: DoubleArray, val x: FloatArray, val y: FloatArray, val z: FloatArray) {
    val size: Int get() = time.size
}

internal enum class Finding {
    FOUND,

    /** O tremor não passou do ruído do sensor. */
    WEAK,

    /** O celular se mexeu durante boa parte da medida. */
    MOVED,

    /** A subida e a descida acharam pontos diferentes. */
    DISAGREE,

    /** Curva sem um pico: ela treme quase igual em tudo, ou treme mais fora da faixa varrida. */
    UNCLEAR,
}

internal class TremorReport(
    val finding: Finding,
    /** Onde a caixa treme mais. Só vale com [Finding.FOUND]. */
    val peakHz: Double,
    /** Quanto ela treme em cada frequência de [Tremor.hz], de 0 a 1. */
    val curve: FloatArray,
    /** Houve um esbarrão, descontado da conta. */
    val bumped: Boolean,
    /** Até onde o sensor mede direto; acima daqui a curva é uma estimativa. */
    val clearHz: Double,
    /** O grave que a caixinha ainda alcança, estimado pela curva. */
    val reachHz: Double?,
)

/**
 * Acha a frequência em que a caixinha treme mais, a partir do acelerômetro do celular deitado em cima dela.
 *
 * Sem permissão especial, o Android entrega no máximo 200 leituras por segundo, e isso só mostra direto o que vibra até 100 vezes por
 * segundo. Acima disso a vibração não some: ela aparece dobrada, em 200 − f, como a roda do carro que parece girar para trás no
 * filme. Como o app sabe qual frequência está tocando em cada instante, ele compara as leituras com essa onda exata, nos instantes
 * exatos em que foram feitas, e a dobra se desfaz na conta. O que não dá para recuperar é o que o filtro do próprio sensor tirou antes
 * de entregar: acima de 100 Hz a curva pode estar mais baixa do que devia, e por isso a tela a trata como estimativa. Em volta de 200 Hz
 * a dobra cai em zero e se confunde com a gravidade; ali a leitura é descartada.
 *
 * A curva é de velocidade (aceleração ÷ 2πf). Em uma peça com mola e massa, como o radiador passivo da caixinha, é a velocidade que tem o
 * pico exatamente na frequência natural, e é ela que a mão sente como tremor mais forte (é a base da norma ISO 5349).
 */
internal object Tremor {
    const val POINTS = 96
    private val plan = SweepPlan()
    private val step = ln(plan.toHz / plan.fromHz) / (POINTS - 1)

    fun hz(point: Int): Double = plan.fromHz * exp(step * point)

    /** Posição de [hz] na curva, de 0 a 1. */
    fun place(hz: Double): Float = (ln(hz / plan.fromHz) / ln(plan.toHz / plan.fromHz)).toFloat()

    fun hzAt(place: Float): Double = plan.fromHz * (plan.toHz / plan.fromHz).pow(place.toDouble())

    /** [drive] diz com que volume o motor tocava em cada instante: a curva mostra a caixinha, e não a rampa nem a proteção. */
    fun read(track: TremorTrack, sweep: SweepPlan, drive: (Double) -> Float): TremorReport {
        // Pela média, as leituras que se perdem fariam o sensor parecer mais lento, e a ponta cega sairia do lugar.
        val rate = if (track.size < 2) 0.0 else 1 / median(track.time.asList().zipWithNext { a, b -> b - a })
        val clearHz = rate * CLEAR_SHARE
        val windows = windows(track)
        if (windows.size < 10 || rate < 40) return refused(Finding.WEAK, clearHz)

        // O Bluetooth atrasa mais do que conta ao Android. O atraso certo é o que faz as leituras baterem melhor com a onda tocada.
        val some = windows.filterIndexed { i, _ -> i % 3 == 0 }
        val delay = DELAYS.maxBy { late -> some.sumOf { it.fit(sweep, late); it.heard } }

        val level = median(windows.map { it.fit(sweep, delay); it.noise })
        var shaken = 0
        var counted = 0
        for (w in windows) {
            val at = w.middle - delay
            w.pass = if (at < sweep.seconds) 0 else 1
            w.hz = sweep.hz(at)
            w.drive = drive(at)
            if (at < 0 || at > sweep.total) continue
            val fold = abs(w.hz - rate * (w.hz / rate).roundToLong())
            if (fold < BLIND_HZ) continue
            counted++
            val still = w.drift < STILL + 0.1 * sqrt(w.heard) && (w.noise < 6 * level || w.noise < 0.7 * sqrt(w.heard) || w.noise < 0.1)
            if (still) w.good = !w.degenerate && w.drive > MIN_DRIVE else shaken++
        }
        if (counted == 0) return refused(Finding.WEAK, clearHz)
        val bumped = shaken >= 2
        val passes = listOf(Pass(windows.filter { it.good && it.pass == 0 }), Pass(windows.filter { it.good && it.pass == 1 }))
        val whole = blend(passes)
        val top = whole.indices.maxBy { whole[it] }
        val peak = whole[top]
        // Em volta de 200 Hz a curva é emendada: a força do tremor se confere no ponto medido mais perto.
        val seen = whole.indices.filter { p -> passes.any { it.speed[p] >= 0 } }.minByOrNull { abs(it - top) } ?: top
        val swing = passes.maxOf { it.swing(seen) }
        fun curve(tall: Double) = FloatArray(POINTS) { if (peak > 0) (whole[it] / peak * tall).toFloat() else 0f }
        // Um tremor que mal se vê não pode virar um morro só porque é o maior que apareceu.
        fun report(finding: Finding) =
            TremorReport(finding, hz(top), curve((swing / (3 * MIN_SWING)).coerceIn(0.0, 1.0)), bumped, clearHz, null)

        return when {
            shaken > counted * 0.3 -> report(Finding.MOVED)
            peak <= 0 || passes.maxOf { it.strength(seen) } < MIN_STRENGTH || swing < MIN_SWING -> report(Finding.WEAK)
            top < 2 || top > POINTS - 4 || median(whole.toList()) > 0.8 * peak -> report(Finding.UNCLEAR)
            !agree(passes, top) -> report(Finding.DISAGREE)
            else -> TremorReport(Finding.FOUND, exp(crest(whole, top)), curve(1.0), bumped, clearHz, reach(whole, top))
        }
    }

    private fun refused(finding: Finding, clearHz: Double) = TremorReport(finding, 0.0, FloatArray(POINTS), false, clearHz, null)

    /** Um trecho curto de leituras, já sem a gravidade nem o balanço lento, que entram como uma reta em cada eixo. */
    private class Window(val time: DoubleArray, private val axes: Array<DoubleArray>) {
        val middle = (time.first() + time.last()) / 2
        private val drifts: DoubleArray = axes.map(::drift).toDoubleArray()

        /** Quanto a direção da gravidade mudou aqui dentro: é o celular se inclinando ou escorregando. */
        val drift = sqrt(drifts.sumOf { it * it })
        private val c = DoubleArray(time.size)
        private val s = DoubleArray(time.size)

        /** Quadrado da amplitude na frequência tocada, já sem a parte que é só ruído. */
        var heard = 0.0

        /** O que o ruído sozinho somaria a esse quadrado. */
        var doubt = 0.0

        /** Desvio do que sobrou, em m/s². */
        var noise = 0.0

        /** Leituras que caem sempre no mesmo ponto da onda não dizem a amplitude dela. */
        var degenerate = false
        var pass = 0
        var hz = 0.0
        var drive = 0f
        var good = false

        init {
            axes.forEach { level(it) }
        }

        fun fit(sweep: SweepPlan, late: Double) {
            for (i in time.indices) {
                val turn = 2 * PI * sweep.cycles(time[i] - late)
                c[i] = cos(turn)
                s[i] = sin(turn)
            }
            level(c)
            level(s)
            var cc = 0.0
            var ss = 0.0
            var cs = 0.0
            for (i in time.indices) {
                cc += c[i] * c[i]
                ss += s[i] * s[i]
                cs += c[i] * s[i]
            }
            val det = cc * ss - cs * cs
            degenerate = det < 0.06 * (cc + ss) * (cc + ss) / 4
            var power = 0.0
            var rest = 0.0
            for (axis in axes) {
                var yc = 0.0
                var ys = 0.0
                var yy = 0.0
                for (i in time.indices) {
                    yc += axis[i] * c[i]
                    ys += axis[i] * s[i]
                    yy += axis[i] * axis[i]
                }
                val a = (yc * ss - ys * cs) / det
                val b = (ys * cc - yc * cs) / det
                power += a * a + b * b
                rest += (yy - a * yc - b * ys).coerceAtLeast(0.0)
            }
            val variance = rest / (time.size - 4)
            noise = sqrt(variance)
            doubt = variance * (cc + ss) / det
            heard = if (degenerate) 0.0 else (power - doubt).coerceAtLeast(0.0)
        }

        /** Tira a média e a inclinação. */
        private fun level(v: DoubleArray) {
            var mean = 0.0
            var slope = 0.0
            var spread = 0.0
            for (i in v.indices) mean += v[i] / v.size
            for (i in v.indices) {
                val t = time[i] - middle
                slope += t * (v[i] - mean)
                spread += t * t
            }
            slope /= spread
            for (i in v.indices) v[i] -= mean + slope * (time[i] - middle)
        }

        private fun drift(v: DoubleArray): Double {
            val third = v.size / 3
            var change = 0.0
            for (i in 0 until third) change += (v[v.size - 1 - i] - v[i]) / third
            return change
        }
    }

    private fun windows(track: TremorTrack): List<Window> = buildList {
        if (track.size < 20) return@buildList
        var first = 0
        var last = 0
        var start = track.time.first()
        while (start + WINDOW <= track.time.last()) {
            while (track.time[first] < start) first++
            while (last < track.size && track.time[last] < start + WINDOW) last++
            // Leituras que faltaram deixam a janela curta demais para comparar.
            if (last - first >= 16) {
                fun axis(v: FloatArray) = DoubleArray(last - first) { v[first + it].toDouble() }
                add(Window(track.time.copyOfRange(first, last), arrayOf(axis(track.x), axis(track.y), axis(track.z))))
            }
            start += HOP
        }
    }

    /** O que uma passada da varredura mostrou em cada ponto da curva. Negativo é ponto sem leitura boa. */
    private class Pass(private val windows: List<Window>) {
        val speed = DoubleArray(POINTS) { p ->
            val square = mean(p) { (sqrt(it.heard) / (2 * PI * it.hz * it.drive)).pow(2) }
            if (square < 0) square else if (strength(p) < 3) 0.0 else sqrt(square)
        }

        /** Quantas vezes o tremor passa do ruído, em energia. */
        fun strength(p: Int): Double = mean(p) { it.heard } / mean(p) { it.doubt }.coerceAtLeast(1e-12)

        /** Amplitude do tremor, em m/s². */
        fun swing(p: Int): Double = sqrt(mean(p) { it.heard }.coerceAtLeast(0.0))

        private inline fun mean(p: Int, value: (Window) -> Double): Double {
            val at = ln(hz(p))
            var sum = 0.0
            var weight = 0.0
            for (w in windows) {
                val off = (ln(w.hz) - at) / BLUR
                if (abs(off) > 3) continue
                val k = exp(-off * off / 2)
                sum += k * value(w)
                weight += k
            }
            return if (weight > 0.05) sum / weight else -1.0
        }
    }

    /** Média das passadas. O celular pode ter assentado melhor no meio do caminho e deixado uma mais fraca: antes, elas se igualam. */
    private fun blend(passes: List<Pass>): DoubleArray {
        val (up, down) = passes.map { it.speed }
        val both = (0 until POINTS).filter { up[it] > 0 && down[it] > 0 }
        val scale = if (both.isEmpty()) 1.0 else both.sumOf { up[it] * down[it] } / both.sumOf { down[it] * down[it] }
        val raw = DoubleArray(POINTS) {
            when {
                up[it] < 0 && down[it] < 0 -> -1.0
                up[it] < 0 -> down[it] * scale
                down[it] < 0 -> up[it]
                else -> (up[it] + down[it] * scale) / 2
            }
        }
        val known = raw.indices.filter { raw[it] >= 0 }
        if (known.isEmpty()) return DoubleArray(POINTS)
        val filled = DoubleArray(POINTS) { p ->
            val before = known.lastOrNull { it <= p } ?: known.first()
            val after = known.firstOrNull { it >= p } ?: known.last()
            // O que a varredura ainda não alcançou fica no chão; a ponta cega, em 200 Hz, segue a vizinha.
            when {
                p < known.first() - EDGE || p > known.last() + EDGE -> 0.0
                before == after -> raw[before]
                else -> raw[before] + (raw[after] - raw[before]) * (p - before) / (after - before)
            }
        }
        return DoubleArray(POINTS) { (filled[maxOf(it - 1, 0)] + 2 * filled[it] + filled[minOf(it + 1, POINTS - 1)]) / 4 }
    }

    /** O alto da crista, em ln(Hz): o vértice da parábola que melhor passa pelos pontos em volta de [top]. */
    private fun crest(v: DoubleArray, top: Int): Double {
        var low = top
        var high = top
        while (low > 0 && top - low < 7 && (v[low - 1] > 0.88 * v[top] || top - low < 2)) low--
        while (high < v.lastIndex && high - top < 7 && (v[high + 1] > 0.88 * v[top] || high - top < 2)) high++
        // Mínimos quadrados de a + b·u + c·u², com u centrado no meio do trecho, onde as somas ímpares se anulam.
        val middle = (low + high) / 2.0
        val n = high - low + 1
        var s2 = 0.0
        var s4 = 0.0
        var y = 0.0
        var yu = 0.0
        var yuu = 0.0
        for (i in low..high) {
            val u = i - middle
            s2 += u * u
            s4 += u * u * u * u
            y += v[i]
            yu += v[i] * u
            yuu += v[i] * u * u
        }
        val bend = (n * yuu - s2 * y) / (n * s4 - s2 * s2)
        val at = if (bend < 0) middle - yu / s2 / (2 * bend) else top.toDouble()
        return ln(plan.fromHz) + step * at.coerceIn(low.toDouble(), high.toDouble())
    }

    /** Cada passada, sozinha, tem que apontar para o mesmo lugar. */
    private fun agree(passes: List<Pass>, top: Int): Boolean {
        val near = passes.mapNotNull { pass ->
            val v = pass.speed
            val around = (top - 7).coerceAtLeast(0)..(top + 7).coerceAtMost(POINTS - 1)
            if (around.count { v[it] >= 0 } < 12) return@mapNotNull null
            val best = around.maxBy { v[it] }
            if (v[best] < 0.7 * v.max()) return false
            crest(v, best)
        }
        return near.isNotEmpty() && near.max() - near.min() < MAX_GAP
    }

    /**
     * Até onde vai o grave. A força que sacode a caixa é a que empurra o ar, então a aceleração dela acompanha o volume do som. O grave
     * acaba onde ela cai 10 dB abaixo do que era do pico para cima.
     */
    private fun reach(speed: DoubleArray, top: Int): Double {
        val push = DoubleArray(POINTS) { speed[it] * hz(it) }
        val usual = median((top until POINTS).map { push[it] })
        var low = top
        while (low > 0 && push[low - 1] > usual * 10.0.pow(-10 / 20.0)) low--
        return hz(low)
    }

    private fun median(values: List<Double>): Double = values.sorted()[values.size / 2]

    private const val WINDOW = 0.6
    private const val HOP = 0.1

    /** Largura, em ln(Hz), do que se mistura em cada ponto da curva. */
    private const val BLUR = 0.012

    /** Com 200 leituras por segundo, até 90 Hz: perto da metade exata o filtro do sensor já começa a cortar. */
    private const val CLEAR_SHARE = 0.45

    /** Distância da taxa do sensor em que a dobra se confunde com a gravidade. */
    private const val BLIND_HZ = 5.0

    /** Pontos que se completam nas pontas da curva. */
    private const val EDGE = 4

    /** Mudança de gravidade, em m/s², que ainda é um celular parado: menos de dois graus. */
    private const val STILL = 0.3
    private const val MIN_DRIVE = 0.02f
    private const val MIN_STRENGTH = 8.0
    private const val MIN_SWING = 0.012

    /** Diferença entre as passadas, em ln(Hz): 8%. */
    private const val MAX_GAP = 0.08

    /** Atrasos a tentar, além do que o Android já informou, em segundos. */
    private val DELAYS = List(31) { -0.15 + it * 0.025 }
}

