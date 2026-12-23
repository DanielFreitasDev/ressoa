package app.ressoa.feature.editor

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.theory.Role
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class EditorShots {
    @get:Rule
    val shots = Shots()
    private val bench = Bench()

    private fun shoot(name: String, id: String, looks: List<Look> = Look.main, act: ComposeTestRule.() -> Unit = {}) = shots.take(
        name, looks,
        act = {
            // Cada foto abre a tela de novo, e a música que não é da pessoa volta a ser a original.
            bench.waitFor("a música abrir") { bench.state.song?.id == id }
            act()
            // Na primeira foto de um teste, ninguém avisa a tela do que mudou.
            Snapshot.sendApplyNotifications()
        },
    ) { bench.Screen(id) }

    @Test
    fun `rolo de notas tocando`() {
        bench.open(ELISE)
        bench.playFrom(12)
        shoot("rolo", ELISE, Look.all)
    }

    @Test
    fun `musica cheia de faixas`() {
        bench.open(FIRST_LIGHT)
        bench.playFrom(40)
        shoot("rolo-cheio", FIRST_LIGHT)
    }

    @Test
    fun `bateria em passos`() {
        bench.open(FIRST_LIGHT)
        bench.show(Role.DRUMS)
        bench.playFrom(40)
        shoot("bateria", FIRST_LIGHT, Look.main + Look.LANDSCAPE_LIGHT + Look.TABLET)
    }

    @Test
    fun `area escolhida`() {
        bench.open(ELISE)
        bench.state.seek(bench.state.bars.starts[4])
        val state = bench.state
        shoot("selecao", ELISE, Look.main + Look.LANDSCAPE_LIGHT) {
            // A placa só sabe o que mostra depois de medida.
            runOnIdle {
                state.view.moveTo(state.bars.starts[4].toDouble())
                val area = Area(state.bars.starts[4], state.bars.starts[6], 64, 90)
                state.selectArea(area)
                state.view.area = area
            }
        }
    }

    @Test
    fun `aviso de copia com faixas unidas`() {
        bench.open(FIRST_LIGHT)
        shoot("copia", FIRST_LIGHT, listOf(Look.DARK, Look.LANDSCAPE_LIGHT, Look.BIG_TEXT)) {
            runOnIdle {
                bench.state.addNote(480, 72)
                bench.state.clearSelection()
            }
        }
    }

    @Test
    fun `mesa das faixas`() {
        bench.open(ELISE)
        shoot("faixas", ELISE, Look.main + Look.LANDSCAPE_LIGHT) {
            runOnIdle { bench.state.toggleSilent(1) }
            onNodeWithText("Faixas").performClick()
        }
    }

    @Test
    fun `ajustes de uma faixa`() {
        bench.open(ELISE)
        shoot("faixa", ELISE) { onNodeWithText("Melodia").performClick() }
    }

    @Test
    fun `lista de timbres`() {
        bench.open(ELISE)
        shoot("timbres", ELISE, listOf(Look.DARK, Look.LIGHT)) {
            onNodeWithText("Melodia").performClick()
            // A página nova só existe depois de alguns quadros.
            repeat(6) {
                Snapshot.sendApplyNotifications()
                ShadowLooper.idleMainLooper()
                mainClock.advanceTimeBy(100)
            }
            onNodeWithText("Timbre").performClick()
        }
    }

    @Test
    fun `papel da faixa nova`() {
        bench.open(ELISE)
        // Com a letra grande a célula fica fora da vista, no fim da fila.
        shoot(
            "faixa-nova", ELISE, listOf(Look.DARK, Look.BIG_TEXT)
        ) { onNodeWithText("Nova").performSemanticsAction(SemanticsActions.OnClick) }
    }

    @Test
    fun `musica inteira`() {
        bench.open(ELISE)
        shoot("musica", ELISE, Look.main + Look.LANDSCAPE_LIGHT) { onNodeWithText("Música").performClick() }
    }
}
