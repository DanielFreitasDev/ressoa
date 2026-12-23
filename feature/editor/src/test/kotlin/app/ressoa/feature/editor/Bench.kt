package app.ressoa.feature.editor

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.playback.SongDeck
import app.ressoa.shots.muteHub
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.robolectric.shadows.ShadowLooper
import java.io.File
import kotlin.test.assertTrue

/** O editor montado com tudo de verdade, menos a caixa de som. [extra] entra no catálogo como se fosse dele. */
internal class Bench(extra: Song? = null) {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    val data = RessoaData(context, scope)
    val hub = muteHub(context, scope)
    val deck = SongDeck(hub, scope, {}, { 60.0 })
    private val catalog = SongCatalog { File("../../songs/src/main/assets", it).inputStream() }
    val state = EditorState(hub, deck, data, scope) { if (it == extra?.id) extra else catalog.load(it) }

    val song: Song get() = checkNotNull(state.song)

    fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
    }

    fun open(id: String) {
        state.open(id) { "$it (cópia)" }
        waitFor("a música abrir") { state.song != null && deck.state.value.let { !it.loading && it.song != null } }
    }

    /** Toca um pouco a partir do compasso [bar], para a agulha e as notas acesas aparecerem. */
    fun playFrom(bar: Int) {
        state.seek(state.bars.starts[bar])
        if (!deck.playing.value) deck.toggle()
        repeat(3) {
            hub.engine.render(4_800)
            ShadowLooper.idleMainLooper()
        }
    }

    /** O que está guardado no aparelho. Quem salva e quem lê dividem a linha principal, então ela não pode ficar presa esperando. */
    fun saved(id: String): Song? {
        val reading = scope.async { data.songs.load(id) }
        waitFor("ler do disco") { reading.isCompleted }
        @OptIn(ExperimentalCoroutinesApi::class)
        return reading.getCompleted()
    }

    fun show(role: Role) = state.show(song.tracks.indexOfFirst { it.role == role })

    @Composable
    fun Screen(id: String) = EditorScreen(state, id, onBack = {}, onShare = {}, Modifier.fillMaxSize())

    companion object {
        /** Quatro faixas de piano, um compasso incompleto na entrada, seções e acordes. */
        const val ELISE = "fur-elise"

        /** Catorze faixas e bateria: mais do que o editor mexe. */
        const val FIRST_LIGHT = "ea10-primeira-luz"
    }
}
