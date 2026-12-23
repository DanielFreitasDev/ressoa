package app.ressoa.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.theory.Role
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Girar o celular ou dividir a tela não pode apagar o que a pessoa fazia, nem esconder as notas e o disco. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w1300dp-h900dp-mdpi")
class ResizeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = Bench()
    private val state = bench.state
    private var size by mutableStateOf(UPRIGHT)
    private var font by mutableStateOf(1f)

    private fun start(id: String) {
        bench.open(id)
        compose.setContent {
            RessoaTheme(ThemeChoice.DARK) {
                CompositionLocalProvider(LocalDensity provides Density(1f, font)) {
                    Box(Modifier.requiredSize(size.width, size.height).testTag("janela"), Alignment.Center) { bench.Screen(id) }
                }
            }
        }
        compose.waitForIdle()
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
    fun `em qualquer janela ha seis linhas de nota e as teclas ficam a mao`() {
        start(ELISE)
        for (letters in listOf(1f, 2f)) for (window in SPLITS + UPRIGHT + LYING) {
            font = letters
            resize(window)
            val rows = state.view.height / state.view.row
            assertTrue(rows >= 5.99f, "$rows linhas em $window, letra $letters")
            assertAtHand("Voltar", "Tocar", "Faixas", "Andamento, tom e suingue", "Duplicar o compasso da agulha", "Desfazer", "Refazer")
        }
    }

    @Test
    fun `em qualquer janela ha quatro pecas de bateria`() {
        start(FIRST_LIGHT)
        compose.runOnIdle { bench.show(Role.DRUMS) }
        for (window in SPLITS) {
            resize(window)
            val rows = state.view.height / state.view.stepRow
            assertTrue(rows >= 2.9f, "$rows peças em $window")
        }
    }

    @Test
    fun `as notas escolhidas e o lugar da placa continuam ao girar e ao dividir a tela`() {
        start(ELISE)
        compose.runOnIdle {
            state.seek(state.bars.starts[8])
            state.view.reveal(state.bars.starts[8])
            state.selectArea(Area(state.bars.starts[8], state.bars.starts[9], 40, 100))
        }
        compose.waitForIdle()
        val chosen = state.chosen
        assertTrue(chosen.isNotEmpty())
        val view = state.view
        fun middle() = view.top - view.height / view.row / 2
        val before = middle()
        val top = view.top
        val left = view.left
        for (next in listOf(LYING, STRIP)) {
            resize(next)
            assertEquals(chosen, state.chosen)
            assertEquals(before, middle(), 0.6f, "a placa pulou em $next")
            assertEquals(left, view.left, 1.0)
        }
        resize(UPRIGHT)
        assertEquals(top, view.top, 0.1f, "a volta não trouxe a placa para o mesmo lugar")
        assertEquals(chosen, state.chosen)
    }

    @Test
    fun `escolher e soltar notas troca a linha de ferramentas em qualquer janela`() {
        start(ELISE)
        for (letters in listOf(1f, 2f)) for (window in SPLITS + UPRIGHT + LYING) {
            font = letters
            resize(window)
            compose.runOnIdle { state.selectAll() }
            compose.waitForIdle()
            assertAtHand("Copiar", "Apagar", "Soltar a seleção", "Tocar")
            assertTrue(compose.onNodeWithContentDescription("Força").fetchSemanticsNode().size.width >= 60, "força sem lugar em $window")
            compose.onNodeWithContentDescription("Soltar a seleção").performClick()
            compose.waitForIdle()
            assertAtHand("Voltar", "Duplicar o compasso da agulha")
        }
    }

    @Test
    fun `o nome que se escreve na gaveta continua ao girar`() {
        start(ELISE)
        compose.onNodeWithText("Melodia").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Renomear").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextReplacement("Mão direita")
        for (next in listOf(LYING, STRIP, UPRIGHT)) {
            resize(next)
            compose.onNode(hasSetTextAction() and hasText("Mão direita")).assertExists("sumiu em $next")
        }
        compose.onNodeWithContentDescription("Guardar nome").performClick()
        compose.waitForIdle()
        assertEquals("Mão direita", state.current?.name)
    }

    @Test
    fun `a gaveta termina em uma linha inteira`() {
        start(FIRST_LIGHT)
        for (window in listOf(LYING, DpSize(384.dp, 400.dp), DpSize(832.dp, 384.dp))) {
            resize(window)
            compose.runOnIdle { }
            compose.onNode(hasContentDescription("Faixas") and hasClickAction()).performClick()
            compose.waitForIdle()
            val rows = compose.onAllNodes(hasContentDescription("Calar ", substring = true)).fetchSemanticsNodes()
            val shown = rows.filter { it.boundsInRoot.height > 0 }
            assertTrue(shown.size in 1 until rows.size, "em $window aparecem ${shown.size} de ${rows.size}")
            for (row in shown) assertEquals(row.size.height.toFloat(), row.boundsInRoot.height, 0.5f, "linha cortada em $window")
            compose.onNodeWithContentDescription("Fechar").performClick()
            compose.waitForIdle()
        }
    }

    private companion object {
        val UPRIGHT = DpSize(384.dp, 780.dp)
        val LYING = DpSize(780.dp, 330.dp)
        val STRIP = DpSize(300.dp, 198.dp)
        val SPLITS = listOf(DpSize(384.dp, 400.dp), DpSize(300.dp, 267.dp), STRIP, DpSize(600.dp, 384.dp))
    }
}
