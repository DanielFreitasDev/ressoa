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
import app.ressoa.shots.muteHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlayScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun `sair do app pelo botao inicio desliga o modo infantil, e voltar liga de novo`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(Dispatchers.Main)
        val state = PlayState(muteHub(context, scope), sharedData(context), scope)
        compose.mainClock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).use { screen ->
            screen.onActivity { it.setContent { RessoaTheme(ThemeChoice.DARK) { PlayScreen(state, onExit = {}) } } }
            compose.mainClock.advanceTimeBy(100)
            assertTrue(state.isOpen)
            // O widget e o botão das Configurações rápidas usam o mesmo motor: com a tela fora de vista, ele volta ao normal.
            screen.moveToState(Lifecycle.State.CREATED)
            assertFalse(state.isOpen)
            screen.moveToState(Lifecycle.State.RESUMED)
            assertTrue(state.isOpen)
        }
    }
}
