package app.ressoa.engine

import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.midi.Swing
import kotlin.math.max

/** A música em vetores simples, pronta para o motor. Tudo aqui já tem o suingue aplicado. */
class CompiledSong internal constructor(
    val lengthTicks: Int,
    /** Cinco números por nota: tique, duração, faixa, altura e força de 1 a 127. */
    val notes: IntArray,
    internal val tempoTicks: IntArray,
    internal val tempoBpm: DoubleArray,
    /** Tique, tempos e unidade. */
    internal val meters: IntArray,
    /** Tique e papel, na ordem do tempo. */
    val sections: IntArray,
    /** Faixa, controle e quantos pontos ela usa de [laneTicks] e [laneValues]. */
    internal val lanes: IntArray,
    internal val laneTicks: IntArray,
    internal val laneValues: FloatArray,
    /** Um bloco de [ChannelControl] por faixa. */
    internal val sounds: FloatArray,
    /** Um por faixa: 1 é bateria, 2 é legato. */
    internal val flags: IntArray,
    internal val master: FloatArray,
    /** As mesmas notas, para quem desenha. */
    val score: SongScore,
) {
    val trackCount: Int get() = flags.size

    fun sectionKind(index: Int): SectionKind? = sections.getOrNull(index * 2 + 1)?.let(SectionKind.entries::get)
}

object SongCompiler {
    const val MAX_TRACKS = 16

    /** Pode levar alguns milissegundos em músicas longas: chame fora da thread da interface. */
    fun compile(song: Song): CompiledSong {
        require(song.tracks.size in 1..MAX_TRACKS) { "o motor toca de 1 a $MAX_TRACKS faixas, e a música tem ${song.tracks.size}" }
        require(song.lengthTicks > 0) { "música sem duração" }
        val swing = Swing(song)
        val notes = IntArray(song.noteCount * 5)
        var at = 0
        song.tracks.forEachIndexed { index, track ->
            track.notes.forEach { note ->
                val start = swing.apply(note.start)
                notes[at++] = start
                notes[at++] = max(1, swing.apply(note.end) - start)
                notes[at++] = index
                notes[at++] = note.pitch
                notes[at++] = note.velocity.coerceIn(1, 127)
            }
        }
        val lanes = song.tracks.flatMapIndexed { index, track -> track.automation.filter { it.points.isNotEmpty() }.map { index to it } }
        val points = lanes.flatMap { it.second.points }
        val sections = song.sections.sortedBy { it.tick }.flatMap { listOf(swing.apply(it.tick), it.kind.ordinal) }.toIntArray()
        return CompiledSong(
            lengthTicks = song.lengthTicks,
            notes = notes,
            tempoTicks = IntArray(song.tempos.size) { song.tempos[it].tick },
            tempoBpm = DoubleArray(song.tempos.size) { song.tempos[it].bpm },
            meters = song.meters.flatMap { listOf(it.tick, it.beats, it.unit) }.toIntArray(),
            sections = sections,
            lanes = lanes.flatMap { (track, lane) -> listOf(track, lane.target.ordinal, lane.points.size) }.toIntArray(),
            laneTicks = IntArray(points.size) { swing.apply(points[it].tick) },
            laneValues = FloatArray(points.size) { points[it].value },
            sounds = FloatArray(song.tracks.size * ChannelControl.entries.size).also { out ->
                song.tracks.forEachIndexed { i, track -> sound(track).copyInto(out, i * ChannelControl.entries.size) }
            },
            flags = IntArray(song.tracks.size) {
                val track = song.tracks[it]
                (if (track.role == Role.DRUMS) 1 else 0) or (if (track.sound.legato) 2 else 0)
            },
            master = master(song),
            score = SongScore(song, notes, sections),
        )
    }

    private fun sound(track: Track): FloatArray {
        val s = track.sound
        val out = FloatArray(ChannelControl.entries.size)
        out[ChannelControl.GAIN_DB.ordinal] = s.gainDb
        out[ChannelControl.LOW_PASS_HZ.ordinal] = s.highCutHz
        out[ChannelControl.HIGH_PASS_HZ.ordinal] = s.lowCutHz
        out[ChannelControl.REVERB.ordinal] = s.reverb
        out[ChannelControl.DELAY.ordinal] = s.delay
        out[ChannelControl.DRIVE.ordinal] = s.drive
        out[ChannelControl.PAN.ordinal] = s.pan
        out[ChannelControl.CHORUS.ordinal] = s.chorus
        out[ChannelControl.DUCK.ordinal] = s.sidechain
        out[ChannelControl.MONO.ordinal] = if (!s.mono) 0f else if (track.role == Role.SUB) 2f else 1f
        return out
    }

    private fun master(song: Song): FloatArray {
        val out = FloatArray(MasterParam.entries.size)
        out[MasterParam.REVERB_SIZE.ordinal] = song.master.reverbSize
        out[MasterParam.REVERB_DAMP.ordinal] = song.master.reverbDamp
        out[MasterParam.DELAY_BEATS.ordinal] = song.master.delayBeats
        out[MasterParam.DELAY_FEEDBACK.ordinal] = song.master.delayFeedback
        out[MasterParam.GLUE.ordinal] = song.master.glue
        // O modelo não diz se a música é eletrônica. Abaixar faixas pelo bumbo é a marca delas, e só delas.
        out[MasterParam.MONO_BASS.ordinal] = if (song.tracks.any { it.sound.sidechain > 0f }) 1f else 0f
        out[MasterParam.GAIN_DB.ordinal] = song.master.gainDb
        return out
    }
}
