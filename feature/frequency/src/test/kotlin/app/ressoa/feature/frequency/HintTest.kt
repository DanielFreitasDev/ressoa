package app.ressoa.feature.frequency

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.shots.connectSpeaker
import app.ressoa.shots.muteHub
import app.ressoa.shots.pass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertTrue

/** O aviso em cima da frequência. Ele só pode falar em volume menor quando a proteção de fato baixa o volume. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-mdpi")
class HintTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val data = RessoaData(context, scope)
    private lateinit var state: FrequencyState

    private fun open(speaker: String) {
        connectSpeaker(context, speaker)
        val hub = muteHub(context, scope)
        state = FrequencyState(hub, data, scope)
        // Com som tocando a tela nunca fica parada: o relógio das animações só anda quando o teste manda.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RessoaTheme(ThemeChoice.LIGHT) { FrequencyScreen(state, rememberFrequencyGlow(state), onFullScreen = {}, onToNote = {}) }
        }
        hub.playTone(true)
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
            compose.mainClock.pass(50)
        }
    }

    private fun protect(on: Boolean) {
        scope.launch { data.preferences.update { it.copy(speakerProtection = on) } }
        waitFor("a escolha chegar à tela") { state.guarded.value == on }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes()

    /** Espera a tela mostrar [warning], ou nenhum aviso quando nulo. */
    private fun expect(hz: Double, warning: String?) {
        state.setHz(hz)
        waitFor(warning ?: "a $hz Hz, nenhum aviso") {
            if (warning == null) listOf("este grave", "este agudo").all { shows(it).isEmpty() }
            else compose.onAllNodesWithText(warning).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `sem a protecao, o aviso nao fala em volume menor`() {
        open("JBL Go 4")
        expect(60.0, "JBL Go 4 não alcança este grave: volume menor")
        expect(200.0, null)
        expect(15_000.0, "Crianças ouvem este agudo: volume menor")
        protect(false)
        expect(15_000.0, "Crianças ouvem este agudo")
        expect(60.0, "JBL Go 4 não alcança este grave")
    }

    @Test
    fun `de uma caixinha que ninguem conhece, o aviso conta que e um palpite`() {
        open("Caixa da Ana")
        expect(40.0, "Não sei se Caixa da Ana alcança este grave: volume menor")
        expect(80.0, null)
        // Sem a proteção nada muda no som, e não há o que contar.
        protect(false)
        expect(40.0, null)
    }
}
