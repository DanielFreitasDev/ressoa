package app.ressoa.theory.suggest

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Key
import app.ressoa.theory.Note
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind

/** Os acordes que se montam só com as notas de uma escala. Numa pentatônica faltam terças, e entram os de quarta e de segunda. */
internal class ScaleChords(val scale: Scale) {
    private val tones = scale.pitchClasses.toSet()

    /** Do mais estável ao mais colorido em cada fundamental, e as fundamentais na ordem dos graus. */
    val all: List<Chord> = scale.pitchClasses.flatMap { root ->
        order.map { Chord(root, it) }.filter { chord -> chord.pitchClasses.all { it in tones } }
    }

    val home: Chord = all.firstOrNull { it.root == scale.tonic } ?: all.first()

    /** O acorde mais simples em cada fundamental, sem o da casa: os que servem de caminho. */
    val away: List<Chord> = all.filter { it.root != home.root }.distinctBy { it.root }

    /**
     * Quanto o acorde cria vontade de voltar para casa: fundamental a uma quinta ou a um passo da tônica, tensão própria, e poucas notas
     * que a casa já tem.
     */
    fun pull(chord: Chord): Float {
        val way = when ((chord.root - scale.tonic).mod(12)) {
            7 -> 1f
            10, 1, 2, 11 -> 0.6f
            5 -> 0.4f
            else -> 0f
        }
        return way + 0.8f * chord.quality.tension - 0.4f * chord.pitchClasses.count { it in home.pitchClasses }
    }

    companion object {
        private val order = listOf(
            ChordQuality.MAJOR, ChordQuality.MINOR, ChordQuality.DOMINANT7, ChordQuality.MINOR7, ChordQuality.MAJOR7, ChordQuality.SUS4,
            ChordQuality.SUS2, ChordQuality.DOMINANT7_SUS4, ChordQuality.MAJOR6, ChordQuality.MINOR6, ChordQuality.HALF_DIMINISHED,
            ChordQuality.DIMINISHED, ChordQuality.AUGMENTED, ChordQuality.DIMINISHED7,
        )

        /** Sete notas ou mais: abaixo disso a escala não tem todos os graus, e um tom tocado no Teclado sempre tem. */
        private val modes = ScaleKind.entries.filter { it.steps.size == 7 }

        /** A escala que manda nos acordes quando a pessoa escolheu [scale]. Com as doze notas liberadas, quem manda é o tom. */
        fun chosen(scale: Scale, played: List<Note>): Scale {
            if (scale.kind != ScaleKind.CHROMATIC) return scale
            fun heard(step: Int) = played.filter { (it.pitch - scale.tonic).mod(12) == step }.sumOf { it.length }
            return Key(scale.tonic, minor = heard(3) > heard(4)).scale
        }

        /** O modo do que foi tocado sem escala escolhida: um Si♭ insistente em Dó é nordestino ou mixolídio. Nulo quando o tom basta. */
        fun mode(played: List<Note>, key: Key): Scale? {
            val heard = played.map { it.pitch.mod(12) }.toSet()
            if (key.pitchClasses.containsAll(heard)) return null
            val home = key.scale.kind.steps
            return modes.filter { (4 in it.steps) != key.minor }.map { Scale(key.tonic, it) }
                .filter { it.pitchClasses.containsAll(heard) }.minByOrNull { mode -> mode.kind.steps.count { it !in home } }
        }
    }
}
