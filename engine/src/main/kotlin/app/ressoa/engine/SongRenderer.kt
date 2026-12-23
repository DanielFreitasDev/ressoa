package app.ressoa.engine

import app.ressoa.theory.Song
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.roundToInt

/**
 * Toca uma música inteira mais depressa que o tempo real, em um motor só dela: exportar, medir o volume, testar.
 * [prepare] roda com a música carregada e antes de ela começar, para ajustar velocidade, tom, faixas e saída.
 */
class SongRenderer(private val bank: InstrumentBank = InstrumentBank.NONE, private val prepare: (AudioEngine) -> Unit = {}) {
    /** Entrega o áudio em pedaços de estéreo intercalado, até a cauda dos efeitos sumir. O vetor é sempre o mesmo. */
    fun render(song: Song, sink: (interleaved: FloatArray, offset: Int, frames: Int) -> Unit) = AudioEngine(bank).use { engine ->
        check(engine.song.load(song)) { "a música não carregou" }
        prepare(engine)
        engine.song.play()
        val chunk = FloatArray(CHUNK * 2)
        // O limitador atrasa a saída: sem tirar isso, o arquivo começaria depois da primeira nota.
        var skip = NativeEngine.outputDelay()
        val limit = ((song.lengthSeconds() * 2 + 60) * AudioEngine.SAMPLE_RATE).toLong()
        while (true) {
            NativeEngine.render(engine.handle, chunk, CHUNK)
            sink(chunk, skip, CHUNK - skip)
            skip = 0
            engine.song.refresh(engine.frames)
            if (engine.song.state.value.ended) break
            check(engine.frames < limit) { "a música não chegou ao fim: há um trecho em repetição?" }
        }
    }

    fun measure(song: Song): Loudness = LoudnessMeter().use { meter ->
        render(song, meter::add)
        meter.read()
    }

    /** Grava em WAV estéreo de 24 bits a 48 kHz. */
    fun writeWav(song: Song, file: File) = RandomAccessFile(file, "rw").use { out ->
        out.setLength(0)
        out.write(ByteArray(HEADER))
        var size = 0
        val bytes = ByteArray(CHUNK * FRAME_BYTES)
        render(song) { sound, offset, frames ->
            var at = 0
            for (i in offset * 2 until (offset + frames) * 2) {
                val v = (sound[i] * 8_388_608f).roundToInt().coerceIn(-8_388_608, 8_388_607)
                bytes[at++] = v.toByte()
                bytes[at++] = (v shr 8).toByte()
                bytes[at++] = (v shr 16).toByte()
            }
            out.write(bytes, 0, at)
            size += at
        }
        out.seek(0)
        out.write(header(size))
    }

    private fun header(size: Int): ByteArray {
        val out = ByteArray(HEADER)
        var at = 0
        fun text(s: String) = s.forEach { out[at++] = it.code.toByte() }
        fun number(v: Int, count: Int) = repeat(count) { out[at++] = (v shr (8 * it)).toByte() }
        text("RIFF")
        number(HEADER - 8 + size, 4)
        text("WAVEfmt ")
        number(16, 4)
        number(1, 2)
        number(2, 2)
        number(AudioEngine.SAMPLE_RATE, 4)
        number(AudioEngine.SAMPLE_RATE * FRAME_BYTES, 4)
        number(FRAME_BYTES, 2)
        number(24, 2)
        text("data")
        number(size, 4)
        return out
    }

    private companion object {
        const val CHUNK = 4096
        const val HEADER = 44
        const val FRAME_BYTES = 6
    }
}
