package app.ressoa

import android.service.quicksettings.Tile
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** O painel das Configurações rápidas aberto: o Android chama [FavoriteTile.onStartListening] uma vez só, e os toques vêm depois. */
@RunWith(RobolectricTestRunner::class)
@Config(application = RessoaApp::class, qualifiers = "pt-rBR", shadows = [SilentOutput::class])
class FavoriteTileTest {
    private val app = ApplicationProvider.getApplicationContext<RessoaApp>()
    private val button = Robolectric.buildService(FavoriteTile::class.java).create().get()

    @After
    fun fecha() {
        app.scope.cancel()
        if (app.running) app.container.hub.engine.close()
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 60_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
        }
    }

    @Test
    fun `o botao acende e apaga a cada toque com o painel aberto`() {
        button.onStartListening()
        waitFor("o primeiro desenho") { button.qsTile.label == "60 Hz" }
        assertEquals(Tile.STATE_INACTIVE, button.qsTile.state)
        assertFalse(app.running, "mostrar o botão não precisa do motor")

        repeat(2) {
            app.container.toggleFavorite {}
            waitFor("acender") { button.qsTile.state == Tile.STATE_ACTIVE }
            assertEquals("Parar 60 Hz, Si1, −49 cents", button.qsTile.contentDescription)
            app.container.toggleFavorite {}
            waitFor("apagar") { button.qsTile.state == Tile.STATE_INACTIVE }
        }

        button.onStopListening()
        app.container.toggleFavorite {}
        waitFor("tocar") { app.container.hub.tonePlaying.value }
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals(Tile.STATE_INACTIVE, button.qsTile.state, "com o painel fechado, quem redesenha é o próximo pedido do Android")
    }
}
