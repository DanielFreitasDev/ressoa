package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.PcmFeed
import app.ressoa.engine.SoundBank
import app.ressoa.engine.SpeakerGuard
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.theory.Song
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.SoundProbe
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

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
 * O que [SongSource] e [FileSource] têm em comum: o motor do app e a sonda que os efeitos usam no celular. O motor calcula o som
 * [ahead] amostras antes de ele ser ouvido.
 */
abstract class EngineSource(bank: SoundBank, private val ahead: Int = 0) : SoundSource {
    protected val engine = AudioEngine(bank)
    private val probe = SoundProbe(engine)

    /** O som já calculado que ninguém ouviu ainda. */
    private var waiting = FloatArray(0)
    override var audio = FloatArray(0)
        protected set

    protected fun play(samples: Int): SoundFrame {
        val sound = waiting + engine.render(samples + ahead - waiting.size / 2)
        audio = sound.copyOf(samples * 2)
        waiting = sound.copyOfRange(samples * 2, sound.size)
        val heard = engine.frames - ahead
        engine.song.refresh(heard)
        return probe.update(heard, samples.toFloat() / AudioEngine.SAMPLE_RATE)
    }

    override fun close() = engine.close()

    companion object {
        /** Os sons do app, com as gravações lidas da pasta do projeto. */
        fun bank(): SoundBank {
            val root = File(checkNotNull(System.getProperty("ressoa.root")) { "rode por tools/lab.sh" })
            return SoundBank({ File(root, "samples/src/main/assets/samples/$it").inputStream().buffered() })
        }
    }
}

/** Uma música tocada pelo motor, com os timbres do app: o efeito recebe exatamente o que receberá no celular. */
class SongSource(song: Song, bank: SoundBank = bank()) : EngineSource(bank) {
    init {
        bank.prepare(song)
        engine.song.load(song)
        engine.song.play()
    }

    override fun next(samples: Int): SoundFrame = play(samples)

    /** `pause`, `play`, `seek` em segundos, `mute` e `unmute` com o número da faixa. */
    override fun act(what: String, value: String?): Boolean {
        when (what) {
            "play" -> engine.song.play()
            "pause" -> engine.song.pause()
            "stop" -> engine.song.stop()
            "seek" -> engine.song.seekSeconds(value!!.toDouble())
            "mute" -> engine.song.setTrackOn(value!!.toInt(), false)
            "unmute" -> engine.song.setTrackOn(value!!.toInt(), true)
            else -> return false
        }
        return true
    }
}

/** Um arquivo de áudio, como os do celular: sem partitura, só o som, em estéreo intercalado. O `ffmpeg` abre qualquer formato. */
class FileSource(private val sound: FloatArray) : EngineSource(SoundBank({ error("um arquivo não usa gravações") }), AHEAD) {
    private val feed = PcmFeed(AudioEngine.SAMPLE_RATE)
    private var sent = 0

    init {
        engine.attach(feed)
        feed.playing = true
    }

    override fun next(samples: Int): SoundFrame {
        sent += feed.write(sound, sent)
        if (sent * 2 >= sound.size) feed.finish()
        return play(samples)
    }

    override fun act(what: String, value: String?): Boolean {
        when (what) {
            "play" -> feed.playing = true
            "pause" -> feed.playing = false
            else -> return false
        }
        return true
    }

    override fun close() {
        super.close()
        feed.close()
    }

    companion object {
        /** A saída do celular guarda pelo menos 80 ms quando ninguém toca com o dedo, e os efeitos contam com essa folga. */
        private const val AHEAD = AudioEngine.SAMPLE_RATE * 80 / 1000

        fun open(file: File): FileSource {
            val process = ProcessBuilder(
                "ffmpeg", "-v", "error", "-i", file.path, "-f", "f32le", "-ac", "2", "-ar", "${AudioEngine.SAMPLE_RATE}", "-",
            ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
            val bytes = process.inputStream.use { it.readBytes() }
            check(process.waitFor() == 0) { "o ffmpeg não abriu $file" }
            val sound = FloatArray(bytes.size / 4)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(sound)
            return FileSource(sound)
        }
    }
}
