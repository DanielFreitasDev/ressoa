package app.ressoa.studio

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.Instrument
import app.ressoa.engine.SoundBank
import app.ressoa.engine.factory.color
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.TimbreInfo
import app.ressoa.theory.Timbres
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

/** Mede, nota a nota, quanto cada timbre soa e por quanto tempo. O resultado é a tabela do modelo de volume do app. */
class TimbreProbe(private val bank: SoundBank) {
    fun table(): String {
        val lines = (Timbres.all.map { it.id } + Kit.entries.map { it.id }).together { id ->
            bank.prepare(id)
            val sound = bank.sound(id)
            Kit.byId(id)?.let { kit(it, sound) } ?: timbre(Timbres[id]!!, sound)
        }
        return lines.joinToString("\n")
    }

    /** Como a energia de cada timbre se reparte pelas frequências, nas mesmas alturas de [table]. */
    fun colors(): String = Timbres.all.together { info ->
        bank.prepare(info.id)
        val sound = bank.sound(info.id)
        info.id + " | " + pitches(info).joinToString(" | ") { pitch ->
            sound.color(pitch).map { (-db(it)).roundToInt().coerceAtMost(NOTHING) }.dropLastWhile { it == NOTHING }.joinToString(" ")
        }
    }.joinToString("\n")

    private fun pitches(info: TimbreInfo): List<Int> {
        val margin = (info.high - info.low) / 8
        return listOf(info.low + margin, (info.low + info.high) / 2, info.high - margin)
    }

    private fun timbre(info: TimbreInfo, sound: Instrument): String {
        val pitches = pitches(info)
        val middle = pitches[1]
        val touch = db(energy(sound, middle, 0.8f, 1f).total) - db(energy(sound, middle, 0.4f, 1f).total)
        val short = energy(sound, middle, 0.8f, 0.4f)
        val before = short.until(0.4) - short.until(0.35)
        val release = (short.total - short.until(0.4)) / (before / 0.05).coerceAtLeast(1e-12)
        return line(info.id, touch, release.coerceAtMost(3.0), pitches.map { it to energy(sound, it, 0.8f, TIMES.last().toFloat()) })
    }

    private fun kit(kit: Kit, sound: Instrument): String {
        val hits = Drum.entries.map { it.midi to energy(sound, it.midi, 0.8f, TIMES.last().toFloat()) }.filter { it.second.total > 1e-9 }
        val main = hits.maxBy { it.second.total }.first
        val touch = db(energy(sound, main, 0.8f, 1f).total) - db(energy(sound, main, 0.4f, 1f).total)
        return line(kit.id, touch, 0.0, hits)
    }

    private fun line(id: String, touch: Double, release: Double, curves: List<Pair<Int, Energy>>): String =
        "$id %.1f %.2f | ".format(Locale.US, touch, release) +
            curves.joinToString(" | ") { (pitch, e) -> "$pitch " + TIMES.joinToString(" ") { "%.1f".format(Locale.US, db(e.until(it))) } }

    private fun db(energy: Double) = 10 * log10(energy.coerceAtLeast(1e-12))

    private fun energy(sound: Instrument, pitch: Int, velocity: Float, held: Float) =
        Energy(sound.play(pitch.toFloat(), velocity, held, held + 3f))

    /** A energia de um som ao longo do tempo, com o peso K da norma BS.1770. */
    private class Energy(sound: FloatArray) {
        private val sums = DoubleArray(sound.size / 2 / STEP)

        init {
            for (side in 0..1) {
                val ear = Ear()
                var sum = 0.0
                for (k in sums.indices) {
                    for (i in k * STEP until (k + 1) * STEP) sum += ear.next(sound[i * 2 + side].toDouble()).let { it * it }
                    sums[k] += sum / AudioEngine.SAMPLE_RATE
                }
            }
        }

        val total: Double get() = sums.last()

        fun until(seconds: Double): Double = sums[(seconds * AudioEngine.SAMPLE_RATE / STEP).toInt().coerceIn(1, sums.size) - 1]

        private companion object {
            const val STEP = 480
        }
    }

    /** Os dois filtros da norma, para 48 kHz. */
    private class Ear {
        private val shelf = Section(1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585)
        private val cut = Section(1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621)

        fun next(x: Double) = cut.next(shelf.next(x))

        private class Section(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
            private var s1 = 0.0
            private var s2 = 0.0

            fun next(x: Double): Double {
                val y = b0 * x + s1
                s1 = b1 * x - a1 * y + s2
                s2 = b2 * x - a2 * y
                return y
            }
        }
    }

    private companion object {
        /** Os mesmos de `TimbreLevel.TIMES`. */
        val TIMES = doubleArrayOf(0.05, 0.1, 0.2, 0.4, 0.8, 1.6, 3.2)

        /** Tão abaixo da nota, em dB, que não muda a conta. */
        const val NOTHING = 50
    }
}
