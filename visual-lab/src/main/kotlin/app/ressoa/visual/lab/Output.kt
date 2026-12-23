package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Copia o que está em [target] para a memória do computador, com a primeira linha no alto. */
class FrameGrabber(private val gl: Gl, private val target: RenderTexture) {
    private val pixels = ByteBuffer.allocateDirect(target.width * target.height * 4).order(ByteOrder.nativeOrder())
    private val bytes = ByteArray(target.width * target.height * 4)

    fun image(): BufferedImage {
        val w = target.width
        val h = target.height
        read()
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val row = IntArray(w)
        for (y in 0 until h) {
            var at = (h - 1 - y) * w * 4
            for (x in 0 until w) {
                val red = bytes[at].toInt() and 0xFF
                val green = bytes[at + 1].toInt() and 0xFF
                val blue = bytes[at + 2].toInt() and 0xFF
                row[x] = (red shl 16) or (green shl 8) or blue
                at += 4
            }
            image.setRGB(0, y, w, 1, row, 0, w)
        }
        return image
    }

    /** As linhas vão de baixo para cima, como o OpenGL as guarda: quem recebe vira a imagem. */
    fun write(out: OutputStream) {
        read()
        out.write(bytes)
    }

    private fun read() {
        gl.bindFramebuffer(Gl.FRAMEBUFFER, target.framebuffer)
        pixels.clear()
        gl.readPixels(0, 0, target.width, target.height, Gl.RGBA, Gl.UNSIGNED_BYTE, pixels)
        pixels.get(bytes)
    }
}

/** Folha de contato: vários quadros em uma imagem só, com o instante de cada um. */
class ContactSheet(private val columns: Int, private val cellWidth: Int) {
    private val cells = ArrayList<Pair<String, BufferedImage>>()

    fun add(label: String, image: BufferedImage) {
        val h = image.height * cellWidth / image.width
        val small = BufferedImage(cellWidth, h, BufferedImage.TYPE_INT_RGB)
        // Média de área: amostrar de longe faria os grãos sumirem ou cintilarem na folha.
        small.createGraphics().run {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            var from = image
            while (from.width > cellWidth * 2) {
                val half = BufferedImage(from.width / 2, from.height / 2, BufferedImage.TYPE_INT_RGB)
                half.createGraphics().run {
                    setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                    drawImage(from, 0, 0, half.width, half.height, null)
                    dispose()
                }
                from = half
            }
            drawImage(from, 0, 0, cellWidth, h, null)
            dispose()
        }
        cells += label to small
    }

    fun save(file: File) {
        if (cells.isEmpty()) return
        val cellHeight = cells.maxOf { it.second.height }
        val across = min(columns, cells.size)
        val rows = ceil(cells.size / across.toDouble()).toInt()
        val sheet = BufferedImage(across * (cellWidth + GAP) - GAP, rows * (cellHeight + GAP) - GAP, BufferedImage.TYPE_INT_RGB)
        val g = sheet.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.font = Font(Font.SANS_SERIF, Font.PLAIN, 18)
        cells.forEachIndexed { i, (label, image) ->
            val x = i % across * (cellWidth + GAP)
            val y = i / across * (cellHeight + GAP)
            g.drawImage(image, x, y, null)
            g.color = Color(0, 0, 0, 150)
            g.fillRect(x, y, g.fontMetrics.stringWidth(label) + 16, 26)
            g.color = Color.WHITE
            g.drawString(label, x + 8, y + 19)
        }
        g.dispose()
        ImageIO.write(sheet, "png", file)
    }

    private companion object {
        const val GAP = 6
    }
}

/** Vídeo MP4 com a trilha do laboratório, pelo ffmpeg. A imagem é reduzida pela própria placa de vídeo. */
class VideoWriter(
    private val gl: Gl,
    private val source: RenderTexture,
    private val file: File,
    private val fps: Int,
    longest: Int,
) : AutoCloseable {
    private val small: RenderTexture
    private val grabber: FrameGrabber
    private val picture = File(file.path + ".imagem.mp4")
    private val sound = File(file.path + ".som.f32")
    private val encoder: Process
    private val pipe: OutputStream
    private val track = BufferedOutputStream(sound.outputStream())

    init {
        val shrink = max(1.0, max(source.width, source.height).toDouble() / longest)
        small = RenderTexture(gl, (source.width / shrink / 2).toInt() * 2, (source.height / shrink / 2).toInt() * 2, Gl.RGBA8)
        grabber = FrameGrabber(gl, small)
        encoder = ProcessBuilder(
            "nice", "-n", "5", "ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba",
            "-s", "${small.width}x${small.height}",
            "-r", "$fps", "-i", "-", "-vf", "vflip", "-c:v", "libx264",
            "-preset", "veryfast", "-crf", "18", "-threads", "2", "-pix_fmt", "yuv420p", picture.path,
        ).inheritIO().redirectInput(ProcessBuilder.Redirect.PIPE).start()
        pipe = BufferedOutputStream(encoder.outputStream, 1 shl 20)
    }

    fun add(audio: FloatArray) {
        gl.bindFramebuffer(Gl.READ_FRAMEBUFFER, source.framebuffer)
        gl.bindFramebuffer(Gl.DRAW_FRAMEBUFFER, small.framebuffer)
        gl.blitFramebuffer(0, 0, source.width, source.height, 0, 0, small.width, small.height, Gl.COLOR_BUFFER_BIT, Gl.LINEAR)
        grabber.write(pipe)
        val bytes = ByteBuffer.allocate(audio.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        audio.forEach(bytes::putFloat)
        track.write(bytes.array())
    }

    override fun close() {
        pipe.close()
        track.close()
        check(encoder.waitFor() == 0) { "o ffmpeg não gravou a imagem" }
        val join = ProcessBuilder(
            "ffmpeg", "-y", "-loglevel", "error", "-i", picture.path, "-f", "f32le", "-ar", "${AudioEngine.SAMPLE_RATE}", "-ac", "2",
            "-i", sound.path,
            "-c:v", "copy", "-c:a", "aac", "-b:a", "160k", "-shortest", file.path,
        ).inheritIO().start()
        check(join.waitFor() == 0) { "o ffmpeg não juntou o som" }
        picture.delete()
        sound.delete()
        small.delete()
    }
}
