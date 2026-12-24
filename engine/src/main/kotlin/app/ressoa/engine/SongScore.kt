package app.ressoa.engine

import app.ressoa.theory.Chord
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song

/**
 * A partitura do jeito que quem desenha precisa: todas as notas na ordem do tempo, com o suingue já aplicado, como o motor as toca.
 *
 * Nasce pronta em [SongCompiler.compile] e não muda mais, então qualquer thread pode ler. Nenhuma consulta aloca memória.
 */
class SongScore internal constructor(val song: Song, notes: IntArray, private val sections: IntArray) {
    val size = notes.size / 5
    val lengthTicks: Int get() = song.lengthTicks
    val start = IntArray(size)
    val end = IntArray(size)
    val pitch = IntArray(size)
    val track = IntArray(size)

    /** Força, de 0 a 1. */
    val velocity = FloatArray(size)

    /** O papel de cada faixa. O número da faixa é também o canal do motor em que ela toca. */
    val roles = Array(song.tracks.size) { song.tracks[it].role }

    /** Duração da nota mais longa: quem procura o que ainda soa não precisa olhar mais para trás do que isso. */
    val longest: Int

    /** Números das notas da melodia, na ordem do tempo. Sem faixa de melodia, vale a que mais se parece com uma. */
    val melody: IntArray

    /** Tem bumbo na bateria: a batida vem dele, e não do que se mede no som. */
    val hasKicks: Boolean

    /** O bumbo é de bateria eletrônica: música de pista. O de uma orquestra marca o ápice, mas não pede caixa de som. */
    val isClub: Boolean

    private val chordTicks = IntArray(song.chords.size) { song.chords[it].tick }

    init {
        // Tique na parte alta e número da nota na baixa: ordenar números simples custa bem menos do que ordenar objetos.
        val order = LongArray(size) { (notes[it * 5].toLong() shl 32) or it.toLong() }
        order.sort()
        var longest = 0
        var kicks = false
        var club = false
        for (i in 0 until size) {
            val at = order[i].toInt() * 5
            start[i] = notes[at]
            end[i] = notes[at] + notes[at + 1]
            track[i] = notes[at + 2]
            pitch[i] = notes[at + 3]
            velocity[i] = notes[at + 4] / 127f
            longest = maxOf(longest, notes[at + 1])
            if (roles[track[i]] == Role.DRUMS && pitch[i] in KICKS) {
                kicks = true
                club = club || Kit.byId(song.tracks[track[i]].timbre)?.recorded == false
            }
        }
        this.longest = longest
        hasKicks = kicks
        isClub = club
        val lead = LEADS.firstOrNull { role -> song.tracks.any { it.role == role && it.notes.isNotEmpty() } }
        melody = if (lead == null) IntArray(0) else (0 until size).filter { roles[track[it]] == lead }.toIntArray()
    }

    fun role(note: Int): Role = roles[track[note]]

    /** A primeira nota que começa em [tick] ou depois; [size] quando não há mais nenhuma. */
    fun firstFrom(tick: Double): Int {
        var low = 0
        var high = size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (start[mid] < tick) low = mid + 1 else high = mid
        }
        return low
    }

    val sectionCount: Int get() = sections.size / 2

    fun sectionStart(section: Int): Int = sections[section * 2]

    fun sectionEnd(section: Int): Int = if (section + 1 < sectionCount) sections[section * 2 + 2] else lengthTicks

    fun sectionKind(section: Int): SectionKind = KINDS[sections[section * 2 + 1]]

    /** A seção em [tick], ou -1 antes da primeira. */
    fun sectionAt(tick: Double): Int {
        var at = sectionCount - 1
        while (at >= 0 && sectionStart(at) > tick) at--
        return at
    }

    /** O acorde em [tick]; nulo antes do primeiro ou em música sem cifra. */
    fun chordAt(tick: Double): Chord? {
        var low = 0
        var high = chordTicks.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (chordTicks[mid] <= tick) low = mid + 1 else high = mid
        }
        return if (low == 0) null else song.chords[low - 1].chord
    }

    private companion object {
        val KICKS = 35..36
        val LEADS = listOf(Role.MELODY, Role.COUNTER, Role.ARPEGGIO, Role.HARMONY, Role.PAD, Role.BASS, Role.SUB)
        val KINDS = SectionKind.entries.toTypedArray()
    }
}
