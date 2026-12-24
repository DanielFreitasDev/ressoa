package app.ressoa.engine

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KickFinderTest {
    private val rate = AudioEngine.SAMPLE_RATE

    /** Tom que despenca de uns 250 para 50 Hz, como o de um bumbo eletrônico. */
    private fun kick(t: Double) = sin(2 * PI * (50 * t + 3 * (1 - exp(-t / 0.015)))) * exp(-t / 0.12)

    /** Nota de baixo de 0,2 s, com harmônicos e um ataque de 3 ms. */
    private fun bass(t: Double, hz: Double): Double {
        if (t !in 0.0..0.2) return 0.0
        val a = 2 * PI * hz * t
        return (sin(a) + 0.4 * sin(2 * a) + 0.2 * sin(3 * a)) * min(1.0, t / 0.003) * min(1.0, (0.2 - t) / 0.02)
    }

    /** As batidas que o [KickFinder] avisa em [seconds] segundos de [sound], já com a espera descontada. */
    private fun hits(seconds: Int, sound: (Double) -> Double): List<Double> {
        val finder = KickFinder()
        return (0 until seconds * rate).filter { finder.next(sound(it / rate.toDouble())) > 0f }
            .map { (it - KickFinder.DELAY) / rate.toDouble() }
    }

    @Test
    fun `o bumbo passa e a nota de baixo do contratempo nao`() {
        // O baixo eletrônico vai de Mi1 a Dó2. Com os harmônicos, ele chega a três quartos do auge do bumbo.
        for (hz in listOf(41.2, 55.0, 65.4)) {
            val found = hits(20) { t -> kick(t % 0.5) * 0.4 + bass((t + 0.25) % 0.5, hz) * 0.2 }.filter { it > 3.9 }
            assertEquals(32, found.size, "baixo em $hz Hz: $found")
            // Cada aviso cai em cima de um bumbo, e não de uma nota.
            for (at in found) assertTrue((at + 0.02) % 0.5 < 0.04, "baixo em $hz Hz: batida em $at")
        }
    }

    @Test
    fun `um baixo que nunca para nao esconde o bumbo`() {
        for (hz in listOf(41.2, 55.0, 98.0)) {
            fun held(t: Double) = (sin(2 * PI * hz * t) + 0.4 * sin(4 * PI * hz * t)) * 0.22
            val found = hits(20) { t -> kick(t % 0.5) * 0.5 + held(t) }.filter { it > 3.9 }
            assertEquals(32, found.size, "baixo em $hz Hz: $found")
        }
    }

    @Test
    fun `sem bumbo nenhum, o ataque do baixo vale como batida`() {
        val found = hits(12) { t -> bass(t % 0.5, 65.4) * 0.4 }.filter { it > 2 }
        assertTrue(found.size in 18..20, "$found")
    }

    @Test
    fun `som parado e silencio nao batem`() {
        assertTrue(hits(6) { 0.0 }.isEmpty())
        assertTrue(hits(6) { t -> sin(2 * PI * 60 * t) * 0.5 }.none { it > 0.5 })
    }
}
