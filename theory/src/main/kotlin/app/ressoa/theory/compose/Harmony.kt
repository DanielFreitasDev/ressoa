package app.ressoa.theory.compose

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Key
import app.ressoa.theory.ScaleKind

/** Papel do acorde na frase: repouso, afastamento ou pedido de volta. */
enum class HarmonicFunction {
    TONIC, PREDOMINANT, DOMINANT;

    companion object {
        /**
         * Além de V e vii°, contam como dominante o ♭VII e o v (música modal, rock, baião) e o ♭II (frígio e
         * substituto do V na bossa): são os acordes que, nesses estilos, fazem a cadência.
         */
        fun of(chord: Chord, tonic: Int): HarmonicFunction = when ((chord.root - tonic).mod(12)) {
            0 -> TONIC
            1, 7, 10, 11 -> DOMINANT
            else -> PREDOMINANT
        }
    }
}

/**
 * Acordes escritos em numerais romanos: maiúsculo é maior, minúsculo é menor, `♭` se escreve `b`.
 * Exemplos: `I`, `ii7`, `bVII`, `V7b9`, `viiø`, `V/3` (terça no baixo), `IV/1` (tônica no baixo).
 */
object Roman {
    private val pattern = Regex("([b#]?)([IV]+|[iv]+)([^/]*)(?:/([1357]))?")
    private val degrees = mapOf("I" to 0, "II" to 2, "III" to 4, "IV" to 5, "V" to 7, "VI" to 9, "VII" to 11)
    private val majorForms = mapOf(
        "" to ChordQuality.MAJOR, "5" to ChordQuality.POWER, "6" to ChordQuality.MAJOR6, "7" to ChordQuality.DOMINANT7,
        "9" to ChordQuality.DOMINANT9, "maj7" to ChordQuality.MAJOR7, "maj9" to ChordQuality.MAJOR9, "sus2" to ChordQuality.SUS2,
        "sus4" to ChordQuality.SUS4, "7sus4" to ChordQuality.DOMINANT7_SUS4, "7b9" to ChordQuality.DOMINANT7_FLAT9,
        "+" to ChordQuality.AUGMENTED,
    )
    private val minorForms = mapOf(
        "" to ChordQuality.MINOR, "5" to ChordQuality.POWER, "6" to ChordQuality.MINOR6, "7" to ChordQuality.MINOR7,
        "9" to ChordQuality.MINOR9,
        "maj7" to ChordQuality.MINOR_MAJOR7, "ø" to ChordQuality.HALF_DIMINISHED, "°" to ChordQuality.DIMINISHED,
        "°7" to ChordQuality.DIMINISHED7,
    )

    fun chord(text: String, tonic: Int): Chord {
        val match = requireNotNull(pattern.matchEntire(text)) { "acorde inválido: $text" }
        val (accidental, numeral, suffix, slash) = match.destructured
        val shift = when (accidental) { "b" -> -1; "#" -> 1; else -> 0 }
        val root = (tonic + degrees.getValue(numeral.uppercase()) + shift).mod(12)
        val forms = if (numeral[0].isUpperCase()) majorForms else minorForms
        val quality = requireNotNull(forms[suffix]) { "acorde inválido: $text" }
        val bass = when (slash) {
            "" -> root
            "1" -> tonic.mod(12)
            else -> (root + quality.intervals[(slash.toInt() - 1) / 2]).mod(12)
        }
        return Chord(root, quality, bass)
    }

    /** Uma frase são 4 células separadas por `|`; os acordes de uma célula dividem o tempo dela por igual. */
    fun phrase(text: String, tonic: Int): List<List<Chord>> =
        text.split('|').map { cell -> cell.trim().split(' ').filter { it.isNotEmpty() }.map { chord(it, tonic) } }
}

/** Pergunta e resposta: a primeira para na dominante, a segunda volta para casa. */
data class Period(val question: String, val answer: String)

/** Repertório de progressões de um modo, por parte da música. */
class HarmonyBook(val a: List<Period>, val b: List<Period>, val outro: List<String>)

/** Acorde que vale a partir de um tique. */
class ChordLine(marks: List<Pair<Int, Chord>>) {
    private val ticks = IntArray(marks.size) { marks[it].first }
    private val chords = marks.map { it.second }
    val size: Int get() = chords.size

    fun at(tick: Int): Chord = chords[index(tick)]

    /** Primeiro tique depois de [tick] em que o acorde muda, ou [fallback]. */
    fun nextChange(tick: Int, fallback: Int): Int = ticks.getOrElse(index(tick) + 1) { fallback }

    private fun index(tick: Int): Int {
        var low = 0
        var high = ticks.size - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (ticks[mid] <= tick) low = mid else high = mid - 1
        }
        return low
    }
}

object LocalScale {
    /**
     * Notas disponíveis sobre um acorde: a escala do tom, com os graus que o acorde altera já trocados.
     * No V de Lá menor, por exemplo, o Sol dá lugar ao Sol♯, senão a melodia briga com a sensível.
     */
    fun of(tonic: Int, kind: ScaleKind, chord: Chord): Set<Int> {
        val scale = kind.steps.map { (tonic + it).mod(12) }.toMutableSet()
        val chordTones = chord.pitchClasses
        chord.quality.intervals.forEachIndexed { i, interval ->
            val tone = (chord.root + interval).mod(12)
            if (tone in scale) return@forEachIndexed
            val raised = (interval == 4) || (i == 0 && 6 in chord.quality.intervals)
            val replaced = (if (raised) tone - 1 else tone + 1).mod(12)
            if (replaced !in chordTones) scale -= replaced
            scale += tone
        }
        return scale.toSortedSet()
    }
}

val Key.pitchClass: Int get() = tonic.mod(12)
