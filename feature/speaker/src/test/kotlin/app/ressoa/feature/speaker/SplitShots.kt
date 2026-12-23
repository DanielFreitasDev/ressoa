package app.ressoa.feature.speaker

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** O disco e o assunto da tela inteiros com o app em metade da tela ou menos. */
@RunWith(RobolectricTestRunner::class)
class SplitShots {
    @get:Rule
    val shots = Shots()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var rig: SpeakerRig? = null

    @After
    fun fecha() {
        rig?.close()
    }

    @Test
    fun `caixinha com a tela dividida`() {
        connectSpeaker(app, "JBL Flip 7")
        val open = SpeakerRig(app).also { rig = it }
        shots.take("dividida-ponto", Look.split) { SpeakerScreen(open.state, onBack = {}, Modifier.fillMaxSize()) }
    }
}
