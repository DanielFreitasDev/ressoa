package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Nos arquivos do celular, cada efeito responde à batida, ao grave, ao médio e ao agudo. Dois filmes do mesmo som andam iguais até uma
 * parte se calar em um deles: o que muda na tela dali em diante é a resposta a ela. Cordas e Água já deixaram o chimbal passar sem mexer
 * um ponto.
 */
class PhoneFileTest {
    /** Uma pancada a cada meio segundo, deslocada de [late], que se apaga em [fall]. */
    private class Part(val name: String, val late: Double, val fall: Double, val sound: (Double) -> Double) {
        /** O som em [t]. De [until] em diante nenhuma pancada nova começa, e a última se apaga sozinha. */
        fun at(t: Double, until: Double): Double {
            if (t < late) return 0.0
            val last = ceil((until - late) / 0.5) - 1
            val since = t - late - 0.5 * min(floor((t - late) / 0.5), last)
            return exp(-since / fall) * sound(since)
        }
    }

    private fun tone(hz: Double, t: Double) = sin(2 * PI * hz * t)

    /** Chiado de chimbal. Cada diferença entre vizinhas tira mais grave: sobra o que passa de uns 6 kHz, e nenhuma nota. */
    private val hiss = Random(5).let { random ->
        var noise = DoubleArray(4_806) { random.nextDouble(-1.0, 1.0) }
        repeat(6) { noise = DoubleArray(noise.size - 1) { (noise[it] - noise[it + 1]) / 2 } }
        noise
    }

    private val parts = listOf(
        Part("batida", 0.0, 0.09) { 0.55 * sin(2 * PI * (50 * it - 6 * exp(-it / 0.03))) },
        Part("grave", 0.25, 0.20) { 0.35 * tone(82.4, it) },
        Part("médio", 0.125, 0.15) { 0.22 * tone(784.0, it) },
        Part("agudo", 0.375, 0.03) { 0.5 * hiss[(it * AudioEngine.SAMPLE_RATE).toInt() % hiss.size] },
    )

    /** O acorde que soa o tempo todo, e com quem as partes disputam a tela. */
    private fun chord(t: Double) = 0.07 * (tone(261.6, t) + tone(329.6, t) + tone(392.0, t))

    /**
     * Depois de [HUSH], cada parte ainda bate uma vez, menos [without]. Dali em diante só o acorde continua: uma pancada a mais cairia em
     * outro lugar nos efeitos que sorteiam, e a diferença pareceria resposta.
     */
    private fun file(without: Part?) = FileSource(
        FloatArray((AudioEngine.SAMPLE_RATE * (END + 0.5)).toInt() * 2) { i ->
            val t = (i / 2) / AudioEngine.SAMPLE_RATE.toDouble()
            (chord(t) + parts.sumOf { it.at(t, if (it === without) HUSH else HUSH + 0.5) }).toFloat()
        },
    )

    /** A claridade de cada ponto, efeito por efeito, a partir da hora em que [without] se cala. */
    private fun film(without: Part?, theme: StageTheme): Map<EffectId, List<ByteArray>> {
        val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        val grabber = FrameGrabber(gl, target)
        val settings = StageSettings().apply { this.theme = theme; density = WIDTH / 411f }
        val stages = EffectId.entries.associateWith { LabStage(gl, it, WIDTH, HEIGHT) }
        val shots = EffectId.entries.associateWith { ArrayList<ByteArray>() }
        file(without).use { source ->
            repeat((END * FPS).toInt()) { i ->
                val frame = source.next(AudioEngine.SAMPLE_RATE / FPS)
                for ((id, stage) in stages) {
                    stage.draw(frame, settings, (i + 1) * 1_000_000_000L / FPS, target.framebuffer)
                    if (i >= HUSH * FPS && i % 3 == 0) shots.getValue(id) += light(grabber)
                }
            }
        }
        assertEquals(Gl.NO_ERROR, gl.getError())
        stages.values.forEach { it.destroy() }
        target.delete()
        return shots
    }

    private fun light(grabber: FrameGrabber): ByteArray {
        val image = grabber.image()
        return ByteArray(WIDTH * HEIGHT) { i ->
            val p = image.getRGB(i % WIDTH, i / WIDTH)
            (((p shr 16 and 255) + 2 * (p shr 8 and 255) + (p and 255)) / 4).toByte()
        }
    }

    /** Parte da tela que muda, em porcentagem, no quadro em que mais muda. */
    private fun apart(a: List<ByteArray>, b: List<ByteArray>): Double = a.indices.maxOf { shot ->
        val x = a[shot]
        val y = b[shot]
        100.0 * x.indices.count { abs((x[it].toInt() and 255) - (y[it].toInt() and 255)) > SEEN } / x.size
    }

    @Test
    fun `os doze efeitos respondem a batida, ao grave, ao medio e ao agudo de um arquivo`() {
        val still = ArrayList<String>()
        for (theme in StageTheme.entries) {
            val whole = film(null, theme)
            val again = film(null, theme)
            for (id in EffectId.entries) {
                assertEquals(0.0, apart(whole.getValue(id), again.getValue(id)), "$id muda com o mesmo som, $theme")
            }
            println("$theme: quanto da tela muda por causa de cada parte")
            val changes = parts.map { film(it, theme) }
            for (id in EffectId.entries) {
                val seen = changes.map { apart(whole.getValue(id), it.getValue(id)) }
                println("%-14s %s".format(id, parts.indices.joinToString { "${parts[it].name} %5.2f%%".format(seen[it]) }))
                parts.indices.filter { seen[it] < LEAST }.mapTo(still) { "$id não responde: ${parts[it].name}, $theme" }
            }
        }
        assertEquals(emptyList(), still)
    }

    companion object {
        private const val WIDTH = 360
        private const val HEIGHT = 780
        private const val FPS = 60

        /** Quando uma parte se cala, em segundos. */
        private const val HUSH = 1.5

        /** Quatro décimos depois da última pancada: um anel na água leva esse tempo para abrir. */
        private const val END = 2.3

        /** Diferença de claridade, de 0 a 255, que se nota em um ponto. */
        private const val SEEN = 10

        /** Um quadrado de uns 20 dp, em porcentagem da tela: o agudo é pequeno, mas tem de se ver. */
        private const val LEAST = 0.1
        private lateinit var context: LabContext
        private lateinit var gl: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            context.needsCard()
            gl = LabGl()
        }

        @AfterClass
        @JvmStatic
        fun close() {
            if (::context.isInitialized) context.close()
        }
    }
}
