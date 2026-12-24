package app.ressoa

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.ressoa.feature.songs.Shelf
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.shots.pass
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

/** O app montado: é aqui que o alto, a barra das áreas e o tocador pequeno disputam o espaço com cada tela. */
@RunWith(RobolectricTestRunner::class)
@Config(application = RessoaApp::class, shadows = [SilentOutput::class])
class ShellShots {
    @get:Rule
    val shots = Shots()

    private val app = ApplicationProvider.getApplicationContext<RessoaApp>()

    @After
    fun fecha() {
        app.scope.cancel()
        app.container.hub.engine.close()
    }

    private fun ComposeTestRule.waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 60_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            mainClock.pass(50)
        }
    }

    private fun shoot(name: String, area: String, looks: List<Look>) = shots.take(name, looks, act = {
        waitFor("o app abrir") { onAllNodes(hasContentDescription("Efeito: ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        val songs = app.container.songs
        if (songs.deck.state.value.compiled == null) {
            waitFor("o catálogo") { songs.on(Shelf.CLASSICAL, emptySet()).isNotEmpty() }
            songs.play(songs.on(Shelf.CLASSICAL, emptySet()), 0, english = false)
            waitFor("a música chegar") { songs.deck.state.value.compiled != null }
            songs.deck.toggle()
        }
        songs.open = false
        // A primeira área já está aberta, e a onda do toque nela sairia diferente em cada foto.
        if (area != "Frequência") onNodeWithText(area).performClick()
    }) { RessoaRoot(app.container) }

    @Test
    fun frequencia() = shoot(
        "casca-frequencia", "Frequência",
        listOf(Look.DARK, Look.BIG_TEXT_LIGHT, Look.LANDSCAPE, Look.LANDSCAPE_LIGHT, Look.LANDSCAPE_BIG_TEXT, Look.TABLET),
    )

    @Test
    fun notas() = shoot("casca-notas", "Notas", listOf(Look.LIGHT, Look.LANDSCAPE, Look.LANDSCAPE_BIG_TEXT_LIGHT))

    @Test
    fun criar() = shoot("casca-criar", "Criar", listOf(Look.DARK, Look.LANDSCAPE_LIGHT, Look.LANDSCAPE_BIG_TEXT))

    @Test
    fun musicas() = shoot("casca-musicas", "Músicas", listOf(Look.LIGHT, Look.LANDSCAPE, Look.LANDSCAPE_BIG_TEXT_LIGHT))
}
