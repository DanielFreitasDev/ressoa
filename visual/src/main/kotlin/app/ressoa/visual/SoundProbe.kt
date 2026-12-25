package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.BeatDetector
import app.ressoa.engine.KickFinder
import app.ressoa.engine.LiveNotes
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Que som parado pode estar em cena. O que soa aparece sempre. */
enum class StillSound {
    /** O último que soou: a onda ou a nota que a pessoa toca tira de cena a música em pausa. */
    LAST,

    /** A música em notas, que é a que a tela mostra. */
    SONG,

    /** O arquivo do celular, que é o que a tela mostra. */
    FILE,

    /** Nenhum: o que está parado no motor é de outra tela. */
    NONE,
}

/**
 * Transforma o áudio que o ouvido está escutando em dados para os efeitos. Uma por palco, sempre na mesma thread.
 * Nada aqui aloca memória por quadro.
 */
class SoundProbe(private val engine: AudioEngine) {
    val frame = SoundFrame()

    private val snapshot = FloatArray(AudioEngine.SNAPSHOT_MAX * AudioEngine.SNAPSHOT_STRIDE)
    private val meter = WaveMeter(frame)
    private val song = SongSense(engine, frame)
    private val heard = HeardNotes(frame)
    private val scout = KickScout(engine)
    private var last = 0L
    private var touched = false

    var still = StillSound.LAST

    /** Atualiza [frame] para a amostra [audible] do motor. */
    fun update(audible: Long, delta: Float): SoundFrame {
        val f = frame
        f.delta = delta
        f.seconds = audible.toDouble() / AudioEngine.SAMPLE_RATE
        engine.history(audible, f.waveLeft, f.waveRight, SoundFrame.WAVE_SIZE)
        song.update(audible, delta, touched, still)
        readVoices(audible)
        meter.measure((audible - last).coerceIn(0L, SoundFrame.WAVE_SIZE.toLong()).toInt(), delta)
        last = audible
        val kick = if (f.fromFile) scout.hear(audible) else meter.kick
        song.beat(audible, kick, delta)
        f.cymbal = 0f
        if (f.fromFile && f.voiceCount == 0) {
            heard.update(meter.magnitude, WaveMeter.HZ_PER_BIN, kick, meter.tick, delta)
            chooseLead()
        }
        f.playing = f.voiceCount > 0 || f.level > 0.002f
        return f
    }

    private fun readVoices(audible: Long) {
        val f = frame
        val n = engine.snapshot(audible, snapshot)
        val roles = f.score?.roles
        var count = 0
        touched = false
        for (i in 0 until n) {
            val at = i * AudioEngine.SNAPSHOT_STRIDE
            // Os primeiros canais são as faixas da música; os outros, notas ao vivo, que ficam como melodia.
            val channel = snapshot[at + 1].toInt()
            if (channel !in 0 until LiveNotes.FIRST_CHANNEL) touched = true
            val track = channel.takeIf { roles != null && it in roles.indices } ?: -1
            // O motor leva até o fim, muda, a nota que já soava em uma faixa que a pessoa calou. Ninguém a ouve: ela não entra na conta.
            if (track >= 0 && f.mutedTracks ushr track and 1 == 1) continue
            val v = f.voices[count++]
            val origin = if (channel < 0) Origin.TONE else if (channel < LiveNotes.FIRST_CHANNEL) Origin.SONG else Origin.LIVE
            v.id = origin.mark(snapshot[at].toInt())
            v.tone = channel < 0
            v.hz = snapshot[at + 3].toDouble().coerceAtLeast(0.5)
            v.level = snapshot[at + 4].coerceIn(0f, 1f)
            v.velocity = v.level
            v.pan = snapshot[at + 5]
            v.age = abs(snapshot[at + 6])
            v.releasing = snapshot[at + 6] < 0f
            VoiceForms.describe(v, snapshot[at + 2].toInt())
            if (track >= 0 && v.role != Role.DRUMS) v.role = roles!![track]
        }
        f.voiceCount = count
        chooseLead()
    }

    /** A cor da tela é a da melodia; sem ela, a da nota mais forte. Bateria não tem cor. */
    private fun chooseLead() {
        val f = frame
        var loudest = 0f
        for (i in 0 until f.voiceCount) {
            val v = f.voices[i]
            if (v.releasing || v.noise >= 0.5f || v.role == Role.DRUMS) continue
            val weight = if (v.role == Role.MELODY) v.level * 4f else v.level
            if (weight > loudest) {
                loudest = weight
                f.leadMidi = Pitch.hzToMidi(v.hz)
            }
        }
    }

    companion object {
        /** Começo da faixa [band]: nove faixas por oitava, com as primeiras presas à resolução da transformada. */
        fun bandHz(band: Int): Double = SoundFrame.BAND_LOW_HZ * 2.0.pow(band / 7.8)
    }
}

/**
 * Procura os bumbos de um arquivo um pouco à frente do ouvido. O som de um arquivo é calculado bem antes de soar, e essa folga paga a
 * espera do [KickFinder]: a batida aparece na hora, e não atrasada.
 */
private class KickScout(private val engine: AudioEngine) {
    private val finder = KickFinder()
    private val left = FloatArray(SoundFrame.WAVE_SIZE)
    private val right = FloatArray(SoundFrame.WAVE_SIZE)

    /** Até onde o som já foi examinado. */
    private var end = 0L

    /** Força do bumbo que o ouvido escuta na amostra [audible], ou 0. */
    fun hear(audible: Long): Float {
        val until = min(engine.frames, audible + KickFinder.DELAY)
        val fresh = (until - end).coerceIn(0L, left.size.toLong()).toInt()
        if (fresh == 0) return 0f
        end = until
        engine.history(until, left, right, fresh)
        var top = 0f
        for (i in 0 until fresh) top = max(top, finder.next((left[i] + right[i]) * 0.5))
        return top
    }
}

/** Mede volume, faixas de frequência e batidas a partir da janela de áudio que já está em [frame]. */
internal class WaveMeter(private val frame: SoundFrame) {
    private val fft = RealFft(SoundFrame.WAVE_SIZE)
    private val window = FloatArray(SoundFrame.WAVE_SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SoundFrame.WAVE_SIZE)).toFloat() }
    private val scratch = FloatArray(SoundFrame.WAVE_SIZE)

    /** O espectro do último [measure], uma amplitude a cada [HZ_PER_BIN]. */
    val magnitude = FloatArray(SoundFrame.WAVE_SIZE / 2)

    private val drum = BeatDetector.kick()
    private val cymbal = BeatDetector.cymbal()

    /** Força do bumbo e do prato ouvidos no último [measure], ou 0. */
    var kick = 0f
        private set
    var tick = 0f
        private set

    private val edges = IntArray(SoundFrame.BANDS + 1) {
        (SoundProbe.bandHz(it) / HZ_PER_BIN).toInt().coerceIn(1, SoundFrame.WAVE_SIZE / 2 - 1)
    }

    /**
     * As vozes de [frame] precisam estar atualizadas: a mais grave define o trecho em que o volume é medido. [fresh] é quantas amostras
     * da janela ainda não foram ouvidas por aqui.
     */
    fun measure(fresh: Int, delta: Float) {
        measureLevel()
        measureSpectrum(delta)
        hearBeats(fresh)
    }

    private fun hearBeats(fresh: Int) {
        kick = 0f
        tick = 0f
        for (i in SoundFrame.WAVE_SIZE - fresh until SoundFrame.WAVE_SIZE) {
            val x = (frame.waveLeft[i] + frame.waveRight[i]) * 0.5
            kick = max(kick, drum.next(x))
            tick = max(tick, cymbal.next(x))
        }
    }

    private fun measureLevel() {
        val f = frame
        // A janela acompanha o grave: medir 20 Hz em 25 ms daria um volume que sobe e desce com a própria onda.
        var lowest = if (f.fromFile) 45.0 else 200.0
        for (i in 0 until f.voiceCount) lowest = minOf(lowest, f.voices[i].hz)
        val count = (AudioEngine.SAMPLE_RATE * 1.5 / lowest).toInt().coerceIn(1200, SoundFrame.WAVE_SIZE)
        var sum = 0.0
        var peak = 0f
        for (i in SoundFrame.WAVE_SIZE - count until SoundFrame.WAVE_SIZE) {
            val l = f.waveLeft[i]
            val r = f.waveRight[i]
            sum += (l * l + r * r) * 0.5
            peak = max(peak, max(abs(l), abs(r)))
        }
        f.level = (sqrt(sum / count) * 1.55).toFloat().coerceIn(0f, 1f)
        f.peak = peak
    }

    private fun measureSpectrum(delta: Float) {
        val f = frame
        for (i in scratch.indices) scratch[i] = (f.waveLeft[i] + f.waveRight[i]) * 0.5f * window[i]
        fft.magnitudes(scratch, magnitude)
        val fall = exp(-delta / 0.16f)
        for (b in 0 until SoundFrame.BANDS) {
            var top = 0f
            for (k in edges[b]..max(edges[b], edges[b + 1] - 1)) top = max(top, magnitude[k])
            // De -66 a -6 dBFS vira 0 a 1, com 3 dB por oitava a favor dos agudos, que têm menos energia na música.
            val db = 20f * log10(top + 1e-7f) + 3f * (b / 9f - 2f)
            val v = ((db + 66f) / 60f).coerceIn(0f, 1f)
            f.bands[b] = if (v > f.bands[b]) v else max(v, f.bands[b] * fall)
        }
        f.bass = average(0, 21)
        f.mid = average(21, 52)
        f.treble = average(52, SoundFrame.BANDS)
    }

    private fun average(from: Int, to: Int): Float {
        var s = 0f
        for (i in from until to) s += frame.bands[i]
        return s / (to - from)
    }

    companion object {
        const val HZ_PER_BIN = AudioEngine.SAMPLE_RATE.toDouble() / SoundFrame.WAVE_SIZE
    }
}

/** Transformada de Fourier para sinal real, com tabelas prontas e nenhuma alocação por chamada. */
class RealFft(private val size: Int) {
    private val half = size / 2
    private val re = FloatArray(half)
    private val im = FloatArray(half)
    private val cosine = FloatArray(half) { cos(2 * PI * it / size).toFloat() }
    private val sine = FloatArray(half) { sin(2 * PI * it / size).toFloat() }
    private val order = IntArray(half)

    init {
        require(size and (size - 1) == 0) { "tamanho precisa ser potência de 2" }
        var bits = 0
        while (1 shl bits < half) bits++
        for (i in 0 until half) order[i] = if (bits == 0) 0 else Integer.reverse(i) ushr (32 - bits)
    }

    /** Amplitude de cada divisão, já normalizada: um seno de amplitude 1 com janela de Hann dá 1. */
    fun magnitudes(input: FloatArray, out: FloatArray) {
        // Metade do trabalho: as amostras pares viram a parte real e as ímpares a imaginária.
        for (i in 0 until half) {
            re[order[i]] = input[i * 2]
            im[order[i]] = input[i * 2 + 1]
        }
        var len = 2
        while (len <= half) {
            val step = size / len
            val mid = len / 2
            var i = 0
            while (i < half) {
                for (k in 0 until mid) {
                    val c = cosine[k * step]
                    val s = sine[k * step]
                    val a = i + k
                    val b = a + mid
                    val xr = re[b] * c + im[b] * s
                    val xi = im[b] * c - re[b] * s
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                }
                i += len
            }
            len *= 2
        }
        val scale = 4f / size
        out[0] = 0f
        for (k in 1 until half) {
            val j = half - k
            val er = (re[k] + re[j]) * 0.5f
            val ei = (im[k] - im[j]) * 0.5f
            val or = (im[k] + im[j]) * 0.5f
            val oi = (re[j] - re[k]) * 0.5f
            val c = cosine[k]
            val s = sine[k]
            val xr = er + or * c + oi * s
            val xi = ei + oi * c - or * s
            out[k] = sqrt(xr * xr + xi * xi) * scale
        }
    }
}
