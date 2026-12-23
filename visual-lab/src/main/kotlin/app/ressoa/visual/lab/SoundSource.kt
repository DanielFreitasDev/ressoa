package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SpeakerGuard
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.SoundProbe
import app.ressoa.visual.SoundVoice
import app.ressoa.visual.WaveMeter
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/** De onde o laboratório tira o som. Cada chamada anda [samples] amostras e devolve o quadro e o áudio daquele trecho. */
interface SoundSource : AutoCloseable {
    fun next(samples: Int): SoundFrame

    /** Áudio do último [next], esquerda e direita intercaladas: é a trilha do vídeo. */
    val audio: FloatArray

    /** Executa uma ação do roteiro. Devolve falso se não a conhece. */
    fun act(what: String, value: String?): Boolean
}

/** Ondas da área Frequência, pelo motor de verdade. */
class ToneSource : SoundSource {
    private val engine = AudioEngine().apply { setGuard(SpeakerGuard(enabled = false)) }
    private val probe = SoundProbe(engine)
    override var audio = FloatArray(0)
        private set

    override fun next(samples: Int): SoundFrame {
        audio = engine.render(samples)
        probe.frame.idleHz = engine.tone.value.voices[0].hz
        return probe.update(engine.frames, samples.toFloat() / AudioEngine.SAMPLE_RATE)
    }

    override fun act(what: String, value: String?): Boolean {
        // `hz` é a primeira onda, `hz2` a segunda e assim por diante; o mesmo vale para wave, gain e pan.
        val digit = what.last().digitToIntOrNull()
        val index = (digit ?: 1) - 1
        when (if (digit == null) what else what.dropLast(1)) {
            "play" -> engine.playTone(true)
            "stop" -> engine.playTone(false)
            "hz" -> voice(index) { it.copy(hz = value!!.toDouble()) }
            "gain" -> voice(index) { it.copy(gain = value!!.toFloat()) }
            "pan" -> voice(index) { it.copy(pan = value!!.toFloat()) }
            "wave" -> voice(index) { it.copy(wave = WaveKind.valueOf(value!!.uppercase())) }
            else -> return false
        }
        return true
    }

    private fun voice(i: Int, change: (ToneVoice) -> ToneVoice) = engine.updateTone { t ->
        require(i < ToneSettings.MAX_VOICES) { "são até ${ToneSettings.MAX_VOICES} ondas" }
        val voices = t.voices.toMutableList()
        while (voices.size <= i) voices += ToneVoice(gain = voices[0].gain)
        voices[i] = change(voices[i])
        t.copy(voices = voices)
    }

    override fun close() = engine.close()
}

/**
 * Uma [Song] tocada por um sintetizador mínimo, sem o motor. Serve para ver os efeitos com música: as notas, o papel de cada faixa, o
 * bumbo, a subida, a seção e o acorde são exatos; o timbre é só parecido.
 */
class SongSource(private val song: Song) : SoundSource {
    private class Event(
        val id: Int,
        val role: Role,
        val start: Double,
        val end: Double,
        val pitch: Int,
        val velocity: Float,
        val pan: Float,
    ) {
        var phase = 0.0
        var filtered = 0f
        var level = 0f
    }

    private val tempo = TempoMap(song)
    private val events = song.tracks.flatMap { track -> track.notes.map { track to it } }.mapIndexed { i, (track, note) ->
        Event(
            i + 1, track.role, tempo.seconds(note.start), tempo.seconds(note.end), note.pitch, note.velocity / 127f, track.sound.pan,
        )
    }.sortedBy { it.start }
    private val active = ArrayList<Event>()
    private val frame = SoundFrame()
    private val meter = WaveMeter(frame)
    private var nextEvent = 0
    private var done = 0L
    private var noise = 12345
    private var beat = 0f
    private var lastSection = -1

    val seconds: Double = tempo.seconds(song.lengthTicks)
    override var audio = FloatArray(0)
        private set

    override fun next(samples: Int): SoundFrame {
        if (audio.size != samples * 2) audio = FloatArray(samples * 2)
        val delta = samples.toFloat() / AudioEngine.SAMPLE_RATE
        var kicked = false
        frame.waveLeft.copyInto(frame.waveLeft, 0, samples)
        frame.waveRight.copyInto(frame.waveRight, 0, samples)
        for (i in 0 until samples) {
            val t = (done + i).toDouble() / AudioEngine.SAMPLE_RATE
            while (nextEvent < events.size && events[nextEvent].start <= t) {
                val e = events[nextEvent++]
                active += e
                if (e.role == Role.DRUMS && e.pitch in KICKS) kicked = true
            }
            var left = 0f
            var right = 0f
            for (k in active.indices) {
                val e = active[k]
                val x = sample(e, t)
                left += x * min(1f, 1f - e.pan)
                right += x * min(1f, 1f + e.pan)
            }
            val at = SoundFrame.WAVE_SIZE - samples + i
            frame.waveLeft[at] = tanh(left)
            frame.waveRight[at] = tanh(right)
            audio[i * 2] = frame.waveLeft[at]
            audio[i * 2 + 1] = frame.waveRight[at]
        }
        done += samples
        val now = done.toDouble() / AudioEngine.SAMPLE_RATE
        active.removeAll { now > it.end && it.level < 0.002f }
        describe(now, delta)
        meter.measure(delta)
        // O bumbo da partitura é exato; o medidor só o adivinha.
        beat = if (kicked) 1f else beat * exp(-delta / 0.12f)
        frame.beat = beat
        frame.playing = now < seconds
        return frame
    }

    private fun envelope(e: Event, t: Double): Float {
        val age = (t - e.start).toFloat()
        val after = (t - e.end).toFloat()
        val (attack, decay, sustain, release) = SHAPES.getValue(e.role)
        val held = min(1f, age / attack) * (sustain + (1f - sustain) * exp(-max(0f, age - attack) / decay))
        return e.velocity * if (after > 0f) held * exp(-after / release) else held
    }

    private fun sample(e: Event, t: Double): Float {
        e.level = envelope(e, t)
        val age = t - e.start
        if (e.role == Role.DRUMS && e.pitch !in KICKS) {
            noise = noise * 1664525 + 1013904223
            val white = noise / 2147483648f
            // Quanto mais agudo o prato, menos grave passa.
            e.filtered += (white - e.filtered) * if (e.pitch in HATS) 0.7f else 0.25f
            return (if (e.pitch in HATS) white - e.filtered else e.filtered * 1.6f) * e.level * 0.30f
        }
        val hz = if (e.role == Role.DRUMS) 48.0 + 130.0 * exp(-age / 0.028) else 440.0 * 2.0.pow((e.pitch - 69) / 12.0)
        e.phase += hz / AudioEngine.SAMPLE_RATE
        e.phase -= kotlin.math.floor(e.phase)
        val a = 2 * PI * e.phase
        // Poucos harmônicos, para nada passar do limite do ouvido nem rebater nos agudos.
        val x = when (e.role) {
            Role.DRUMS -> sin(a) * 1.5
            Role.BASS, Role.SUB -> sin(a) + sin(2 * a) * 0.35 + sin(3 * a) * 0.18
            Role.PAD, Role.HARMONY -> sin(a) + sin(3 * a) * 0.11
            Role.ARPEGGIO -> sin(a) + sin(3 * a) * 0.33 + sin(5 * a) * 0.2
            else -> sin(a) + sin(2 * a) * 0.5 + sin(3 * a) * 0.33 + sin(4 * a) * 0.25
        }
        return (x * e.level * GAIN.getValue(e.role)).toFloat()
    }

    private fun describe(now: Double, delta: Float) {
        val f = frame
        f.delta = delta
        f.seconds = now
        var n = 0
        var lead = 0f
        for (k in active.indices.reversed()) {
            if (n == SoundFrame.MAX_VOICES) break
            val e = active[k]
            if (e.level < 0.002f) continue
            fill(f.voices[n++], e, now)
            // A melodia dá a cor da tela; sem ela, a nota mais forte.
            val weight = e.level * if (e.role == Role.MELODY) 4f else if (e.role == Role.DRUMS) 0f else 1f
            if (weight > lead) {
                lead = weight
                f.leadMidi = e.pitch.toDouble()
            }
        }
        f.voiceCount = n
        val tick = tempo.tick(now)
        val section = song.sections.indexOfLast { it.tick <= tick }
        if (section != lastSection) {
            lastSection = section
            f.sectionCount++
        }
        f.section = song.sections.getOrNull(section)?.kind
        f.build = if (f.section == SectionKind.BUILD) {
            val from = song.sections[section].tick
            val to = song.sections.getOrNull(section + 1)?.tick ?: song.lengthTicks
            ((tick - from) / (to - from)).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
        val chord = song.chords.lastOrNull { it.tick <= tick }?.chord
        f.chord = chord
        f.tension += ((chord?.quality?.tension ?: 0f) - f.tension) * (1f - exp(-delta / 0.3f))
    }

    private fun fill(v: SoundVoice, e: Event, now: Double) {
        val drum = e.role == Role.DRUMS
        val kick = drum && e.pitch in KICKS
        v.id = e.id
        v.hz = if (kick) 55.0 else if (drum) (if (e.pitch in HATS) 8000.0 else 1800.0) else 440.0 * 2.0.pow((e.pitch - 69) / 12.0)
        v.level = e.level
        v.velocity = e.velocity
        v.pan = e.pan
        v.age = (now - e.start).toFloat()
        v.releasing = now > e.end
        v.role = e.role
        v.noise = if (drum && !kick) 1f else 0f
        v.sine = 0f
        v.triangle = 0f
        v.square = 0f
        v.saw = 0f
        when (e.role) {
            Role.PAD, Role.HARMONY -> { v.sine = 0.6f; v.triangle = 0.4f }
            Role.ARPEGGIO -> v.square = 1f
            Role.BASS -> { v.sine = 0.6f; v.saw = 0.4f }
            Role.MELODY, Role.COUNTER -> { v.sine = 0.2f; v.saw = 0.8f }
            else -> v.sine = 1f
        }
    }

    override fun act(what: String, value: String?) = false

    override fun close() = Unit

    private data class Shape(val attack: Float, val decay: Float, val sustain: Float, val release: Float)

    private companion object {
        val KICKS = 35..36
        val HATS = setOf(42, 44, 46, 49, 51, 57, 59)
        val SHAPES = Role.entries.associateWith {
            when (it) {
                Role.MELODY, Role.COUNTER -> Shape(0.012f, 0.35f, 0.55f, 0.12f)
                Role.HARMONY -> Shape(0.03f, 0.8f, 0.45f, 0.25f)
                Role.PAD -> Shape(0.35f, 1f, 0.9f, 0.6f)
                Role.ARPEGGIO -> Shape(0.004f, 0.12f, 0.2f, 0.06f)
                Role.BASS, Role.SUB -> Shape(0.008f, 0.4f, 0.7f, 0.07f)
                Role.DRUMS -> Shape(0.002f, 0.09f, 0f, 0.04f)
                Role.EFFECTS -> Shape(0.2f, 1f, 1f, 0.3f)
            }
        }
        val GAIN = Role.entries.associateWith {
            when (it) {
                Role.MELODY -> 0.22f
                Role.BASS, Role.SUB -> 0.32f
                Role.DRUMS -> 0.75f
                Role.HARMONY, Role.PAD -> 0.11f
                else -> 0.12f
            }
        }
    }
}
