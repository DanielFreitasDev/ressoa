package app.ressoa.feature.notes

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.sound.ui.SoundPrint
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.Timbres
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Os desenhos da gaveta de timbres vêm do som. Com `-Pcapturas=gravar`, mede tudo de novo e grava o arquivo que o app lê. */
@RunWith(RobolectricTestRunner::class)
class SoundPrintsTest {
    private val samples = File("../../samples/src/main/assets/samples")
    private val saved = File("../../sound-ui/src/main/res/raw/sound_prints.txt")

    private fun measure(id: String): SoundPrint {
        val bank = SoundBank({ path -> File(samples, path).inputStream() })
        return AudioEngine(bank).use { engine ->
            bank.prepare(id)
            val kit = Kit.byId(id) != null
            bank.assign(engine, 16, if (kit) Role.DRUMS else Role.MELODY, id)
            engine.render(RATE / 10)
            // Uma nota grave e forte dá um ciclo com bastantes pontos. Da bateria, o bumbo.
            val midi = if (kit) Drum.KICK.midi else Timbres[id]!!.let { ((it.low + it.high) / 2).coerceIn(it.low, it.high) }
            engine.live.start(midi.toFloat(), 0.9f)
            val sound = engine.render(RATE * 3 / 2)
            val mono = FloatArray(sound.size / 2) { (sound[it * 2] + sound[it * 2 + 1]) / 2 }
            SoundPrint(if (kit) hit(mono) else cycle(mono, 440 * 2.0.pow((midi - 69) / 12.0)), envelope(mono))
        }
    }

    /** Volume em 24 pedaços de um segundo e meio. A raiz aproxima do que o ouvido sente. */
    private fun envelope(mono: FloatArray): FloatArray {
        val size = mono.size / SoundPrint.ENVELOPE_POINTS
        val loud = FloatArray(SoundPrint.ENVELOPE_POINTS) { i ->
            sqrt((0 until size).sumOf { mono[i * size + it].toDouble().pow(2) } / size).toFloat()
        }
        val top = loud.max().coerceAtLeast(1e-6f)
        return FloatArray(loud.size) { sqrt(loud[it] / top) }
    }

    /** Um ciclo perto de um quarto de segundo, a partir de onde a onda sobe pelo zero. */
    private fun cycle(mono: FloatArray, hz: Double): FloatArray {
        val period = RATE / hz
        val from = (RATE * 0.22).toInt()
        val start = (from until from + period.roundToInt() * 2).firstOrNull { mono[it] <= 0 && mono[it + 1] > 0 } ?: from
        return spread(mono, start, period)
    }

    /** A bateria não tem ciclo que se repita: valem os primeiros instantes da batida. */
    private fun hit(mono: FloatArray): FloatArray {
        val start = mono.indexOfFirst { abs(it) > 0.02f }.coerceAtLeast(0)
        return spread(mono, start, RATE * 0.02)
    }

    private fun spread(mono: FloatArray, start: Int, length: Double): FloatArray {
        val points = FloatArray(SoundPrint.WAVE_POINTS) {
            mono[(start + it * length / SoundPrint.WAVE_POINTS).roundToInt().coerceAtMost(mono.size - 1)]
        }
        val middle = points.average().toFloat()
        val top = points.maxOf { abs(it - middle) }.coerceAtLeast(1e-6f)
        return FloatArray(points.size) { (points[it] - middle) / top }
    }

    @Test
    fun `cada timbre tem um desenho tirado do som dele`() {
        val ids = Timbres.all.map { it.id } + Kit.entries.map { it.id }
        if (System.getProperty("roborazzi.test.record") == "true") {
            saved.writeText(ids.joinToString("") { "$it ${measure(it).encode()}\n" })
        }
        val stored = saved.readLines().associate { line ->
            line.split(' ').let { (id, wave, envelope) -> id to SoundPrint.decode(wave, envelope) }
        }
        assertEquals(ids.toSet(), stored.keys)
        assertEquals(ids.size, stored.values.map { it.encode() }.toSet().size, "nenhum desenho se repete")
        // Uma amostra de cada tipo confere com o som de agora.
        for (id in listOf("saw", "piano", "flute", "organ", "kit-808")) {
            val now = measure(id)
            val then = stored.getValue(id)
            assertTrue(now.envelope.indices.all { abs(now.envelope[it] - then.envelope[it]) < 0.06f }, "$id mudou de volume")
            assertTrue(now.wave.indices.all { abs(now.wave[it] - then.wave[it]) < 0.12f }, "$id mudou de onda")
        }
    }

    private companion object {
        const val RATE = 48_000
    }
}
