package app.ressoa.engine.toys

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.ToneParam
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * A figura de uma brincadeira: o próprio som, em uma grade de [COLUMNS] instantes por [BANDS] faixas de altura.
 * Cada valor vai de 0 (silêncio) a 1 (o ponto mais forte). As faixas têm um terço de oitava, de 40 Hz a 10 kHz, e a
 * faixa 0 é a mais grave.
 */
class ToyPortrait(val values: FloatArray, /** Duração do trecho retratado. */ val seconds: Float) {
    operator fun get(column: Int, band: Int): Float = values[column * BANDS + band]

    companion object {
        const val COLUMNS = 40
        const val BANDS = 24
        const val LOW_HZ = 40.0

        /** Faixas mostradas, em decibéis abaixo do ponto mais forte. */
        private const val RANGE_DB = 42f

        /** O retrato escolhe, entre as posições possíveis neste tanto a mais de som, a que tem mais acontecimentos. */
        private const val EXTRA = 1.1

        /** Um trecho mais longo que isto é tocado mais depressa, sem mudar as alturas: a figura é a mesma e sai em menos tempo. */
        private const val PLAYED_SECONDS = 0.8f

        /** Com muitas camadas o motor demora mais: segundos de uma camada só que cabem no orçamento do retrato. */
        private const val PLAYED_LAYERS = 3.6f

        private val RATES = intArrayOf(
            ToneParam.VIB_RATE, ToneParam.VIB2_RATE, ToneParam.TREM_RATE, ToneParam.TREM2_RATE,
            ToneParam.FILTER_LFO_RATE, ToneParam.STEP_RATE, ToneParam.STEP_RATE_END,
        )
        private val TIMES = intArrayOf(
            ToneParam.SWEEP_TIME, ToneParam.PITCH_ENV_TIME, ToneParam.STEP_RATE_TIME, ToneParam.STEP_DELAY, ToneParam.STEP_REST,
            ToneParam.ENV_ATTACK, ToneParam.ENV_HOLD, ToneParam.ENV_DECAY, ToneParam.FILTER_ENV_TIME, ToneParam.STEP_GLIDE,
        )

        private fun faster(layer: Map<Int, Float>, speed: Float) = layer.mapValues { (id, value) ->
            when (id) {
                in RATES -> value * speed
                in TIMES -> value / speed
                else -> value
            }
        }

        /**
         * Toca a brincadeira em um motor só dela, fora do tempo real, e desenha o trecho mais característico.
         * Leva poucos milissegundos; chame fora da thread da interface e guarde o resultado.
         */
        fun of(toy: Toy): ToyPortrait {
            val speed = max(1f, toy.portraitSeconds / min(PLAYED_SECONDS, PLAYED_LAYERS / toy.layers.size))
            val column = toy.portraitSeconds.toDouble() / speed / COLUMNS
            val columns = (COLUMNS * EXTRA).toInt()
            val frames = ((columns * column + SpectrumFrame.SECONDS) * AudioEngine.SAMPLE_RATE).toInt()
            val sound = AudioEngine().use { engine ->
                engine.setEco(true)
                engine.setToneRamp(Toys.RAMP_SECONDS)
                engine.loadScene(toy.layers.map { faster(it, speed) })
                engine.playTone(true)
                engine.render(frames)
            }
            val mono = FloatArray(frames) { (sound[it * 2] + sound[it * 2 + 1]) * 0.5f }
            val energy = spectrogram(mono, columns, column)
            val from = mostEventful(energy, columns)
            val picture = energy.copyOfRange(from * BANDS, (from + COLUMNS) * BANDS)
            val top = max(picture.max(), 1e-12f)
            for (i in picture.indices) picture[i] = (1f + 10f * log10(picture[i] / top + 1e-9f) / RANGE_DB).coerceIn(0f, 1f)
            return ToyPortrait(picture, toy.portraitSeconds)
        }

        /** Energia por coluna e faixa. Uma coluna longa olha mais de um instante e fica com o mais forte: nenhuma batida se perde. */
        private fun spectrogram(sound: FloatArray, columns: Int, seconds: Double): FloatArray {
            val frame = SpectrumFrame(sound)
            val looks = ceil(seconds / SpectrumFrame.STEP).toInt().coerceAtLeast(1)
            val out = FloatArray(columns * BANDS)
            for (c in 0 until columns) {
                for (k in 0 until looks) {
                    frame.read(((c + k.toDouble() / looks) * seconds * AudioEngine.SAMPLE_RATE).toInt())
                    for (b in 0 until BANDS) out[c * BANDS + b] = max(out[c * BANDS + b], frame.bands[b])
                }
            }
            return out
        }

        /** Primeira coluna da janela em que a energia mais muda de um instante para o outro. */
        private fun mostEventful(energy: FloatArray, columns: Int): Int {
            val change = DoubleArray(columns)
            for (c in 0 until columns) {
                for (b in 0 until BANDS) {
                    val before = if (c == 0) 0f else energy[(c - 1) * BANDS + b]
                    change[c] += max(0.0, energy[c * BANDS + b].toDouble().pow(0.25) - before.toDouble().pow(0.25))
                }
            }
            // O que acontece no começo do quadro pesa mais: a figura abre com a batida, e não com o silêncio antes dela.
            return (0..columns - COLUMNS).maxBy { at -> (0 until COLUMNS).sumOf { change[at + it] * (1.6 - it.toDouble() / COLUMNS) } }
        }
    }
}

/**
 * Energia de um instante em cada faixa. Os graves pedem uma janela longa para separar as alturas e os agudos, uma curta
 * para separar as batidas: por isso são duas transformadas, a grave sobre o som com um oitavo das amostras.
 */
private class SpectrumFrame(private val sound: FloatArray) {
    val bands = FloatArray(ToyPortrait.BANDS)
    private val slow = FloatArray(sound.size / SLOWER) { i ->
        var sum = 0f
        for (k in 0 until SLOWER) sum += sound[i * SLOWER + k]
        sum / SLOWER
    }
    private val lowPower = FloatArray(LOW_SIZE / 2)
    private val highPower = FloatArray(HIGH_SIZE / 2)

    fun read(at: Int) {
        low.power(slow, at / SLOWER, lowPower)
        high.power(sound, at + (LOW_SIZE * SLOWER - HIGH_SIZE) / 2, highPower)
        for (b in bands.indices) {
            val from = EDGES[b]
            val to = EDGES[b + 1]
            val power = if (from < SPLIT_HZ) {
                average(lowPower, from / LOW_BIN, to / LOW_BIN)
            } else {
                average(highPower, from / HIGH_BIN, to / HIGH_BIN)
            }
            // Um terço de oitava é mais largo no agudo: a média vezes a largura é a energia que o ouvido junta.
            bands[b] = power * ((to - from) / ToyPortrait.LOW_HZ).toFloat()
        }
    }

    /** Média de [power] entre duas posições fracionárias. */
    private fun average(power: FloatArray, from: Double, to: Double): Float {
        var sum = 0.0
        var i = from.toInt()
        while (i < to && i < power.size) {
            sum += power[i] * (min(to, i + 1.0) - max(from, i.toDouble()))
            i++
        }
        return (sum / (to - from)).toFloat()
    }

    companion object {
        private const val SLOWER = 8
        private const val LOW_SIZE = 512
        private const val HIGH_SIZE = 1024
        private val EDGES = DoubleArray(ToyPortrait.BANDS + 1) { ToyPortrait.LOW_HZ * 2.0.pow(it / 3.0) }
        private const val SPLIT_HZ = 600.0
        private const val LOW_BIN = AudioEngine.SAMPLE_RATE.toDouble() / SLOWER / LOW_SIZE
        private const val HIGH_BIN = AudioEngine.SAMPLE_RATE.toDouble() / HIGH_SIZE

        /** Som que um instante precisa ter pela frente. */
        const val SECONDS = LOW_SIZE * SLOWER / AudioEngine.SAMPLE_RATE.toDouble()

        /** Espaço máximo entre dois instantes, para não pular uma batida curta. */
        const val STEP = 0.04

        private val low = PowerSpectrum(LOW_SIZE)
        private val high = PowerSpectrum(HIGH_SIZE)
    }
}

/** Espectro de potência com janela de Hann, por transformada rápida de Fourier de tamanho [size] (potência de 2). */
private class PowerSpectrum(private val size: Int) {
    private val window = FloatArray(size) { (0.5 - 0.5 * cos(2 * PI * it / size)).toFloat() * 4f / size }
    private val cosine = FloatArray(size / 2) { cos(2 * PI * it / size).toFloat() }
    private val sine = FloatArray(size / 2) { -sin(2 * PI * it / size).toFloat() }
    private val order = IntArray(size) { Integer.reverse(it) ushr (Integer.numberOfLeadingZeros(size) + 1) }

    /** Lê [size] amostras a partir de [at] e escreve a potência de cada linha até a metade da taxa. Fora do som é silêncio. */
    fun power(sound: FloatArray, at: Int, out: FloatArray) {
        val re = FloatArray(size)
        val im = FloatArray(size)
        for (i in 0 until size) re[order[i]] = if (at + i < sound.size) sound[at + i] * window[i] else 0f
        var half = 1
        while (half < size) {
            val turn = size / (2 * half)
            for (start in 0 until size step 2 * half) {
                for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val c = cosine[k * turn]
                    val s = sine[k * turn]
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
            }
            half *= 2
        }
        for (i in out.indices) out[i] = re[i] * re[i] + im[i] * im[i]
    }
}
