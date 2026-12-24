package app.ressoa.playback

import android.app.Application
import android.media.AudioDeviceInfo
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.SoundBank
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.shots.MuteOutput
import app.ressoa.shots.connectSpeaker
import app.ressoa.theory.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Quanto grave chega à saída, conforme o aparelho em uso e a proteção. */
@RunWith(RobolectricTestRunner::class)
class ProtectionTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    private val hubs = mutableListOf<SoundHub>()
    private val hub get() = hubs.last()

    private fun connect(name: String?, type: Int = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) {
        connectSpeaker(app, name, type)
        hubs += SoundHub(app, scope, SoundBank({ error("sem gravações") }), ::MuteOutput)
        ShadowLooper.idleMainLooper()
        assertEquals(name.orEmpty(), hub.route.value.name)
    }

    @After
    fun fecha() {
        scope.cancel()
        hubs.forEach { it.engine.close() }
    }

    /** O nível de meio segundo de som, em dB, depois de ele se acomodar. */
    private fun level(): Double {
        hub.engine.render(96_000)
        return 20 * log10(hub.engine.render(24_000).let { out -> sqrt(out.sumOf { it.toDouble() * it } / out.size) })
    }

    /** Uma nota grave de música: o Mi de 41 Hz. */
    private fun songBass(): Double {
        hub.bank.assign(hub.engine, LiveNotes.FIRST_CHANNEL, Role.BASS, "sub")
        val note = hub.note(28f)
        return level().also { hub.engine.live.release(note) }
    }

    private fun tone(hz: Double): Double {
        hub.engine.setTone(ToneSettings(listOf(ToneVoice(hz = hz, gain = 0.5f))))
        hub.playTone(true)
        return level()
    }

    @Test
    fun `sem a protecao, a caixinha recebe o grave inteiro das musicas`() {
        connect("Fone", AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        val whole = songBass()
        connect("JBL Go 4")
        hub.bassHarmonics = false
        val guarded = songBass()
        // O corte tira 12 dB por oitava, e 41 Hz fica mais de uma oitava abaixo dos 90 Hz que ela alcança.
        assertTrue(guarded < whole - 12, "com proteção saem $guarded dB dos $whole dB")
        hub.protection = false
        assertEquals(whole, songBass(), 0.5)
    }

    @Test
    fun `no alto-falante do celular o corte nao e protecao, e fica`() {
        connect(null)
        hub.bassHarmonics = false
        val guarded = songBass()
        hub.protection = false
        assertEquals(guarded, songBass(), 1.0)
    }

    @Test
    fun `em uma caixinha desconhecida o tom fundo sai mais baixo, e a musica nao perde nada`() {
        connect("Caixa da Ana")
        val high = tone(200.0)
        assertEquals(-14.5, tone(30.0) - high, 1.0, "a 30 Hz")
        hub.playTone(false)
        val guarded = songBass()
        hub.protection = false
        assertEquals(guarded, songBass(), 0.5, "ninguém sabe onde cortar")
        assertEquals(high, tone(30.0), 1.0)
    }
}
