package app.ressoa.playback

import android.media.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals

class PcmTest {
    private fun bytes(size: Int, fill: ByteBuffer.() -> Unit): ByteBuffer =
        ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).apply(fill).apply { flip() }

    private fun assertSound(expected: List<Float>, actual: FloatArray) {
        assertEquals(expected.size, actual.size)
        expected.forEachIndexed { i, v -> assertEquals(v, actual[i], 1e-4f, "amostra $i") }
    }

    @Test
    fun `todos os formatos chegam no mesmo volume`() {
        val wanted = listOf(0.5f, -0.25f)
        assertSound(wanted, Pcm(48_000, 2, AudioFormat.ENCODING_PCM_FLOAT).stereo(bytes(8) { putFloat(0.5f); putFloat(-0.25f) }))
        assertSound(wanted, Pcm(48_000, 2, AudioFormat.ENCODING_PCM_16BIT).stereo(bytes(4) { putShort(16_384); putShort(-8_192) }))
        assertSound(wanted, Pcm(48_000, 2, AudioFormat.ENCODING_PCM_32BIT).stereo(bytes(8) { putInt(1 shl 30); putInt(-(1 shl 29)) }))
        assertSound(wanted, Pcm(48_000, 2, AudioFormat.ENCODING_PCM_8BIT).stereo(bytes(2) { put(192.toByte()); put(96.toByte()) }))
        // 24 bits: do byte menos para o mais significativo.
        assertSound(
            wanted,
            Pcm(48_000, 2, AudioFormat.ENCODING_PCM_24BIT_PACKED).stereo(bytes(6) { put(byteArrayOf(0, 0, 0x40, 0, 0, 0xE0.toByte())) }),
        )
    }

    @Test
    fun `numero estragado vira silencio`() {
        val broken = bytes(16) { listOf(Float.NaN, Float.POSITIVE_INFINITY, -1e30f, -0.5f).forEach(::putFloat) }
        assertSound(listOf(0f, 0f, 0f, -0.5f), Pcm(48_000, 2, AudioFormat.ENCODING_PCM_FLOAT).stereo(broken))
    }

    @Test
    fun `mono vai para os dois lados, e o canal do meio do cinema nao se perde`() {
        assertSound(listOf(0.5f, 0.5f), Pcm(44_100, 1, AudioFormat.ENCODING_PCM_FLOAT).stereo(bytes(4) { putFloat(0.5f) }))
        val six = bytes(24) { listOf(0.1f, 0.2f, 0.4f, 0f, 0f, 0f).forEach(::putFloat) }
        assertSound(listOf(0.1f + 0.2828f, 0.2f + 0.2828f), Pcm(48_000, 6, AudioFormat.ENCODING_PCM_FLOAT).stereo(six))
    }

    @Test
    fun `le so o pedaco que o decodificador marcou`() {
        val buffer = bytes(16) { listOf(9f, 9f, 0.5f, -0.5f).forEach(::putFloat) }
        buffer.position(8)
        assertSound(listOf(0.5f, -0.5f), Pcm(48_000, 2, AudioFormat.ENCODING_PCM_FLOAT).stereo(buffer))
    }
}
