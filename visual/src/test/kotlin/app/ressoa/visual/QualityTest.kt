package app.ressoa.visual

import kotlin.math.ceil
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QualityTest {
    /** Um celular em que o quadro mais bonito leva [cost] trocas de tela, e o mais simples um quarto disso. */
    private class Phone(var cost: Double, var period: Long = 8_333_333L) {
        val governor = QualityGovernor()
        var quality = 1f
        var late = 0
        var frames = 0

        /** Desenha por [seconds]: o quadro que não fica pronto espera a troca seguinte. */
        fun run(seconds: Int, effect: EffectId = EffectId.PLATE) {
            var time = 0L
            while (time < seconds * 1_000_000_000L) {
                val turns = max(1.0, ceil(cost * (0.25 + 0.75 * quality) * (if (frames % 7 == 0) 1.03 else 1.0)))
                val interval = (turns * period).toLong()
                quality = governor.frame(effect, interval, period)
                time += interval
                frames++
                if (turns > 1.0) late++
            }
        }
    }

    @Test
    fun `um celular que da conta fica sempre na melhor qualidade`() {
        val phone = Phone(0.9)
        phone.run(120)
        assertEquals(1f, phone.quality)
        assertEquals(0, phone.late)
    }

    @Test
    fun `um efeito pesado demais desce depressa, para perto do que cabe, e quase nao engasga`() {
        for (cost in listOf(1.2, 1.5, 1.8, 2.0)) {
            val phone = Phone(cost)
            phone.run(2)
            assertTrue(cost * (0.25 + 0.75 * phone.quality) <= 1.0, "com $cost ainda atrasa em ${phone.quality}")
            phone.run(600)
            val best = (1 / cost - 0.25) / 0.75
            val fits = max(0.3, best - 0.2)..best + 0.001
            assertTrue(phone.quality in fits, "com $cost parou em ${phone.quality}, e cabe $best")
            assertTrue(phone.late < phone.frames * 0.01, "com $cost, ${phone.late} de ${phone.frames} quadros atrasaram")
        }
    }

    @Test
    fun `a tela que passa de 120 para 60 Hz nao tira qualidade`() {
        val phone = Phone(0.8)
        phone.run(20)
        phone.period = 16_666_667L
        phone.run(60)
        assertEquals(1f, phone.quality)
    }

    @Test
    fun `quando sobra tempo a qualidade volta`() {
        val phone = Phone(1.8)
        phone.run(30)
        assertTrue(phone.quality < 0.6f)
        phone.cost = 0.7
        phone.run(300)
        assertEquals(1f, phone.quality)
    }

    @Test
    fun `um tropeco nao baixa a qualidade, e cada efeito tem a sua`() {
        val phone = Phone(0.8)
        phone.run(5)
        assertEquals(1f, phone.governor.frame(EffectId.PLATE, 900_000_000L, phone.period))
        val heavy = Phone(2.2)
        heavy.run(5)
        assertTrue(heavy.quality < 0.5f)
        assertEquals(1f, heavy.governor.frame(EffectId.RIVER, heavy.period, heavy.period))
        assertEquals(heavy.quality, heavy.governor.frame(EffectId.PLATE, heavy.period, heavy.period))
    }
}
