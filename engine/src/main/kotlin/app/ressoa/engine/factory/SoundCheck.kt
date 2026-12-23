package app.ressoa.engine.factory

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.Instrument
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.Patch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * O que se mede em uma nota tocada fora do tempo real, sem reverb, eco nem coro. Serve a qualquer timbre de síntese; leva alguns
 * milissegundos por nota, então chame fora da thread da interface.
 */
class SoundCheck private constructor(
    /** LUFS. Média do que se ouve ou, no som que morre sozinho, os 400 ms mais fortes. */
    val loudness: Float,
    /** Pico verdadeiro, em dBTP. */
    val peakDb: Float,
    /** Deslocamento da onda para um dos lados do zero, em dBFS. */
    val offsetDb: Float,
    /** Centro do espectro, em Hz: metade do que se ouve está de cada lado, contando em oitavas. Alto é brilhante. */
    val center: Float,
    /** Parte da energia em cada faixa, em dB em relação ao total: abaixo de 250 Hz, até 2 kHz, de 2 a 5 kHz e acima de 8 kHz. */
    val low: Float,
    val mid: Float,
    val presence: Float,
    val air: Float,
    /** Segundos até 70% do volume mais alto. */
    val attack: Float,
    /** Segundos do ponto mais forte até cair 40 dB, ou até o fim da medida. */
    val tail: Float,
    /** Distância até a nota pedida. */
    val cents: Float,
    /** Aspereza, de 0 (um seno) a perto de 1: parciais próximos que brigam, pela curva de Plomp e Levelt. */
    val roughness: Float,
    /** Quantos dB um estalo no ataque ou ao soltar passa do agudo que o som já tem. Abaixo de 6 não se ouve. */
    val clickDb: Float,
    private val print: FloatArray,
) {
    /**
     * Quanto dois sons diferem, em dB: a diferença média entre os espectros em terços de oitava no ataque, no corpo, no fim e
     * depois de soltar. Compare medidas da mesma nota. Perto de 0 é o mesmo som; acima de 15, outro instrumento.
     */
    fun distance(other: SoundCheck): Float {
        var sum = 0.0
        var count = 0
        for (i in print.indices) {
            if (max(print[i], other.print[i]) <= PRINT_FLOOR) continue
            sum += (print[i] - other.print[i]).toDouble().pow(2)
            count++
        }
        return if (count == 0) 0f else sqrt(sum / count).toFloat()
    }

    companion object {
        /** Toca [note] por [held] segundos e mede. [sustains] diz se o som continua com a tecla presa, sem cair muito. */
        fun of(patch: Patch, note: Float, sustains: Boolean = true, held: Float = 1f, velocity: Float = 0.8f): SoundCheck {
            val instrument = Instrument.synth(patch)
            try {
                return of(instrument.play(note, velocity, held, held + AFTER), note, sustains, held)
            } finally {
                instrument.retire()
            }
        }

        /** Mede [sound], intercalado a 48 kHz, com uma nota que começa em zero e é solta em [held] segundos. */
        fun of(sound: FloatArray, note: Float, sustains: Boolean, held: Float): SoundCheck {
            require(sound.size >= 2 * FRAME) { "som curto demais para medir" }
            val released = min((held * RATE).toInt(), sound.size / 2)
            val (loudness, peak) = volume(sound, released, sustains)
            val spectra = Spectra(sound, released)
            val levels = levels(sound)
            val top = levels.max()
            val peakAt = levels.indexOfFirst { it >= 0.98f * top }
            val gone = (peakAt until levels.size).firstOrNull { levels[it] < 0.01f * top } ?: levels.size
            val long = LongSpectrum(sound, DesignSound.midiHz(note.toDouble()))
            return SoundCheck(
                loudness, peak, offset(sound, released), spectra.center(),
                spectra.share(0.0, 250.0), spectra.share(250.0, 2_000.0), spectra.share(2_000.0, 5_000.0), spectra.share(8_000.0, 24_000.0),
                attack = levels.indexOfFirst { it >= 0.7f * top } * LEVEL_FRAMES / RATE.toFloat(),
                tail = (gone - peakAt) * LEVEL_FRAMES / RATE.toFloat(),
                cents = long.cents(), roughness = long.roughness(), clickDb = click(sound, released), print = spectra.print(),
            )
        }

        private const val RATE = AudioEngine.SAMPLE_RATE
        private const val AFTER = 0.35f
        private const val FRAME = 4096
        private const val HOP = FRAME / 2
        private const val LEVEL_FRAMES = 480
        private const val PRINT_FLOOR = -45f
        private const val BANDS = 25  // terços de oitava, de 50 Hz a 12,8 kHz
        private const val FIRST_BAND = 50.0

        private fun db(power: Double) = (10 * log10(max(power, 1e-12))).toFloat()

        private fun volume(sound: FloatArray, released: Int, sustains: Boolean): Pair<Float, Float> = LoudnessMeter().use { meter ->
            val hop = RATE / 10
            var loudest = -100f
            var held = -100f
            var at = 0
            while (at < sound.size / 2) {
                val frames = min(hop, sound.size / 2 - at)
                meter.add(sound, at, frames)
                at += frames
                val now = meter.read()
                loudest = max(loudest, now.momentary)
                if (at <= released) held = now.integrated
            }
            (if (sustains) held else loudest) to meter.read().truePeakDb
        }

        private fun levels(sound: FloatArray) = FloatArray(sound.size / 2 / LEVEL_FRAMES) { block ->
            var sum = 0f
            for (i in block * LEVEL_FRAMES * 2 until (block + 1) * LEVEL_FRAMES * 2) sum += sound[i] * sound[i]
            sqrt(sum / LEVEL_FRAMES)
        }

        private fun offset(sound: FloatArray, released: Int): Float {
            var left = 0.0
            var right = 0.0
            for (i in 0 until released) {
                // A janela impede que um ciclo cortado no meio pareça um deslocamento.
                val w = (1 - cos(2 * PI * i / released)) / released
                left += sound[i * 2] * w
                right += sound[i * 2 + 1] * w
            }
            return 2 * db(max(abs(left), abs(right)))
        }

        /** Um estalo é um pulso curto que passa dos 8 kHz: compara os primeiros milissegundos do evento com os vizinhos. */
        private fun click(sound: FloatArray, released: Int): Float {
            val block = RATE / 1000
            val high = FloatArray(sound.size / 2 / block)
            for (side in 0..1) {
                val filters = Array(2) { HighPass(8_000.0) }
                for (i in 0 until high.size * block) {
                    val y = filters[1].tick(filters[0].tick(sound[i * 2 + side].toDouble()))
                    high[i / block] += (y * y / block).toFloat()
                }
            }
            fun loudest(from: Int, to: Int) = (from.coerceAtLeast(0) until to.coerceAtMost(high.size)).maxOfOrNull { high[it] } ?: 0f
            val end = released / block
            val attack = loudest(0, 4) / max(loudest(4, 60), INAUDIBLE)
            val release = if (end < high.size) loudest(end - 1, end + 9) / max(loudest(end - 60, end - 2), INAUDIBLE) else 0f
            return max(0f, db(max(attack, release).toDouble()))
        }

        private const val INAUDIBLE = 3e-8f  // -75 dBFS
    }

    /** Espectros curtos ao longo da nota. Os dois lados entram juntos, um na parte real e outro na imaginária. */
    private class Spectra(sound: FloatArray, private val released: Int) {
        private val count = (sound.size / 2 - FRAME) / HOP + 1
        private val bands = Array(count) { DoubleArray(BANDS) }

        /** Onde a energia de cada faixa está de verdade, em oitavas: sem isto, o centro andaria aos saltos de um terço de oitava. */
        private val place = DoubleArray(BANDS)
        private val power = DoubleArray(FRAME / 2)

        init {
            val fourier = Fourier.of(FRAME)
            val re = DoubleArray(FRAME)
            val im = DoubleArray(FRAME)
            for (f in 0 until count) {
                for (i in 0 until FRAME) {
                    val w = HANN[i] / (FRAME / 2)
                    re[i] = sound[(f * HOP + i) * 2] * w
                    im[i] = sound[(f * HOP + i) * 2 + 1] * w
                }
                fourier.transform(re, im)
                for (k in 1 until FRAME / 2) {
                    val m = FRAME - k
                    val p = (re[k] * re[k] + im[k] * im[k] + re[m] * re[m] + im[m] * im[m]) / 2
                    if (f * HOP < released) power[k] += p
                    val band = BAND_OF[k]
                    if (band < 0) continue
                    bands[f][band] += p
                    if (f * HOP < released) place[band] += p * OCTAVE_OF[k]
                }
            }
        }

        fun share(from: Double, to: Double): Float {
            val total = power.sum()
            val part = (1 until FRAME / 2).sumOf { k -> if (k * BIN in from..to) power[k] else 0.0 }
            return db(part / max(total, 1e-20))
        }

        fun center(): Float {
            val held = DoubleArray(BANDS) { b -> (0 until count).sumOf { f -> if (f * HOP < released) bands[f][b] else 0.0 } }
            var sum = 0.0
            var total = 0.0
            for (b in held.indices) {
                if (held[b] <= 0) continue
                sum += sqrt(held[b]) * place[b] / held[b]
                total += sqrt(held[b])
            }
            return if (total > 0) 2.0.pow(sum / total).toFloat() else FIRST_BAND.toFloat()
        }

        fun print(): FloatArray {
            fun slice(from: Double, to: Double): DoubleArray {
                val frames = (0 until count).filter { (it + 1) * HOP / RATE.toDouble() in from..to }
                    .ifEmpty { listOf(((from * RATE / HOP).toInt()).coerceIn(0, count - 1)) }
                return DoubleArray(BANDS) { b -> frames.sumOf { bands[it][b] } / frames.size }
            }
            val end = released / RATE.toDouble()
            val slices = listOf(slice(0.0, 0.1), slice(0.2, 0.45), slice(end - 0.4, end - 0.05), slice(end + 0.1, end + 0.3))
            val top = max(slices.maxOf { it.max() }, 1e-12)
            return FloatArray(slices.size * BANDS) { max(PRINT_FLOOR, db(slices[it / BANDS][it % BANDS] / top)) }
        }

        private companion object {
            const val BIN = RATE / FRAME.toDouble()
            val HANN = DoubleArray(FRAME) { 0.5 - 0.5 * cos(2 * PI * it / FRAME) }
            val OCTAVE_OF = DoubleArray(FRAME / 2) { k -> log2(max(k, 1) * BIN) }
            val BAND_OF = IntArray(FRAME / 2) { k ->
                if (k == 0) -1 else (3 * log2(k * BIN / FIRST_BAND)).roundToInt().let { if (it in 0 until BANDS) it else -1 }
            }
        }
    }

    /** Um espectro só, longo o bastante para separar parciais vizinhos. */
    private class LongSpectrum(sound: FloatArray, private val hz: Double) {
        private val power: DoubleArray

        init {
            val skip = min(RATE / 20, sound.size / 2 / 8)
            val n = min(SIZE, sound.size / 2 - skip)
            val re = DoubleArray(SIZE)
            val im = DoubleArray(SIZE)
            for (i in 0 until n) {
                val w = (0.5 - 0.5 * cos(2 * PI * i / n)) * 4 / n
                re[i] = sound[(skip + i) * 2] * w
                im[i] = sound[(skip + i) * 2 + 1] * w
            }
            Fourier.of(SIZE).transform(re, im)
            power = DoubleArray(SIZE / 2) { k ->
                val mirror = (SIZE - k) % SIZE
                if (k == 0) 0.0 else (re[k] * re[k] + im[k] * im[k] + re[mirror] * re[mirror] + im[mirror] * im[mirror]) / 4
            }
        }

        /** O centro de cada harmônico, pesado pela força dele. */
        fun cents(): Float {
            var sum = 0.0
            var weight = 0.0
            for (n in 1..8) {
                val f = hz * n
                if (f > 6_000) break
                val reach = max(3.0, f * 0.04 / BIN)  // 70 cents: cabe um vibrato, sem encostar no harmônico vizinho
                val from = (f / BIN - reach).roundToInt().coerceAtLeast(1)
                val to = (f / BIN + reach).roundToInt()
                var energy = 0.0
                var moment = 0.0
                for (k in from..to) {
                    energy += power[k]
                    moment += power[k] * k
                }
                if (energy <= 0) continue
                sum += energy * 1200 * log2(moment / energy * BIN / f)
                weight += energy
            }
            return if (weight > 0) (sum / weight).toFloat() else 0f
        }

        fun roughness(): Float {
            val floor = power.max() * 1e-5
            val last = (12_000 / BIN).toInt()
            val peaks = (2 until last).filter { power[it] > floor && power[it] >= power[it - 1] && power[it] > power[it + 1] }
                .sortedByDescending { power[it] }.take(MOST_PEAKS)
            var clash = 0.0
            for (i in peaks.indices) {
                for (j in 0 until i) {
                    val a = min(peaks[i], peaks[j]) * BIN
                    val b = max(peaks[i], peaks[j]) * BIN
                    // Sethares, "Local consonance": as constantes descrevem a curva de Plomp e Levelt.
                    val x = (b - a) * 0.24 / (0.0207 * a + 18.96)
                    clash += sqrt(power[peaks[i]] * power[peaks[j]]) * 5.0 * (exp(-3.51 * x) - exp(-5.75 * x))
                }
            }
            return (clash / max(peaks.sumOf { power[it] }, 1e-12)).toFloat()
        }

        private companion object {
            const val SIZE = 32_768
            const val BIN = RATE / SIZE.toDouble()
            const val MOST_PEAKS = 24
        }
    }

    /** Filtro de segunda ordem que tira o grave, com ressonância de Butterworth. */
    private class HighPass(hz: Double) {
        private val w = 2 * PI * hz / RATE
        private val alpha = sin(w) / sqrt(2.0)
        private val b0 = (1 + cos(w)) / 2 / (1 + alpha)
        private val a1 = -2 * cos(w) / (1 + alpha)
        private val a2 = (1 - alpha) / (1 + alpha)
        private var z1 = 0.0
        private var z2 = 0.0

        fun tick(x: Double): Double {
            val y = b0 * x + z1
            z1 = -2 * b0 * x - a1 * y + z2
            z2 = b0 * x - a2 * y
            return y
        }
    }
}
