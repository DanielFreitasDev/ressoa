package app.ressoa.playback

import android.app.Application
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.SoundBank
import app.ressoa.shots.MuteOutput
import app.ressoa.theory.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SoundHubTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val audio = shadowOf(app.getSystemService(AudioManager::class.java))
    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    private val bank = SoundBank({ error("sem gravações") })
    private val hub = SoundHub(app, scope, bank, ::MuteOutput)

    @After
    fun fecha() {
        scope.cancel()
        hub.engine.close()
    }

    /** A nota mais forte que se ouve em meio segundo. */
    private fun peak() = hub.engine.render(24_000).maxOf(::abs)

    /** A saída do app fecha alguns segundos depois do silêncio. */
    private fun quiet(seconds: Int) = repeat(seconds) {
        hub.engine.render(48_000)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }

    @Test
    fun `na ligacao a nota nao soa, e volta a soar quando ela acaba`() {
        bank.assign(hub.engine, LiveNotes.FIRST_CHANNEL, Role.HARMONY, "organ")
        hub.note(60f)
        assertTrue(peak() > 0f)
        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        quiet(3)
        assertEquals(LiveNotes.NONE, hub.note(60f))
        assertEquals(0f, peak(), SILENCE, "nada pode soar durante a ligação")
        hub.engine.live.release(LiveNotes.NONE)
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertNotEquals(LiveNotes.NONE, hub.note(60f))
        assertTrue(peak() > 0f)
    }

    @Test
    fun `depois de uma ligacao longa o som volta`() {
        hub.playTone(true)
        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(hub.tonePlaying.value)
        quiet(40)
        // Devolver a vez no meio da ligação faria o Android não avisar quando ela acaba.
        assertNull(audio.lastAbandonedAudioFocusRequest)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(hub.tonePlaying.value)
    }

    @Test
    fun `quem pausou na ligacao continua em silencio, e a vez e devolvida`() {
        hub.playTone(true)
        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        hub.playTone(false)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(hub.tonePlaying.value)
        quiet(12)
        assertNotNull(audio.lastAbandonedAudioFocusRequest)
    }

    private companion object {
        /** −120 dB. A cauda dos filtros do motor nunca chega ao zero exato. */
        const val SILENCE = 1e-6f
    }
}
