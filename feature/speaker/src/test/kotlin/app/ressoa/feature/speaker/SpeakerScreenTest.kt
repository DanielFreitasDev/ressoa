package app.ressoa.feature.speaker

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.Speaker
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.shots.connectSpeaker
import app.ressoa.shots.pass
import app.ressoa.shots.turnReaderOn
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-notnight-hdpi")
class SpeakerScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var rig: SpeakerRig
    private lateinit var scenario: ActivityScenario<ComponentActivity>

    @Before
    fun abre() = open("JBL Flip 7")

    private fun open(name: String) {
        connectSpeaker(app, name)
        rig = SpeakerRig(app)
        rig.state.leave()
        runBlocking { rig.data.speakers.save(Speaker("bt:JBL Go 4", "A da cozinha", shakeHz = 98f)) }
        // Com som tocando a tela nunca fica parada: o relógio das animações só anda quando o teste manda.
        compose.mainClock.autoAdvance = false
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { it.setContent { RessoaTheme(ThemeChoice.LIGHT) { SpeakerScreen(rig.state, {}, Modifier.fillMaxSize()) } } }
        settle()
    }

    @After
    fun fecha() {
        scenario.close()
        rig.close()
    }

    private fun settle(seconds: Double = 0.6) = repeat(6) {
        rig.pass(seconds / 6)
        compose.mainClock.pass((seconds * 1000 / 6).toLong())
    }

    private fun press(text: String) {
        compose.onNode(hasText(text) and hasClickAction()).performClick()
        settle()
    }

    private fun pressDisc(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        settle()
    }

    @Test
    fun `mede, marca com o e aqui e mostra o ponto`() {
        pressDisc("Procurar o ponto")
        assertTrue(rig.state.measuring)
        assertTrue(rig.sensor.listening)
        settle(9.0)
        press("É aqui!")
        assertFalse(rig.state.measuring)
        assertFalse(rig.sensor.listening)
        rig.waitFor("o ponto ser guardado") { rig.state.here.value?.shakeHz != null }
        settle()
        compose.onNodeWithText("Salvo: o ponto é onde você sentiu.").assertExists()
    }

    @Test
    fun `tela escondida cala tudo`() {
        pressDisc("Procurar o ponto")
        settle(3.0)
        scenario.moveToState(Lifecycle.State.CREATED)
        rig.pass(0.4)
        assertFalse(rig.sensor.listening)
        assertFalse(rig.state.sounding.value)
        assertEquals(0f, rig.heard.last())
    }

    @Test
    fun `o relevo do treme-caixa e um controle para quem usa leitor de tela`() {
        press("Treme-caixa")
        compose.onNodeWithContentDescription("Relevo do tremor, ainda sem medida")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(Tremor.place(80.0)) }
        settle()
        assertEquals(80.0, rig.state.shakeHz(null), 0.05)
        pressDisc("Mais 0,1 hertz")
        assertEquals(80.1, rig.state.shakeHz(null), 0.05)
        pressDisc("Tocar o treme-caixa")
        settle(2.0)
        assertEquals(80.1, rig.hub.engine.toneHz, 0.05)
    }

    @Test
    @Config(qualifiers = "pt-rBR-w832dp-h336dp-land-notnight-hdpi")
    fun `deitado, a sincronia tem uma bola so`() {
        press("Sincronia")
        compose.onNodeWithContentDescription("Bola que bate na placa junto com a palma").assertExists()
        press("Só de ouvido")
        compose.onNodeWithContentDescription("Toque aqui junto com cada palma").assertExists()
    }

    @Test
    fun `com o leitor de tela, renomear comeca pelo campo e continua pela linha dela`() {
        app.turnReaderOn()
        press("Salvas")
        press("A da cozinha")
        press("Renomear")
        settle()
        val reading = compose.onNode(isFocused())
        reading.assert(hasSetTextAction())
        reading.performTextReplacement("A da varanda")
        reading.performImeAction()
        rig.waitFor("o nome novo") { rig.state.saved.value.single().name == "A da varanda" }
        settle()
        settle()
        reading.assert(hasText("A da varanda") and hasClickAction())
    }

    @Test
    fun `com o leitor de tela, desligar a protecao leva a pergunta, e a resposta traz de volta`() {
        app.turnReaderOn()
        press("Proteção")
        press("Proteger a caixinha")
        val reading = compose.onNode(isFocused())
        reading.assert(hasText("Sem a proteção, um grave forte pode estragar o alto-falante."))
        press("Deixar ligada")
        reading.assert(hasText("Proteger a caixinha") and hasClickAction())
    }

    @Test
    fun `com o leitor de tela, desistir do numero volta para quem o pediu`() {
        app.turnReaderOn()
        fecha()
        open("Caixa da feira")
        press("Proteção")
        press("Dizer o número")
        val reading = compose.onNode(isFocused())
        reading.assertContentDescriptionEquals("0 Hz")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
        reading.assert(hasText("Dizer o número") and hasClickAction())
    }

    @Test
    fun `com o leitor de tela, trocar de aba com o numero aberto nao puxa a leitura de volta`() {
        app.turnReaderOn()
        fecha()
        open("Caixa da feira")
        press("Proteção")
        press("Dizer o número")
        press("Treme-caixa")
        settle()
        compose.onNode(hasText("Dizer") and hasClickAction()).assertExists().assertIsNotFocused()
    }

    @Test
    fun `esquece uma guardada e desfaz`() {
        press("Salvas")
        compose.onNode(hasText("A da cozinha") and hasClickAction()).performClick()
        settle()
        press("Esquecer")
        rig.waitFor("ela sumir") { rig.state.saved.value.isEmpty() }
        settle()
        press("Desfazer")
        rig.waitFor("ela voltar") { rig.state.saved.value.size == 1 }
    }
}
