package app.ressoa.theory

import kotlinx.serialization.Serializable

/** [symbol] é a cifra que se lê no Brasil; [english], a dos países de língua inglesa, onde "7M" não existe. */
@Serializable
enum class ChordQuality(val intervals: List<Int>, val symbol: String, val english: String = symbol) {
    MAJOR(listOf(0, 4, 7), ""),
    MINOR(listOf(0, 3, 7), "m"),
    DIMINISHED(listOf(0, 3, 6), "°"),
    AUGMENTED(listOf(0, 4, 8), "+"),
    SUS2(listOf(0, 2, 7), "sus2"),
    SUS4(listOf(0, 5, 7), "sus4"),
    POWER(listOf(0, 7), "5"),
    MAJOR6(listOf(0, 4, 7, 9), "6"),
    MINOR6(listOf(0, 3, 7, 9), "m6"),
    DOMINANT7(listOf(0, 4, 7, 10), "7"),
    MAJOR7(listOf(0, 4, 7, 11), "7M", "maj7"),
    MINOR7(listOf(0, 3, 7, 10), "m7"),
    HALF_DIMINISHED(listOf(0, 3, 6, 10), "m7(♭5)"),
    DIMINISHED7(listOf(0, 3, 6, 9), "°7"),
    DOMINANT9(listOf(0, 4, 7, 10, 14), "9"),
    MAJOR9(listOf(0, 4, 7, 11, 14), "7M(9)", "maj9"),
    MINOR9(listOf(0, 3, 7, 10, 14), "m7(9)", "m9"),
    MINOR_MAJOR7(listOf(0, 3, 7, 11), "m(7M)", "m(maj7)"),
    DOMINANT7_SUS4(listOf(0, 5, 7, 10), "7sus4"),
    DOMINANT7_FLAT9(listOf(0, 4, 7, 10, 13), "7(♭9)"),
    ;

    val minor: Boolean get() = 3 in intervals

    /** De 0 (repouso) a 1 (pede resolução). A Aurora se agita com este número. */
    val tension: Float
        get() = when (this) {
            MAJOR, MINOR, POWER -> 0f
            MAJOR6, SUS2, MINOR6 -> 0.15f
            MAJOR7, MINOR7, MAJOR9, MINOR9 -> 0.25f
            SUS4, DOMINANT7_SUS4 -> 0.4f
            DOMINANT7, DOMINANT9 -> 0.6f
            MINOR_MAJOR7, AUGMENTED -> 0.7f
            HALF_DIMINISHED, DOMINANT7_FLAT9, DIMINISHED -> 0.85f
            DIMINISHED7 -> 1f
        }
}

@Serializable
data class Chord(val root: Int, val quality: ChordQuality, val bass: Int = root) {
    val pitchClasses: List<Int> get() = quality.intervals.map { (root + it).mod(12) }

    operator fun contains(midi: Int): Boolean = midi.mod(12) in pitchClasses

    fun transpose(semitones: Int): Chord = Chord((root + semitones).mod(12), quality, (bass + semitones).mod(12))

    fun label(english: Boolean = false, flats: Boolean = false): String {
        val name = Pitch.className(root, english, flats) + if (english) quality.english else quality.symbol
        return if (bass.mod(12) == root.mod(12)) name else "$name/${Pitch.className(bass, english, flats)}"
    }

    /** A cifra como se escreve dentro de [key]: Lá♯ em Fá maior é Si♭, e o acorde emprestado de Dó menor em Dó maior é Lá♭. */
    fun label(key: Key, english: Boolean = false): String = label(english, key.flatsFor(this))
}
