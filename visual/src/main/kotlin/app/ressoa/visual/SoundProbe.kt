package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.WaveKind
import app.ressoa.theory.Pitch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Transforma o áudio que o ouvido está escutando em dados para os efeitos. Uma por palco, sempre na mesma thread.
 * Nada aqui aloca memória por quadro.
 */
class SoundProbe(private val engine: AudioEngine) {
    val frame = SoundFrame()

    private val snapshot = FloatArray(AudioEngine.SNAPSHOT_MAX * AudioEngine.SNAPSHOT_STRIDE)
    private val meter = WaveMeter(frame)

    /** Atualiza [frame] para a amostra [audible] do motor. */
    fun update(audible: Long, delta: Float): SoundFrame {
        val f = frame
        f.delta = delta
        f.seconds = audible.toDouble() / AudioEngine.SAMPLE_RATE
        engine.history(audible, f.waveLeft, f.waveRight, SoundFrame.WAVE_SIZE)
        readVoices(audible)
        meter.measure(delta)
        f.playing = f.voiceCount > 0 || f.level > 0.002f
        return f
    }

    private fun readVoices(audible: Long) {
        val f = frame
        val n = engine.snapshot(audible, snapshot)
        var loudest = 0f
        for (i in 0 until n) {
            val at = i * AudioEngine.SNAPSHOT_STRIDE
            val v = f.voices[i]
            v.id = snapshot[at].toInt()
            v.tone = snapshot[at + 1] < 0f
            v.hz = snapshot[at + 3].toDouble().coerceAtLeast(0.5)
            v.level = snapshot[at + 4].coerceIn(0f, 1f)
            v.velocity = v.level
            v.pan = snapshot[at + 5]
            v.age = abs(snapshot[at + 6])
            v.releasing = snapshot[at + 6] < 0f
            shape(v, WaveKind.entries.getOrElse(snapshot[at + 2].toInt()) { WaveKind.SINE })
            if (!v.releasing && v.level > loudest && v.noise < 0.5f) {
                loudest = v.level
                f.leadMidi = Pitch.hzToMidi(v.hz)
            }
        }
        f.voiceCount = n
    }

    private fun shape(v: SoundVoice, wave: WaveKind) {
        v.sine = 0f
        v.triangle = 0f
        v.square = 0f
        v.saw = 0f
        v.noise = 0f
        when (wave) {
            WaveKind.TRIANGLE -> v.triangle = 1f
            WaveKind.SQUARE, WaveKind.PULSE, WaveKind.STAIRS -> v.square = 1f
            WaveKind.SAW_UP, WaveKind.SAW_DOWN -> v.saw = 1f
            WaveKind.HALF_SINE -> { v.sine = 0.5f; v.saw = 0.5f }
            WaveKind.WHITE_NOISE, WaveKind.PINK_NOISE, WaveKind.BROWN_NOISE -> v.noise = 1f
            WaveKind.DRAWN -> { v.sine = 0.4f; v.triangle = 0.2f; v.square = 0.2f; v.saw = 0.2f }
            WaveKind.SINE -> v.sine = 1f
        }
    }

    companion object {
        /** Começo da faixa [band]: nove faixas por oitava, com as primeiras presas à resolução da transformada. */
        fun bandHz(band: Int): Double = SoundFrame.BAND_LOW_HZ * 2.0.pow(band / 7.8)
    }
}

/** Mede volume, faixas de frequência e batida a partir da janela de áudio que já está em [frame]. */
class WaveMeter(private val frame: SoundFrame) {
    private val fft = RealFft(SoundFrame.WAVE_SIZE)
    private val window = FloatArray(SoundFrame.WAVE_SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SoundFrame.WAVE_SIZE)).toFloat() }
    private val scratch = FloatArray(SoundFrame.WAVE_SIZE)
    private val magnitude = FloatArray(SoundFrame.WAVE_SIZE / 2)
    private val edges = IntArray(SoundFrame.BANDS + 1) {
        (SoundProbe.bandHz(it) / HZ_PER_BIN).toInt().coerceIn(1, SoundFrame.WAVE_SIZE / 2 - 1)
    }
    private var bassSlow = 0f

    /** As vozes de [frame] precisam estar atualizadas: a mais grave define o trecho em que o volume é medido. */
    fun measure(delta: Float) {
        measureLevel()
        measureSpectrum(delta)
    }

    private fun measureLevel() {
        val f = frame
        // A janela acompanha o grave: medir 20 Hz em 25 ms daria um volume que sobe e desce com a própria onda.
        var lowest = 200.0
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
        // Batida provisória: grave que cresce mais depressa que a própria média. O sequenciador avisa a exata.
        bassSlow += (f.bass - bassSlow) * (1f - exp(-delta / 0.25f))
        val jump = ((f.bass - bassSlow) * 5f).coerceIn(0f, 1f)
        f.beat = max(jump, f.beat * exp(-delta / 0.12f))
    }

    private fun average(from: Int, to: Int): Float {
        var s = 0f
        for (i in from until to) s += frame.bands[i]
        return s / (to - from)
    }

    private companion object {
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
