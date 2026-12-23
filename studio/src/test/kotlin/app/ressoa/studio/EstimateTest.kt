package app.ressoa.studio

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.mix.LoudnessModel
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** O app mistura o que compõe sem tocar nada: o volume que ele calcula para uma faixa precisa ser o que o motor toca. */
class EstimateTest {
    private val studio = Studio(File(System.getProperty("ressoa.root")))

    private fun line(timbre: String, pitch: Int, sound: TrackSound, vararg lanes: AutomationLane): Song {
        val notes = List(16) { Note(it * Song.PPQ, Song.PPQ - 40, pitch + it % 4 * 2, 100) }
        val track = Track(Role.BASS, timbre, notes, sound = sound, automation = lanes.toList())
        return Song("t", "t", listOf(track), lengthTicks = 16 * Song.PPQ)
    }

    /** Quanto a conta passa do som, em dB. */
    private fun error(song: Song): Double {
        val heard = Balance(song, studio.bank).voices.single().lufs
        return LoudnessModel.integrated(LoudnessModel.moments(song, song.tracks.single())) - heard
    }

    @Test
    fun `a conta do volume acompanha os cortes da mesa`() {
        val voices = listOf("bass-synthwave" to 33, "bass-acid" to 36, "bass-reese" to 33, "supersaw" to 60, "piano" to 48, "organ" to 55)
        val opening = AutomationLane(AutomationTarget.LOW_PASS_HZ, listOf(AutomationPoint(0, 120f), AutomationPoint(16 * Song.PPQ, 6_000f)))
        val ring = AutomationLane(AutomationTarget.RESONANCE, listOf(AutomationPoint(0, 0.6f)))
        val wrong = mutableListOf<String>()
        for ((timbre, pitch) in voices) {
            val songs = mapOf(
                "sem corte" to line(timbre, pitch, TrackSound()),
                "agudos acima de 250 Hz" to line(timbre, pitch, TrackSound(highCutHz = 250f)),
                "graves abaixo de 400 Hz" to line(timbre, pitch, TrackSound(lowCutHz = 400f)),
                "corte que abre" to line(timbre, pitch, TrackSound(), opening),
                "corte que abre e canta" to line(timbre, pitch, TrackSound(), opening, ring),
            )
            for ((cut, song) in songs) {
                val error = error(song)
                if (abs(error) > 2.5) wrong += "$timbre, $cut: %.1f dB".format(error)
            }
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }
}
