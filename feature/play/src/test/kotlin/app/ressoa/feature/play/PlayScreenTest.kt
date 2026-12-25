package app.ressoa.feature.play

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.shots.heard
import app.ressoa.shots.muteHub
import app.ressoa.shots.pass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PlayScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun open(act: (ActivityScenario<ComponentActivity>, PlayState) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(Dispatchers.Main)
        val state = PlayState(muteHub(context, scope), sharedData(context), scope)
        compose.mainClock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).use { screen ->
            screen.onActivity { it.setContent { RessoaTheme(ThemeChoice.DARK) { PlayScreen(state, onExit = {}) } } }
            compose.mainClock.pass(500)
            act(screen, state)
        }
    }

    @Test
    fun `sair do app pelo botao inicio desliga o modo infantil, e voltar liga de novo`() = open { screen, state ->
        assertTrue(state.isOpen)
        // O widget e o botão das Configurações rápidas usam o mesmo motor: com a tela fora de vista, ele volta ao normal.
        screen.moveToState(Lifecycle.State.CREATED)
        assertFalse(state.isOpen)
        screen.moveToState(Lifecycle.State.RESUMED)
        assertTrue(state.isOpen)
    }

    /** As figuras formam um arco, com os jogos dentro dele: pela altura, os jogos entrariam no meio das cenas. */
    @Test
    @Config(qualifiers = "pt-rBR-w384dp-h832dp")
    fun `o leitor de tela passa pelo arco, pelos jogos e so entao entra na cena`() = open { _, _ ->
        val order = listOf(
            "Sair de Brincar", "Fogos", "Fundo do mar", "Espaço", "Bichos", "Bolhas", "Tambores",
            "Jogo: repita a sequência", "Jogo: grave ou agudo", "Jogo: ache a nota", "Fogos: toque para soar",
        )
        assertEquals(order, compose.heard().map { it.removePrefix("escolhido · ").substringBefore(" · ") })
    }
}
