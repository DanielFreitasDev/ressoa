package app.ressoa.theory

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** Escalas usadas pela Grade, pelo compositor e pelas sugestões. Os passos contam semitons a partir da tônica. */
@Serializable
enum class ScaleKind(val steps: List<Int>, val minorish: Boolean) {
    MAJOR(listOf(0, 2, 4, 5, 7, 9, 11), false),
    NATURAL_MINOR(listOf(0, 2, 3, 5, 7, 8, 10), true),
    HARMONIC_MINOR(listOf(0, 2, 3, 5, 7, 8, 11), true),
    MELODIC_MINOR(listOf(0, 2, 3, 5, 7, 9, 11), true),
    DORIAN(listOf(0, 2, 3, 5, 7, 9, 10), true),
    PHRYGIAN(listOf(0, 1, 3, 5, 7, 8, 10), true),
    LYDIAN(listOf(0, 2, 4, 6, 7, 9, 11), false),
    MIXOLYDIAN(listOf(0, 2, 4, 5, 7, 9, 10), false),
    MAJOR_PENTATONIC(listOf(0, 2, 4, 7, 9), false),
    MINOR_PENTATONIC(listOf(0, 3, 5, 7, 10), true),
    BLUES(listOf(0, 3, 5, 6, 7, 10), true),
    /** Modo do baião: mixolídio com a quarta aumentada. */
    NORTHEASTERN(listOf(0, 2, 4, 6, 7, 9, 10), false),
    PHRYGIAN_DOMINANT(listOf(0, 1, 4, 5, 7, 8, 10), true),
    HIRAJOSHI(listOf(0, 2, 3, 7, 8), true),
    WHOLE_TONE(listOf(0, 2, 4, 6, 8, 10), false),
    CHROMATIC((0..11).toList(), false),
}

@Serializable
data class Scale(val tonic: Int, val kind: ScaleKind) {
    val pitchClasses: List<Int> get() = kind.steps.map { (tonic + it).mod(12) }
    val size: Int get() = kind.steps.size

    /** Escreve-se com bemóis: vale a grafia que menos repete letras e, no empate, a do tom de mesmo nome. */
    val prefersFlats: Boolean get() {
        fun letters(flats: Boolean) = pitchClasses.distinctBy { Pitch.className(it, english = true, flats)[0] }.size
        return when (letters(true).compareTo(letters(false))) {
            1 -> true
            -1 -> false
            else -> Key(tonic, kind.minorish).prefersFlats
        }
    }

    operator fun contains(midi: Int): Boolean = (midi - tonic).mod(12) in kind.steps

    /** Altura do grau [degree], contado de zero a partir da tônica mais próxima de [aroundMidi]; aceita graus negativos. */
    fun pitch(degree: Int, aroundMidi: Int = 60): Int {
        val base = aroundMidi - (aroundMidi - tonic).mod(12)
        return base + 12 * degree.floorDiv(size) + kind.steps[degree.mod(size)]
    }

    /** Grau da nota, contado como em [pitch], ou null se ela não pertence à escala. */
    fun degree(midi: Int, aroundMidi: Int = 60): Int? {
        val base = aroundMidi - (aroundMidi - tonic).mod(12)
        val index = kind.steps.indexOf((midi - base).mod(12))
        return if (index < 0) null else (midi - base).floorDiv(12) * size + index
    }

    /** A nota da escala mais próxima; no empate, a de baixo. */
    fun snap(midi: Int): Int = (0..6).firstNotNullOf { d -> listOf(midi - d, midi + d).firstOrNull { it in this } }

    fun notesBetween(low: Int, high: Int): List<Int> = (low..high).filter { it in this }
}

/** Tom de uma música ou de um trecho: Dó maior, Lá menor... */
@Serializable
data class Key(val tonic: Int, val minor: Boolean) {
    val scale: Scale get() = Scale(tonic.mod(12), if (minor) ScaleKind.NATURAL_MINOR else ScaleKind.MAJOR)
    val prefersFlats: Boolean get() = (if (minor) tonic + 3 else tonic).mod(12) in setOf(1, 3, 5, 8, 10)

    /** O acorde se escreve com bemóis: pelo tom ou porque baixou um grau dele. Grau que subiu, como a sensível do menor, leva sustenido. */
    fun flatsFor(chord: Chord): Boolean {
        val step = (chord.root - tonic).mod(12)
        return when {
            step in scale.kind.steps -> prefersFlats
            step in setOf(1, 3, 8, 10) -> true
            else -> prefersFlats && !minor
        }
    }

    fun label(english: Boolean = false): String {
        val name = Pitch.className(tonic, english, prefersFlats)
        return if (english) "$name ${if (minor) "minor" else "major"}" else "$name ${if (minor) "menor" else "maior"}"
    }

    companion object {
        // Perfis de Krumhansl e Kessler: quanto cada grau "pertence" ao tom na percepção de ouvintes.
        private val majorProfile = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        private val minorProfile = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

        /** Tom mais provável de um conjunto de notas, pesado pela duração. */
        fun detect(notes: List<Note>): Key {
            val weight = DoubleArray(12)
            notes.forEach { weight[it.pitch.mod(12)] += it.length.toDouble() }
            return (0..11).flatMap { t -> listOf(Key(t, false), Key(t, true)) }.maxBy { key ->
                correlation(weight, if (key.minor) minorProfile else majorProfile, key.tonic)
            }
        }

        private fun correlation(weight: DoubleArray, profile: DoubleArray, tonic: Int): Double {
            val meanW = weight.average()
            val meanP = profile.average()
            var top = 0.0
            var w2 = 0.0
            var p2 = 0.0
            for (i in 0..11) {
                val w = weight[(i + tonic).mod(12)] - meanW
                val p = profile[i] - meanP
                top += w * p
                w2 += w * w
                p2 += p * p
            }
            return if (abs(w2) < 1e-12) 0.0 else top / kotlin.math.sqrt(w2 * p2)
        }
    }
}
