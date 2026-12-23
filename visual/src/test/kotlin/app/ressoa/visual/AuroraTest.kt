package app.ressoa.visual

import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertTrue

class AuroraTest {
    /** Folha virada de costas aparece na tela como um triângulo duro. A conta é a mesma de `sheetAt`, no shader. */
    @Test
    fun `a dobra nunca vira a folha de costas, nem no acorde mais tenso`() {
        for (tension in listOf(0f, 0.3f, 0.6f, 1f)) for (fold in listOf(0.135f, 0.25f, 0.36f, 0.6f)) {
            val side = AuroraEffect.pleat(fold, tension)
            assertTrue(side <= fold)
            var least = 1f
            for (i in 0 until 400) for (stir in 0 until 40) {
                val s = i * 0.01f - 2f
                val a = 0.95f * 2.6f * cos(s * 2.6f + stir + 1.2f)
                val b = 0.62f * 5.9f * cos(s * 5.9f - stir * 1.5f + 0.7f)
                val c = 0.34f * tension * 0.7f * 12.5f * cos(s * 12.5f + stir * 2.6f)
                least = minOf(least, 1f + side * (a + b + c))
            }
            assertTrue(least > 0.05f, "com dobra $fold e tensão $tension a folha avança só $least")
        }
    }
}
