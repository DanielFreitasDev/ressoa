package app.ressoa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.ressoa.shots.pass
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.visual.StillSound
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** O app montado, com o motor, o banco e a interface de verdade. */
@RunWith(RobolectricTestRunner::class)
@Config(application = RessoaApp::class, qualifiers = "pt-rBR-w384dp-h832dp", shadows = [SilentOutput::class])
class ShellTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<RessoaApp>()
    private val stage get() = app.container.stage
    private var open by mutableStateOf(true)

    @Before
    fun abre() {
        // Com som, a tela nunca sossega: o relógio só anda quando o teste manda.
        compose.mainClock.autoAdvance = false
        compose.setContent { if (open) RessoaRoot(app.container) }
        waitFor("o app abrir") { effectButton() }
    }

    @After
    fun fecha() {
        // A tela sai antes do motor que ela consulta.
        open = false
        waitFor("a tela sair") { !effectButton() }
        app.scope.cancel()
        app.container.hub.engine.close()
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 60_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
            compose.mainClock.pass(50)
        }
    }

    private fun effectButton() = compose.onAllNodes(hasContentDescription("Efeito: ", substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `a prancheta de desenhar toma o lugar do palco e o devolve`() {
        assertFalse(stage.request.paused)
        compose.runOnUiThread { app.container.frequency.startDrawing() }
        waitFor("o palco parar") { stage.request.paused }
        assertFalse(effectButton(), "por trás da prancheta não há efeito para escolher")
        compose.onNodeWithText("Pronto").performClick()
        waitFor("o palco voltar") { !stage.request.paused && effectButton() }
    }

    /** O nome da música fica logo abaixo do retrato: o de outra tela, ali, parece ser o dela. */
    @Test
    fun `em Criar, a musica de outra tela nao fica parada no palco`() {
        val create = app.container.create
        val songs = app.container.songs
        compose.onNodeWithText("Criar").performClick()
        waitFor("a primeira música de Criar") { create.deck.state.value.compiled != null }
        assertEquals(StillSound.NONE, stage.request.still, "nada tocou ainda")

        create.deck.toggle()
        waitFor("a de Criar no motor") { stage.request.still == StillSound.SONG }
        create.deck.toggle()
        songs.deck.open(Song("outra", "Outra", listOf(Track(Role.MELODY, "sine", listOf(Note(0, 480, 60, 90)))), lengthTicks = 1_920))
        waitFor("a de Músicas no motor") { stage.request.still == StillSound.NONE }
        compose.onNodeWithText("Músicas").performClick()
        waitFor("a área dela") { stage.request.still == StillSound.SONG }
        compose.onNodeWithText("Frequência").performClick()
        waitFor("uma área de ondas") { stage.request.still == StillSound.LAST }
    }
}
