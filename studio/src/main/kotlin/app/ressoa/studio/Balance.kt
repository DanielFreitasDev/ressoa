package app.ressoa.studio

import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SongRenderer
import app.ressoa.engine.SoundBank
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.mix.LoudnessModel
import app.ressoa.theory.mix.Voice

/** Todas as faixas de uma música, tocadas e medidas uma a uma, no volume em que entram na mistura. */
class Balance(val song: Song, bank: SoundBank) {
    val voices: List<Voice>

    init {
        bank.prepare(song)
        voices = song.tracks.indices.map { Voice(song.tracks[it].role, song.tracks[it].timbre, moments(it, bank)) }
    }

    /** O volume dos últimos 400 ms, medido a cada 85 ms. */
    private fun moments(index: Int, bank: SoundBank): DoubleArray {
        val own = song.tracks[index]
        // O bumbo continua batendo, mudo, para a faixa se abaixar como na mistura.
        val kick = song.tracks.filterIndexed { i, t -> i != index && t.role == Role.DRUMS && own.sound.sidechain > 0f }.map { it.mute() }
        val alone = song.copy(tracks = listOf(own) + kick, master = song.master.copy(glue = 0f, gainDb = -LOW))
        val moments = ArrayList<Double>()
        LoudnessMeter().use { meter ->
            SongRenderer(bank).render(alone) { sound, offset, frames ->
                meter.add(sound, offset, frames)
                moments += meter.read().momentary.let { if (it.isFinite()) it + LOW.toDouble() else LoudnessModel.SILENCE }
            }
        }
        return moments.toDoubleArray()
    }

    private fun Track.mute() = copy(
        sound = sound.copy(gainDb = -60f, reverb = 0f, delay = 0f, chorus = 0f),
        automation = automation.filter { it.target != AutomationTarget.GAIN_DB },
    )

    private companion object {
        /** Medido baixo, para o limitador não entrar, e devolvido ao volume de verdade. */
        const val LOW = 12f
    }
}
