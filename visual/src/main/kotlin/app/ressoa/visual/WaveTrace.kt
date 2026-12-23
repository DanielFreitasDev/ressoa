package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Dois terços de segundo do áudio ouvido, montado quadro a quadro: a janela de [SoundFrame] não cabe dois ciclos de 20 Hz.
 *
 * Também acha onde um ciclo começa, para a onda ficar parada na tela como em um osciloscópio de verdade.
 */
class WaveTrace {
    val left = FloatArray(SIZE)
    val right = FloatArray(SIZE)

    /** Número da próxima amostra a chegar. Os outros instantes desta classe contam na mesma régua. */
    var end = 0L
        private set

    /** Quantas amostras chegaram no último [push]. */
    var fresh = 0
        private set

    fun push(frame: SoundFrame) {
        val now = (frame.seconds * AudioEngine.SAMPLE_RATE).roundToLong()
        fresh = if (now - end in 0L..SoundFrame.WAVE_SIZE.toLong()) (now - end).toInt() else SoundFrame.WAVE_SIZE
        if (now - end !in 0L..SoundFrame.WAVE_SIZE.toLong()) {
            left.fill(0f)
            right.fill(0f)
        }
        for (i in 0 until fresh) {
            val at = index(now - fresh + i)
            left[at] = frame.waveLeft[SoundFrame.WAVE_SIZE - fresh + i]
            right[at] = frame.waveRight[SoundFrame.WAVE_SIZE - fresh + i]
        }
        end = now
    }

    /**
     * Instante do último ciclo de [hz] que começou pelo menos [span] amostras atrás: a onda fundamental cruza o zero subindo.
     *
     * Mede a fase da fundamental em vários ciclos em vez de procurar o cruzamento na onda: assim o ponto não treme com ruído nem com
     * harmônicos, e vale até quando um ciclo tem quatro amostras.
     *
     * [wave] é [left], [right] ou outra trilha de [SIZE] amostras na mesma régua. Ondas lentas demais para caber não travam: correm.
     */
    fun cycleStart(wave: FloatArray, hz: Double, span: Double): Double {
        val period = AudioEngine.SAMPLE_RATE / hz
        if (period + span > SIZE - 64) return end - span
        val cycles = max(1.0, floor(min(LOCK_MAX, max(LOCK_MIN, period * 2)) / period))
        val count = min((cycles * period).toInt(), SIZE - 1)
        val step = 2 * PI / period
        val turnCos = cos(step)
        val turnSin = sin(step)
        var c = 1.0
        var s = 0.0
        var inPhase = 0.0
        var quadrature = 0.0
        // Anda para trás a partir da última amostra, girando o par seno e cosseno em vez de recalculá-lo.
        for (i in 1..count) {
            val nc = c * turnCos - s * turnSin
            s = s * turnCos + c * turnSin
            c = nc
            val x = wave[index(end - i)]
            inPhase -= x * s
            quadrature += x * c
        }
        // x(t) ≈ sen(ω·t + fase), com t = 0 em `end`.
        val phase = atan2(quadrature, inPhase)
        val zero = -phase / step
        return end + zero - ceil((zero + span) / period) * period
    }

    /**
     * Entre o ciclo de [start] e os anteriores, o que mais se parece com [shown], o desenho do quadro passado.
     *
     * Num acorde a soma só se repete depois de vários ciclos da nota mais grave. Pegar sempre o último mostraria um trecho diferente a
     * cada quadro, e a onda viraria um borrão.
     */
    fun steady(wave: FloatArray, start: Double, hz: Double, span: Double, shown: FloatArray): Double {
        val period = AudioEngine.SAMPLE_RATE / hz
        var best = start
        var least = Float.MAX_VALUE
        for (k in 0 until CANDIDATES) {
            val from = start - k * period
            if (end - from > SIZE - 64) break
            var apart = 0f
            for (i in shown.indices) apart += abs(wave[index((from + span * i / shown.size).toLong())] - shown[i])
            // O empate fica com o mais recente.
            if (apart < least * 0.97f - 1e-4f) {
                least = apart
                best = from
            }
        }
        for (i in shown.indices) shown[i] = wave[index((best + span * i / shown.size).toLong())]
        return best
    }

    /** Valor da onda no instante [at], com o traço reconstruído entre as amostras. [step] é a distância até o ponto vizinho do desenho. */
    fun at(wave: FloatArray, at: Double, step: Double): Float {
        if (step > 2.0) return average(wave, at - step / 2, at + step / 2)
        val base = floor(at).toLong()
        val f = at - base
        if (f < 1e-6) return wave[index(base)]
        // Soma de senos cardinais: no agudo, ligar as amostras com retas mostraria uma onda que não existe.
        val s = sin(PI * f) / PI
        var sum = 0.0
        for (k in -TAPS + 1..TAPS) {
            val at = base + k
            if (at >= end) break
            val x = f - k
            val near = 1 - (x / TAPS) * (x / TAPS)
            sum += wave[index(at)] * (if (k and 1 == 0) s else -s) / x * near * near
        }
        return sum.toFloat()
    }

    private fun average(wave: FloatArray, from: Double, to: Double): Float {
        val a = floor(from).toLong()
        val b = floor(to).toLong()
        var sum = 0.0
        for (i in a..b) {
            val weight = min(i + 1.0, to) - max(i.toDouble(), from)
            sum += wave[index(min(i, end - 1))] * weight
        }
        return (sum / (to - from)).toFloat()
    }

    /** Verdade quando os dois lados tocam coisas diferentes o bastante para merecerem um traço cada um. */
    fun isStereo(count: Int = 2048): Boolean {
        var apart = 0f
        var total = 1e-6f
        for (i in 1..count) {
            val k = index(end - i)
            apart += abs(left[k] - right[k])
            total += abs(left[k]) + abs(right[k])
        }
        return apart / total > 0.12f
    }

    companion object {
        /** Tamanho de [left] e [right], que dão a volta: use [index] para achar a posição de uma amostra. */
        const val SIZE = 1 shl 15
        private const val TAPS = 12
        private const val CANDIDATES = 12
        private const val LOCK_MIN = 1024.0
        private const val LOCK_MAX = 6144.0

        fun index(sample: Long): Int = (sample and (SIZE - 1).toLong()).toInt()
    }
}
