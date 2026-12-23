package app.ressoa.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import app.ressoa.engine.PcmFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong

/** Abre um arquivo de áudio com os decodificadores do próprio Android: MP3, M4A, FLAC, WAV e OGG. */
internal class FileDecoder(private val context: Context, private val uri: Uri) {
    private val wanted = AtomicLong(NOTHING)

    /** Pula para [seconds]. Pode ser chamada de qualquer thread. */
    fun seek(seconds: Double) = wanted.set((seconds * 1_000_000).toLong().coerceAtLeast(0))

    /**
     * Decodifica até ser cancelada. [ready] recebe a fila assim que a taxa do arquivo é conhecida. Depois do fim, continua viva à
     * espera de um pulo para trás.
     */
    suspend fun run(ready: suspend (PcmFeed) -> Unit) = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
                ?: throw IOException("o arquivo não tem áudio")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            // Sem este pedido, FLAC e MP3 saem em 16 bits. Quem não souber entregar assim avisa no formato de saída.
            format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT)
            codec = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            codec.configure(format, null, null, 0)
            codec.start()
            pump(extractor, codec, ready)
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private suspend fun pump(extractor: MediaExtractor, codec: MediaCodec, ready: suspend (PcmFeed) -> Unit) {
        val info = MediaCodec.BufferInfo()
        var out: Pcm? = null
        var feed: PcmFeed? = null
        var inputDone = false
        var landing = false
        while (true) {
            currentCoroutineContext().ensureActive()
            val target = wanted.getAndSet(NOTHING)
            if (target != NOTHING) {
                extractor.seekTo(target, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()
                inputDone = false
                landing = true
            }
            if (!inputDone) {
                val at = codec.dequeueInputBuffer(WAIT_MICROS)
                if (at >= 0) {
                    val size = extractor.readSampleData(requireNotNull(codec.getInputBuffer(at)), 0)
                    if (size < 0) {
                        codec.queueInputBuffer(at, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(at, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val at = codec.dequeueOutputBuffer(info, WAIT_MICROS)
            if (at == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED || at >= 0 && out == null) {
                out = Pcm(codec.outputFormat)
                if (feed == null) feed = PcmFeed(out.rate).also { ready(it) }
            }
            if (at < 0) continue
            val pcm = requireNotNull(out)
            val queue = requireNotNull(feed)
            if (landing && info.size > 0) {
                queue.flush(info.presentationTimeUs * pcm.rate / 1_000_000)
                landing = false
            }
            if (info.size > 0) {
                val buffer = requireNotNull(codec.getOutputBuffer(at))
                buffer.position(info.offset).limit(info.offset + info.size)
                deliver(pcm.stereo(buffer), queue)
            }
            codec.releaseOutputBuffer(at, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                queue.finish()
                while (wanted.get() == NOTHING) delay(50)
            }
        }
    }

    /** A fila cheia segura a decodificação. Um pulo no meio da espera descarta o resto do pedaço. */
    private suspend fun deliver(sound: FloatArray, feed: PcmFeed) {
        var done = 0
        val frames = sound.size / 2
        while (done < frames && wanted.get() == NOTHING) {
            done += feed.write(sound, done, frames - done)
            if (done < frames) delay(20)
        }
    }

    private companion object {
        const val NOTHING = -1L
        const val WAIT_MICROS = 4_000L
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
                    ((data.get(at).toInt() and 0xFF) or ((data.get(at + 1).toInt() and 0xFF) shl 8) or (data.get(at + 2).toInt() shl 16)) / 8_388_608f
                AudioFormat.ENCODING_PCM_32BIT -> data.getInt(at) / 2_147_483_648f
                else -> data.getFloat(at)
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
}
