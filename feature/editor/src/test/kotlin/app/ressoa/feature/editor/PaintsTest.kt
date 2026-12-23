package app.ressoa.feature.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.ressoa.design.Material
import app.ressoa.visual.StageTheme
import kotlin.test.Test
import kotlin.test.assertTrue

class PaintsTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `os nomes das notas se leem no teclado do rolo, nos dois temas e com a tecla acesa`() {
        for (m in listOf(Material(StageTheme.DARK), Material(StageTheme.LIGHT))) {
            val p = Paints(m)
            val resting = contrast(p.keyInk, p.whiteKey)
            assertTrue(resting >= 4.5f, "escuro ${m.isDark}, em repouso: $resting")
            for (pitch in 0..127) {
                val lit = contrast(m.onNote, p.litKey[pitch])
                assertTrue(lit >= 4.5f, "escuro ${m.isDark}, nota $pitch acesa: $lit")
            }
        }
    }
}
