package app.ressoa.feature.editor

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.MainTestClock
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.engine.factory.ToneTimbre
import app.ressoa.engine.factory.ToyNote
import app.ressoa.engine.factory.ToyTimbre
import app.ressoa.playback.SongDeck
import app.ressoa.shots.muteHub
import app.ressoa.shots.pass
import app.ressoa.songs.SongCatalog
import app.ressoa.sound.ui.UserSounds
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import org.robolectric.shadows.ShadowLooper
import java.io.File
import kotlin.test.assertTrue

/** O editor montado com tudo de verdade, menos a caixa de som. [extra] entra no catálogo como se fosse dele. */
internal class Bench(extra: Song? = null) {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    val data = RessoaData(context, scope)
    val hub = muteHub(context, scope)
    private val sounds = UserSounds(data.timbres, hub.bank)
    val deck = SongDeck(hub, scope, { sounds.bring(it.song) }, { 60.0 })
    private val catalog = SongCatalog { File("../../songs/src/main/assets", it).inputStream() }
    val state = EditorState(hub, deck, data, scope, sounds) { if (it == extra?.id) extra else catalog.load(it) }

    val song: Song get() = checkNotNull(state.song)

    fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
    }

    /**
     * Espera a tela abrir [id] e a placa ir às notas dela. Quem mexe antes disso ora vê a placa seguir a mudança, ora não, conforme a
     * pressa do disco.
     */
    fun settle(clock: MainTestClock, id: String) {
        waitFor("a música abrir") { state.song?.id == id }
        clock.pass(100)
        assertTrue(state.view.height > 0f, "a placa não foi medida")
    }

    /** Cria uma nota no meio do que a placa mostra, como faria um dedo, e a deixa sem escolher. */
    fun touchIn(start: Int) {
        val seen = state.view.whole
        state.addNote(start, (seen.first + seen.last) / 2)
        state.clearSelection()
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

    /** Um timbre feito na Fábrica, como ela o guarda. */
    fun design(name: String, design: TimbreDesign = TimbreDesign()): String = own(name, SavedTimbre.DESIGN, design.toJson())

    /** Um som da Frequência que "Virar nota" guardou. */
    fun tone(name: String, tone: ToneSettings): String = own(name, SavedTimbre.TONE, ToneTimbre.toJson(tone))

    /** O mesmo com uma brincadeira. */
    fun toy(name: String, toy: ToyNote): String = own(name, SavedTimbre.TOY, ToyTimbre.toJson(toy))

    private fun own(name: String, kind: String, json: String): String {
        val id = await { data.timbres.save(name, kind, json) }
        waitFor("o timbre chegar à tela") { state.mine.orEmpty().any { it.id == id } }
        return id
    }

    /** O que está guardado no aparelho. */
    fun saved(id: String): Song? = await { data.songs.load(id) }

    /** Os ids de Minhas músicas. */
    fun library(): List<String> = await { data.songs.observeSongs().first() }.map { it.id }

    /** Descarta [id] como faz quem limpa os rascunhos: o que a pessoa guardou fica. */
    fun discard(id: String) = await { data.songs.discardDraft(id) }

    fun forget(id: String) = await { data.songs.delete(id) }

    /** Uma música do catálogo, sem abrir. */
    fun song(id: String): Song = await { checkNotNull(catalog.load(id)) }

    /** Quem salva e quem lê dividem a linha principal, então ela não pode ficar presa esperando. */
    fun <T> await(block: suspend () -> T): T {
        val work = scope.async { block() }
        waitFor("o disco responder") { work.isCompleted }
        @OptIn(ExperimentalCoroutinesApi::class)
        return work.getCompleted()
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
