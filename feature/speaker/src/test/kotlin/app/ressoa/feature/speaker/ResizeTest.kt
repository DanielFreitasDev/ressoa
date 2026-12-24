package app.ressoa.feature.speaker

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.shots.connectSpeaker
import app.ressoa.shots.pass
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Girar o celular ou dividir a tela não pode apagar o que a pessoa fazia, nem esconder o que ela aperta sem olhar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w1300dp-h900dp-mdpi")
class ResizeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var rig: SpeakerRig
    private lateinit var scenario: ActivityScenario<ComponentActivity>
    private var size by mutableStateOf(UPRIGHT)
    private var font by mutableStateOf(1f)

    @Before
    fun abre() {
        connectSpeaker(app, "JBL Flip 7")
        rig = SpeakerRig(app)
        rig.state.leave()
        // Com som tocando a tela nunca fica parada: o relógio das animações só anda quando o teste manda.
        compose.mainClock.autoAdvance = false
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                RessoaTheme(ThemeChoice.LIGHT) {
                    CompositionLocalProvider(LocalDensity provides Density(1f, font)) {
                        Box(Modifier.requiredSize(size.width, size.height).testTag("janela"), Alignment.Center) {
                            SpeakerScreen(rig.state, {})
                        }
                    }
                }
            }
        }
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

    private fun resize(to: DpSize) {
        size = to
        settle()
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

    private fun seen(text: String): Rect = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot

    @Test
    fun `a pergunta e o disco aparecem em qualquer janela`() {
        for (letters in listOf(1f, 2f)) for (window in SPLITS + UPRIGHT + LYING) {
            font = letters
            resize(window)
            assertAtHand("Voltar", "Procurar o ponto")
            assertTrue(seen("Onde ela treme mais?").height >= 20, "a pergunta sumiu em $window, letra $letters")
            assertTrue(place("Procurar o ponto").width >= 55)
        }
    }

    @Test
    fun `medindo, a tecla que se aperta sem olhar fica inteira, e em uma tira ela fica ao lado do disco`() {
        compose.onNodeWithContentDescription("Procurar o ponto").performClick()
        settle(2.0)
        for (letters in listOf(1f, 2f)) for (window in SPLITS + UPRIGHT + LYING) {
            font = letters
            resize(window)
            val node = compose.onNode(hasText("É aqui!") and hasClickAction()).fetchSemanticsNode()
            val key = Rect(node.positionInRoot, node.size.toSize())
            val disc = place("Parar de procurar")
            assertEquals(key.height, node.boundsInRoot.height, 0.5f, "\"É aqui!\" cortada em $window, letra $letters")
            assertTrue(key.width >= 150 && key.height >= 48, "\"É aqui!\" tem ${key.size}")
            assertTrue(!key.overlaps(disc))
            if (window.height < 300.dp) {
                assertTrue(key.left >= disc.right && key.center.y in disc.top..disc.bottom, "longe do disco em $window")
            }
        }
        assertTrue(rig.state.measuring, "a medida continua ao girar")
        compose.onNode(hasText("É aqui!") and hasClickAction()).performClick()
        settle()
        assertTrue(!rig.state.measuring)
    }

    @Test
    fun `o numero que se digita e a aba continuam ao girar e ao dividir a tela`() {
        compose.runOnIdle { rig.state.open(SpeakerTab.GUARD); rig.state.typingReach = true }
        settle()
        for (digit in listOf("6", "5")) compose.onNodeWithContentDescription(digit).performClick()
        settle()
        for (next in SPLITS + LYING + UPRIGHT) {
            resize(next)
            compose.onNodeWithContentDescription("65 Hz").assertExists("sumiu em $next")
        }
        assertEquals(SpeakerTab.GUARD, rig.state.tab)
        compose.onNodeWithContentDescription("Pronto").performClick()
        rig.waitFor("guardar") { rig.state.route.value.lowHz == 65.0 }
    }

    @Test
    fun `em uma tira a bola das palmas continua a vista`() {
        compose.runOnIdle { rig.state.open(SpeakerTab.SYNC) }
        for (window in SPLITS) {
            resize(window)
            assertAtHand("Bater palmas", "Adiantar 5 milissegundos", "Atrasar 5 milissegundos")
            val ball = compose.onNode(hasContentDescription("Bola", substring = true)).fetchSemanticsNode().boundsInRoot
            assertTrue(ball.width >= 100 && ball.height >= 80, "a bola tem ${ball.size} em $window")
        }
    }

    private companion object {
        val UPRIGHT = DpSize(384.dp, 780.dp)
        val LYING = DpSize(780.dp, 330.dp)
        val STRIP = DpSize(300.dp, 198.dp)
        val SPLITS = listOf(DpSize(384.dp, 400.dp), DpSize(300.dp, 267.dp), STRIP, DpSize(600.dp, 384.dp))
    }
}
