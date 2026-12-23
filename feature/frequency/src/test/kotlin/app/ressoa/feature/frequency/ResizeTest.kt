package app.ressoa.feature.frequency

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.shots.muteHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertTrue

/** Girar o celular ou dividir a tela não pode apagar o que a pessoa fazia. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w1300dp-h900dp-mdpi")
class ResizeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val state = FrequencyState(muteHub(context, scope), RessoaData(context, scope), scope)
    private var size by mutableStateOf(UPRIGHT)

    @Before
    fun abre() = compose.setContent {
        RessoaTheme(ThemeChoice.DARK) {
            Box(Modifier.requiredSize(size.width, size.height), Alignment.Center) {
                FrequencyScreen(state, rememberFrequencyGlow(state), onFullScreen = {}, onToNote = {})
            }
        }
    }

    private fun resize(to: DpSize) {
        size = to
        compose.waitForIdle()
    }

    private fun key(name: String) = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(name)))

    /**
     * Um celular de 384 x 832 dp. Em volta da tela ficam a barra de estado, o nome do app, as quatro áreas e o que o Android usa embaixo:
     * a linha dos gestos ou os três botões. A areia sobe por trás do nome e da barra de estado.
     */
    @Test
    fun `o palco fica com mais da metade da tela`() {
        for (android in listOf(16, 48)) {
            val above = 24 + 52
            resize(DpSize(384.dp, (832 - above - 58 - android).dp))
            val stage = compose.onNodeWithContentDescription("Palco", substring = true).fetchSemanticsNode().boundsInRoot
            val share = (above + stage.height) / 832
            println("palco de Frequência com $android dp do Android embaixo: %.1f%% da tela".format(share * 100))
            assertTrue(share > 0.5f, "$share da tela")
        }
    }

    @Test
    fun `o numero que se digita continua ao girar e ao dividir a tela`() {
        compose.onNodeWithContentDescription("60", substring = true).performClick()
        for (digit in listOf("4", "3", "2")) key(digit).performSemanticsAction(SemanticsActions.OnClick)
        key("432 Hz").assertExists()
        for (next in listOf(LYING, STRIP, UPRIGHT)) {
            resize(next)
            key("432 Hz").assertExists("sumiu em $next")
        }
        key("Pronto").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { kotlin.test.assertEquals(432.0, state.tone.main.hz) }
    }

    @Test
    fun `o nome da onda desenhada continua ao girar`() {
        compose.runOnIdle { state.startDrawing() }
        compose.onNodeWithText("Salvar").performClick()
        compose.onNodeWithText("Onda 1").performTextReplacement("Serra da vovó")
        resize(LYING)
        compose.onNodeWithText("Serra da vovó").assertExists()
        compose.onNodeWithText("Salvar").performClick()
        // O banco responde de outra linha de execução: é preciso deixar o relógio do Android andar enquanto se espera.
        val limit = System.nanoTime() + 20_000_000_000
        while (state.drawings.value.isEmpty()) {
            kotlin.test.assertTrue(System.nanoTime() < limit, "não guardou; ainda pede o nome: ${compose.onAllNodesWithText("Serra da vovó").fetchSemanticsNodes().size}")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
        kotlin.test.assertEquals("Serra da vovó", state.drawings.value.single().name)
    }

    @Test
    fun `a gaveta aberta continua aberta ao girar`() {
        compose.runOnIdle { state.panel = Panel.TOYS }
        compose.onNodeWithContentDescription("Ver todas as brincadeiras").performClick()
        val sheet = SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)
        compose.onNode(sheet).assertExists()
        resize(LYING)
        compose.onNode(sheet).assertExists()
    }

    @Test
    fun `cada tecla e um botao so para o leitor de tela`() {
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and SemanticsMatcher.expectValue(
            SemanticsProperties.ContentDescription, listOf(context.getString(R.string.freq_plus, "1")),
        )).assert(hasClickAction())
        // Antes, a letra desenhada na tecla era um segundo elemento, sem função e sem nome de verdade.
        for (letters in listOf("+1", "+10", "−1")) compose.onAllNodesWithText(letters).assertCountEquals(0)
    }

    private companion object {
        val UPRIGHT = DpSize(384.dp, 680.dp)
        val LYING = DpSize(780.dp, 330.dp)
        val STRIP = DpSize(300.dp, 198.dp)
    }
}
