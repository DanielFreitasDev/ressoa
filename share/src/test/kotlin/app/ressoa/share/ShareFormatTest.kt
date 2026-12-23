package app.ressoa.share

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShareFormatTest {
    @Test
    fun `o nome do arquivo e o da musica, sem o que os sistemas recusam`() {
        assertEquals("Pour Élise.m4a", fileName("Pour Élise", "m4a"))
        assertEquals("AC DC ao vivo.mid", fileName("AC/DC:  ao\nvivo?", "mid"))
        assertEquals("etc passwd.wav", fileName("../../etc/passwd", "wav"))
        assertEquals("Ressoa.mp4", fileName("  ...  ", "mp4"))
        assertEquals("Ressoa.mp4", fileName("", "mp4"))
    }

    @Test
    fun `nome comprido e cortado sem partir uma letra`() {
        val name = fileName("a".repeat(79) + "🎵" + "b".repeat(300), "wav")
        assertEquals("a".repeat(79) + ".wav", name)
        assertTrue(fileName("ç".repeat(500), "ressoa").toByteArray().size <= 255)
    }
}
