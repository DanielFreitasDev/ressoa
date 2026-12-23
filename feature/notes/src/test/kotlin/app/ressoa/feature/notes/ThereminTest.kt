package app.ressoa.feature.notes

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.ressoa.design.RessoaTheme
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** O Teremim, com dedos e caneta, medido no som. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-hdpi")
class ThereminTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = Bench()
    private val state = bench.state

    @Before
    fun abre() {
        state.tune(Scale(0, ScaleKind.MAJOR))
        compose.setContent { RessoaTheme { bench.Screen() } }
        compose.onNodeWithText("Teremim").performClick()
        compose.waitForIdle()
        bench.waitFor("o timbre") { !state.loading }
        bench.quiet()
    }

    private fun line(name: String): Rect = compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot

    /** Um ponto do palco na altura [midi], que pode ter fração; [y] vai de 0, no alto, a 1. Contado do canto do Dó4. */
    private fun spot(midi: Double, y: Float = 0.6f): Offset {
        val low = line("Dó4")
        val step = (line("Dó5").center.x - low.center.x) / 12
        return Offset((low.width / 2 + (midi - 60) * step).toFloat(), low.height * y)
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithContentDescription("Dó4").performTouchInput(block)
        compose.waitForIdle()
    }

    private fun heardAt(midi: Double): Double {
        touch { down(0, spot(midi)) }
        bench.hear(0.25)
        return bench.hear(0.6).pitch(midi).also { touch { up(0) }; bench.quiet() }
    }

    @Test
    fun `livre, a altura e a do ponto exato do dedo`() {
        state.snapTo(0f)
        for (midi in listOf(60.0, 63.4, 66.7)) assertEquals(midi, heardAt(midi), 0.08)
    }

    @Test
    fun `colado, a altura e sempre a da nota da escala mais perto`() {
        state.snapTo(1f)
        // De Dó maior, 63,4 fica mais perto do Mi, e 66,7, do Sol.
        for ((midi, note) in listOf(60.3 to 60.0, 63.4 to 64.0, 66.7 to 67.0)) assertEquals(note, heardAt(midi), 0.05)
    }

    @Test
    fun `com meio encaixe, perto da nota ela para e no meio do caminho passa`() {
        state.snapTo(0.5f)
        assertEquals(60.0, heardAt(60.4), 0.05)
        val between = heardAt(60.85)
        assertTrue(between > 60.1 && between < 60.85, "$between")
        val scale = state.scale
        val curve = (0..240).map { Snap.pull(60 + it * 0.05f, scale, 0.5f) }
        assertTrue(curve.zipWithNext().all { (a, b) -> b >= a - 1e-4f && b - a < 0.12f }, "a altura nunca volta nem salta")
    }

    @Test
    fun `arrastar sobe sem escadinha nem buraco`() {
        state.snapTo(0f)
        touch { down(0, spot(60.0)) }
        bench.hear(0.5)
        // Um aviso do dedo a cada 8 ms, como em uma tela de 120 Hz.
        val pieces = (1..100).map { i ->
            touch { moveTo(0, spot(60 + i * 0.07), delayMillis = 8) }
            bench.hear(0.008)
        }
        val slide = Sound(pieces.fold(FloatArray(0)) { all, piece -> all + piece.raw })
        assertTrue(slide.roughest(0.02, 0.78) < 4.0, "salto de ${slide.roughest(0.02, 0.78)} dB")
        val heights = listOf(0.1, 0.3, 0.5, 0.7).map { at -> slide.pitch(60 + at / 0.8 * 7, at - 0.04, at + 0.04) }
        assertTrue(heights.zipWithNext().all { (a, b) -> b > a + 1 }, "$heights")
        touch { up(0) }
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    @Test
    fun `mais em cima fica mais brilhante`() {
        state.snapTo(1f)
        fun overtones(y: Float): Double {
            touch { down(0, spot(60.0, y)) }
            bench.hear(0.3)
            val sound = bench.hear(0.5)
            touch { up(0) }
            bench.quiet()
            val hz = 261.626
            return maxOf(sound.tone(hz * 3), sound.tone(hz * 2)) - sound.tone(hz)
        }
        val top = overtones(0.05f)
        val bottom = overtones(0.95f)
        assertTrue(top > bottom + 10, "harmônicos a $top dB em cima e a $bottom dB embaixo")
    }

    @Test
    fun `dois dedos sao duas vozes, cada uma no seu caminho`() {
        state.snapTo(1f)
        touch { down(0, spot(60.0)); down(1, spot(67.0)) }
        bench.hear(0.3)
        val both = bench.hear(0.5)
        assertTrue(both.tone(261.626) > -40 && both.tone(391.995) > -40)
        touch { moveTo(1, spot(69.0)) }
        bench.hear(0.3)
        val moved = bench.hear(0.5)
        assertTrue(moved.tone(261.626) > -40 && moved.tone(440.0) > -40)
        assertTrue(moved.tone(391.995) < both.tone(391.995) - 25, "a segunda voz saiu do Sol")
        touch { up(0); up(1) }
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    // ---- a caneta ----

    private fun composeView(root: View = compose.activity.window.decorView): ComposeView? = when (root) {
        is ComposeView -> root
        is ViewGroup -> (0 until root.childCount).firstNotNullOfOrNull { composeView(root.getChildAt(it)) }
        else -> null
    }

    private var penDown = 0L

    /** Um evento da caneta com tantas amostras de pressão quantas vierem, uma a cada 4 ms; a última é a atual. */
    private fun pen(action: Int, at: Offset, vararg pressures: Float) {
        val view = composeView()!!
        val end = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) penDown = end
        val tool = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_STYLUS })
        fun sample(pressure: Float) = arrayOf(MotionEvent.PointerCoords().apply { x = at.x; y = at.y; this.pressure = pressure; size = 1f })
        val event = MotionEvent.obtain(
            penDown, end - (pressures.size - 1) * 4L, action, 1, tool, sample(pressures[0]), 0, 0, 1f, 1f, 0, 0,
            InputDevice.SOURCE_STYLUS, 0,
        )
        for (i in 1 until pressures.size) event.addBatch(end - (pressures.size - 1 - i) * 4L, sample(pressures[i]), 0)
        compose.runOnUiThread { view.dispatchTouchEvent(event) }
        event.recycle()
        compose.waitForIdle()
    }

    private fun pass(millis: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(millis))

    @Test
    fun `a pressao da caneta e o volume, sem degrau`() {
        state.snapTo(1f)
        val at = line("Dó4").topLeft + spot(60.0)
        pen(MotionEvent.ACTION_DOWN, at, 0.2f)
        bench.hear(0.4)
        val soft = bench.hear(0.3).db()
        // De leve a forte em 400 ms, com quatro medidas em cada aviso.
        val rise = (1..25).map { i ->
            pass(16)
            pen(MotionEvent.ACTION_MOVE, at, *FloatArray(4) { k -> 0.2f + 0.8f * ((i - 1) * 4 + k + 1) / 100f })
            bench.hear(0.016)
        }
        val growing = Sound(rise.fold(FloatArray(0)) { all, piece -> all + piece.raw })
        bench.hear(0.2)
        val loud = bench.hear(0.3).db()
        assertTrue(loud > soft + 15, "de $soft a $loud dB")
        assertTrue(growing.roughest(0.0, 0.4) < 4.0, "degrau de ${growing.roughest(0.0, 0.4)} dB")
        pen(MotionEvent.ACTION_UP, at, 0f)
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    @Test
    fun `as amostras do historico contam, e nao so a ultima`() {
        state.snapTo(1f)
        val at = line("Dó4").topLeft + spot(60.0)
        fun after(vararg pressures: Float): Double {
            pen(MotionEvent.ACTION_DOWN, at, 0.1f)
            bench.hear(0.4)
            pass(32)
            pen(MotionEvent.ACTION_MOVE, at, *pressures)
            bench.hear(0.2)
            return bench.hear(0.3).db().also { pen(MotionEvent.ACTION_UP, at, 0f); bench.quiet() }
        }
        val burst = after(1f, 1f, 1f, 1f, 1f, 1f, 1f, 0.1f)
        val still = after(0.1f, 0.1f, 0.1f, 0.1f, 0.1f, 0.1f, 0.1f, 0.1f)
        assertTrue(burst > still + 6, "$burst contra $still dB")
    }
}
