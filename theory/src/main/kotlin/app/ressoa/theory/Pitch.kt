package app.ressoa.theory

import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/** As 12 classes de altura, com os nomes que aparecem na tela. */
object Pitch {
    const val A4_HZ = 440.0
    const val A4_MIDI = 69

    private val sharpsPt = listOf("Dó", "Dó♯", "Ré", "Ré♯", "Mi", "Fá", "Fá♯", "Sol", "Sol♯", "Lá", "Lá♯", "Si")
    private val flatsPt = listOf("Dó", "Ré♭", "Ré", "Mi♭", "Mi", "Fá", "Sol♭", "Sol", "Lá♭", "Lá", "Si♭", "Si")
    private val sharpsEn = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")
    private val flatsEn = listOf("C", "D♭", "D", "E♭", "E", "F", "G♭", "G", "A♭", "A", "B♭", "B")

    fun midiToHz(midi: Double): Double = A4_HZ * 2.0.pow((midi - A4_MIDI) / 12.0)
    fun midiToHz(midi: Int): Double = midiToHz(midi.toDouble())
    fun hzToMidi(hz: Double): Double = A4_MIDI + 12.0 * log2(hz / A4_HZ)

    fun pitchClass(midi: Int): Int = midi.mod(12)

    /** Oitava na numeração científica: o Lá de 440 Hz é Lá4, e 60 Hz fica perto de Si1. */
    fun octave(midi: Int): Int = midi.floorDiv(12) - 1

    fun className(pitchClass: Int, english: Boolean = false, flats: Boolean = false): String {
        val names = if (english) (if (flats) flatsEn else sharpsEn) else (if (flats) flatsPt else sharpsPt)
        return names[pitchClass.mod(12)]
    }

    /** Abaixo de 16 Hz a oitava é negativa, com o mesmo sinal de menos dos cents: o hífen pareceria separar a nota do número. */
    fun name(midi: Int, english: Boolean = false, flats: Boolean = false): String {
        val octave = octave(midi)
        return className(pitchClass(midi), english, flats) + if (octave < 0) "\u2212${-octave}" else "$octave"
    }

    fun nearest(hz: Double): NearestNote {
        val exact = hzToMidi(hz)
        val midi = exact.roundToInt()
        return NearestNote(midi, ((exact - midi) * 100.0).roundToInt())
    }
}

/** A nota mais próxima de uma frequência e a distância até ela, em centésimos de semitom. */
data class NearestNote(val midi: Int, val cents: Int) {
    fun label(english: Boolean = false): String {
        val note = Pitch.name(midi, english)
        return when {
            cents == 0 -> note
            cents > 0 -> "$note, +$cents cents"
            else -> "$note, \u2212${-cents} cents"
        }
    }
}
