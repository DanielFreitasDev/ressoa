package app.ressoa.feature.frequency

import android.app.Application
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.engine.toys.Toys
import app.ressoa.shots.muteHub
import app.ressoa.shots.pass
import app.ressoa.shots.turnReaderOn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O que a pessoa faz com o dedo, e que girar o celular ou dividir a tela não pode apagar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w1300dp-h900dp-mdpi")
class FrequencyScreenTest {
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
    fun `digitar com o dedo e tocar em Pronto escolhe a frequencia`() {
        compose.onNodeWithContentDescription("60", substring = true).performClick()
        for (name in listOf("4", "4", "0", "Pronto")) key(name).performTouchInput { click() }
        compose.runOnIdle { assertEquals(440.0, state.tone.main.hz) }
    }

    /** O que o leitor de tela diz da peça em que está. */
    private fun reading(): String =
        compose.onNode(isFocused()).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()

    @Test
    fun `com o leitor de tela, abrir e fechar os algarismos segue pelo numero`() {
        shadowOf(compose.activity.getSystemService(AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        compose.onNodeWithContentDescription("60", substring = true).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("60,00 Hz", reading())
        for (name in listOf("4", "4", "0", "Pronto")) key(name).performTouchInput { click() }
        compose.mainClock.advanceTimeBy(1_000)
        assertTrue(reading().startsWith("440,00 hertz"), reading())
    }

    @Test
    fun `quem aciona uma tecla de passo pelo leitor de tela ouve o numero novo`() {
        val up = key(context.getString(R.string.freq_octave_up))
        fun answer() = up.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        assertNull(answer())
        up.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("120,00 Hz", answer())
        compose.mainClock.advanceTimeBy(4_000)
        assertNull(answer(), "a resposta velha seria lida de novo")
    }

    @Test
    fun `a rodinha do mouse gira a roda, um semitom por passo`() {
        val wheel = key(context.getString(R.string.freq_wheel))
        wheel.performMouseInput { moveTo(center); scroll(-1f) }
        assertEquals(63.6, state.tone.main.hz, 0.01)
        wheel.performMouseInput { repeat(13) { scroll(1f) } }
        assertEquals(30.0, state.tone.main.hz, 0.01)
    }

    @Test
    fun `uma tecla tocada durante o embalo da roda vale mais que o embalo`() {
        compose.mainClock.autoAdvance = false
        key(context.getString(R.string.freq_wheel)).performTouchInput { swipeLeft(durationMillis = 60) }
        compose.mainClock.advanceTimeBy(50)
        val rolling = state.tone.main.hz
        compose.mainClock.advanceTimeBy(50)
        assertNotEquals(rolling, state.tone.main.hz, "a roda não pegou embalo")
        key(context.getString(R.string.freq_octave_up)).performTouchInput { click() }
        val chosen = state.tone.main.hz
        compose.mainClock.advanceTimeBy(4_000)
        assertEquals(chosen, state.tone.main.hz)
    }

    @Test
    fun `dois dedos mexem nos dois controles do movimento ao mesmo tempo`() {
        compose.runOnIdle {
            state.panel = Panel.MOTION
            state.tapMotion(MotionKind.PULSE)
        }
        compose.waitForIdle()
        val places = listOf(R.string.motion_speed, R.string.motion_amount)
            .map { key(context.getString(it)).fetchSemanticsNode().boundsInRoot }
        compose.onAllNodes(isRoot())[0].performTouchInput {
            places.forEachIndexed { finger, at -> down(finger, at.center) }
            for (step in listOf(-30f, -300f)) {
                places.indices.forEach { updatePointerBy(it, Offset(step, 0f)) }
                move()
            }
            places.indices.forEach(::up)
        }
        compose.runOnIdle {
            val pulse = assertNotNull(state.tone.motion.pulse)
            assertEquals(0.2f, pulse.rate, 0.01f, "a velocidade parou no meio do caminho")
            assertEquals(0f, pulse.depth, "a força parou no meio do caminho")
        }
    }

    @Test
    fun `a prancheta parte do desenho guardado que a pessoa acabou de escolher`() {
        val step = List(FrequencyState.DRAWN_POINTS) { if (it < FrequencyState.DRAWN_POINTS / 2) 1f else -1f }
        compose.runOnIdle { state.startDrawing() }
        compose.waitForIdle()
        compose.runOnIdle { state.draw(step) }
        compose.onNodeWithContentDescription(context.getString(R.string.draw_board)).performTouchInput { click() }
        compose.runOnIdle {
            val drawn = assertNotNull(state.voice.drawing)
            val changed = drawn.indices.filter { drawn[it] != step[it] }
            assertTrue(changed.size <= 2, "um toque mudou ${changed.size} pontos: a prancheta riscou por cima do desenho anterior")
        }
        compose.runOnIdle { state.draw(step) }
        compose.onNodeWithText(context.getString(R.string.draw_smooth)).performClick()
        compose.runOnIdle { assertEquals(smooth(step.toFloatArray()).toList(), state.voice.drawing) }
    }

    /** Com o dedo acima da prancheta, todos os pontos vão para o alto dela. O motor não tem o que tocar, e a tela conta o que soa. */
    @Test
    fun `linha reta avisa que o que se ouve e uma senoide`() {
        compose.runOnIdle { state.startDrawing() }
        val flat = context.getString(R.string.draw_flat)
        // A prancheta tem um nome só para o leitor de tela: o texto dentro dela aparece na árvore inteira.
        fun warns() = compose.onAllNodesWithText(flat, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        val board = compose.onNodeWithContentDescription(context.getString(R.string.draw_board))
        assertFalse(warns())
        compose.runOnIdle { state.draw(List(FrequencyState.DRAWN_POINTS) { 1f }) }
        assertTrue(warns())
        board.performTouchInput { swipe(Offset(width * 0.3f, height * 0.8f), Offset(width * 0.7f, height * 0.2f)) }
        assertFalse(warns())
    }

    /** Ao lado dos controles, em uma janela estreita, a tecla de salvar é só um ícone. */
    @Test
    fun `trocar uma onda guardada se le por extenso mesmo em uma janela estreita`() {
        resize(DpSize(600.dp, 384.dp))
        compose.runOnIdle { state.startDrawing(); state.draw(wave(40)) }
        key("Salvar").performClick()
        key("Salvar").performClick()
        waitForDrawings(1)
        compose.runOnIdle { state.draw(wave(80)) }
        key("Salvar").performClick()
        compose.onNodeWithText("Onda 2").performTextReplacement("Onda 1")
        compose.onNodeWithText("Trocar").assertExists()
    }

    @Test
    fun `os atalhos do teclado voltam a valer depois de digitar e de fechar a gaveta`() {
        compose.onNodeWithContentDescription("60", substring = true).performClick()
        for (name in listOf("4", "4", "0", "Pronto")) key(name).performTouchInput { click() }
        fun up() {
            compose.waitForIdle()
            compose.onAllNodes(isRoot())[0].performKeyInput { pressKey(Key.DirectionUp) }
        }
        up()
        compose.runOnIdle { assertEquals(880.0, state.tone.main.hz) }
        compose.runOnIdle { state.panel = Panel.TOYS }
        compose.onNodeWithContentDescription("Ver todas as brincadeiras").performClick()
        compose.onNodeWithContentDescription("Fechar").performClick()
        up()
        compose.runOnIdle { assertEquals(1_760.0, state.tone.main.hz) }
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
        compose.runOnIdle { assertEquals(432.0, state.tone.main.hz) }
    }

    /** O banco responde de outra linha de execução: é preciso deixar o relógio do Android andar enquanto se espera. */
    private fun waitForDrawings(count: Int) {
        val limit = System.nanoTime() + 20_000_000_000
        while (state.drawings.value.size != count) {
            assertTrue(System.nanoTime() < limit, "há ${state.drawings.value.size} ondas guardadas, e não $count")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
        compose.waitForIdle()
    }

    @Test
    fun `o nome da onda desenhada continua ao girar`() {
        compose.runOnIdle { state.startDrawing() }
        compose.onNodeWithText("Salvar").performClick()
        compose.onNodeWithText("Onda 1").performTextReplacement("Serra da vovó")
        resize(LYING)
        compose.onNodeWithText("Serra da vovó").assertExists()
        compose.onNodeWithText("Salvar").performClick()
        waitForDrawings(1)
        assertEquals("Serra da vovó", state.drawings.value.single().name)
    }

    @Test
    fun `com o leitor de tela, guardar a onda comeca pelo campo do nome e continua por Pronto`() {
        compose.activity.turnReaderOn()
        compose.runOnIdle { state.startDrawing() }
        compose.onNodeWithText("Salvar").performClick()
        compose.mainClock.pass(1_000)
        compose.onNode(isFocused()).assert(hasSetTextAction())
        compose.onNodeWithText("Salvar").performClick()
        waitForDrawings(1)
        compose.mainClock.pass(1_000)
        compose.onNode(isFocused()).assertTextEquals("Pronto")
    }

    /** Uma onda quadrada que fica em cima até o ponto [k]. */
    private fun wave(k: Int) = List(FrequencyState.DRAWN_POINTS) { if (it < k) 1f else -1f }

    @Test
    fun `o nome sugerido nunca e o de outra onda, e escrever o de outra avisa que troca`() {
        compose.runOnIdle { state.startDrawing() }
        for (n in 1..2) {
            compose.runOnIdle { state.draw(wave(n * 40)) }
            compose.onNodeWithText("Salvar").performClick()
            compose.onNodeWithText("Onda $n").assertExists()
            compose.onNodeWithText("Salvar").performClick()
            waitForDrawings(n)
        }
        compose.runOnIdle { state.deleteDrawing(state.drawings.value.single { it.name == "Onda 1" }) }
        waitForDrawings(1)
        compose.runOnIdle { state.draw(wave(120)) }
        compose.onNodeWithText("Salvar").performClick()
        compose.onNodeWithText("Onda 1").performTextReplacement("onda 2 ")
        compose.onNodeWithText("Trocar").assertExists()
        compose.onNodeWithText("onda 2 ").performTextReplacement("")
        compose.onNodeWithText("Salvar").performClick()
        waitForDrawings(2)
        assertEquals(mapOf("Onda 1" to wave(120), "Onda 2" to wave(80)), state.drawings.value.associate { it.name to it.points })
    }

    @Test
    fun `a onda apagada sem querer volta com o mesmo nome`() {
        compose.runOnIdle {
            state.startDrawing()
            state.draw(wave(40))
            state.saveDrawing("Serrote")
        }
        waitForDrawings(1)
        key("Apagar Serrote").performClick()
        waitForDrawings(0)
        compose.onNodeWithText("Salvar").performClick()
        compose.onNodeWithText("Serrote").assertExists()
        compose.onNodeWithText("Salvar").performClick()
        waitForDrawings(1)
        assertEquals(wave(40), state.drawings.value.single { it.name == "Serrote" }.points)
    }

    @Test
    fun `o desenho sem nome espera enquanto se prova uma onda guardada`() {
        compose.runOnIdle {
            state.startDrawing()
            state.draw(wave(40))
            state.saveDrawing("Serrote")
        }
        waitForDrawings(1)
        compose.onNodeWithText("Sua onda").assertDoesNotExist()
        compose.runOnIdle { state.draw(wave(90)) }
        repeat(2) {
            compose.onNodeWithText("Serrote").performSemanticsAction(SemanticsActions.OnClick)
            compose.runOnIdle { assertEquals(wave(40), state.voice.drawing) }
            compose.onNodeWithText("Sua onda").performSemanticsAction(SemanticsActions.OnClick)
            compose.runOnIdle { assertEquals(wave(90), state.voice.drawing) }
        }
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

    /** O número grande só mostra uma altura: sem o aviso, a pessoa escolhe 60 Hz e não entende por que ouve outra coisa. */
    @Test
    fun `a aba fechada conta que ha outra onda ou um movimento ligado`() {
        fun said(tab: String) = compose.onNodeWithText(tab).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        assertNull(said("Misturar"))
        assertNull(said("Movimento"))

        compose.runOnIdle {
            state.addVoice()
            state.tapMotion(MotionKind.PULSE)
            state.tapMotion(MotionKind.VIBRATO)
        }
        assertEquals("2 ondas", said("Misturar"))
        assertEquals("Pulsação, Vibrato", said("Movimento"))

        // A brincadeira toca no lugar das ondas: enquanto isso, nada do que elas têm se ouve.
        compose.runOnIdle { state.play(Toys["passarinho"]!!) }
        assertNull(said("Misturar"))
        assertNull(said("Movimento"))
    }

    private companion object {
        val UPRIGHT = DpSize(384.dp, 680.dp)
        val LYING = DpSize(780.dp, 330.dp)
        val STRIP = DpSize(300.dp, 198.dp)
    }
}
