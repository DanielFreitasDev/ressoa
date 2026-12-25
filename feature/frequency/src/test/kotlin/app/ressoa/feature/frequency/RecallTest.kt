package app.ressoa.feature.frequency

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.FrequencyStand
import app.ressoa.data.RessoaData
import app.ressoa.data.Settings
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.toys.Toys
import app.ressoa.shots.muteHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A mistura de ondas da pessoa: como ela cresce, e como volta depois que o widget toca a favorita por cima ou que o app reabre. */
@RunWith(RobolectricTestRunner::class)
class RecallTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val data = RessoaData(context, scope)
    private val state = reopen()
    private val favorite = ToneSettings(listOf(ToneVoice(hz = 432.0)))

    private fun reopen() = FrequencyState(muteHub(context, scope), data, scope)

    private fun mix(): ToneSettings {
        repeat(2) { state.addVoice() }
        state.setHz(300.0)
        return state.tone
    }

    @Test
    fun `cada onda nova soma uma nota ao acorde e nunca repete a que ja soa`() {
        state.setHz(220.0)
        repeat(3) { state.addVoice() }
        assertEquals(listOf(220.0, 330.0, 440.0, 550.0), state.tone.voices.map { it.hz })
        state.removeVoice(1)
        state.select(0)
        state.addVoice()
        assertEquals(listOf(220.0, 440.0, 550.0, 330.0), state.tone.voices.map { it.hz })
        for (edge in listOf(ToneSettings.MIN_HZ, ToneSettings.MAX_HZ)) {
            while (state.tone.voices.size > 1) state.removeVoice()
            state.setHz(edge)
            repeat(3) { state.addVoice() }
            assertEquals(4, state.tone.voices.map { it.hz }.distinct().size, "$edge Hz")
        }
    }

    @Test
    fun `a mistura volta depois da favorita`() {
        val mine = mix()
        state.recall(favorite)
        assertEquals(favorite, state.tone)
        state.recall(favorite)
        state.giveBackIfUntouched()
        assertEquals(mine, state.tone)
        assertNull(state.waiting)
    }

    @Test
    fun `quem mexeu na favorita fica com ela e ainda pode voltar`() {
        val mine = mix()
        state.recall(favorite)
        state.setHz(500.0)
        state.giveBackIfUntouched()
        assertNotEquals(mine, state.tone)
        state.giveBack()
        assertEquals(mine, state.tone)
    }

    /** O relógio do teste não anda: sem [FrequencyState.flush], a gravação de sempre ainda estaria esperando a mão parar. */
    @Test
    fun `sair do app guarda o ultimo ajuste na hora, e o da pessoa em vez da favorita`() {
        val mine = mix()
        state.recall(favorite)
        state.flush()
        assertEquals(mine, waitForDisk { it.lastTone == mine }.lastTone)
    }

    private fun waitForDisk(ready: (Settings) -> Boolean): Settings {
        var saved: Settings? = null
        val reading = scope.launch { data.preferences.settings.collect { saved = it } }
        val limit = System.nanoTime() + 10_000_000_000
        while (saved?.let(ready) != true) {
            assertTrue(System.nanoTime() < limit, "no disco ficou $saved")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
        reading.cancel()
        return saved!!
    }

    /** O Android encerra o app quando quer. Na volta, a tela está parada e como a pessoa deixou. */
    @Test
    fun `a aba, a brincadeira e a altura dela voltam depois de reabrir`() {
        val robot = Toys["robo"]!!
        val mine = mix()
        state.panel = Panel.TOYS
        state.play(robot)
        state.setHz(robot.maxHz)
        state.flush()
        val saved = waitForDisk { it.frequencyStand.toyHz == robot.maxHz }
        val again = reopen()
        again.restore(saved)
        assertEquals(Panel.TOYS, again.panel)
        assertEquals(robot, again.toy)
        assertEquals(robot.maxHz, again.shownHz)
        assertFalse(again.playing.value)
        again.leaveToy()
        assertEquals(mine, again.tone, "as ondas esperavam por baixo")
    }

    @Test
    fun `um movimento ligado volta com os ajustes a mostra`() {
        state.panel = Panel.MOTION
        state.tapMotion(MotionKind.SWEEP)
        state.flush()
        val again = reopen()
        again.restore(waitForDisk { it.frequencyStand.panel == "MOTION" })
        assertEquals(MotionKind.SWEEP, again.tuned)
        // O primeiro toque nele desliga, como na tela que a pessoa deixou.
        again.tapMotion(MotionKind.SWEEP)
        assertNull(again.tone.motion.sweep)
    }

    /** O widget pede a volta de novo, e o que ele leu pode ser mais velho que o último ajuste. */
    @Test
    fun `a tela so volta uma vez, e nunca por cima de quem ja mexeu`() {
        val old = Settings(lastTone = favorite, frequencyStand = FrequencyStand("MIX"))
        state.restore(old)
        assertEquals(favorite, state.tone)
        state.setHz(300.0)
        state.flush()
        state.restore(old)
        assertEquals(300.0, state.tone.main.hz)
        val other = reopen()
        other.setHz(500.0)
        other.restore(old)
        assertEquals(500.0, other.tone.main.hz)
        assertEquals(Panel.WAVE, other.panel)
    }

    @Test
    fun `a favorita que ja estava na tela nao deixa nada esperando`() {
        state.recall(favorite)
        state.giveBack()
        state.setHz(432.0)
        state.recall(state.tone)
        assertNull(state.waiting)
    }
}
