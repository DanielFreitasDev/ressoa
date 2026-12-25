package app.ressoa.visual

import app.ressoa.theory.Role
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * As notas que se ouvem em um arquivo do celular. Ele não traz partitura, então elas saem do espectro: cada pico firme vira uma voz,
 * com a altura, a força e o começo dela. Assim os efeitos que desenham notas funcionam também com as músicas do usuário.
 *
 * Não é uma transcrição: harmônicos fortes passam por notas e notas fracas somem. Para o olho, o que importa é entrar junto com o som.
 */
internal class HeardNotes(private val frame: SoundFrame) {
    private val strength = FloatArray(NOTES)
    private val exact = FloatArray(NOTES)
    private val level = FloatArray(NOTES)
    private val slow = FloatArray(NOTES)
    private val age = FloatArray(NOTES)
    private val id = IntArray(NOTES)
    private var nextId = Origin.FILE.mark(1)
    private var reference = 0f

    /** Um bit por nota já escrita no quadro. */
    private var taken = 0L

    private val drums = arrayOf(Drum(55.0, 0.24f, noise = false), Drum(8000.0, 0.09f, noise = true))

    /**
     * Escreve as vozes em [frame] a partir de [magnitude], o espectro medido há pouco. [beat] e [tick] são a força da batida que se
     * ouviu agora no grave e no agudo, ou 0.
     */
    fun update(magnitude: FloatArray, hzPerBin: Double, beat: Float, tick: Float, delta: Float) {
        findPeaks(magnitude, hzPerBin)
        var top = 0f
        for (n in 0 until NOTES) top = max(top, strength[n])
        // Cada nota é forte ou fraca perto do que a música vinha fazendo, e não de um valor fixo: há arquivos bem mais baixos.
        reference = max(top, reference * exp(-delta / 1.5f))
        val open = max(FLOOR, reference * 0.20f)
        for (n in 0 until NOTES) follow(n, open, delta)
        val f = frame
        f.voiceCount = 0
        taken = 0L
        while (f.voiceCount < MAX) {
            val n = strongest()
            if (n < 0) break
            write(n)
        }
        drums[0].hear(beat, delta)
        drums[1].hear(tick, delta)
        for (d in drums) if (d.level > 0.02f && f.voiceCount < SoundFrame.MAX_VOICES) d.write(f.voices[f.voiceCount++])
        f.cymbal = drums[1].level
        if (tick > 0f) f.cymbalCount++
    }

    private fun findPeaks(magnitude: FloatArray, hzPerBin: Double) {
        strength.fill(0f)
        val last = min(magnitude.size - 2, (HIGHEST_HZ / hzPerBin).toInt())
        for (k in 3..last) {
            val here = magnitude[k]
            if (here < FLOOR || here <= magnitude[k - 1] || here < magnitude[k + 1]) continue
            // Uma parábola pelos três pontos, em decibéis, acha o topo entre duas divisões do espectro.
            val a = ln(magnitude[k - 1] + 1e-9f)
            val b = ln(here)
            val c = ln(magnitude[k + 1] + 1e-9f)
            val shift = (0.5f * (a - c) / (a - 2 * b + c)).coerceIn(-0.5f, 0.5f)
            val midi = 69f + 12f * log2(((k + shift) * hzPerBin / 440.0).toFloat())
            val n = midi.roundToInt() - LOWEST
            if (n !in 0 until NOTES) continue
            // Na música, o agudo tem menos energia: sem a compensação, só o baixo apareceria.
            var v = here * 2f.pow((midi - 60f) / 24f)
            // Um pico em cima do harmônico de outro mais forte quase sempre é só o timbre dele.
            for (step in HARMONICS) if (n >= step && strength[n - step] > v * 0.6f) v *= 0.35f
            if (v > strength[n]) {
                strength[n] = v
                exact[n] = midi
            }
        }
    }

    private fun follow(n: Int, open: Float, delta: Float) {
        val v = strength[n]
        val was = level[n]
        level[n] = if (v > was) v + (was - v) * exp(-delta / 0.012f) else v + (was - v) * exp(-delta / 0.10f)
        slow[n] += (level[n] - slow[n]) * (1f - exp(-delta / 0.12f))
        age[n] += delta
        val sounding = id[n] != 0
        val struck = level[n] > open && level[n] > slow[n] * 1.5f
        when {
            struck && (!sounding || age[n] > 0.16f) -> {
                id[n] = nextId++
                age[n] = 0f
            }
            sounding && level[n] < open * 0.45f -> id[n] = 0
        }
    }

    /** A nota mais forte que ainda não foi escrita neste quadro, ou -1. */
    private fun strongest(): Int {
        var best = -1
        for (n in 0 until NOTES) {
            if (id[n] != 0 && taken ushr n and 1L == 0L && (best < 0 || level[n] > level[best])) best = n
        }
        if (best >= 0) taken = taken or (1L shl best)
        return best
    }

    private fun write(n: Int) {
        val v = frame.voices[frame.voiceCount++]
        val loud = sqrt((level[n] / (reference + 1e-6f)).coerceIn(0f, 1f))
        v.id = id[n]
        v.tone = false
        v.hz = 440.0 * 2.0.pow((exact[n] - 69.0) / 12.0)
        v.level = loud
        v.velocity = loud
        v.pan = 0f
        v.age = age[n]
        v.releasing = false
        v.role = if (n + LOWEST < 48) Role.BASS else if (frame.voiceCount == 1) Role.MELODY else Role.HARMONY
        v.sine = 0.4f
        v.triangle = 0.2f
        v.square = 0.2f
        v.saw = 0.2f
        v.noise = 0f
    }

    /** Uma peça de bateria ouvida: soa a cada batida nova e some sozinha. */
    private inner class Drum(private val hz: Double, private val fall: Float, private val noise: Boolean) {
        var level = 0f
            private set
        private var force = 0f
        private var age = 0f
        private var id = 0

        fun hear(hit: Float, delta: Float) {
            level *= exp(-delta / fall)
            age += delta
            if (hit > 0f) {
                id = nextId++
                age = 0f
                force = hit
                level = hit
            }
        }

        fun write(v: SoundVoice) {
            v.id = id
            v.tone = false
            v.hz = hz
            v.level = level
            v.velocity = force
            v.pan = 0f
            v.age = age
            v.releasing = false
            v.role = Role.DRUMS
            v.sine = if (noise) 0f else 1f
            v.triangle = 0f
            v.square = 0f
            v.saw = 0f
            v.noise = if (noise) 1f else 0f
        }
    }

    companion object {
        /** Quantas vozes um arquivo pode ter, fora as duas da bateria. */
        const val MAX = 8

        /** Do Lá0 ao Dó7: 64 notas, para caber um bit de cada em [taken]. */
        private const val LOWEST = 33
        private const val NOTES = 64
        private const val HIGHEST_HZ = 2200.0
        private const val FLOOR = 0.0015f
        private val HARMONICS = intArrayOf(12, 19, 24, 28, 31, 34, 36)
    }
}
