package app.ressoa.visual

import app.ressoa.theory.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DunesTest {
    private val frame = SoundFrame()
    private val wrinkles = DunesEffect.Wrinkles()

    /** Toca [notes] (número da nota e altura) por [seconds]. */
    private fun play(seconds: Double, vararg notes: Pair<Int, Double>, tone: Boolean = false, reduced: Boolean = false) {
        frame.voiceCount = notes.size
        repeat((seconds * 60).toInt()) { step ->
            notes.forEachIndexed { i, (number, pitch) ->
                frame.voices[i].apply {
                    id = number
                    hz = pitch
                    level = 0.5f
                    role = Role.MELODY
                    age = step / 60f
                    this.tone = tone
                }
            }
            wrinkles.follow(frame, reduced, 1 / 60f)
        }
    }

    private fun running() = wrinkles.places.toList().chunked(4).filter { it[2] > 0f }

    @Test
    fun `cada toque de uma nota repetida solta uma ruga que corre`() {
        for (number in 0 until 6) play(0.1, number to 494.0)
        val runs = running().map { it[1] }.sorted()
        assertEquals(6, runs.size)
        assertTrue(runs.zipWithNext().all { (near, far) -> far - near > 0.15f }, "rugas emboladas: $runs")
    }

    @Test
    fun `um acorde solta uma ruga so e a onda parada nenhuma`() {
        play(0.5, 0 to 262.0, 1 to 330.0, 2 to 392.0)
        assertEquals(1, running().size)
        play(2.0)
        assertEquals(0, running().size, "a ruga não acaba no silêncio")
        play(1.0, 9 to 220.0, tone = true)
        assertEquals(0, running().size)
    }

    @Test
    fun `com menos movimento a ruga e mais baixa`() {
        play(0.2, 0 to 494.0)
        val full = running().single()[2]
        play(2.0)
        play(0.2, 1 to 494.0, reduced = true)
        assertTrue(running().single()[2] < full * 0.5f)
    }
}
