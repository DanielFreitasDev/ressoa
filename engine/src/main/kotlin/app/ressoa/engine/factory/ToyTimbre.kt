package app.ressoa.engine.factory

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.Instrument
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SampleSettings
import app.ressoa.engine.toys.Toy
import app.ressoa.engine.toys.Toys
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.sqrt

/** Uma brincadeira e a frequência em que a roda a deixou. */
@Serializable
data class ToyNote(val toy: String, val hz: Double)

/**
 * "Virar nota" de uma brincadeira. Ela junta camadas, batidas e sorteios que não cabem em um timbre de síntese, então vira uma gravação
 * do próprio motor, em laço: cada tecla toca o mesmo som mais grave ou mais agudo, mais devagar ou mais depressa.
 */
object ToyTimbre {
    fun toJson(note: ToyNote): String = JSON.encodeToString(ToyNote.serializer(), note)

    /** Nulo se [text] não descreve uma brincadeira que este app conhece. */
    fun fromJson(text: String): ToyNote? = try {
        JSON.decodeFromString(ToyNote.serializer(), text).takeIf { Toys[it.toy] != null && it.hz.isFinite() }
    } catch (_: IllegalArgumentException) {  // inclui os erros do JSON
        null
    }

    /**
     * A tecla, com fração, que toca a brincadeira como ela é. É a nota da frequência dela, na oitava do meio do teclado: um ronco de
     * 45 Hz não pode exigir a ponta do piano para soar como ronco.
     */
    fun key(note: ToyNote): Float {
        val pitch = 69 + 12 * log2(hz(note) / 440)
        return (pitch - 12 * floor((pitch - MIDDLE) / 12)).toFloat()
    }

    /** Toca a brincadeira em um motor só dela e a guarda. Leva algumas dezenas de milissegundos: fora da thread da interface. */
    fun instrument(note: ToyNote, shape: Int = 0): Instrument {
        val sound = record(toy(note), hz(note), RECORDED)
        val loop = Loop.of(sound)
        loop.join(sound)
        val taped = sound.copyOf(loop.end * 2)
        val key = key(note)
        fun make(gain: Float) = Instrument.recorded(taped, key, loop.start, loop.end, SampleSettings(gain = gain, release = RELEASE), shape)
        // O volume é o dos outros timbres: uma nota tocada com força 0,8 sai em -18 LUFS. Goteira e relógio, que são batidas soltas no
        // silêncio, ficam no volume que o pico deixa.
        val trial = make(0f)
        val heard = trial.play(key, held = loop.end / RATE.toFloat())
        trial.retire()
        val loudness = LoudnessMeter().use { meter -> meter.add(heard); meter.read().integrated }
        val room = 20 * log10(PEAK / heard.maxOf(::abs).coerceAtLeast(1e-6f))
        return make(minOf(TARGET_LUFS - loudness, room).coerceIn(-24f, 24f))
    }

    /**
     * O desenho do som, com pico 1: um ciclo do instante mais forte dele. Os ciclos de um som agudo têm poucas amostras, então nele vão
     * vários, lado a lado.
     */
    fun wave(note: ToyNote, points: Int): FloatArray {
        val toy = toy(note)
        val stereo = record(toy, hz(note), (toy.portraitSeconds.coerceIn(0.5f, 3f) * RATE).toInt())
        val sound = FloatArray(stereo.size / 2) { stereo[it * 2] + stereo[it * 2 + 1] }
        val cycle = RATE / hz(note)
        val span = (cycle * ceil(FEWEST / cycle)).coerceAtMost(sound.size / 2.0)
        val top = (0 until sound.size - span.toInt() - 2).maxBy { abs(sound[it]) }
        // Começa em um zero antes do pico, de preferência subindo, como as ondas da área Frequência.
        val before = top downTo max(1, top - span.toInt())
        val start = listOf(1f, -1f)
            .firstNotNullOfOrNull { sign -> before.firstNotNullOfOrNull { cross(sound, it, sign) } }
            ?: top.toDouble()
        val drawing = FloatArray(points) { at(sound, start + span * it / points) }
        // O tom de muitas brincadeiras anda, e chuva e mar nem tom têm: um ciclo depois a onda não está na mesma altura. A diferença se
        // espalha pelo desenho inteiro, e o fim encontra o começo.
        val gap = at(sound, start + span) - at(sound, start)
        for (i in drawing.indices) drawing[i] -= gap * i / points
        val peak = drawing.maxOf(::abs).coerceAtLeast(1e-6f)
        for (i in drawing.indices) drawing[i] /= peak
        return drawing
    }

    /** Onde, entre a amostra anterior e [i], a onda deixa o zero para o lado de [sign]. Nulo se não é ali. */
    private fun cross(sound: FloatArray, i: Int, sign: Float): Double? {
        val before = (sound.getOrNull(i - 1) ?: return null) * sign
        val now = (sound.getOrNull(i) ?: return null) * sign
        return if (before <= 0f && now > 0f) i - now.toDouble() / (now - before) else null
    }

    /** A amostra em uma posição com fração, por uma curva que passa pelas vizinhas. */
    private fun at(sound: FloatArray, position: Double): Float {
        val i = position.toInt()
        val t = (position - i).toFloat()
        fun near(k: Int) = sound[(i + k).coerceIn(sound.indices)]
        val (a, b, c, d) = floatArrayOf(near(-1), near(0), near(1), near(2))
        return b + 0.5f * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)))
    }

    private fun toy(note: ToyNote): Toy = Toys.all.first { it.id == note.toy }

    private fun hz(note: ToyNote): Double = toy(note).let { note.hz.coerceIn(it.minHz, it.maxHz) }

    private fun record(toy: Toy, hz: Double, frames: Int): FloatArray = AudioEngine().use { engine ->
        engine.setEco(true)
        engine.setToneRamp(Toys.RAMP_SECONDS)
        engine.loadScene(toy.layersAt(hz))
        engine.playTone(true)
        engine.render(frames)
    }

    private const val RATE = AudioEngine.SAMPLE_RATE
    private const val RECORDED = 9 * RATE
    private const val TARGET_LUFS = -18f

    /** Um pouco abaixo do limitador do motor. */
    private const val PEAK = 0.8f
    private const val RELEASE = 0.25f

    /** Com menos amostras que isto, o desenho de um ciclo vira um polígono. */
    private const val FEWEST = 48

    /** Sol abaixo do dó central: a oitava dali para cima é o meio do teclado. */
    private const val MIDDLE = 55.0

    private val JSON = Json { ignoreUnknownKeys = true }
}

/** O trecho que se repete, em quadros. */
internal class Loop(val start: Int, val end: Int) {
    /**
     * Faz o fim do trecho chegar ao que vinha antes do começo dele, para a volta não ter emenda. Os dois pedaços se parecem mais ou menos:
     * quanto menos, mais a soma deles precisa subir para o volume não afundar no meio.
     */
    fun join(sound: FloatArray) {
        val alike = likeness(sound, start - FADE, end - FADE, FADE).coerceIn(0.0, 1.0)
        for (i in 0 until FADE) {
            val into = (i + 0.5) / FADE
            val away = 1 - into
            val level = 1 / sqrt(into * into + away * away + 2 * alike * into * away)
            for (side in 0..1) {
                val at = (end - FADE + i) * 2 + side
                val before = (start - FADE + i) * 2 + side
                sound[at] = ((sound[at] * away + sound[before] * into) * level).toFloat()
            }
        }
    }

    companion object {
        /** Quadros da passagem do fim para o começo: 0,12 s. */
        const val FADE = 5_760

        /** Um olhar a cada 10 ms. */
        private const val STEP = 480
        private const val BEFORE = 20
        private const val AFTER = 90
        private const val SHORTEST = 200
        private const val BANDS = 3
        private const val SILENCE = 1e-5

        /**
         * Procura dois instantes parecidos, com o que vem antes e depois deles: assim um coração continua no compasso e um grilo não
         * engole um canto. Entre dois pares iguais, vale o laço mais longo, que se repete menos, e a emenda no silêncio, que não se ouve.
         */
        fun of(sound: FloatArray): Loop {
            val looks = look(sound)
            val last = looks.size / BANDS - AFTER
            var best = Loop(0, 0)
            var least = Double.MAX_VALUE
            for (start in 60 until 200 step 2) {
                for (end in start + SHORTEST until last) {
                    var cost = 0.12 * (last - (end - start)) / last + 0.02 * looks[start * BANDS].coerceAtLeast(looks[end * BANDS])
                    var k = -BEFORE
                    while (k < AFTER && cost < least) {
                        for (b in 0 until BANDS) {
                            cost += abs(looks[(start + k) * BANDS + b] - looks[(end + k) * BANDS + b]) / (BEFORE + AFTER)
                        }
                        k++
                    }
                    if (cost < least) {
                        least = cost
                        best = Loop(start * STEP, end * STEP)
                    }
                }
            }
            return Loop(best.start, align(sound, best))
        }

        /** Acerta o fim por até 10 ms para a onda chegar no mesmo ponto do ciclo. */
        private fun align(sound: FloatArray, loop: Loop): Int {
            fun score(end: Int) = likeness(sound, loop.start - FADE, end - FADE, FADE)
            val near = (loop.end - STEP..loop.end + STEP step 8).maxBy(::score)
            return (near - 7..near + 7).maxBy(::score)
        }

        /** Volume do grave, do meio e do agudo a cada olhar, em unidades de 10 dB. */
        private fun look(sound: FloatArray): FloatArray {
            val count = sound.size / 2 / STEP
            val out = FloatArray(count * BANDS)
            var low = 0.0
            var middle = 0.0
            for (c in 0 until count) {
                val sum = DoubleArray(BANDS)
                for (i in c * STEP until (c + 1) * STEP) {
                    val x = (sound[i * 2] + sound[i * 2 + 1]) * 0.5
                    low += (x - low) * 0.026  // 200 Hz
                    middle += (x - middle) * 0.23  // 2 kHz
                    sum[0] += low * low
                    sum[1] += (middle - low) * (middle - low)
                    sum[2] += (x - middle) * (x - middle)
                }
                for (b in 0 until BANDS) out[c * BANDS + b] = max(0.0, log10(sum[b] / STEP / SILENCE / SILENCE)).toFloat()
            }
            return out
        }

        /** De -1 a 1, o quanto dois trechos de [count] quadros são a mesma onda. */
        private fun likeness(sound: FloatArray, one: Int, other: Int, count: Int): Double {
            var both = 0.0
            var a = 0.0
            var b = 0.0
            for (i in 0 until count step 2) {
                val x = sound[(one + i) * 2] + sound[(one + i) * 2 + 1]
                val y = sound[(other + i) * 2] + sound[(other + i) * 2 + 1]
                both += x * y
                a += x * x
                b += y * y
            }
            return both / sqrt(max(a * b, 1e-20))
        }
    }
}
