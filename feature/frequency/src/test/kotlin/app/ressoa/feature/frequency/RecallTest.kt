package app.ressoa.feature.frequency

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.shots.muteHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** O widget toca a favorita sem apagar o que a pessoa montava na tela. */
@RunWith(RobolectricTestRunner::class)
class RecallTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val data = RessoaData(context, scope)
    private val state = FrequencyState(muteHub(context, scope), data, scope)
    private val favorite = ToneSettings(listOf(ToneVoice(hz = 432.0)))

    private fun mix(): ToneSettings {
        repeat(2) { state.addVoice() }
        state.setHz(300.0)
        return state.tone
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
        var saved: ToneSettings? = null
        scope.launch { data.preferences.settings.collect { saved = it.lastTone } }
        val limit = System.nanoTime() + 10_000_000_000
        while (saved != mine && System.nanoTime() < limit) {
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
        assertEquals(mine, saved)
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
