package app.ressoa.feature.frequency

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.engine.toys.Toys
import app.ressoa.shots.muteHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A brincadeira toma o lugar das ondas, a roda a leva para cima e para baixo, e as ondas voltam como estavam. */
@RunWith(RobolectricTestRunner::class)
class ToyModeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val hub = muteHub(context, scope)
    private val state = FrequencyState(hub, RessoaData(context, scope), scope)
    private val robot = assertNotNull(Toys["robo"])

    /** Meio segundo de som do motor, depois de [skip] segundos. */
    private fun hear(skip: Double = 1.0): FloatArray {
        hub.engine.render((skip * 48_000).toInt())
        return hub.engine.render(24_000)
    }

    private fun FloatArray.level(hz: Double): Double {
        var re = 0.0
        var im = 0.0
        for (i in 0 until size / 2) {
            val v = this[i * 2] + this[i * 2 + 1]
            re += v * cos(2 * PI * hz * i / 48_000)
            im += v * sin(2 * PI * hz * i / 48_000)
        }
        return hypot(re, im) * 2 / size
    }

    private fun FloatArray.peak() = maxOf { abs(it) }

    @Test
    fun `tocar em uma brincadeira a liga, e o segundo toque para`() {
        state.setHz(440.0)
        state.play(robot)
        assertEquals(robot, state.toy)
        assertTrue(hub.tonePlaying.value)
        assertEquals(robot.baseHz, state.shownHz)
        val sound = hear()
        assertTrue(sound.peak() > 0.05f, "a brincadeira soa: ${sound.peak()}")
        assertTrue(sound.level(440.0) < 0.02, "a onda da pessoa espera calada")
        state.play(robot)
        assertFalse(hub.tonePlaying.value)
        assertEquals(robot, state.toy, "parar não esquece qual era")
    }

    @Test
    fun `a roda leva a brincadeira ate uma oitava para cada lado`() {
        state.play(robot)
        state.setHz(robot.baseHz * 1.5)
        assertEquals(robot.baseHz * 1.5, state.shownHz, 0.01)
        state.setHz(20_000.0)
        assertEquals(robot.maxHz, state.shownHz, 0.01)
        state.octave(up = false)
        state.octave(up = false)
        state.octave(up = false)
        assertEquals(robot.minHz, state.shownHz, 0.01)
    }

    @Test
    fun `escolher uma onda ou voltar traz as ondas de antes`() {
        val mine = ToneSettings(listOf(ToneVoice(wave = WaveKind.SQUARE, hz = 440.0)))
        state.recall(mine)
        state.play(robot)
        hear()
        state.leaveToy()
        assertNull(state.toy)
        assertEquals(mine, state.tone)
        assertEquals(440.0, state.shownHz)
        assertTrue(hear().level(440.0) > 0.05, "a onda volta a soar sem parar no caminho")
        state.play(robot)
        // A mesma onda de antes também tira a brincadeira.
        state.setWave(WaveKind.SQUARE)
        assertNull(state.toy)
        assertTrue(hear().level(440.0) > 0.05)
        state.play(robot)
        state.tapMotion(MotionKind.VIBRATO)
        assertNull(state.toy)
        assertTrue(state.tone.motion.vibrato != null, "o primeiro toque liga o movimento, mesmo com a brincadeira no meio")
    }

    @Test
    fun `parada, ela volta na altura em que estava, mesmo depois de alguem usar o motor`() {
        state.play(robot)
        state.setHz(robot.maxHz)
        state.toggle()
        // A Caixinha toma as ondas emprestadas para medir e depois as devolve.
        val before = hub.engine.tone.value
        hub.engine.setTone(ToneSettings(listOf(ToneVoice(hz = 100.0))))
        hub.engine.setTone(before)
        state.toggle()
        val again = hear()
        assertEquals(robot.maxHz, state.shownHz, 0.01)
        assertTrue(again.peak() > 0.05f)
        assertTrue(again.level(before.main.hz) < 0.02 || robot.maxHz == before.main.hz, "é a brincadeira que volta, e não a onda")
    }

    @Test
    fun `toda brincadeira soa quando escolhida na tela`() {
        val mute = Toys.all.filter { toy ->
            state.play(toy)
            var loudest = 0f
            // As que têm silêncio no meio podem demorar a dar a primeira batida.
            repeat(16) { if (loudest < 0.02f) loudest = maxOf(loudest, hear(0.0).peak()) }
            loudest < 0.02f
        }
        assertEquals(emptyList(), mute.map { it.id })
    }
}
