package app.ressoa.feature.create

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.ressoa.shots.Look
import app.ressoa.shots.Place
import app.ressoa.shots.Shots
import app.ressoa.sound.ui.rememberDeckGlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** O disco e o assunto da tela inteiros com o app em metade da tela ou menos. */
@RunWith(RobolectricTestRunner::class)
class SplitShots {
    @get:Rule
    val shots = Shots(Place.AREA)

    private val app = App(seed = 3).enter()

    @After
    fun fecha() = app.close()

    @Test
    fun `criar com a tela dividida`() {
        app.pass(3.0)
        for (panel in listOf(CreatePanel.COMPOSE, CreatePanel.LAYERS, CreatePanel.LIBRARY)) {
            app.state.panel = panel
            shots.take("dividida-${panel.name.lowercase()}", Look.split) {
                CreateScreen(app.state, rememberDeckGlow(app.state.deck), {}, {}, {}, Modifier.fillMaxSize())
            }
        }
    }
}
