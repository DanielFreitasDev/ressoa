package app.ressoa.feature.factory

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import app.ressoa.design.RessoaTheme
import app.ressoa.engine.factory.FilterStyle
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.shots.pass
import app.ressoa.shots.turnReaderOn
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Os gestos da tela, com o dedo de verdade do Compose. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-hdpi")
class FactoryTouchTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = TestBench()
    private val state = bench.state

    private lateinit var glow: FactoryGlow

    @Before
    fun abre() {
        compose.setContent {
            RessoaTheme {
                glow = rememberFactoryGlow(state)
                FactoryScreen(state, null, {})
            }
        }
        bench.waitFor("o primeiro som") { state.wave.any { it != 0f } }
    }

    @After
    fun fecha() {
        // A prévia de um parente ainda pode soar.
        compose.runOnIdle { state.leave() }
    }

    /** Os limites da área das barras, tirados da primeira e da última. */
    private fun bars() = compose.onNodeWithContentDescription("Harmônico 1").fetchSemanticsNode().boundsInRoot
        .let { first -> first.copy(right = compose.onNodeWithContentDescription("Harmônico 32").fetchSemanticsNode().boundsInRoot.right) }

    private fun screen() = compose.onAllNodesWithContentDescription("Harmônico 1").onFirst()

    @Test
    fun `riscar passa por todas as barras e e um passo so do desfazer`() {
        val area = bars()
        val before = state.design
        screen().performTouchInput {
            val at = { x: Float, y: Float -> Offset(area.width * x, area.height * y) }
            down(at(0.05f, 0.1f))
            moveTo(at(0.5f, 0.5f))
            moveTo(at(0.95f, 0.8f))
            up()
        }
        compose.waitForIdle()
        val bars = assertNotNull(state.design).bars
        assertTrue(bars.subList(1, 30).all { it > 0f }, "$bars")
        assertTrue(bars[2] > bars[15] && bars[15] > bars[29])
        state.undo()
        assertEquals(before, state.design)
    }

    @Test
    fun `dois toques apagam uma barra e desfazer devolve`() {
        state.setBars(List(TimbreDesign.BARS) { 0.5f })
        state.settle()
        compose.waitForIdle()
        val spot = Offset(bars().width * 8.5f / 32, bars().height * 0.4f)
        screen().performTouchInput {
            down(spot); up()
            advanceEventTime(100)
            down(spot + Offset(1f, 2f)); moveBy(Offset(2f, 1f)); up()
        }
        compose.waitForIdle()
        assertEquals(0f, state.design?.bars?.get(8))
        assertEquals(0.5f, state.design?.bars?.get(7))
        state.undo()
        assertEquals(0.5f, state.design?.bars?.get(8))
    }

    private fun drag(description: SemanticsMatcher, from: Offset, by: Offset) {
        compose.onNode(description).performTouchInput {
            down(from)
            repeat(10) { moveBy(by / 10f) }
            up()
        }
        compose.waitForIdle()
    }

    /** O desenho fica logo acima da linha com o nome do controle: conta a partir dela, em dp. */
    private val density get() = compose.density.density

    @Test
    fun `os pontos do envelope mudam os controles`() {
        compose.onNodeWithText("Envelope").performClick()
        compose.waitForIdle()
        val first = assertNotNull(state.design)
        val label = compose.onNode(hasContentDescription(Knob.ATTACK.pt)).fetchSemanticsNode().boundsInRoot
        // O pico fica no alto do desenho; o dedo pega o ponto mais perto.
        drag(hasContentDescription(Knob.ATTACK.pt), Offset(label.width * 0.3f, -190 * density), Offset(60 * density, 0f))
        val attack = assertNotNull(state.design)
        assertTrue(attack[Knob.ATTACK] > first[Knob.ATTACK] * 3, "entrada: ${attack[Knob.ATTACK]}")
        assertEquals(first[Knob.SUSTAIN], attack[Knob.SUSTAIN])
        // O fim fica no chão, à direita.
        drag(hasContentDescription(Knob.RELEASE.pt), Offset(label.width * 0.5f, -14 * density), Offset(40 * density, 0f))
        assertTrue(assertNotNull(state.design)[Knob.RELEASE] > first[Knob.RELEASE] * 1.5f)
    }

    @Test
    fun `o ponto do filtro anda nos dois sentidos e tocar na curva liga o filtro`() {
        state.set(FilterStyle.OFF)
        compose.onNodeWithText("Filtro").performClick()
        compose.waitForIdle()
        val plot = hasContentDescription(Knob.CUT.pt)
        compose.onNode(plot).performTouchInput { down(Offset(80 * density, -30 * density)); up() }
        compose.waitForIdle()
        val on = assertNotNull(state.design)
        assertEquals(FilterStyle.LOW, on.filter)
        compose.onNode(plot).performTouchInput {
            down(Offset(80 * density, -50 * density))
            repeat(10) { moveBy(Offset(8 * density, -3 * density)) }
            up()
        }
        compose.waitForIdle()
        val moved = assertNotNull(state.design)
        assertTrue(moved[Knob.CUT] > on[Knob.CUT] * 1.5f, "corte de ${on[Knob.CUT]} a ${moved[Knob.CUT]}")
        assertTrue(moved[Knob.RESONANCE] > on[Knob.RESONANCE] + 0.1f)
    }

    @Test
    fun `o leitor de tela muda cada controle`() {
        val adjustable = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        val seen = HashSet<String>()
        for (tab in listOf("Envelope", "Filtro", "Movimento", "Efeitos")) {
            compose.onNodeWithText(tab).performClick()
            compose.waitForIdle()
            for (knob in Knob.entries) {
                val node = compose.onAllNodes(hasContentDescription(knob.pt) and adjustable)
                if (node.fetchSemanticsNodes().isEmpty()) continue
                val before = assertNotNull(state.design)[knob]
                val target = if (knob.position(before) > 0.5f) 0.2f else 0.9f
                node.onFirst().performSemanticsAction(SemanticsActions.SetProgress) { it(target) }
                compose.waitForIdle()
                assertTrue(assertNotNull(state.design)[knob] != before, "$knob não mudou")
                seen += knob.key
            }
        }
        assertEquals(Knob.entries.map { it.key }.toSet(), seen)
        compose.onNodeWithText("Harmônicos").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Harmônico 7").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        assertEquals(1f, state.design?.bars?.get(6))
    }

    @Test
    fun `inventar, variar, escolher com o dedo e guardar`() {
        compose.onNodeWithText("Desfazer").assertIsNotEnabled()
        compose.onNodeWithText("Inventar").performClick()
        bench.waitInventor()
        assertNotNull(state.bench.name)
        compose.waitForIdle()
        compose.onNodeWithText("Variar").performClick()
        bench.waitInventor()
        assertEquals(4, state.relatives.size)
        compose.waitForIdle()
        val third = state.relatives[2].bench
        compose.onNodeWithContentDescription(assertNotNull(third.name).pt).performTouchInput { down(center) }
        assertEquals(third, state.bench, "soa assim que o dedo encosta")
        bench.waitFor("a prévia") { state.hand == third.note }
        compose.onNodeWithContentDescription(assertNotNull(third.name).pt).performTouchInput { up() }

        compose.onNodeWithText("Salvar").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextReplacement("Trovão")
        compose.onNodeWithText("Salvar").performClick()
        bench.waitFor("guardado") { state.saved }
        compose.waitForIdle()
        compose.onNodeWithText("Trovão").assertIsDisplayed()
        compose.onNodeWithText("Salvo").assertIsDisplayed()

        compose.onNodeWithText("Meus").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Apagar").performClick()
        bench.waitFor("apagado") { state.shelf.isEmpty() }
        compose.waitForIdle()
        compose.onNodeWithText("Trovão foi apagado").assertIsDisplayed()
        state.restore()
        bench.waitFor("de volta") { state.shelf.size == 1 }
        assertNull(state.erased)
    }

    @Test
    fun `a frase acende as teclas do piano`() {
        compose.onNodeWithContentDescription("Ouvir o timbre").performClick()
        bench.waitFor("uma tecla acesa") {
            bench.hub.engine.render(2_400)
            compose.waitForIdle()
            (0..127).any { glow.lit(it) > 0f }
        }
    }

    @Test
    fun `com o leitor de tela, guardar comeca pelo campo do nome e continua pela tecla que guardou`() {
        compose.activity.turnReaderOn()
        compose.waitForIdle()
        fun reading() = compose.onNode(isFocused())
        compose.onNodeWithText("Salvar").performClick()
        compose.mainClock.pass(1_000)
        reading().assert(hasSetTextAction())
        reading().performTextReplacement("Trovão")
        compose.onNodeWithText("Salvar").performClick()
        compose.mainClock.pass(1_000)
        bench.waitFor("guardado") { state.saved }
        compose.waitForIdle()
        reading().assertTextEquals("Salvo")
    }

    @Test
    fun `renomear outro timbre com o campo aberto mostra o nome dele`() {
        state.save("Sino")
        bench.waitFor("guardado") { state.saved }
        compose.waitForIdle()
        compose.onNodeWithText("Salvo").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Trovão")
        state.duplicate(state.shelf.single().timbre)
        bench.waitFor("a cópia") { state.shelf.size == 2 }
        val copy = state.shelf.first { it.timbre.name == "Sino 2" }
        compose.onNodeWithText("Meus").performClick()
        // As ações aparecem na linha do timbre que está na bancada.
        compose.onNodeWithText("Sino 2").performClick()
        bench.waitFor("a cópia na bancada") { state.bench.id == copy.timbre.id }
        compose.waitForIdle()
        compose.onNodeWithText("Renomear").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("Sino 2")).assertExists()
    }

    @Test
    fun `os atalhos do teclado voltam a valer depois de dar um nome e de fechar a gaveta`() {
        fun space() {
            compose.waitForIdle()
            compose.onAllNodes(isRoot())[0].performKeyInput { pressKey(Key.Spacebar) }
        }
        compose.onNodeWithText("Salvar").performClick()
        compose.onNodeWithContentDescription("Cancelar").performClick()
        space()
        bench.waitFor("a frase tocar") { state.deck.playing.value }
        compose.onNodeWithText("Meus").performClick()
        compose.onNodeWithContentDescription("Fechar").performClick()
        space()
        bench.waitFor("a frase parar") { !state.deck.playing.value }
    }

    @Test
    fun `o piano toca o timbre`() {
        compose.onNodeWithContentDescription("Dó4").performTouchInput { down(center) }
        assertEquals(60, state.hand)
        val on = Ear(bench.hub.engine.render(Ear.RATE / 2)).level(0.1, 0.5)
        assertTrue(on > 1e-3, "$on")
        compose.onNodeWithContentDescription("Dó4").performTouchInput { up() }
        assertNull(state.hand)
    }
}
