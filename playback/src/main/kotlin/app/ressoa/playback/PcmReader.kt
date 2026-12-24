package app.ressoa.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Lê um arquivo de áudio em pedaços, com os decodificadores do próprio Android: MP3, M4A, FLAC, WAV e OGG. Trava enquanto espera o
 * decodificador, então fica fora da thread principal, sempre na mesma corrotina.
 */
internal class PcmReader(context: Context, uri: Uri) : AutoCloseable {
    /** Um pedaço do som, em estéreo intercalado. [micros] é o lugar dele na música. */
    class Block(val sound: FloatArray, val rate: Int, val micros: Long)

    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var pcm: Pcm? = null
    private var inputDone = false
    private var ended = false

    /** Quanto dura, pelo que o arquivo diz. Zero quando ele não diz. */
    val seconds: Double

    init {
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            }
                ?: throw IOException("o arquivo não tem áudio")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            seconds = format.getLong(MediaFormat.KEY_DURATION, 0) / 1_000_000.0
            val mime = requireNotNull(format.getString(MediaFormat.KEY_MIME))
            // Sem este pedido, o MP3 sai em 16 bits. Quem não souber entregar assim avisa no formato de saída. De um WAV ou FLAC o Android
            // já tira o som pronto, e ali o mesmo campo diz como ele está guardado: mudá-lo faria ler 16 bits como ponto flutuante.
            if (mime != MediaFormat.MIMETYPE_AUDIO_RAW) format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT)
            codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
            } catch (e: Exception) {
                codec.release()
                throw e
            }
        } catch (e: Exception) {
            extractor.release()
            throw e
        }
    }

    fun seek(micros: Long) {
        extractor.seekTo(micros, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        codec.flush()
        inputDone = false
        ended = false
    }

    /** O próximo pedaço, ou nulo no fim do arquivo. */
    fun next(): Block? {
        var quiet = 0
        while (!ended) {
            feed()
            val at = codec.dequeueOutputBuffer(info, WAIT_MICROS)
            if (at == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED || at >= 0 && pcm == null) pcm = Pcm(codec.outputFormat)
            if (at < 0) {
                // Um arquivo estragado pode deixar o decodificador mudo para sempre.
                if (++quiet * WAIT_MICROS > GIVE_UP_MICROS) throw IOException("o decodificador parou de responder")
                continue
            }
            ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            val shape = requireNotNull(pcm)
            val block = if (info.size == 0) null else {
                val buffer = requireNotNull(codec.getOutputBuffer(at))
                buffer.position(info.offset).limit(info.offset + info.size)
                Block(shape.stereo(buffer), shape.rate, info.presentationTimeUs)
            }
            codec.releaseOutputBuffer(at, false)
            if (block != null) return block
        }
        return null
    }

    override fun close() {
        codec.release()
        extractor.release()
    }

    private fun feed() {
        if (inputDone) return
        val at = codec.dequeueInputBuffer(WAIT_MICROS)
        if (at < 0) return
        val size = extractor.readSampleData(requireNotNull(codec.getInputBuffer(at)), 0)
        if (size < 0) {
            codec.queueInputBuffer(at, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputDone = true
        } else {
            codec.queueInputBuffer(at, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
    }

    private companion object {
        const val WAIT_MICROS = 4_000L
        const val GIVE_UP_MICROS = 5_000_000L
    }
}

/** Passa o que o decodificador entrega para estéreo em ponto flutuante. */
internal class Pcm(val rate: Int, private val channels: Int, private val encoding: Int) {
    constructor(format: MediaFormat) : this(
        format.getInteger(MediaFormat.KEY_SAMPLE_RATE), format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
        format.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT),
    )

    fun stereo(bytes: ByteBuffer): FloatArray {
        val data = bytes.order(ByteOrder.nativeOrder())
        val sampleBytes = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 1
            AudioFormat.ENCODING_PCM_16BIT -> 2
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
            else -> throw IOException("formato de amostra $encoding")
        }
        val frames = data.remaining() / (sampleBytes * channels)
        val start = data.position()
        fun sample(frame: Int, channel: Int): Float {
            val at = start + (frame * channels + channel) * sampleBytes
            return when (encoding) {
                AudioFormat.ENCODING_PCM_8BIT -> ((data.get(at).toInt() and 0xFF) - 128) / 128f
                AudioFormat.ENCODING_PCM_16BIT -> data.getShort(at) / 32_768f
                AudioFormat.ENCODING_PCM_24BIT_PACKED ->
                    (
                        (data.get(at).toInt() and 0xFF) or ((data.get(at + 1).toInt() and 0xFF) shl 8) or (data.get(at + 2).toInt() shl 16)
                        ) / 8_388_608f
                AudioFormat.ENCODING_PCM_32BIT -> data.getInt(at) / 2_147_483_648f
                else -> {
                    // Um arquivo estragado pode trazer infinito ou algo que nem número é, e um só deles calaria os filtros do motor.
                    val v = data.getFloat(at)
                    if (abs(v) < LOUDEST) v else 0f
                }
            }
        }
        return FloatArray(frames * 2) { i ->
            val frame = i / 2
            when {
                channels == 1 -> sample(frame, 0)
                // Cinema em casa: a voz vem no canal do meio e precisa entrar nos dois lados.
                channels >= 3 -> sample(frame, i % 2) + 0.707f * sample(frame, 2)
                else -> sample(frame, i % 2)
            }
        }
    }

    private companion object {
        /** Muito acima do que qualquer gravação tem: o volume cheio é 1. */
        const val LOUDEST = 100f
    }
}
