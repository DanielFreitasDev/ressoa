package app.ressoa.studio

import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SoundBank
import app.ressoa.engine.SongRenderer
import app.ressoa.theory.Song
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** O alvo do pedido: músicas em -16 LUFS (volume que o ouvido percebe) e pico verdadeiro até -1 dBTP. */
const val TARGET_LUFS = -16.0
const val CEILING_DB = -1.0

/** Uma música medida, já no volume certo. */
class Level(
    val gainDb: Double,
    val lufs: Double,
    val truePeakDb: Double,
    /** Quanto o limitador teve de baixar o ponto mais forte, em dB. */
    val worstCutDb: Double,
    /** Parte do tempo em que ele baixou mais de 1 dB. */
    val cutShare: Double,
)

/** Acha o volume que leva cada música ao alvo. */
class Leveler(private val bank: SoundBank) {
    private val renderer = SongRenderer(bank)

    fun level(song: Song): Level {
        bank.prepare(song).let {
            check(it.broken.isEmpty() && it.noRoom.isEmpty()) { "${song.id}: gravações que não abriram: ${it.broken + it.noRoom}" }
        }
        // Bem baixo, o limitador não entra, e a conta do volume e dos picos sai limpa.
        val peaks = Peaks()
        val free = measure(song, -QUIET, peaks)
        check(free.integrated.isFinite()) { "${song.id}: não saiu som" }
        var gain = TARGET_LUFS - (free.integrated + QUIET)
        var heard = measure(song, gain)
        // O limitador come um pouco do volume: uma ou duas voltas acertam.
        var turns = 0
        while (abs(heard.integrated - TARGET_LUFS) > TOLERANCE && turns++ < 4) {
            gain += TARGET_LUFS - heard.integrated
            heard = measure(song, gain)
        }
        val over = peaks.all.map { it + QUIET + gain - CEILING_DB }
        return Level(gain, heard.integrated, heard.truePeakDb, max(0.0, over.max()), over.count { it > 1.0 } / over.size.toDouble())
    }

    private fun measure(song: Song, gainDb: Double, peaks: Peaks? = null): Heard = LoudnessMeter().use { meter ->
        renderer.render(song.copy(master = song.master.copy(gainDb = gainDb.toFloat()))) { sound, offset, frames ->
            meter.add(sound, offset, frames)
            peaks?.add(sound, offset, frames)
        }
        meter.read().let { Heard(it.integrated.toDouble(), it.truePeakDb.toDouble()) }
    }

    private class Heard(val integrated: Double, val truePeakDb: Double)

    /** O pico de cada 10 ms, em dB. */
    private class Peaks {
        val all = ArrayList<Double>()
        private var top = 0f
        private var count = 0

        fun add(sound: FloatArray, offset: Int, frames: Int) {
            for (i in offset until offset + frames) {
                top = max(top, max(abs(sound[i * 2]), abs(sound[i * 2 + 1])))
                if (++count == WINDOW) {
                    all += 20 * log10(max(top, 1e-9f).toDouble())
                    top = 0f
                    count = 0
                }
            }
        }
    }

    private companion object {
        const val QUIET = 20.0
        const val TOLERANCE = 0.25
        const val WINDOW = 480
    }
}

/** Soma de volumes em dB. */
fun Iterable<Double>.sumDb(): Double = 10 * log10(sumOf { 10.0.pow(it / 10) })
