package app.ressoa.feature.editor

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
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.shots.Look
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
        change = {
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
