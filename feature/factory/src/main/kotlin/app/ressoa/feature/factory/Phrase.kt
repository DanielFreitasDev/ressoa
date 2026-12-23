package app.ressoa.feature.factory

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound

/**
 * A frase curta que mostra o timbre. As notas começam a cada colcheia, para um controle mexido se ouvir logo na seguinte, mas duram o
 * dobro: assim um som que cresce devagar também aparece. No fim há um respiro, para ouvir o que sobra ao soltar.
 */
internal object Phrase {
    private const val EIGHTH = Song.PPQ / 2

    /** A primeira nota espera um instante: é o tempo de o motor receber o timbre da bancada. */
    private const val WAIT = 60
    private const val BPM = 104.0
    private val steps = intArrayOf(0, 7, 12, 16, 14, 12, 7, 4, 9, 7, 12, 14, 16, 12)
    private const val EIGHTHS = 16

    /** O trecho que se repete. */
    val loop = WAIT until WAIT + EIGHTHS * EIGHTH

    /** A frase a partir da nota [root]. */
    fun of(root: Int, title: String) = Song(
        id = "fabrica-$root", title = title, lengthTicks = loop.last + 1, tempos = listOf(TempoMark(0, BPM)),
        tracks = listOf(
            Track(
                Role.MELODY, "user:bancada", sound = TrackSound(reverb = 0f),
                notes = steps.mapIndexed { i, step ->
                    val last = i == steps.lastIndex
                    Note(WAIT + i * EIGHTH, if (last) EIGHTH else EIGHTH * 2 - 20, root + step, if (i % 4 == 0) 104 else 92)
                },
            ),
        ),
    )

    /** Um som que entra devagar pede uma frase mais lenta: até metade da velocidade. */
    fun speedFor(attack: Float): Double = (0.6 / attack.coerceAtLeast(0.01f)).coerceIn(0.5, 1.0)
}
