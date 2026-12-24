package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EventKind
import app.ressoa.engine.EventReader
import app.ressoa.engine.SongField
import app.ressoa.engine.SongPhase
import app.ressoa.engine.SongScore
import app.ressoa.engine.SongState
import app.ressoa.theory.SectionKind
import kotlin.math.exp
import kotlin.math.max

/**
 * O que a partitura conta além das notas: seção, subida antes do drop, acorde, tensão e a hora de cada bumbo.
 *
 * Tudo vale para a amostra que o ouvido escuta, e não para a que o motor acabou de calcular, uns instantes à frente.
 */
internal class SongSense(private val engine: AudioEngine, private val frame: SoundFrame) {
    private val heard = DoubleArray(SongField.COUNT)
    private val kicks = Kicks(engine)
    private var section = -1
    private var state: SongState? = null
    private var loaded: SongScore? = null
    private var fileFrame = 0.0
    private var fileStill = REST

    /** Dos dois que ficam no motor em pausa, a música e o arquivo do celular, foi o arquivo que soou por último. */
    private var file = false

    /** Nenhum dos dois está em cena. */
    private var away = false

    /**
     * Atualiza a parte da música em [frame]. Vem antes das vozes, que tiram o papel de cada uma de [SoundFrame.score]. [touched] conta que
     * uma onda ou nota ao vivo soa, e [still], quem pode ficar em cena quando nada mais toca.
     */
    fun update(audible: Long, delta: Float, touched: Boolean, still: StillSound) {
        val f = frame
        val before = f.score
        val song = engine.song.compiled?.score
        val known = engine.song.listen(audible, heard)
        val phase = if (known) PHASES[heard[SongField.PHASE].toInt()] else SongPhase.STOPPED
        cast(song, phase.sounds, touched, still, delta)
        val score = if (file || away) null else song
        val inScene = known && score != null
        f.score = score
        f.fromFile = file && !away
        f.phase = if (inScene) phase else SongPhase.STOPPED
        f.tick = if (inScene) heard[SongField.TICK] else 0.0
        f.bpm = if (inScene) heard[SongField.BPM] else 0.0
        readChoices()

        val now = if (score != null && f.phase.sounds) score else null
        val at = now?.sectionAt(f.tick) ?: -1
        if (at >= 0 && (at != section || score !== before)) f.sectionCount++
        section = at
        f.section = if (now == null || at < 0) null else now.sectionKind(at)
        f.build = if (now == null || f.section != SectionKind.BUILD) {
            0f
        } else {
            val from = now.sectionStart(at)
            ((f.tick - from) / max(1, now.sectionEnd(at) - from)).toFloat().coerceIn(0f, 1f)
        }
        val chord = now?.chordAt(f.tick)
        f.chord = chord
        f.tension += ((chord?.quality?.tension ?: 0f) - f.tension) * (1f - exp(-delta / 0.3f))
    }

    /** Decide quem está em cena. */
    private fun cast(song: SongScore?, songSounds: Boolean, touched: Boolean, still: StillSound, delta: Float) {
        val place = heard[SongField.FILE_FRAME]
        // O motor anota o lugar do arquivo a cada 8 ms: em uma tela rápida, dois quadros seguidos veem o mesmo sem que ele tenha parado.
        fileStill = if (engine.hasFile && place != fileFrame) 0f else fileStill + delta
        fileFrame = place
        val fileSounds = fileStill < REST
        when {
            songSounds -> file = false
            fileSounds -> file = true
            still == StillSound.SONG -> file = false
            still == StillSound.FILE -> file = true
            song != null && song !== loaded -> file = false
        }
        // A música que só foi aberta espera o arquivo parar para entrar em cena.
        if (!fileSounds) loaded = song
        away = !songSounds && !fileSounds && when (still) {
            StillSound.LAST -> away || touched
            StillSound.SONG, StillSound.FILE -> false
            StillSound.NONE -> true
        }
    }

    /**
     * Escreve a batida em [frame]. Quando a música tem bumbo, vale a hora exata dele na partitura; sem ela, [measured], a força da
     * batida que se ouviu agora no som.
     */
    fun beat(audible: Long, measured: Float, delta: Float) {
        val f = frame
        val kick = kicks.heard(audible)
        val exact = f.score?.hasKicks == true && f.phase.sounds
        val hit = if (exact) kick else measured
        if (hit > 0f) f.beatCount++
        // Uma batida fraca também precisa aparecer.
        f.beat = max(if (hit > 0f) 0.6f + 0.4f * hit else 0f, f.beat * exp(-delta / BEAT_FALL))
    }

    private fun readChoices() {
        val now = engine.song.state.value
        if (now === state) return
        state = now
        var muted = 0
        for (track in now.mutedTracks) muted = muted or (1 shl track)
        frame.mutedTracks = muted
        frame.transpose = now.transpose
    }

    companion object {
        const val BEAT_FALL = 0.12f

        /** Segundos no mesmo lugar para o arquivo contar como parado. */
        private const val REST = 0.1f
        private val PHASES = SongPhase.entries.toTypedArray()
    }
}

/** Guarda os avisos de bumbo até o ouvido chegar neles: o motor os manda quando calcula a nota, um pouco antes de ela soar. */
private class Kicks(private val engine: AudioEngine) {
    private val reader = EventReader()
    private val frames = LongArray(SIZE)
    private val force = FloatArray(SIZE)
    private var first = 0
    private var count = 0

    /** Força do bumbo que soou desde a última chamada, ou 0. Os que passaram com o palco parado não contam. */
    fun heard(audible: Long): Float {
        do {
            val n = engine.events(reader)
            for (i in 0 until n) if (reader.type(i) == EventKind.KICK) add(reader.frames[i], reader.a(i))
        } while (n == reader.frames.size)
        var top = 0f
        while (count > 0 && frames[first] <= audible) {
            if (frames[first] > audible - LATE) top = max(top, force[first].coerceIn(0.01f, 1f))
            first = (first + 1) % SIZE
            count--
        }
        return top
    }

    private fun add(at: Long, strength: Float) {
        if (count == SIZE) {
            first = (first + 1) % SIZE
            count--
        }
        val slot = (first + count++) % SIZE
        frames[slot] = at
        force[slot] = strength
    }

    private companion object {
        const val SIZE = 32
        const val LATE = AudioEngine.SAMPLE_RATE / 10
    }
}
