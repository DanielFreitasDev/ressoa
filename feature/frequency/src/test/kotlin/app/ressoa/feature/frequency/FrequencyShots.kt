package app.ressoa.feature.frequency

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.WaveKind
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.shots.muteHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FrequencyShots {
    @get:Rule
    val shots = Shots()

    private fun state() = FrequencyState(muteHub(ApplicationProvider.getApplicationContext(), CoroutineScope(Dispatchers.Main)))

    private fun shoot(name: String, looks: List<Look> = Look.main, state: FrequencyState = state()) = shots.take(name, looks) {
        FrequencyScreen(state, rememberFrequencyGlow(state), onFullScreen = {}, onToNote = {}, Modifier.fillMaxSize())
    }

    @Test
    fun `tela de abertura`() = shoot("abertura", Look.all)

    @Test
    fun `onda quadrada tocando em 440 Hz`() = shoot("tocando", state = state().apply { setHz(440.0); setWave(WaveKind.SQUARE); play() })

    @Test
    fun `quatro ondas misturadas`() = shoot(
        "misturar", state = state().apply { panel = Panel.MIX; repeat(3) { addVoice() }; play() },
    )

    @Test
    fun `varredura com os ajustes ao lado do botao`() = shoot(
        "movimento", Look.main + Look.ENGLISH, state().apply { panel = Panel.MOTION; tapMotion(MotionKind.SWEEP) },
    )

    @Test
    fun `prancheta de desenhar a onda`() = shoot("desenhar", state = state().apply { startDrawing() })

    @Test
    fun `teclado numerico`() {
        val state = state()
        shots.take("digitar", act = { onNodeWithContentDescription("60", substring = true).performClick() }) {
            FrequencyScreen(state, rememberFrequencyGlow(state), onFullScreen = {}, onToNote = {}, Modifier.fillMaxSize())
        }
    }
}
