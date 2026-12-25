package app.ressoa

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import app.ressoa.design.Piano
import app.ressoa.design.rememberPianoState
import app.ressoa.shots.pass
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** A troca de telas, com telas de mentira: cada uma conta os toques e anota por onde passou o ciclo de vida dela. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w384dp-h832dp")
class ScreensTest {
    private data class Key(val name: String) : NavKey

    @get:Rule
    val compose = createComposeRule()

    private val stack = mutableStateListOf<NavKey>(Key("A"))
    private val events = ArrayList<String>()

    /** A tela que usa o "voltar" para si, como Músicas com uma música aberta, e quantas vezes ele chegou nela. */
    private var greedy by mutableStateOf<String?>(null)
    private var caught = 0

    /** Quantas notas o piano da tela "Piano" tocou. */
    private var notes = 0
    private lateinit var back: OnBackPressedDispatcher

    @Before
    fun abre() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            Screens(stack, { stack.removeAt(stack.lastIndex) }) { key -> NavEntry(key) { Page((it as Key).name) } }
        }
        settle()
    }

    @Composable
    private fun Page(name: String) {
        var touches by rememberSaveable { mutableIntStateOf(0) }
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val observer = LifecycleEventObserver { _, event -> events += "$name $event" }
            owner.lifecycle.addObserver(observer)
            onDispose {
                owner.lifecycle.removeObserver(observer)
                events += "$name saiu"
            }
        }
        BackHandler(greedy == name) { caught++ }
        if (name == "Piano") return Piano(rememberPianoState(octave = 4), { _, _, _ -> notes++ }, { _, _ -> }, Modifier.fillMaxSize())
        BasicText("$name $touches", Modifier.fillMaxSize().clickable { touches++ })
    }

    private fun settle() = compose.mainClock.pass(700)

    /** As telas montadas agora, à vista ou sumindo. */
    private fun shown() =
        listOf("A", "B", "C").filter { compose.onAllNodes(hasText("$it ", substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun show(vararg names: String) = compose.runOnUiThread {
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        names.forEach { stack += Key(it) }
    }

    /** O dedo entra pela borda e anda até [far], de 0 a 1. */
    private fun pull(far: Float) {
        fun at(progress: Float) = BackEventCompat(progress * 300, 400f, progress, BackEventCompat.EDGE_LEFT)
        compose.runOnUiThread { back.dispatchOnBackStarted(at(0f)) }
        for (step in 1..3) {
            compose.mainClock.pass(16)
            compose.runOnUiThread { back.dispatchOnBackProgressed(at(far * step / 3)) }
        }
        compose.mainClock.pass(48)
    }

    private fun release() = compose.runOnUiThread { back.onBackPressed() }

    /** O `NavDisplay` da biblioteca fechava o app quando a tela mudava no quadro em que a troca anterior terminava. */
    @Test
    fun `em qualquer quadro de uma troca comeca outra`() {
        for (wait in 0L..480L step 16) {
            show("B")
            if (wait > 0) compose.mainClock.pass(wait)
            show("C")
            settle()
            assertEquals(listOf("C"), shown(), "C pedida $wait ms depois de B")
        }
    }

    @Test
    fun `em qualquer quadro da volta comeca outra volta`() {
        for (wait in 0L..480L step 16) {
            show("B", "C")
            settle()
            pull(0.4f)
            release()
            if (wait > 0) compose.mainClock.pass(wait)
            pull(0.4f)
            release()
            settle()
            assertEquals(listOf("A"), shown(), "segundo gesto $wait ms depois do primeiro")
        }
    }

    @Test
    fun `o gesto mostra a tela de tras, e o dedo que desiste a manda embora`() {
        show("B")
        settle()
        pull(0.5f)
        assertEquals(listOf("A", "B"), shown())
        compose.runOnUiThread { back.dispatchOnBackCancelled() }
        settle()
        assertEquals(listOf("B"), shown())
        assertEquals("B ON_RESUME", events.last { it.startsWith("B") })

        pull(0.5f)
        release()
        settle()
        assertEquals(listOf("A"), shown())
        assertEquals("A ON_RESUME", events.last { it.startsWith("A") })
    }

    @Test
    fun `quem esta por baixo nao recebe o voltar de quem abriu por cima`() {
        greedy = "B"
        for (wait in 16L..480L step 16) {
            show("B")
            settle()
            compose.runOnUiThread { stack += Key("C") }
            compose.mainClock.pass(wait)
            release()
            settle()
            assertEquals(listOf("B"), shown(), "voltar $wait ms depois de abrir C")
        }
        for (wait in 16L..480L step 16) {
            show("B", "C")
            settle()
            pull(0.6f)
            compose.runOnUiThread { back.dispatchOnBackCancelled() }
            compose.mainClock.pass(wait)
            release()
            settle()
            assertEquals(listOf("B"), shown(), "voltar $wait ms depois de desistir do gesto")
        }
        assertEquals(0, caught)
        release()
        assertEquals(1, caught, "em cima, B recebe o voltar")
    }

    @Test
    fun `a tela que volta esta como a pessoa deixou, e a que saiu recomeca`() {
        repeat(2) {
            compose.onNodeWithText("A $it").performClick()
            settle()
        }
        show("B")
        settle()
        compose.onNodeWithText("B 0").performClick()
        release()
        settle()
        compose.onNodeWithText("A 2").assertExists()
        show("B")
        settle()
        compose.onNodeWithText("B 0").assertExists()
    }

    /** O piano aceita vários dedos e lê os toques por conta própria: uma tecla tocada nesses instantes ainda soava. */
    @Test
    fun `a tela que sai nao toca mais nenhuma nota`() {
        fun tap() = compose.onRoot().performTouchInput { click(center) }
        show("Piano")
        settle()
        tap()
        assertEquals(1, notes)
        release()
        repeat(10) {
            compose.mainClock.pass(16)
            tap()
        }
        settle()
        assertEquals(1, notes)
    }

    @Test
    fun `quem sai da pilha para no comeco da troca, e nao no fim`() {
        show("B")
        settle()
        assertEquals("B ON_RESUME", events.last { it.startsWith("B") })
        show("C")
        compose.mainClock.pass(48)
        assertContains(events, "B ON_STOP")
        assertFalse("B saiu" in events, "a tela ainda está sumindo")
        settle()
        assertContains(events, "B saiu")
        assertEquals("C ON_RESUME", events.last())
    }
}
