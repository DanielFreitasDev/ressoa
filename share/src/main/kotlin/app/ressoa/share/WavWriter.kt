package app.ressoa.share

import app.ressoa.engine.AudioEngine
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Grava WAV estéreo a 48 kHz, com [bits] de 16 ou 24. O tamanho entra no cabeçalho ao fechar. */
internal class WavWriter(file: File, private val bits: Int) : AutoCloseable {
    private val stream = FileOutputStream(file)
    private val out = BufferedOutputStream(stream, 1 shl 16)
    private val bytes = bits / 8
    private val scale = (1 shl (bits - 1)).toFloat()
    private var size = 0

    init {
        out.write(ByteArray(HEADER))
    }

    fun add(sound: FloatArray, offset: Int, frames: Int) {
        for (i in offset * 2 until (offset + frames) * 2) {
            val v = (sound[i] * scale).roundToInt().coerceIn(-scale.toInt(), scale.toInt() - 1)
            for (b in 0 until bytes) out.write(v shr (8 * b))
        }
        size += frames * 2 * bytes
    }

    override fun close() {
        out.use {
            it.flush()
            stream.channel.write(header(), 0)
        }
    }

    private fun header() = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(HEADER - 8 + size).put("WAVEfmt ".toByteArray()).putInt(16)
        putShort(1).putShort(2).putInt(AudioEngine.SAMPLE_RATE).putInt(AudioEngine.SAMPLE_RATE * 2 * bytes)
        putShort((2 * bytes).toShort()).putShort(bits.toShort()).put("data".toByteArray()).putInt(size)
        flip()
    }

    private companion object {
        const val HEADER = 44
    }
}
