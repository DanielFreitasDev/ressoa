package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * O traço do osciloscópio com uma música inteira soando.
 *
 * A soma de dez instrumentos nunca se repete, e desenhada crua ela vira um tremor sem forma. A saída é a dos osciloscópios de bancada:
 * somar vários ciclos seguidos da nota que manda ([MusicLead]). O que é dela se reforça, o resto se cancela, e a onda daquele instrumento
 * aparece parada. Um pouco do som cru continua por cima, porque a música não é só aquela nota.
 *
 * A forma é da nota que manda; o tamanho é do volume de tudo que soa, comparado com o trecho mais forte que a música já teve. Assim um
 * piano baixinho faz um traço baixo, e nenhum trecho passa da altura do drop.
 */
class MusicTrace(private val points: Int) {
    val lead = MusicLead(hold = 0.55f)

    /** O desenho, da esquerda para a direita, de -1 a 1. */
    val heights = FloatArray(points + 1)

    private val drawn = FloatArray(points + 1)
    private val mono = FloatArray(WaveTrace.SIZE)
    private val folded = FloatArray(FOLDED)
    private val softened = FloatArray(FOLDED)
    private var loudest = LOUD
    private var volume = 0f
    private val next = FloatArray(points + 1)

    fun update(frame: SoundFrame, trace: WaveTrace, dt: Float) {
        for (i in trace.fresh downTo 1) {
            val at = WaveTrace.index(trace.end - i)
            mono[at] = (trace.left[at] + trace.right[at]) * 0.5f
        }
        lead.update(frame, dt)
        if (!lead.active) return
        val hz = if (lead.hz > 0) lead.hz.coerceAtLeast(LOWEST_HZ) else DEFAULT_HZ
        val period = AudioEngine.SAMPLE_RATE / hz
        val span = period * cycles(hz)
        // Um ciclo de sobra, para o desenho poder começar em qualquer ponto dele.
        val count = ceil(span + period).toInt() + 2
        val start = trace.cycleStart(mono, hz, span + period + 2)
        // Quase sem som, o que sobra é chiado: ele não pode encher o traço.
        val top = max(fold(start, period, count), max(0.12f * frame.level, 1e-4f))
        val step = span / points
        val first = alignment(period, step, top)
        var apart = 0f
        for (i in heights.indices) {
            val x = first + i * step
            val k = x.toInt()
            val f = (x - k).toFloat()
            next[i] = (folded[k] + (folded[k + 1] - folded[k]) * f) / top
            apart += abs(next[i] - drawn[i])
        }
        apart /= heights.size
        // Mudança pequena segue rápido; grande, no passo de quem tem peso. Sem isso, cada golpe de um rufo trocaria o desenho inteiro, e o
        // preto do cordão pulando pela tela clara piscaria. Só o drop corta de uma vez.
        val morph = if (lead.sinceDrop < 0.05f) 1f - exp(-dt / 0.012f) else min(1f - exp(-dt / 0.055f), HURRY * dt / max(apart, 1e-3f))
        var highest = 0f
        for (i in heights.indices) {
            drawn[i] += (next[i] - drawn[i]) * morph
            highest = max(highest, abs(drawn[i]))
        }
        // A passagem de um desenho a outro achata a onda no caminho; o ganho devolve a altura.
        val gain = size(frame, dt) / max(highest, 0.35f)
        for (i in heights.indices) heights[i] = drawn[i] * gain
    }

    /** Altura do traço, de 0 a 1. O volume inteiro fica um pouco abaixo do alto: o que sobra é do drop. */
    private fun size(frame: SoundFrame, dt: Float): Float {
        // Sobe devagar: um bumbo passa rápido e não pode encolher as notas em volta dele.
        loudest = max(
            if (frame.level > loudest) loudest + (frame.level - loudest) * (1f - exp(-dt / 0.25f)) else loudest * exp(-dt / FORGET),
            LOUD,
        )
        var wanted = (frame.level / loudest).coerceAtMost(1f).pow(0.6f)
        // O volume é medido em uma janela que ainda traz a subida: no drop não dá para esperar por ela.
        val slams = frame.score?.hasKicks == true
        if (slams && lead.sinceDrop < 0.4f) wanted = 1f
        val pace = if (wanted > volume) (if (slams && lead.sinceDrop < 0.4f) 0.015f else 0.05f) else 0.30f
        volume += (wanted - volume) * (1f - exp(-dt / pace))
        val peak = if (slams) exp(-max(0f, lead.sinceDrop - 1f) / 3f) else 0f
        return volume * (USUAL + (1f - USUAL) * peak)
    }

    /**
     * Em que ponto do ciclo começar para o traço ficar o mais parecido com o que já está na tela. A fase da nota se perde quando um bumbo
     * passa por cima dela; o olho, não.
     */
    private fun alignment(period: Double, step: Double, top: Float): Double {
        var best = 0.0
        var least = Float.MAX_VALUE
        for (n in 0 until SHIFTS) {
            val from = period * n / SHIFTS
            var apart = 0f
            for (i in 0..points step points / 64) apart += abs(folded[(from + i * step).toInt()] / top - drawn[i])
            if (apart < least * 0.98f) {
                least = apart
                best = from
            }
        }
        return best
    }

    /** Média dos ciclos que terminam em [start] mais [count] amostras, os mais novos com mais peso. Devolve o pico dela. */
    private fun fold(start: Double, period: Double, count: Int): Float {
        folded.fill(0f, 0, count)
        val turns = ceil(MEMORY * AudioEngine.SAMPLE_RATE / period).toInt().coerceIn(3, 48)
        var total = 0f
        for (turn in 0 until turns) {
            val from = start - turn * period
            if (from < start - REACH) break
            val weight = 1f - 0.7f * turn / turns
            total += weight
            val base = floor(from).toLong()
            val f = (from - base).toFloat()
            for (i in 0 until count) {
                val a = mono[WaveTrace.index(base + i)]
                val b = mono[WaveTrace.index(base + i + 1)]
                folded[i] += (a + (b - a) * f) * weight
            }
        }
        for (i in 0 until count) {
            val raw = mono[WaveTrace.index(floor(start).toLong() + i)]
            folded[i] = folded[i] / total * (1f - RAW) + raw * RAW
        }
        // Acima do 12º harmônico o que sobra é chiado: no cordão ele viraria uma franja. Duas passadas cortam sem deixar degrau.
        val reach = (period / 24).toInt()
        smooth(folded, softened, count, reach)
        smooth(softened, folded, count, reach)
        var low = Float.MAX_VALUE
        var high = -Float.MAX_VALUE
        for (i in 0 until count) {
            low = min(low, folded[i])
            high = max(high, folded[i])
        }
        // Pelo meio, e não pela média: uma onda de picos para um lado só usaria metade da altura.
        val middle = (low + high) / 2
        for (i in 0 until count) folded[i] -= middle
        return (high - low) / 2
    }

    /** Média de cada amostra com as [reach] de cada lado. */
    private fun smooth(from: FloatArray, to: FloatArray, count: Int, reach: Int) {
        var sum = 0f
        for (i in 0 until min(reach, count)) sum += from[i]
        for (i in 0 until count) {
            if (i + reach < count) sum += from[i + reach]
            if (i - reach > 0) sum -= from[i - reach - 1]
            to[i] = sum / (min(i + reach, count - 1) - max(i - reach, 0) + 1)
        }
    }

    companion object {
        private const val DEFAULT_HZ = 110.0
        private const val LOWEST_HZ = 26.0
        private const val SHIFTS = 48
        private const val FOLDED = 8192

        /** Até onde para trás há som guardado, descontado o trecho que o próprio traço ocupa. */
        private const val REACH = WaveTrace.SIZE - FOLDED - 64.0
        private const val RAW = 0.08f

        /** O quanto o desenho pode mudar por segundo, na média do traço. A altura inteira é 2. */
        private const val HURRY = 2f

        /** Quanto tempo de som entra na média, em segundos: dois ciclos do baixo mais grave, para ele também se cancelar. */
        private const val MEMORY = 0.05
        private const val FORGET = 18f

        /** O menor volume que conta como forte: sem ele, uma música toda baixinha pareceria tão alta quanto as outras. */
        private const val LOUD = 0.26f
        private const val USUAL = 0.85f

        /** De 1,5 ciclo no grave a 7 no agudo: grave é grande, agudo é pequeno, e o olho separa um do outro. */
        fun cycles(hz: Double): Double = 1.5 + 5.5 * (ln(hz / 30.0) / ln(16_000.0 / 30.0)).coerceIn(0.0, 1.0)
    }
}
