package app.ressoa.feature.songs

import android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS
import android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
import android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import app.ressoa.design.RessoaTheme
import app.ressoa.design.SongShape
import app.ressoa.shots.pass
import app.ressoa.shots.readerDoes
import app.ressoa.shots.turnReaderOn
import app.ressoa.sound.ui.Tape
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A fita de uma música tocando, para quem usa o app de ouvido. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-xhdpi")
class TapeReaderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val total = 200.0
    private var seconds by mutableDoubleStateOf(11.0)
    private val tape get() = compose.onNodeWithContentDescription("Lugar na música")
    private val other get() = compose.onNodeWithText("Outra peça")

    @Before
    fun listen() {
        compose.activity.turnReaderOn()
        compose.mainClock.autoAdvance = false
    }

    /** Abre a fita de uma música de [bars] compassos iguais. */
    private fun open(bars: Int = 100) {
        val shape = SongShape(FloatArray(bars) { it.toFloat() / bars }, FloatArray(bars) { 1f }, emptyList())
        compose.setContent {
            RessoaTheme {
                Column {
                    Text("Outra peça")
                    Tape(shape, { seconds }, total, { seconds = it }, remember { mutableStateOf(Color.Red) })
                }
            }
        }
        compose.mainClock.pass(500)
    }

    /** Um gesto do leitor em [node]. */
    private fun act(node: SemanticsNodeInteraction, action: Int) {
        node.readerDoes(action)
        compose.mainClock.pass(50)
    }

    private fun play(time: Double) = repeat((time * 10).toInt()) {
        seconds += 0.1
        compose.mainClock.pass(100)
    }

    private fun told() = tape.fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test
    fun `parado na fita, o leitor nao repete o lugar a cada segundo`() {
        open()
        act(other, ACTION_ACCESSIBILITY_FOCUS)
        play(3.0)
        assertTrue(told() in setOf("0:13 de 3:20", "0:14 de 3:20"), "quem chega ouve o lugar de agora, e ouviu ${told()}")

        act(tape, ACTION_ACCESSIBILITY_FOCUS)
        val heard = told()
        repeat(20) {
            play(0.5)
            assertEquals(heard, told(), "falou por cima da música")
        }
        act(other, ACTION_ACCESSIBILITY_FOCUS)
        play(0.4)
        assertTrue(told().startsWith("0:24"), "ao sair, a fita ficou com o lugar velho: ${told()}")
    }

    @Test
    fun `quando a musica para, o leitor diz onde ela ficou`() {
        open()
        act(tape, ACTION_ACCESSIBILITY_FOCUS)
        play(20.0)
        assertEquals("0:11 de 3:20", told())
        compose.mainClock.pass(1_000)
        assertTrue(told().startsWith("0:3"), told())
    }

    @Test
    fun `o gesto de pular conta do lugar de agora, e nao do que foi lido`() {
        open()
        act(tape, ACTION_ACCESSIBILITY_FOCUS)
        play(60.0)
        act(tape, ACTION_SCROLL_FORWARD)
        assertEquals(81.0, seconds, 1.5)
        assertTrue(told().startsWith("1:2"), told())
        play(60.0)
        act(tape, ACTION_SCROLL_BACKWARD)
        assertEquals(131.0, seconds, 1.5)
        assertTrue(told().startsWith("2:1"), told())
    }

    @Test
    fun `em uma musica de poucos compassos, o gesto sempre sai do lugar`() {
        open(bars = 4)
        act(tape, ACTION_ACCESSIBILITY_FOCUS)
        val forward = List(4) { act(tape, ACTION_SCROLL_FORWARD); seconds }
        assertEquals(listOf(50.0, 100.0, 150.0, 150.0), forward)
        val back = List(3) { act(tape, ACTION_SCROLL_BACKWARD); seconds }
        assertEquals(listOf(100.0, 50.0, 0.0), back)
    }
}
