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

    private fun <T> PlayQueue<T>.renew(list: List<T>) = renew(list) { a, b -> a == b }

    @Test
    fun `a lista nova nao tira da atual, e a que saiu da a vez a que viria depois`() {
        val queue = PlayQueue<String>()
        queue.renew(listOf("a"))
        assertNull(queue.current)
        queue.open(listOf("a", "b", "c"), 1)
        queue.renew(listOf("z", "a", "b", "c"))
        assertEquals("b", queue.current)
        queue.renew(listOf("z", "a", "c"))
        assertEquals("c", queue.current)
        queue.renew(listOf("z", "a"))
        assertEquals("a", queue.current, "sem nenhuma adiante, fica a que veio antes")
        queue.renew(emptyList())
        assertNull(queue.current)
        assertNull(queue.step(1, around = true))
    }

    @Test
    fun `embaralhada, a lista nova toca o que falta sem repetir o que ja passou`() {
        val queue = PlayQueue<Int>(Random(7))
        queue.shuffle = true
        queue.open(List(10) { it }, 3)
        val heard = List(4) { queue.step(1, around = true)!! } + 3
        val now = queue.current
        queue.renew(List(14) { it })
        assertEquals(now, queue.current)
        assertEquals((0 until 14).toSet() - heard.toSet(), List(9) { queue.step(1, around = false)!! }.toSet())
    }
}
