package app.ressoa.theory.skins

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.mix.withGain
import kotlin.math.roundToInt

/**
 * Feita para a caixinha tremer. Cada nota do baixo vai para a oitava em que fica mais perto da frequência em que a caixa
 * vibra mais, e dura até a próxima: é a nota longa que põe a caixa em movimento, e não o ataque.
 */
internal class SpeakerShaker(private val layers: Layers, context: SkinContext) {
    private val spot = context.sweetSpotMidi
    private val song = layers.song

    fun dress(): Song {
        val line = sustained()
        val kicks = kickTicks()
        val tuned = kicks.map { Note(it, layers.ticksOf(0.28, it), near(layers.keyAt(it).tonic), 118) }
        val tracks = song.tracks.filter { it.role != Role.BASS && it.role != Role.SUB && it.role != Role.DRUMS }.map(::makeRoom) + listOf(
            Track(
                Role.BASS, timbre(line, "bass-round", "triangle"), line, "Baixo",
                TrackSound(gainDb = 0f, reverb = 0f, highCutHz = 1200f, drive = 0.25f, sidechain = 0.45f, mono = true, legato = true),
                listOf(layers.breathe(AutomationTarget.DRIVE, 0.15f, 0.4f)),
            ),
            Track(
                Role.SUB, timbre(line, "sub", "sine"), line, "Sub",
                TrackSound(gainDb = 3f, reverb = 0f, sidechain = 0.55f, mono = true, legato = true),
                listOf(layers.breathe(AutomationTarget.GAIN_DB, 2f, 4f)),
            ),
            // O conjunto dá o estalo e avisa o sidechain; o corpo do bumbo é uma nota, e por isso pode ser afinado.
            Track(
                Role.DRUMS, Kit.TR808.id, kicks.map { Note(it, 60, Drum.KICK.midi, 100) }, "Bumbo",
                TrackSound(gainDb = -6f, reverb = 0f, mono = true),
            ),
            Track(Role.BASS, timbre(tuned, "bass-808", "sine"), tuned, "Bumbo afinado", TrackSound(gainDb = 1f, reverb = 0f, mono = true)),
        ) + percussion()
        return song.copy(tracks = fitEngine(tracks.filter { it.notes.isNotEmpty() }))
    }

    /** As faixas que a roupagem soma podem passar do que o motor toca. Sai primeiro o que menos se nota na caixinha: o enfeite agudo. */
    private fun fitEngine(tracks: List<Track>): List<Track> {
        val over = tracks.size - MAX_TRACKS
        if (over <= 0) return tracks
        val spare = tracks.filter { it.role in SPARE }.asReversed().sortedBy { SPARE.indexOf(it.role) }.take(over).toSet()
        return tracks.filter { it !in spare }
    }

    /** A oitava da nota mais próxima do ponto da caixinha. */
    private fun near(pitch: Int): Int {
        val pc = pitch.mod(12)
        return pc + 12 * ((spot - pc) / 12).roundToInt()
    }

    private fun timbre(notes: List<Note>, first: String, second: String) =
        if (notes.all { it.pitch in rangeOf(first) }) first else second

    /**
     * Baixo corrido não dá tempo de a caixa responder. Fica uma nota por tempo, notas iguais se juntam, e cada uma dura até a
     * seguinte. A barra ataca de novo para o tremor ter pulso.
     */
    private fun sustained(): List<Note> {
        val source = layers.bass
        val picked = mutableListOf<Note>()
        var i = 0
        layers.bars.forEach { bar ->
            val p = bar.pulse
            (bar.start until bar.end step p.ticks).forEach { beat ->
                while (i < source.size && source[i].end <= beat) i++
                val n = source.getOrNull(i)?.takeIf { it.start < beat + p.ticks }
                val pitch = near(n?.pitch ?: layers.chordAt(beat).bass)
                if (picked.lastOrNull()?.pitch != pitch || beat == bar.start) picked += Note(maxOf(beat, n?.start ?: beat), 0, pitch, 108)
            }
        }
        val entrance = song.tracks.flatMap { it.notes }.minOf { it.start }
        val heard = picked.filter { it.start >= entrance }
        val ends = heard.drop(1).map { it.start } + song.lengthTicks
        return heard.zip(ends) { n, end -> n.copy(length = end - n.start) }.filter { it.length > 0 }
    }

    private fun kickTicks(): List<Int> {
        val written = layers.drums.flatMap { it.notes }.filter { it.pitch in KICKS }
        if (written.isNotEmpty()) return written.map { it.start }.distinct().sorted()
        return layers.bars.filter { it.whole }.flatMap { bar ->
            val p = bar.pulse
            (0 until p.count).filter { p.strength(it) > 0 }.map { bar.start + it * p.ticks }
        }
    }

    /** O resto do arranjo sai da região grave, senão embola com o baixo justamente onde a caixa responde mais. */
    private fun makeRoom(track: Track): Track {
        val range = rangeOf(track.timbre)
        val notes = if (track.role == Role.MELODY) fitTrack(track.notes, track.timbre) else {
            track.notes.map { if (it.pitch < 52 && it.pitch + 12 <= range.last) it.copy(pitch = it.pitch + 12) else it }
                .let { fitTrack(it, track.timbre) }
        }
        val quieter = track.withGain(track.sound.gainDb - 3f)
        return quieter.copy(notes = notes, sound = quieter.sound.copy(lowCutHz = maxOf(track.sound.lowCutHz, 160f)))
    }

    private fun percussion(): List<Track> = layers.drums.map { t ->
        val quieter = t.withGain(t.sound.gainDb - 4f)
        quieter.copy(notes = t.notes.filter { it.pitch !in KICKS }, sound = quieter.sound.copy(lowCutHz = 160f))
    }

    private companion object {
        /** O teto do motor, que este módulo não enxerga. */
        const val MAX_TRACKS = 16
        val SPARE = listOf(Role.EFFECTS, Role.PAD, Role.ARPEGGIO, Role.COUNTER, Role.HARMONY)
        val KICKS = setOf(Drum.KICK.midi, Drum.KICK_SOFT.midi, Drum.SURDO.midi)
    }
}
