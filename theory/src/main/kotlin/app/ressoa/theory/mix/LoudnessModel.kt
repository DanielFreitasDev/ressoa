package app.ressoa.theory.mix

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Track
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Estima quanto uma faixa soa sem tocá-la: soma a energia de cada nota como o ouvido a pesa (norma BS.1770). O comportamento de cada
 * timbre foi medido no computador, com o motor e os sons de verdade (`tools/estudio.sh timbres`).
 */
object LoudnessModel {
    /** O volume da faixa, em LUFS, nos últimos 400 ms, a cada 100 ms. Sem som, [SILENCE]. */
    fun moments(song: Song, track: Track, map: TempoMap = TempoMap(song)): DoubleArray = moments(power(song, track, map))

    /** O mesmo, a partir da potência de cada passo. */
    internal fun moments(power: DoubleArray) = DoubleArray(power.size) { i ->
        var sum = 0.0
        for (k in max(0, i - WINDOW + 1)..i) sum += power[k]
        db(sum / WINDOW) ?: SILENCE
    }

    /**
     * A potência da faixa em cada passo de 100 ms, já com o ganho dela e o abaixamento a cada bumbo. Com [filters], também com o que os
     * cortes de grave e de agudo tiram.
     */
    internal fun power(song: Song, track: Track, map: TempoMap, filters: Boolean = true): DoubleArray {
        val steps = DoubleArray((map.seconds(song.lengthTicks) / STEP).toInt() + TAIL)
        val drums = track.role == Role.DRUMS
        val level = TimbreLevels[track.timbre]
        val filter = if (filters) ChannelFilter.of(track, level, map, steps.size) else null
        for (note in track.notes) {
            val from = map.seconds(note.start)
            val held = map.seconds(note.end) - from
            level.spread(note.pitch, note.velocity / 127.0, held, from, drums, steps) { filter?.passes(note.pitch, it) ?: 1.0 }
        }
        val curve = track.automation.firstOrNull { it.target == AutomationTarget.GAIN_DB && it.points.isNotEmpty() }
        val duck = if (track.sound.sidechain > 0f) duck(song, track, map, steps.size) else null
        return DoubleArray(steps.size) { i ->
            val gain = curve?.at(map.tick(i * STEP)) ?: track.sound.gainDb.toDouble()
            if (steps[i] == 0.0) 0.0 else steps[i] / STEP * 10.0.pow(gain / 10) * (duck?.get(i) ?: 1.0)
        }
    }

    /** Quanto sobra da potência da faixa em cada passo, com a mesma curva do motor (`Ducker`): some no bumbo e volta em meio tempo. */
    private fun duck(song: Song, track: Track, map: TempoMap, size: Int): DoubleArray {
        val depth = track.sound.sidechain.toDouble()
        val low = DoubleArray(size * FINE)
        for (drums in song.tracks) if (drums.role == Role.DRUMS) for (hit in drums.notes) {
            if (hit.pitch != Drum.KICK.midi && hit.pitch != Drum.KICK_SOFT.midi) continue
            val at = map.seconds(hit.start)
            val back = ((map.seconds(hit.start + Song.PPQ) - at) / 2).coerceIn(0.08, 0.22)
            val first = (at / STEP * FINE).toInt()
            for (k in first until min(low.size, first + ((DUCK_HOLD + back) / STEP * FINE).toInt())) {
                val x = ((k - first) * STEP / FINE - DUCK_HOLD).coerceAtLeast(0.0) / back
                low[k] = max(low[k], 1 - x * x * (3 - 2 * x))
            }
        }
        return DoubleArray(size) { i -> (0 until FINE).sumOf { (1 - depth * low[i * FINE + it]).pow(2) } / FINE }
    }

    /**
     * Quanto os picos que o compressor da mesa enxerga passam do volume integrado. Música de ataques curtos, como a de cordas
     * dedilhadas sobre bateria, é mais segurada que uma de notas presas com o mesmo volume.
     */
    internal fun peaks(power: DoubleArray): Double {
        val loud = db(power.sorted().getOrElse(power.size * 95 / 100) { 0.0 }) ?: return PEAKS
        return CREST + CREST_SLOPE * (loud - integrated(moments(power)))
    }

    /** O volume integrado de uma lista de momentos, com os mesmos cortes de silêncio da norma. */
    fun integrated(moments: DoubleArray): Double {
        val audible = moments.filter { it > -70.0 }
        if (audible.isEmpty()) return SILENCE
        val gate = mean(audible) - 10.0
        return mean(audible.filter { it > gate })
    }

    /**
     * O volume depois do compressor da mesa (`Mixer::Glue`, com a mesma curva e o mesmo ganho automático): ele levanta a música suave
     * e segura a forte. [peaks] é a distância entre o volume e os picos que ele enxerga; sem ela, vale a de uma música comum.
     */
    fun glued(lufs: Double, glue: Float, peaks: Double = PEAKS): Double {
        if (glue <= 0f || lufs <= SILENCE) return lufs
        val threshold = -12.0 - 12.0 * glue
        val slope = 1 - 1 / (1 + 2.0 * glue)
        fun cut(over: Double) = when {
            over <= -KNEE / 2 -> 0.0
            over >= KNEE / 2 -> slope * over
            else -> slope * (over + KNEE / 2).pow(2) / (2 * KNEE)
        }
        return lufs + cut(-threshold) / 2 - cut(lufs + peaks - threshold)
    }

    private fun mean(levels: List<Double>) = 10 * log10(levels.sumOf { 10.0.pow(it / 10) } / levels.size)

    private fun db(power: Double): Double? = if (power > 1e-12) 10 * log10(power) - 0.691 else null

    const val SILENCE = -120.0
    private const val KNEE = 10.0
    private const val PEAKS = 3.4

    /** A reta que melhor explica 24 músicas medidas no motor: dentro de um passo de 100 ms a onda ainda passa da média. */
    private const val CREST = 1.4
    private const val CREST_SLOPE = 0.9

    /** A faixa fica calada por 34 ms, contados do bumbo, antes de voltar. */
    private const val DUCK_HOLD = 0.034

    /** Fatias de cada passo na conta do abaixamento. */
    private const val FINE = 10
    internal const val STEP = 0.1
    private const val WINDOW = 4

    /** Três segundos depois da última nota. */
    private const val TAIL = 30
}

/** O valor de uma curva em um instante, como no motor: reta entre dois pontos, e em oitavas quando é frequência. */
internal fun AutomationLane.at(tick: Double): Double {
    val next = points.indexOfFirst { it.tick > tick }
    if (next <= 0) return (if (next == 0) points.first() else points.last()).value.toDouble()
    val (a, b) = points[next - 1] to points[next]
    val part = (tick - a.tick) / (b.tick - a.tick)
    val octaves = target == AutomationTarget.LOW_PASS_HZ || target == AutomationTarget.HIGH_PASS_HZ
    if (octaves && a.value > 0 && b.value > 0) return a.value * (b.value / a.value).toDouble().pow(part)
    return a.value + (b.value - a.value) * part
}

/** Como um timbre se comporta, medido em três alturas, da mais grave para a mais aguda. */
class TimbreLevel(
    private val pitches: IntArray,
    /** A energia acumulada da nota presa, com força 0,8, nos tempos de [TIMES]. */
    private val energy: Array<DoubleArray>,
    /** Quantos dB muda ao dobrar a força. */
    private val touch: Double,
    /** Quanto tempo de som sobra depois de soltar, em segundos do volume que havia. */
    private val release: Double,
    /** Que parte da energia de cada altura cai em cada faixa de meia oitava ([BANDS]). Nulo na bateria, que os filtros não descontam. */
    private val color: Array<DoubleArray>? = null,
) {
    /** Que parte da energia de uma nota sobra depois de um filtro que deixa passar [response] de cada frequência. */
    internal fun passes(pitch: Int, response: (Double) -> Double): Double {
        if (color == null) return 1.0
        val at = place(pitch)
        val low = min(at.toInt(), color.lastIndex)
        val high = min(low + 1, color.lastIndex)
        val base = Pitch.midiToHz(pitch.toDouble())
        return (0 until BANDS).sumOf { band ->
            val share = color[low][band] + (color[high][band] - color[low][band]) * (at - low)
            if (share < 1e-6) 0.0 else share * response(base * 2.0.pow((band + FIRST_BAND) / 2.0))
        }
    }

    /** Reparte a energia de uma nota pelos passos de tempo de [steps]. De cada passo sobra o que [passing] disser. */
    internal fun spread(
        pitch: Int,
        velocity: Double,
        held: Double,
        from: Double,
        drum: Boolean,
        steps: DoubleArray,
        passing: (Int) -> Double,
    ) {
        val gain = 10.0.pow(touch * log2(max(velocity, 0.02) / 0.8) / 10)
        // Na bateria cada peça tem a sua medida, e o som não depende de quanto a nota dura.
        val at = if (drum) pitches.indexOf(pitch).let { if (it < 0) return else it.toDouble() } else place(pitch)
        val length = if (drum) TIMES.last() else held
        var step = (from / LoudnessModel.STEP).toInt()
        var before = 0.0
        var time = 0.0
        while (step < steps.size && time < length) {
            time = min((step + 1) * LoudnessModel.STEP - from, length)
            val now = energy(at, time)
            steps[step] += (now - before) * gain * passing(step)
            before = now
            if (time < length) step++
        }
        if (drum) return
        val last = energy(at, length) - energy(at, max(0.0, length - 0.05))
        val tail = last / min(0.05, length) * release * gain
        // O rabo da nota cai pela metade a cada passo: a soma é a mesma, e o ouvido não percebe a forma dele.
        var left = tail
        while (step < steps.size && left > tail * 0.05) {
            steps[step] += left / 2 * passing(step)
            step++
            left /= 2
        }
    }

    private fun place(pitch: Int): Double = when {
        pitch <= pitches[0] -> 0.0
        pitch >= pitches[2] -> 2.0
        pitch <= pitches[1] -> (pitch - pitches[0]) / (pitches[1] - pitches[0]).toDouble()
        else -> 1 + (pitch - pitches[1]) / (pitches[2] - pitches[1]).toDouble()
    }

    private fun energy(at: Double, time: Double): Double {
        val low = min(at.toInt(), energy.lastIndex)
        val high = min(low + 1, energy.lastIndex)
        return energy(energy[low], time) + (energy(energy[high], time) - energy(energy[low], time)) * (at - low)
    }

    private fun energy(curve: DoubleArray, time: Double): Double {
        val k = TIMES.indexOfFirst { time <= it }
        if (k < 0) {
            // Mais longa que a medida: segue no passo do último trecho.
            val rate = (curve.last() - curve[curve.size - 2]) / (TIMES.last() - TIMES[TIMES.size - 2])
            return curve.last() + rate * (time - TIMES.last())
        }
        val t0 = if (k == 0) 0.0 else TIMES[k - 1]
        val e0 = if (k == 0) 0.0 else curve[k - 1]
        return e0 + (curve[k] - e0) * (time - t0) / (TIMES[k] - t0)
    }

    companion object {
        val TIMES = doubleArrayOf(0.05, 0.1, 0.2, 0.4, 0.8, 1.6, 3.2)

        /** Faixas de meia oitava, contadas da nota. A primeira fica uma oitava abaixo dela, onde alguns baixos têm o sub. */
        const val BANDS = 20
        const val FIRST_BAND = -2
    }
}
