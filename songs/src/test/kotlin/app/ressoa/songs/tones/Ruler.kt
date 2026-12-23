package app.ressoa.songs.tones

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.LoudnessMeter
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Medidas de um toque, para conferir sem ouvir. O som é sempre estéreo intercalado a 48 kHz. */
object Ruler {
    const val RATE = AudioEngine.SAMPLE_RATE

    /** Abaixo disto um alto-falante de celular quase não responde. */
    const val PHONE_LOW = 400.0

    fun db(amplitude: Double): Double = 20 * log10(max(amplitude, 1e-9))
    fun hz(midi: Double): Double = 440 * 2.0.pow((midi - 69) / 12)

    /**
     * Quanto a emenda salta, em dBFS. O próximo quadro de um som contínuo está perto de onde os três últimos apontam; o salto é o
     * erro dessa previsão na volta, descontado o maior erro dos 5 ms vizinhos, que é o próprio som.
     */
    fun jump(sound: FloatArray): Double = (0..1).maxOf { side ->
        val frames = sound.size / 2
        fun at(i: Int) = sound[(i.mod(frames)) * 2 + side].toDouble()
        fun miss(i: Int) = abs(at(i) - 3 * at(i - 1) + 3 * at(i - 2) - at(i - 3))
        val seam = (0..2).maxOf(::miss)
        val around = ((-NEAR until 0) + (3 until NEAR)).maxOf(::miss)
        db(max(seam - around, 0.0))
    }

    /** Diferença de nível entre os 10 ms de cada lado da emenda, em dB. */
    fun step(sound: FloatArray): Double {
        val n = RATE / 100
        return db(rms(sound, 0, n)) - db(rms(sound, sound.size / 2 - n, sound.size / 2))
    }

    fun rms(sound: FloatArray, from: Int, to: Int): Double =
        sqrt((from * 2 until to * 2).sumOf { sound[it].toDouble() * sound[it] } / ((to - from) * 2))

    fun peak(sound: FloatArray, from: Int = 0, to: Int = sound.size / 2): Double =
        db((from * 2 until to * 2).maxOfOrNull { abs(sound[it].toDouble()) } ?: 0.0)

    /** O que passa por um alto-falante de celular: corta-graves de quarta ordem em [PHONE_LOW]. */
    fun phone(sound: FloatArray): FloatArray {
        val out = sound.copyOf()
        for (side in 0..1) for (q in doubleArrayOf(0.5412, 1.3066)) {
            val g = tan(PI * PHONE_LOW / RATE)
            val a1 = 1 / (1 + g * (g + 1 / q))
            var s1 = 0.0
            var s2 = 0.0
            for (i in side until out.size step 2) {
                val x = out[i].toDouble()
                val band = a1 * s1 + g * a1 * (x - s2)
                val low = s2 + g * band
                s1 = 2 * band - s1
                s2 = 2 * low - s2
                out[i] = (x - band / q - low).toFloat()
            }
        }
        return out
    }

    /** Volume integrado de um trecho; o de um som curto é o do momento mais forte. */
    fun lufs(sound: FloatArray, from: Double = 0.0, to: Double = sound.size / 2.0 / RATE): Double {
        val part = sound.copyOfRange((from * RATE).toInt() * 2, minOf((to * RATE).toInt() * 2, sound.size))
        val hop = RATE / 10
        val padded = part.copyOf(part.size + hop * 8)
        return LoudnessMeter().use { meter ->
            val loudest = (0 until padded.size / 2 / hop).maxOf { at ->
                meter.add(padded, at * hop, hop)
                if (at < 3) -70f else meter.read().momentary
            }
            (if (part.size / 2 < RATE * 2) loudest else meter.read().integrated).toDouble()
        }
    }

    /**
     * Quanto da energia que soa logo depois de cada ataque da melodia é da própria melodia: a fundamental e os dois harmônicos seguintes
     * das notas dela que soam ali. É o que diz se ela aparece por cima do acompanhamento. [sound] começa [lead] quadros antes da
     * primeira nota.
     */
    fun clarity(song: Song, sound: FloatArray, lead: Int): List<Double> {
        val time = TempoMap(song)
        val melody = song.track(Role.MELODY)!!
        val bend = melody.automation.firstOrNull { it.target == AutomationTarget.PITCH_SEMITONES }
        return melody.notes.map { note ->
            val start = time.seconds(note.start)
            val seconds = (time.seconds(note.end) - start).coerceIn(0.05, 0.16)
            val from = ((start + 0.012) * RATE).toInt() + lead
            val mono = DoubleArray((seconds * RATE).toInt()) { i ->
                val at = (from + i) * 2
                val window = 0.5 - 0.5 * cos(2 * PI * i / (seconds * RATE))
                if (at + 1 < sound.size) (sound[at] + sound[at + 1]) / 2.0 * window else 0.0
            }
            // A nota que escorrega leva a régua junto: a fase anda pela altura de cada instante, que o motor segue com um atraso.
            val moved = FloatArray(mono.size) { i -> bend?.at(time.tick(start + 0.012 - LAG + i.toDouble() / RATE).toInt()) ?: 0f }
            val last = time.tick(start + seconds)
            val sounding = melody.notes.filter { it.start < last && it.end > note.start }.map { it.pitch }.distinct()
            val own = sounding.sumOf { pitch ->
                val turns = DoubleArray(mono.size)
                for (i in 1 until turns.size) turns[i] = turns[i - 1] + hz(pitch + moved[i].toDouble()) / RATE
                (1..3).sumOf { k -> power(mono, turns, k, SLACK * k * hz(pitch.toDouble())) }
            }
            (own / max(mono.sumOf { it * it }, 1e-12)).coerceAtMost(1.0)
        }
    }

    /**
     * Energia de [x] até [width] Hz para cada lado do harmônico [k] de uma fase dada em voltas. O harmônico desce para zero e só
     * então é medido raia por raia, em blocos curtos, porque o que interessa ficou lento.
     */
    private fun power(x: DoubleArray, turns: DoubleArray, k: Int, width: Double): Double {
        val re = DoubleArray(x.size / BLOCK + 1)
        val im = DoubleArray(re.size)
        x.forEachIndexed { i, v ->
            re[i / BLOCK] += v * cos(2 * PI * k * turns[i])
            im[i / BLOCK] -= v * sin(2 * PI * k * turns[i])
        }
        val bins = ceil(width * x.size / RATE).toInt()
        return (-bins..bins).sumOf { bin ->
            var a = 0.0
            var b = 0.0
            for (i in re.indices) {
                val angle = 2 * PI * bin * i * BLOCK / x.size
                a += re[i] * cos(angle) + im[i] * sin(angle)
                b += im[i] * cos(angle) - re[i] * sin(angle)
            }
            2 * (a * a + b * b) / x.size
        }
    }

    /** O vibrato, a afinação do instrumento gravado e a nota que escorrega cabem em 4% da altura, menos de um semitom. */
    private const val SLACK = 0.04

    /** O motor leva uns 10 ms para alcançar a curva de altura. */
    private const val LAG = 0.010
    private const val BLOCK = 8
    private const val NEAR = 240
}
