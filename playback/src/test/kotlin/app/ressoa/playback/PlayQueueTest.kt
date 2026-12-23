package app.ressoa.playback

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayQueueTest {
    @Test
    fun `anda na ordem, para no fim e da a volta quando pedem`() {
        val queue = PlayQueue<String>()
        assertNull(queue.current)
        assertNull(queue.step(1, around = true))
        queue.open(listOf("a", "b", "c"), 1)
        assertEquals("b", queue.current)
        assertEquals("c", queue.step(1, around = false))
        assertNull(queue.step(1, around = false))
        assertEquals("c", queue.current)
        assertEquals("a", queue.step(1, around = true))
        assertEquals("c", queue.step(-1, around = true))
    }

    @Test
    fun `embaralhada comeca pela escolhida e passa por todas antes de repetir`() {
        val list = List(40) { it }
        val queue = PlayQueue<Int>(Random(7))
        queue.shuffle = true
        queue.open(list, 12)
        val heard = List(40) { queue.current!!.also { queue.step(1, around = true) } }
        assertEquals(12, heard.first())
        assertEquals(list.toSet(), heard.toSet())
        assert(heard != List(40) { (it + 12) % 40 }) { "não embaralhou" }
        // Ligar e desligar no meio não troca a que está tocando.
        val now = queue.current
        queue.shuffle = false
        assertEquals(now, queue.current)
        assertEquals((now!! + 1) % 40, queue.step(1, around = true))
    }
}
