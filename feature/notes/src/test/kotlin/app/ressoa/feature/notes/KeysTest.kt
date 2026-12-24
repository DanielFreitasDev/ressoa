package app.ressoa.feature.notes

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import app.ressoa.design.RessoaTheme
import app.ressoa.theory.Pitch
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.Timbres
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Teclado e Grade, com os dedos do Compose e o som do motor. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-hdpi")
class KeysTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = Bench()
    private val state = bench.state

    /** O celular deitou. O app não recria a Activity: só as medidas mudam, como aqui. */
    private var turned by mutableStateOf(false)
    private var factory = false

    @Before
    fun abre() {
        bench.state.choose("organ")
        compose.setContent {
            val size = if (turned) Modifier.requiredSize(832.dp, 384.dp) else Modifier.requiredSize(384.dp, 832.dp)
            RessoaTheme { Box(size) { bench.Screen(onFactory = { factory = true }) } }
        }
        compose.waitForIdle()
        bench.waitFor("o timbre") { !state.loading }
        bench.quiet()
    }

    /** O meio da parte de baixo da tecla, onde só há a branca. */
    private fun key(name: String): Offset =
        compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot
            .let { Offset(it.center.x, it.bottom - it.height * 0.15f) }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithContentDescription("Dó4").performTouchInput(block)
        compose.waitForIdle()
    }

    /** Os toques são dados a partir do canto da tecla Dó4. */
    private fun at(name: String): Offset = key(name) - compose.onNodeWithContentDescription("Dó4").fetchSemanticsNode().boundsInRoot.topLeft

    private fun Sound.has(name: Int) = tone(Pitch.midiToHz(name)) > -45

    @Test
    fun `cada dedo segura uma nota e solta so a dele`() {
        val c = at("Dó4"); val e = at("Mi4"); val g = at("Sol4")
        touch { down(0, c); down(1, e); down(2, g) }
        bench.hear(0.3)
        val three = bench.hear(0.5)
        assertTrue(listOf(60, 64, 67).all { three.has(it) }, "as três soam")
        touch { up(1) }
        bench.hear(0.6)
        val two = bench.hear(0.5)
        assertTrue(two.has(60) && two.has(67), "as que ficaram soam")
        assertTrue(two.tone(Pitch.midiToHz(64)) < three.tone(Pitch.midiToHz(64)) - 30, "a solta calou")
        touch { up(0); up(2) }
        bench.quiet()
        assertTrue(bench.hub.engine.idle, "nada ficou preso")
    }

    @Test
    fun `dez dedos tocam dez notas`() {
        val names = listOf("Dó4", "Ré4", "Mi4", "Fá4", "Sol4", "Lá4", "Si4", "Dó5", "Ré5", "Mi5")
        val spots = names.map(::at)
        touch { spots.forEachIndexed { i, spot -> down(i, spot) } }
        bench.hear(0.3)
        val all = bench.hear(1.0)
        listOf(60, 62, 64, 65, 67, 69, 71, 72, 74, 76).forEach { assertTrue(all.has(it), "faltou $it: ${all.tone(Pitch.midiToHz(it))}") }
        touch { repeat(10) { up(it) } }
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    @Test
    fun `escorregar liga as notas e soltar fora do teclado cala`() {
        val c = at("Dó4"); val d = at("Ré4")
        touch { down(0, c) }
        bench.hear(0.3)
        touch { moveTo(0, d) }
        val passing = bench.hear(0.4)
        assertTrue(passing.db(0.0, 0.1) > passing.db(0.3, 0.4) - 6, "o som não para entre as duas")
        assertEquals(62.0, passing.pitch(62.0, 0.15, 0.4), 0.05)
        touch { moveTo(0, d + Offset(0f, -3000f)); up(0) }
        bench.quiet()
        assertTrue(bench.hub.engine.idle, "a nota acabou mesmo com o dedo fora")
    }

    @Test
    fun `mais embaixo na tecla soa mais forte`() {
        state.choose("saw")
        val low = compose.onNodeWithContentDescription("Dó4").fetchSemanticsNode().boundsInRoot
            .let { Offset(it.width / 4, it.height * 0.97f) }
        val high = Offset(low.x, low.y * 0.66f)
        fun loud(spot: Offset): Double {
            bench.quiet()
            touch { down(0, spot) }
            bench.hear(0.3)
            return bench.hear(0.4).db().also { touch { up(0) } }
        }
        assertTrue(loud(low) > loud(high) + 2)
    }

    @Test
    fun `trocar de aba no meio da nota nao deixa nada preso`() {
        val c = at("Dó4")
        touch { down(0, c) }
        assertTrue(bench.hear(0.3).db() > -60)
        compose.runOnIdle { state.show(NotesTab.DRUMS) }
        compose.waitForIdle()
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    @Test
    fun `girar no meio de uma nota nao deixa nada preso`() {
        val c = at("Dó4"); val g = at("Sol4")
        touch { down(0, c); down(1, g) }
        assertTrue(bench.hear(0.3).db() > -60)
        turned = true
        compose.waitForIdle()
        assertTrue(!state.hand.busy)
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    @Test
    fun `sair do app no meio de uma nota nao deixa nada preso`() {
        val c = at("Dó4")
        touch { down(0, c) }
        assertTrue(bench.hear(0.3).db() > -60)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
        // O dedo que ainda estava lá não recomeça a nota sozinho.
        state.hand.slide(0, 62, 0.8f)
        assertTrue(!state.hand.busy)
    }

    @Test
    fun `na gaveta, o primeiro toque deixa ouvir e o segundo escolhe`() {
        state.choose("sine")
        compose.onNodeWithContentDescription("Timbre: Seno", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Quadrada").performClick()
        bench.waitFor("a amostra") { state.heard != null }
        assertTrue(bench.hear(0.2).db() > -50)
        assertEquals("sine", state.timbre, "ouvir não troca")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Usar Quadrada").performClick()
        assertEquals("square", state.timbre)
    }

    @Test
    fun `todos os timbres estao na gaveta e a Fabrica abre dali`() {
        compose.onNodeWithContentDescription("Timbre: Órgão", substring = true).performClick()
        compose.waitForIdle()
        for (timbre in Timbres.all) compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(timbre.pt))
        // À vista em qualquer ponto da lista: a prateleira dos timbres da pessoa só existe quando ela tem algum.
        compose.onNodeWithText("Meus").assertDoesNotExist()
        compose.onNodeWithText("Criar timbre").performClick()
        assertTrue(factory)
    }

    @Test
    fun `a grade so tem notas da escala e escorregar troca de nota`() {
        state.tune(Scale(2, ScaleKind.MINOR_PENTATONIC))
        compose.onNodeWithText("Grade").performClick()
        compose.waitForIdle()
        bench.quiet()
        // A mesma nota mora em mais de uma fileira.
        val d = compose.onAllNodesWithContentDescription("Ré4").onFirst()
        d.performTouchInput { down(0, center) }
        compose.waitForIdle()
        bench.hear(0.3)
        assertEquals(62.0, bench.hear(0.4).pitch(62.0), 0.05)
        val f = compose.onAllNodesWithContentDescription("Fá4").onFirst().fetchSemanticsNode().boundsInRoot.center
        val corner = d.fetchSemanticsNode().boundsInRoot.topLeft
        d.performTouchInput { moveTo(0, f - corner) }
        compose.waitForIdle()
        bench.hear(0.2)
        assertEquals(65.0, bench.hear(0.4).pitch(65.0), 0.05)
        d.performTouchInput { up(0) }
        compose.waitForIdle()
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
        val map = GridMap(state.scale, 6, 7)
        val notes = (0 until 42).map { map.midi(it % 6, it / 6) }
        assertTrue(notes.all { it in state.scale } && 62 in notes)
        assertEquals(5, map.midi(0, 1) - map.midi(0, 0), "as fileiras sobem em quartas")
    }
}
