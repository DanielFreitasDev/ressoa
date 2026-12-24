package app.ressoa.feature.factory

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.engine.factory.Knob
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Girar o celular ou dividir a tela não pode apagar o que a pessoa fazia, nem esconder o disco e as teclas. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w1300dp-h900dp-mdpi")
class ResizeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = TestBench()
    private val state = bench.state
    private var size by mutableStateOf(UPRIGHT)
    private var font by mutableStateOf(1f)

    @Before
    fun abre() {
        compose.setContent {
            RessoaTheme(ThemeChoice.DARK) {
                CompositionLocalProvider(LocalDensity provides Density(1f, font)) {
                    Box(Modifier.requiredSize(size.width, size.height).testTag("janela"), Alignment.Center) {
                        FactoryScreen(state, null, {})
                    }
                }
            }
        }
        bench.waitFor("o primeiro som") { state.wave.any { it != 0f } }
    }

    private fun resize(to: DpSize) {
        size = to
        compose.waitForIdle()
    }

    private fun key(name: String) = compose.onNode(hasContentDescription(name) and hasClickAction()).fetchSemanticsNode()

    /** A peça inteira, mesmo a parte que alguma coisa corta. */
    private fun place(name: String): Rect = key(name).let { Rect(it.positionInRoot, it.size.toSize()) }

    private val window: Rect get() = compose.onNodeWithTag("janela").fetchSemanticsNode().let { Rect(it.positionInRoot, it.size.toSize()) }

    /** Cada peça de [names] cabe na janela, tem o tamanho do dedo e não cobre outra. */
    private fun assertAtHand(vararg names: String) {
        val room = window.inflate(1f)
        val places = names.map { it to place(it) }
        for ((name, at) in places) {
            assertEquals(at, at.intersect(room), "$name fora de $room em $size, letra $font")
            // O alcance do dedo passa um pouco do desenho de uma tecla pequena.
            val touch = key(name).touchBoundsInRoot
            assertTrue(touch.width >= 47 && touch.height >= 43, "$name tem ${touch.size}")
        }
        for ((i, a) in places.withIndex()) for (b in places.drop(i + 1)) {
            assertTrue(!a.second.deflate(1f).overlaps(b.second), "${a.first} e ${b.first} se cobrem em $size, letra $font")
        }
    }

    @Test
    fun `em qualquer janela o disco e as quatro teclas ficam a mao`() {
        for (letters in listOf(1f, 2f)) for (window in SPLITS + UPRIGHT + LYING) {
            font = letters
            resize(window)
            assertAtHand("Voltar", "Inventar", "Desfazer", "Ouvir o timbre", "Variar", "Meus timbres")
        }
    }

    @Test
    fun `a onda nunca passa por cima das abas`() {
        for (letters in listOf(1f, 2f)) for (window in SPLITS + UPRIGHT + (330..780 step 30).map { DpSize(384.dp, it.dp) }) {
            font = letters
            resize(window)
            val waves = compose.onAllNodes(hasContentDescription("Desenho da onda", substring = true)).fetchSemanticsNodes()
            for (wave in waves) {
                assertTrue(wave.size.height >= 47, "a onda ficou com ${wave.size.height} em $window")
                val tabs = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes()
                val tab = tabs.first().positionInRoot
                val foot = wave.positionInRoot + Offset(wave.size.width.toFloat(), wave.size.height.toFloat())
                assertTrue(foot.x <= tab.x || foot.y <= tab.y + 1, "onda sobre as abas em $window")
            }
        }
    }

    @Test
    fun `a barra cai sob o dedo depois de mudar a altura da janela`() {
        val first = hasContentDescription("Harmônico 1")
        fun height() = compose.onNode(first).fetchSemanticsNode().size.height
        /** O chão das barras fica a 20 dp do pé, em qualquer altura. */
        fun touchGround(): Float {
            compose.runOnIdle { state.setBar(0, 1f) }
            compose.onNode(first).performTouchInput { down(Offset(width / 2f, height - 21f)); up() }
            compose.waitForIdle()
            return checkNotNull(state.design).bars[0]
        }
        val tall = height()
        assertTrue(touchGround() < 0.02f)
        resize(DpSize(384.dp, 560.dp))
        assertNotEquals(tall, height(), "a janela menor não mudou as barras")
        val low = touchGround()
        assertTrue(low < 0.02f, "o dedo no chão deixou a barra em $low")
    }

    @Test
    fun `o nome que se escreve continua ao girar e ao dividir a tela`() {
        compose.onNode(hasText("Salvar") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextReplacement("Serra da vovó")
        for (next in listOf(LYING, STRIP, UPRIGHT)) {
            resize(next)
            compose.onNode(hasSetTextAction() and hasText("Serra da vovó")).assertExists("sumiu em $next")
        }
        compose.onNode(hasText("Salvar") and hasClickAction()).performClick()
        bench.waitFor("guardar") { state.shelf.isNotEmpty() }
        assertEquals("Serra da vovó", state.shelf.single().timbre.name)
    }

    @Test
    fun `com letra grande o nome de cada controle cabe inteiro`() {
        font = 2f
        for (window in SPLITS + UPRIGHT + LYING) for (tab in listOf(FactoryTab.FILTER, FactoryTab.MOVEMENT, FactoryTab.EFFECTS)) {
            compose.runOnIdle { state.show(tab) }
            resize(window)
            for (knob in Knob.entries) {
                val found = compose.onAllNodes(hasText(knob.pt), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: continue
                val drawn = ArrayList<TextLayoutResult>()
                found.config[SemanticsActions.GetTextLayoutResult].action?.invoke(drawn)
                val name = drawn.single()
                assertFalse(name.isLineEllipsized(0), "${knob.pt} cortado em $window")
                // A densidade do teste é 1: um sp em letra 200% são dois pixels.
                assertTrue(name.layoutInput.style.fontSize.value * 2 >= 12, "${knob.pt} com ${name.layoutInput.style.fontSize} em $window")
            }
        }
    }

    @Test
    fun `a gaveta e a aba abertas continuam ao girar`() {
        compose.runOnIdle { state.show(FactoryTab.EFFECTS) }
        compose.onNodeWithContentDescription("Meus timbres").performClick()
        val sheet = SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)
        for (next in listOf(LYING, STRIP, UPRIGHT)) {
            resize(next)
            compose.onNode(sheet).assertExists("a gaveta sumiu em $next")
            assertEquals(FactoryTab.EFFECTS, state.tab)
        }
    }

    private companion object {
        val UPRIGHT = DpSize(384.dp, 780.dp)
        val LYING = DpSize(780.dp, 330.dp)
        val STRIP = DpSize(300.dp, 198.dp)
        val SPLITS = listOf(DpSize(384.dp, 400.dp), DpSize(300.dp, 267.dp), STRIP, DpSize(600.dp, 384.dp))
    }
}
