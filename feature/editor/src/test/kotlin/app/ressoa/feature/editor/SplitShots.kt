package app.ressoa.feature.editor

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.shots.Shots
import app.ressoa.theory.Role
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** As notas e o disco à vista, e tudo em volta deles arrumado, com o app em metade da tela ou menos. */
@RunWith(RobolectricTestRunner::class)
class SplitShots {
    @get:Rule
    val shots = Shots()
    private val bench = Bench()

    private fun shoot(name: String, id: String, act: ComposeTestRule.() -> Unit = {}) = shots.split(
        name,
        act = {
            bench.waitFor("a música abrir") { bench.state.song?.id == id }
            act()
        },
    ) { bench.Screen(id) }

    @Test
    fun `rolo com a tela dividida`() {
        bench.open(ELISE)
        bench.playFrom(12)
        shoot("rolo", ELISE)
    }

    @Test
    fun `bateria com a tela dividida`() {
        bench.open(FIRST_LIGHT)
        bench.show(Role.DRUMS)
        bench.playFrom(40)
        shoot("bateria", FIRST_LIGHT)
    }

    @Test
    fun `notas escolhidas com a tela dividida`() {
        bench.open(ELISE)
        val state = bench.state
        state.seek(state.bars.starts[4])
        shoot("selecao", ELISE) {
            runOnIdle {
                state.view.moveTo(state.bars.starts[4].toDouble())
                state.selectArea(Area(state.bars.starts[4], state.bars.starts[6], 64, 90))
            }
        }
    }

    @Test
    fun `aviso com a tela dividida`() {
        bench.open(FIRST_LIGHT)
        shoot("copia", FIRST_LIGHT) {
            runOnIdle {
                bench.state.addNote(480, 72)
                bench.state.clearSelection()
            }
        }
    }

    @Test
    fun `gaveta das faixas com a tela dividida`() {
        bench.open(FIRST_LIGHT)
        shoot("faixas", FIRST_LIGHT) {
            onNode(hasContentDescription("Faixas") and hasClickAction()).performClick()
        }
    }
}
