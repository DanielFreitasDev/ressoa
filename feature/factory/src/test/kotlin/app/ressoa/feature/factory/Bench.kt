package app.ressoa.feature.factory

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.engine.OutputParam
import app.ressoa.engine.SpeakerGuard
import app.ressoa.shots.muteHub
import app.ressoa.sound.ui.UserSounds
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.robolectric.shadows.ShadowLooper

/** A Fábrica montada com o motor de verdade e a saída muda. */
internal class TestBench {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    val scope = CoroutineScope(Dispatchers.Main + Job())
    val data = RessoaData(context, scope)
    val hub = muteHub(context, scope)
    val sounds = UserSounds(data.timbres, hub.bank)
    val state = FactoryState(hub, data, scope, sounds, seed = 11)

    init {
        ShadowLooper.idleMainLooper()
        // No alto-falante do celular, o motor soma harmônicos aos graves das notas: aqui se mede o timbre, e não a ajuda.
        hub.engine.setOutput(OutputParam.BASS_HARMONICS, 0f)
        hub.engine.setGuard(SpeakerGuard(enabled = false))
    }

    fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 30_000_000_000
        while (true) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
        }
    }

    /**
     * Espera o inventor acabar, demore o que demorar: ele mede dezenas de sons, e com o computador ocupado isso não tem hora. O fim é
     * certo, porque [FactoryState.making] se apaga também quando o trabalho falha.
     */
    fun waitInventor() {
        while (state.making) {
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
    }

    /** Mexe nos controles e espera o som novo chegar ao motor. */
    fun turn(change: FactoryState.() -> Unit) {
        state.change()
        waitFor("o som novo") { state.voiced == state.bench.craft }
    }

    /** O mesmo para o que lê do disco antes de mudar. */
    fun change(change: FactoryState.() -> Unit) {
        val before = state.bench
        state.change()
        waitFor("a troca") { state.bench !== before }
        turn {}
    }

    fun open() = turn { enter("Fábrica") }

    /** O que Virar nota faz com um som da área Frequência. Devolve o id do timbre. */
    fun receive(craft: Craft, name: String): String {
        var id: String? = null
        state.receive(craft, name) { id = it }
        waitFor("o timbre guardado") { id != null }
        return checkNotNull(id)
    }

    /** O mesmo, com o timbre já aberto na bancada. */
    fun openReceived(craft: Craft, name: String) {
        val id = receive(craft, name)
        change { open(id) }
    }

    /** Toca [note] no piano da tela por [held] segundos e ouve mais [after] depois de soltar. */
    fun hear(note: Int = 60, held: Double = 1.0, after: Double = 1.0): Ear {
        // O que ainda soava da nota anterior não pode entrar na medida.
        hub.engine.render(Ear.RATE * 8)
        state.press(1, note, 0.8f)
        val on = hub.engine.render((held * Ear.RATE).toInt())
        state.release(1)
        return Ear(on + hub.engine.render((after * Ear.RATE).toInt()))
    }

    fun close() {
        scope.coroutineContext[Job]?.cancel()
        ShadowLooper.idleMainLooper()
        hub.engine.close()
    }
}
