package app.ressoa.studio

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.LoudnessMeter

/** Acha, enquanto a música toca, os trechos longos e bem mais baixos que ela. */
class Quiet(private val seconds: Double) : AutoCloseable {
    class Stretch(val from: Double, val seconds: Double, val belowDb: Double)

    private val meter = LoudnessMeter()
    private val levels = ArrayList<Double>()
    private var pending = 0

    fun add(sound: FloatArray, offset: Int, frames: Int) {
        var at = offset
        val end = offset + frames
        while (at < end) {
            val part = minOf(end - at, STEP - pending)
            meter.add(sound, at, part)
            at += part
            pending += part
            if (pending == STEP) {
                pending = 0
                levels += meter.read().shortTerm.toDouble()
            }
        }
    }

    fun stretches(): List<Stretch> {
        val whole = meter.read().integrated
        val inside = levels.indices.filter { time(it) in WINDOW + EDGE..seconds - EDGE }
        val out = ArrayList<Stretch>()
        var start = -1
        for (i in inside + -1) {
            val low = i >= 0 && levels[i] < whole - BELOW_DB
            if (low && start < 0) start = i
            if (!low && start >= 0) {
                val last = if (i < 0) inside.last() + 1 else i
                // Cada medida olha para os três segundos anteriores: o trecho começou antes da primeira que caiu.
                val length = (last - start) * STEP_SECONDS + WINDOW
                if (length > LONG) out += Stretch(time(start) - WINDOW, length, whole - (start until last).minOf { levels[it] })
                start = -1
            }
        }
        return out
    }

    private fun time(i: Int) = (i + 1) * STEP_SECONDS

    override fun close() = meter.close()

    private companion object {
        const val STEP_SECONDS = 0.5
        const val STEP = (AudioEngine.SAMPLE_RATE * STEP_SECONDS).toInt()

        /** A janela da medida de curto prazo da norma. */
        const val WINDOW = 3.0

        /** O que se perdoa na entrada e na saída. */
        const val EDGE = 4.0
        const val LONG = 6.0
        const val BELOW_DB = 12.0
    }
}
