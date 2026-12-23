package app.ressoa.theory.mix

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Track
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Uma faixa diante de quem mistura: o papel dela e o volume a cada instante, em LUFS. */
class Voice(val role: Role, val timbre: String, val moments: DoubleArray) {
    val lufs: Double = LoudnessModel.integrated(moments)
}

/** O volume da melodia menos o do resto, em cada instante em que ela soa, do pior para o melhor. */
class Lead(private val sorted: List<Double>) {
    fun at(share: Double): Double = sorted.getOrElse(((sorted.size - 1) * share).toInt()) { Double.NaN }

    val median: Double get() = at(0.5)

    /** Parte do tempo em que o resto cobre a melodia. */
    val covered: Double get() = sorted.count { it < COVERED }.toDouble() / sorted.size.coerceAtLeast(1)

    private companion object {
        const val COVERED = -2.0
    }
}

/**
 * Onde cada papel fica na mistura: quantos LU atrás da melodia, com [slack] de folga para os dois lados, e entre quanto e quanto a
 * melodia passa do resto somado, no meio do tempo.
 */
class Places(private val behind: Map<Role, Double>, val least: Double, val most: Double, val slack: Double = 2.5) {
    fun of(role: Role): Double = behind[role] ?: 8.0

    companion object {
        /** Música de tema e acompanhamento: a melodia manda. */
        val SONG = Places(
            mapOf(
                Role.COUNTER to 5.0, Role.HARMONY to 8.0, Role.PAD to 10.0, Role.ARPEGGIO to 8.0, Role.BASS to 4.0, Role.SUB to 6.0,
                Role.DRUMS to 6.0, Role.EFFECTS to 8.0,
            ),
            least = 3.0, most = 7.0,
        )

        /** Música de pista: a batida e o grave andam lado a lado com o tema. */
        val CLUB = Places(
            mapOf(
                Role.COUNTER to 4.0, Role.HARMONY to 6.0, Role.PAD to 8.0, Role.ARPEGGIO to 7.0, Role.BASS to 3.0, Role.SUB to 5.0,
                Role.DRUMS to 1.0, Role.EFFECTS to 8.0,
            ),
            least = 0.0, most = 4.0,
        )

        /** Treme-caixa: o grave passa à frente, e o tema ainda se ouve por cima dele. */
        val SHAKER = Places(
            mapOf(
                Role.COUNTER to 6.0, Role.HARMONY to 9.0, Role.PAD to 11.0, Role.ARPEGGIO to 9.0, Role.BASS to 0.0, Role.SUB to 0.0,
                Role.DRUMS to 6.0, Role.EFFECTS to 9.0,
            ),
            least = -1.0, most = 4.0,
        )
    }
}

/**
 * Acerta o volume das faixas como quem mistura um disco: a melodia à frente e cada papel no seu lugar atrás dela. O que já está perto
 * do lugar fica como está.
 */
object AutoMix {
    /**
     * Mistura pelo volume estimado, sem tocar nada: leva poucos milissegundos. É o que o app usa no que nasce nele. As faixas de
     * [keep] ficam no volume em que estão, e a música inteira sai perto de [TARGET_LUFS].
     *
     * Sem [filters], os cortes de grave e de agudo não entram na conta. É assim que nascem as faixas eletrônicas prontas: o volume delas
     * foi acertado depois, faixa a faixa, com o motor.
     */
    fun mix(song: Song, places: Places = Places.SONG, keep: List<Track> = emptyList(), filters: Boolean = true): Song {
        val powers = powers(song, filters)
        val voices = song.tracks.mapIndexed { i, t -> Voice(t.role, t.timbre, LoudnessModel.moments(powers[i])) }
        val change = changes(voices, places).mapIndexed { i, c -> if (song.tracks[i] in keep) 0.0 else c }.toDoubleArray()
        return song.copy(
            tracks = song.tracks.mapIndexed { i, t -> t.withGain(((t.sound.gainDb + change[i]) * 10).roundToInt() / 10f) },
            master = song.master.copy(gainDb = level(song, powers, change)),
        )
    }

    /** Quantos dB somar à música inteira para ela sair em [TARGET_LUFS]. */
    fun level(song: Song): Float = level(song, powers(song), DoubleArray(song.tracks.size))

    private fun level(song: Song, powers: List<DoubleArray>, change: DoubleArray): Float {
        val power = together(powers, change)
        val lufs = LoudnessModel.integrated(LoudnessModel.moments(power))
        val loudness = LoudnessModel.glued(lufs, song.master.glue, LoudnessModel.peaks(power))
        return if (loudness > LoudnessModel.SILENCE) (TARGET_LUFS - loudness).toFloat().coerceIn(-24f, 12f) else 0f
    }

    private fun powers(song: Song, filters: Boolean = true): List<DoubleArray> {
        val map = TempoMap(song)
        return song.tracks.map { LoudnessModel.power(song, it, map, filters) }
    }

    /** A potência de todas as faixas somadas, em cada passo. */
    private fun together(powers: List<DoubleArray>, change: DoubleArray): DoubleArray {
        val gains = DoubleArray(change.size) { 10.0.pow(change[it] / 10) }
        return DoubleArray(powers.maxOfOrNull { it.size } ?: 0) { i -> powers.indices.sumOf { powers[it][i] * gains[it] } }
    }

    /** Quanto mudar cada faixa, em dB. A melodia fica parada. */
    fun changes(voices: List<Voice>, places: Places = Places.SONG): DoubleArray {
        val melody = voices.indexOfFirst { it.role == Role.MELODY }
        if (melody < 0 || voices[melody].lufs <= LoudnessModel.SILENCE) return DoubleArray(voices.size)
        val change = DoubleArray(voices.size) { k ->
            if (k == melody || voices[k].lufs <= LoudnessModel.SILENCE) return@DoubleArray 0.0
            val place = places.of(voices[k].role)
            val behind = voices[melody].lufs - voices[k].lufs
            // Quem foi escrito para soar baixinho, como um triângulo, não vira solista.
            (behind - behind.coerceIn(place - places.slack, place + places.slack)).coerceAtMost(6.0)
        }
        val lead = lead(voices, change).median
        if (lead.isNaN()) return change
        val push = lead - lead.coerceIn(places.least, places.most)
        // Em peça de um instrumento só, quem reparte a força entre as mãos é a partitura: só se corrige melodia encoberta.
        val solo = voices.map { it.timbre }.distinct().size == 1
        return DoubleArray(change.size) { if (it == melody || solo && push > 0) change[it] else change[it] + push.coerceIn(-8.0, 4.0) }
    }

    /** Como a melodia fica diante do resto se cada faixa mudar [change] dB. */
    fun lead(voices: List<Voice>, change: DoubleArray = DoubleArray(voices.size)): Lead {
        val melody = voices.indexOfFirst { it.role == Role.MELODY }
        if (melody < 0) return Lead(emptyList())
        val own = voices[melody]
        return Lead(
            own.moments.indices.filter { own.moments[it] > own.lufs - ACTIVE }.map { i ->
                var rest = 1e-12
                voices.forEachIndexed { k, v ->
                    if (k != melody) rest += 10.0.pow((v.moments.getOrElse(i) { LoudnessModel.SILENCE } + change[k] - relief(v.role)) / 10)
                }
                own.moments[i] + change[melody] - 10 * log10(rest)
            }.sorted(),
        )
    }

    /** O grave esconde pouco uma melodia duas oitavas acima dele, e a batida só a cobre por um instante. */
    private fun relief(role: Role) = when (role) {
        Role.BASS, Role.SUB -> 5.0
        Role.DRUMS -> 3.0
        else -> 0.0
    }

    /** Volume com que toda música sai do app. */
    const val TARGET_LUFS = -16.0

    /** A melodia conta como presente até 12 LU abaixo do volume dela. */
    private const val ACTIVE = 12.0
}

/** Muda o ganho da faixa, e junto a curva de volume, que vale no lugar dele. */
fun Track.withGain(gainDb: Float): Track {
    val change = gainDb - sound.gainDb
    if (change == 0f) return this
    return copy(
        sound = sound.copy(gainDb = gainDb),
        automation = automation.map { lane ->
            if (lane.target != AutomationTarget.GAIN_DB) return@map lane
            lane.copy(points = lane.points.map { it.copy(value = it.value + change) })
        },
    )
}

/** A mesma faixa em outro instrumento, no volume em que ela já soava. */
fun Song.recast(track: Track, timbre: String): Track {
    val other = track.copy(timbre = timbre)
    if (track.notes.isEmpty()) return other
    val map = TempoMap(this)
    val change = LoudnessModel.integrated(LoudnessModel.moments(this, track, map)) -
        LoudnessModel.integrated(LoudnessModel.moments(this, other, map))
    return other.withGain(((track.sound.gainDb + change) * 10).roundToInt().coerceIn(-300, 120) / 10f)
}
