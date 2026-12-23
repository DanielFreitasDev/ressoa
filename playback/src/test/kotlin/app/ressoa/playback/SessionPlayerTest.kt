package app.ressoa.playback

import android.app.Application
import android.media.AudioManager
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.SoundBank
import app.ressoa.shots.MuteOutput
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** O que a tela bloqueada e o serviço de som enxergam. */
@RunWith(RobolectricTestRunner::class)
class SessionPlayerTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val audio = shadowOf(app.getSystemService(AudioManager::class.java))
    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    private val hub = SoundHub(app, scope, SoundBank({ error("sem gravações") }), ::MuteOutput)
    private val player = SessionPlayer(hub, scope)

    @After
    fun fecha() {
        scope.cancel()
        hub.engine.close()
    }

    private fun focus(change: Int) {
        assertNotNull(audio.lastAudioFocusRequest?.listener).onAudioFocusChange(change)
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun `em uma ligacao o som fica suspenso, e nao pausado`() {
        hub.tone.describe("60 Hz", "Si1", null)
        hub.playTone(true)
        ShadowLooper.idleMainLooper()
        assertTrue(player.isPlaying)
        // Um player pausado perde o serviço depois de dez minutos, e a música voltaria muda de uma ligação longa.
        focus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(player.isPlaying)
        assertTrue(player.playWhenReady)
        assertEquals(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS, player.playbackSuppressionReason)
        focus(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(player.isPlaying)
    }

    @Test
    fun `pausar durante a ligacao vale depois dela`() {
        hub.tone.describe("60 Hz", "Si1", null)
        hub.playTone(true)
        focus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        player.pause()
        ShadowLooper.idleMainLooper()
        assertFalse(player.playWhenReady)
        focus(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(player.playWhenReady)
        assertFalse(hub.tonePlaying.value)
    }
}
