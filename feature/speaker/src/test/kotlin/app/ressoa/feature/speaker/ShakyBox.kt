package app.ressoa.feature.speaker

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random
import kotlin.random.asJavaRandom

/** Uma ressonância: uma massa presa em uma mola, empurrada pelo som. */
internal class Resonance(val hz: Double, val q: Double, val strength: Double = 1.0)

/**
 * Uma caixinha simulada com um celular em cima. Resolve o movimento de cada ressonância no tempo, amostra por amostra do som, e devolve
 * o que um acelerômetro de celular contaria: poucas leituras por segundo, em instantes tortos, com ruído, degraus e gravidade.
 */
internal class ShakyBox(
    private val resonances: List<Resonance>,
    private val rate: Double = 200.0,
    /** Desvio do ruído de cada eixo, em m/s². */
    private val noise: Double = 0.02,
    /** Quanto cada leitura se adianta ou atrasa, como parte do intervalo. */
    private val jitter: Double = 0.05,
    /** Parte das leituras que não chega. */
    private val lost: Double = 0.01,
    /** Aceleração, em m/s², que o som no volume cheio provoca no pico. */
    private val push: Double = 1.5,
    /** Atraso do Bluetooth que o Android não conta, em segundos. */
    private val late: Double = 0.0,
    /** O celular escorrega nestes instantes, em segundos, e assenta torto. */
    private val slips: List<Double> = emptyList(),
    /** O filtro que o sensor aplica antes de entregar, em Hz. 0 não filtra. */
    private val sensorCut: Double = 0.0,
    seed: Int = 1,
) {
    private val random = Random(seed)
    private val gauss = random.asJavaRandom()

    /** [sound] tem [soundRate] amostras por segundo e começa no instante zero. */
    fun feel(sound: FloatArray, soundRate: Int): TremorTrack {
        val dt = 1.0 / soundRate
        val moves = resonances.map { move(it, sound, dt) }
        val cut = if (sensorCut > 0) 1 - exp(-2 * PI * sensorCut * dt) else 1.0
        var state = 0.0
        val shake = DoubleArray(sound.size) { i ->
            state += cut * (moves.sumOf { it[i] } - state)
            state
        }

        val time = ArrayList<Double>()
        val axes = List(3) { ArrayList<Float>() }
        // O tremor é mais forte para cima e para baixo, mas aparece um pouco nos três eixos.
        val lean = doubleArrayOf(0.25, 0.15, 0.95)
        for (k in 0 until (sound.size * dt * rate).toInt()) {
            val at = (k + jitter * (random.nextDouble() - 0.5)) / rate
            if (at < 0 || random.nextDouble() < lost) continue
            val a = shake.getOrElse(((at - late) * soundRate).roundToInt()) { 0.0 }
            // Cada escorregão inclina o celular uns 4 graus e sacode por um terço de segundo.
            val tilt = slips.sumOf { s -> ((at - s) / 0.3).coerceIn(0.0, 1.0) } * 0.07
            val jolt = slips.sumOf { s -> if (at - s in 0.0..0.35) 2.5 * sin(2 * PI * 7 * (at - s)) * (1 - (at - s) / 0.35) else 0.0 }
            val gravity = doubleArrayOf(9.81 * sin(tilt), 0.12, 9.81 * cos(tilt))
            time += at
            for (axis in 0..2) {
                val v = gravity[axis] + a * lean[axis] + jolt * (if (axis == 0) 1.0 else 0.4) + noise * gauss.nextGaussian()
                axes[axis] += ((v / LSB).roundToInt() * LSB).toFloat()
            }
        }
        return TremorTrack(time.toDoubleArray(), axes[0].toFloatArray(), axes[1].toFloatArray(), axes[2].toFloatArray())
    }

    /**
     * Aceleração da massa. A integração é a trapezoidal, com a frequência compensada: a conta simples de Euler empurrava o pico 1,6% para
     * cima em 170 Hz, e o erro parecia ser do app.
     */
    private fun move(r: Resonance, sound: FloatArray, dt: Double): DoubleArray {
        val g = tan(PI * r.hz * dt)
        val loss = 1 / r.q
        val gain = push * r.strength / r.q
        var first = 0.0
        var second = 0.0
        return DoubleArray(sound.size) { i ->
            val push = (gain * sound[i] - (g + loss) * first - second) / (1 + g * (g + loss))
            val speed = g * push + first
            val place = g * speed + second
            first = g * push + speed
            second = g * speed + place
            push
        }
    }

    private companion object {
        /** O menor degrau de um acelerômetro de 16 bits em ±8 g. */
        const val LSB = 0.0024
    }
}

/** A varredura como o motor a toca: rampa de 4 segundos no começo e, abaixo do limite dado, a proteção. */
internal class IdealSweep(private val sweep: SweepPlan) {
    fun drive(at: Double, guard: Double = 0.0): Float {
        val ramp = (at / 4).coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
        val hz = sweep.hz(at)
        val cut = if (hz < guard) maxOf((hz / guard) * (hz / guard), 0.063) else 1.0
        return (0.8 * ramp * cut).toFloat()
    }

    fun sound(guard: Double = 0.0) = FloatArray((sweep.total * RATE).toInt()) {
        val at = it / RATE.toDouble()
        (drive(at, guard) * sin(2 * PI * sweep.cycles(at))).toFloat()
    }

    companion object {
        const val RATE = 4_800
    }
}
