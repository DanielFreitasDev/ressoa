package app.ressoa.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.hardware.display.DisplayManager
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.text.TextPaint
import android.text.TextUtils
import android.view.Display
import android.view.Surface
import androidx.core.content.res.ResourcesCompat
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SongCompiler
import app.ressoa.theory.Song
import app.ressoa.visual.StageTheme
import app.ressoa.visual.android.OffscreenStage
import app.ressoa.visual.android.SongPortrait
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Os codificadores do próprio celular. */
class AndroidCodecs(private val context: Context) : Codecs {
    override fun audio(): AudioCodec = AacCodec()

    override fun video(engine: AudioEngine, song: Song, look: VideoLook): VideoCodec =
        AvcCodec { stage -> VideoPicture(stage.gl, engine, look, VIDEO_WIDTH, VIDEO_HEIGHT, caption(context, song.title)) }

    override fun picture(song: Song, theme: StageTheme, file: File) {
        // A tela em pé, ponto a ponto: esticada, a areia viraria mancha.
        val screen = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).mode
        val width = minOf(screen.physicalWidth, screen.physicalHeight)
        val height = maxOf(screen.physicalWidth, screen.physicalHeight)
        val portrait = SongPortrait.of(SongCompiler.compile(song).score, theme, width, height)
        try {
            val written = file.outputStream().use { portrait.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!written) throw IOException("a imagem não foi escrita")
        } finally {
            portrait.recycle()
        }
    }
}

/** Tira do codificador o que estiver pronto. Os dados de abertura vêm à parte, no formato de saída. */
private class Drain(private val codec: MediaCodec) {
    private val info = MediaCodec.BufferInfo()
    private var opening: ByteArray? = null

    val config: ByteArray get() = checkNotNull(opening) { "o codificador não disse o formato" }

    fun run(untilEnd: Boolean, out: (packet: ByteArray, key: Boolean) -> Unit) {
        var idle = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (untilEnd) WAIT_MICROS else 0)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val format = codec.outputFormat
                opening = listOf("csd-0", "csd-1").mapNotNull(format::getByteBuffer).map { it.copy() }.reduceOrNull(ByteArray::plus)
            }
            if (index < 0) {
                if (!untilEnd) return
                check(++idle < MAX_IDLE) { "o codificador parou de responder" }
                continue
            }
            idle = 0
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                val data = checkNotNull(codec.getOutputBuffer(index))
                data.position(info.offset).limit(info.offset + info.size)
                out(data.copy(), info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0)
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
        }
    }

    private fun ByteBuffer.copy() = ByteArray(remaining()).also { duplicate().get(it) }

    private companion object {
        const val WAIT_MICROS = 10_000L

        /** Dez segundos sem nenhum quadro. */
        const val MAX_IDLE = 1_000
    }
}

private class AacCodec : AudioCodec {
    private val codec = open()
    private val drain = Drain(codec)
    private var fed = 0L

    override val priming get() = PRIMING
    override val config get() = drain.config

    /** O do Android vem em todo aparelho e tem atraso conhecido. O do fabricante fica de reserva. */
    private fun open(): MediaCodec {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AudioEngine.SAMPLE_RATE, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, ShareFormat.AUDIO_BITS)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 15)
        }
        val codec = try {
            MediaCodec.createByCodecName("c2.android.aac.encoder")
        } catch (_: IOException) {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        } catch (_: IllegalArgumentException) {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        }
        return codec.started { configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE) }
    }

    override fun encode(sound: FloatArray, offset: Int, frames: Int, out: (ByteArray) -> Unit) {
        var done = 0
        while (done < frames) {
            val index = input(out)
            val buffer = checkNotNull(codec.getInputBuffer(index)).order(ByteOrder.nativeOrder())
            val count = minOf(frames - done, buffer.capacity() / BYTES)
            for (i in (offset + done) * 2 until (offset + done + count) * 2) {
                buffer.putShort((sound[i] * 32_768f).roundToInt().coerceIn(-32_768, 32_767).toShort())
            }
            codec.queueInputBuffer(index, 0, count * BYTES, micros(), 0)
            fed += count
            done += count
        }
        drain.run(untilEnd = false) { packet, _ -> out(packet) }
    }

    override fun finish(out: (ByteArray) -> Unit) {
        codec.queueInputBuffer(input(out), 0, 0, micros(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain.run(untilEnd = true) { packet, _ -> out(packet) }
    }

    /** Com as entradas todas ocupadas, é a saída que está cheia: esvazia e tenta de novo. */
    private fun input(out: (ByteArray) -> Unit): Int {
        repeat(MAX_TRIES) {
            val index = codec.dequeueInputBuffer(10_000)
            if (index >= 0) return index
            drain.run(untilEnd = false) { packet, _ -> out(packet) }
        }
        error("o codificador de som parou de responder")
    }

    private fun micros() = fed * 1_000_000 / AudioEngine.SAMPLE_RATE

    override fun close() = codec.release()

    private companion object {
        const val BYTES = 4
        const val MAX_TRIES = 1_000

        /** Duas janelas do AAC: o atraso do codificador do Android, que ele não informa. */
        const val PRIMING = 2048
    }
}

private class AvcCodec(paint: (OffscreenStage) -> VideoPicture) : VideoCodec {
    private val codec = open()
    private val drain = Drain(codec)
    private val surface: Surface
    private val stage: OffscreenStage
    private val picture: VideoPicture

    override val config get() = drain.config

    init {
        var surface: Surface? = null
        var stage: OffscreenStage? = null
        try {
            surface = codec.createInputSurface()
            codec.start()
            stage = OffscreenStage(surface)
            picture = paint(stage)
        } catch (e: Exception) {
            stage?.close()
            surface?.release()
            codec.release()
            throw e
        }
        this.surface = surface
        this.stage = stage
    }

    private fun open(): MediaCodec {
        fun format(high: Boolean) = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, VIDEO_WIDTH, VIDEO_HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, ShareFormat.VIDEO_BITS)
            setInteger(MediaFormat.KEY_FRAME_RATE, Mp4Writer.FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            // O MP4 daqui grava os quadros na ordem em que saem: nada de quadro que depende do seguinte.
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            if (high) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel42)
            }
        }
        fun attempt(high: Boolean): MediaCodec {
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            try {
                codec.configure(format(high), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                return codec
            } catch (e: Exception) {
                codec.release()
                throw e
            }
        }
        return try {
            attempt(high = true)
        } catch (_: Exception) {
            // Nem todo codificador aceita o perfil High neste tamanho; sem pedir perfil, ele escolhe o que sabe.
            attempt(high = false)
        }
    }

    override fun draw(index: Int, heard: Long, out: (ByteArray, Boolean) -> Unit) {
        picture.draw(heard, framebuffer = 0)
        stage.present(index * 1_000_000_000L / Mp4Writer.FPS)
        drain.run(untilEnd = false, out)
    }

    override fun finish(out: (ByteArray, Boolean) -> Unit) {
        codec.signalEndOfInputStream()
        drain.run(untilEnd = true, out)
    }

    override fun close() {
        picture.delete()
        stage.close()
        codec.release()
        surface.release()
    }
}

private inline fun MediaCodec.started(configure: MediaCodec.() -> Unit): MediaCodec = try {
    configure()
    start()
    this
} catch (e: Exception) {
    release()
    throw e
}

/** O nome da música e, embaixo e menor, o do app: no canto de baixo, acima de onde os aplicativos põem a legenda. */
internal fun caption(context: Context, title: String): Caption {
    fun paint(size: Float, axes: String) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ResourcesCompat.getFont(context, app.ressoa.design.R.font.roboto_flex)
        textSize = size
        color = Color.BLACK
        fontVariationSettings = axes
    }
    val name = paint(44f, "'wght' 640, 'wdth' 110, 'opsz' 28")
    val app = paint(28f, "'wght' 800, 'wdth' 151, 'opsz' 24").apply { alpha = 170 }
    val shown = TextUtils.ellipsize(title, name, (VIDEO_WIDTH - 2 * CAPTION_LEFT).toFloat(), TextUtils.TruncateAt.END).toString()
    val width = ceil(maxOf(name.measureText(shown), app.measureText("Ressoa"))).toInt() + 4
    val height = 104
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawText(shown, 0f, 44f, name)
        drawText("Ressoa", 0f, 90f, app)
    }
    val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
    bitmap.copyPixelsToBuffer(pixels)
    bitmap.recycle()
    pixels.rewind()
    return Caption(CAPTION_LEFT, VIDEO_HEIGHT - CAPTION_BOTTOM - height, width, height, pixels)
}

private const val CAPTION_LEFT = 72
private const val CAPTION_BOTTOM = 220
