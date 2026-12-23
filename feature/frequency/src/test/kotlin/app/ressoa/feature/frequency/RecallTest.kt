package app.ressoa.feature.frequency

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.shots.muteHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** O widget toca a favorita sem apagar o que a pessoa montava na tela. */
@RunWith(RobolectricTestRunner::class)
class RecallTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val state = FrequencyState(muteHub(context, scope), RessoaData(context, scope), scope)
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

    @Test
    fun `a favorita que ja estava na tela nao deixa nada esperando`() {
        state.recall(favorite)
        state.giveBack()
        state.setHz(432.0)
        state.recall(state.tone)
        assertNull(state.waiting)
    }
}
