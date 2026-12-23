package app.ressoa.feature.factory

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.shots.Look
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
            state.showRelatives(kin)
            state.choose(1)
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
            onNode((hasText("Guardar") or hasContentDescription("Guardar")) and hasClickAction()).performClick()
        }
    }
}

/** Os quatro tamanhos de janela, cada um também no outro tema e com a letra a 200%. */
private fun Shots.split(name: String, change: ComposeTestRule.() -> Unit = {}, content: @Composable () -> Unit) {
    val act = changing(change)
    take("dividida-$name", Look.split, act = act, content = content)
    for (look in Look.split) take("dividida-$name-outro-tema", listOf(look), act = act) {
        RessoaTheme(if (look.dark) ThemeChoice.LIGHT else ThemeChoice.DARK) {
            Box(Modifier.fillMaxSize().background(Ressoa.material.plate)) { content() }
        }
    }
    take("dividida-$name-letra-200", Look.split, act = act) {
        // A letra de 200% do Android não cresce por igual: por isso a escala vem de uma configuração, e não de um número.
        val big = Configuration(LocalConfiguration.current).apply { fontScale = 2f }
        val context = LocalContext.current.createConfigurationContext(big)
        CompositionLocalProvider(LocalConfiguration provides big, LocalDensity provides Density(context), content = content)
    }
}

/** Na primeira foto de um teste, ninguém avisa a tela do que [change] mudou, e ela sairia como estava antes. */
private fun changing(change: ComposeTestRule.() -> Unit): ComposeTestRule.() -> Unit = {
    change()
    Snapshot.sendApplyNotifications()
}
