package app.ressoa.feature.factory

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.shots.Shots
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** O disco, as teclas e os controles inteiros com o app em metade da tela ou menos. */
@RunWith(RobolectricTestRunner::class)
class SplitShots {
    @get:Rule
    val shots = Shots()
    private val bench = TestBench()
    private val state = bench.state

    private fun shoot(name: String, act: ComposeTestRule.() -> Unit = {}) =
        shots.split(name, act) { FactoryScreen(state, null, {}, Modifier.fillMaxSize()) }

    private fun shootTab(name: String, tab: FactoryTab) {
        bench.open()
        state.show(tab)
        shoot(name)
    }

    @Test
    fun `fabrica com a tela dividida`() = shoot("abertura")

    @Test
    fun `envelope com a tela dividida`() = shootTab("envelope", FactoryTab.ENVELOPE)

    @Test
    fun `filtro com a tela dividida`() = shootTab("filtro", FactoryTab.FILTER)

    @Test
    fun `movimento com a tela dividida`() = shootTab("movimento", FactoryTab.MOVEMENT)

    @Test
    fun `variar com a tela dividida`() {
        bench.open()
        val design = TimbreDesign()
        val kin = listOf("Sino de vidro" to 9_000f, "Sino que treme" to 3_000f, "Flauta fria" to 1_200f, "Trovão macio" to 400f)
            .map { (name, cut) -> name to design.with(Knob.CUT, cut) }
            .map { (name, made) -> Relative(Bench(Craft.Drawn(made), BenchName(name)), made.wave()) }
        shoot("variar") {
            // Com o som já montado, a prévia dele começa em todas as fotos no mesmo instante, e acaba antes delas.
            bench.turn {
                showRelatives(kin)
                choose(1)
            }
        }
    }

    @Test
    fun `dar um nome com a tela dividida`() {
        val id = runBlocking { bench.data.timbres.save("Sino de papel", SavedTimbre.DESIGN, TimbreDesign().toJson()) }
        bench.open()
        bench.change { open(id) }
        state.set(Knob.CUT to 900f)
        state.settle()
        shoot("guardar") {
            onNode((hasText("Salvar") or hasContentDescription("Salvar")) and hasClickAction()).performClick()
        }
    }
}
