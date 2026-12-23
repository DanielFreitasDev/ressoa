package app.ressoa.engine.factory

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.Instrument
import app.ressoa.theory.Pitch
import app.ressoa.theory.mix.TimbreLevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.roundToInt

/**
 * Como a energia da nota [pitch] se reparte pelas faixas de [TimbreLevel], com o peso que a norma BS.1770 dá a cada frequência. É o que
 * permite prever quanto de um som sobra depois do filtro da mesa, sem tocá-lo. Toca pouco mais de meio segundo fora do tempo real.
 */
fun Instrument.color(pitch: Int): DoubleArray {
    val seconds = SIZE.toFloat() / AudioEngine.SAMPLE_RATE
    val sound = play(pitch.toFloat(), 0.8f, seconds, seconds)
    val base = log2(Pitch.midiToHz(pitch.toDouble()))
    val bands = DoubleArray(TimbreLevel.BANDS)
    for (side in 0..1) {
        // A nota nasce do silêncio e só precisa de uma saída macia: a janela não apaga o ataque, que é onde mora o brilho.
        val re = DoubleArray(SIZE) { sound.getOrElse(it * 2 + side) { 0f } * (0.5 + 0.5 * cos(PI * it / SIZE)) }
        val im = DoubleArray(SIZE)
        Fourier.of(SIZE).transform(re, im)
        for (bin in 1 until SIZE / 2) {
            val hz = bin.toDouble() * AudioEngine.SAMPLE_RATE / SIZE
            val band = ((log2(hz) - base) * 2).roundToInt() - TimbreLevel.FIRST_BAND
            if (band in bands.indices) bands[band] += (re[bin] * re[bin] + im[bin] * im[bin]) * weight(2 * PI * bin / SIZE)
        }
    }
    val total = bands.sum()
    return if (total > 0) DoubleArray(bands.size) { bands[it] / total } else bands
}

/** O peso do ouvido em uma frequência, em radianos por amostra: os dois filtros da norma, para 48 kHz. */
private fun weight(w: Double) =
    power(w, 1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585) *
        power(w, 1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621)

private fun power(w: Double, b0: Double, b1: Double, b2: Double, a1: Double, a2: Double): Double {
    val c1 = cos(w)
    val c2 = cos(2 * w)
    val top = b0 * b0 + b1 * b1 + b2 * b2 + 2 * (b0 * b1 + b1 * b2) * c1 + 2 * b0 * b2 * c2
    val under = 1 + a1 * a1 + a2 * a2 + 2 * (a1 + a1 * a2) * c1 + 2 * a2 * c2
    return top / under
}

private const val SIZE = 32_768
