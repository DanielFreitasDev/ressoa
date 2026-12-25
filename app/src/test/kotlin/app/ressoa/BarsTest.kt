package app.ressoa

import android.content.res.Configuration
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.ThemeSetting
import app.ressoa.shots.pass
import app.ressoa.shots.stopAll
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertEquals

/** O relógio e a linha dos gestos do Android são escuros no tema claro e claros no escuro, seja qual for o tema do Android. */
@RunWith(RobolectricTestRunner::class)
@Config(application = RessoaApp::class, qualifiers = "pt-rBR-w384dp-h832dp-night", shadows = [SilentOutput::class])
class BarsTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<RessoaApp>()
    private val container get() = app.container

    @After
    fun fecha() {
        // A tela sai antes do motor que ela consulta.
        compose.activityRule.scenario.moveToState(Lifecycle.State.DESTROYED)
        app.scope.stopAll()
        container.hub.engine.close()
    }

    /** Se o relógio e a linha estão escuros. */
    private fun darkInk(): List<Boolean> {
        val window = compose.activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        return listOf(bars.isAppearanceLightStatusBars, bars.isAppearanceLightNavigationBars)
    }

    private fun choose(theme: ThemeSetting) {
        container.change { it.copy(theme = theme) }
        repeat(100) {
            if (container.settings.value?.theme == theme) return@repeat
            Thread.sleep(20)
            ShadowLooper.idleMainLooper()
        }
        compose.mainClock.pass(200)
    }

    private fun turn() {
        val decor = compose.activity.window.decorView
        compose.runOnUiThread { decor.dispatchConfigurationChanged(Configuration(decor.resources.configuration)) }
        compose.mainClock.pass(200)
    }

    @Test
    fun `girar o celular nao muda a cor do relogio`() {
        compose.mainClock.autoAdvance = false
        val dark = listOf(false, false)
        val light = listOf(true, true)
        for ((theme, ink) in listOf(ThemeSetting.SYSTEM to dark, ThemeSetting.LIGHT to light, ThemeSetting.DARK to dark)) {
            choose(theme)
            assertEquals(ink, darkInk(), "$theme")
            turn()
            assertEquals(ink, darkInk(), "$theme, depois de girar")
        }
    }
}
