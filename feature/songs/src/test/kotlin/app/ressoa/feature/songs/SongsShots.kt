package app.ressoa.feature.songs

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.playback.FileDeck
import app.ressoa.playback.Layer
import app.ressoa.playback.PhoneAudio
import app.ressoa.playback.SongDeck
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.shots.muteHub
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.TempoMap
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.Ornament
import app.ressoa.theory.vary.RhythmChange
import app.ressoa.theory.vary.Variation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SongsShots {
    @get:Rule
    val shots = Shots()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val data = RessoaData(context, scope)
    private val hub = muteHub(context, scope)
    private val audio = PhoneAudio(context, scope)
    private val state = SongsState(
        hub, SongDeck(hub, scope, {}, { 60.0 }), FileDeck(context, hub, scope, audio), SongCatalog(context.assets), data, audio, scope, { 60.0 },
    ).also { state -> waitFor("o catálogo") { state.songs.isNotEmpty() } }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
    }

    private fun ready() = waitFor("a música abrir") { state.deck.state.value.let { !it.loading && it.song != null } }

    /** Abre a música [id] tocando, em [at] segundos. */
    private fun play(id: String, at: Double, panel: PlayerPanel = PlayerPanel.SKIN) {
        state.panel = panel
        state.play(state.songs, state.songs.indexOfFirst { it.id == id }, english = false)
        ready()
        state.deck.seek(at)
        hub.engine.render(4_800)
        ShadowLooper.idleMainLooper()
    }

    private fun shoot(name: String, looks: List<Look> = Look.main) = shots.take(name, looks) { Screen() }

    @Composable
    private fun Screen() = SongsScreen(state, rememberSongGlow(state), onFullScreen = {}, Modifier.fillMaxSize())

    @Test
    fun `lista de abertura`() = shoot("lista", Look.all)

    @Test
    fun `aba com dois tipos de musica`() {
        state.shelf = Shelf.WORLD
        shoot("lista-mundo", Look.main + Look.ENGLISH)
    }

    @Test
    fun `eletronicas mostram estilo e andamento`() {
        state.shelf = Shelf.ELECTRONIC
        shoot("lista-eletronica", Look.main + Look.ENGLISH)
    }

    @Test
    fun `lista com uma favorita e uma musica tocando`() {
        runBlocking { data.catalog.setFavorite(ELISE, true) }
        waitFor("a favorita") { state.favorites.value.isNotEmpty() }
        play(ELISE, 24.0)
        state.open = false
        shoot("lista-tocando")
    }

    @Test
    fun `tocador`() {
        play(ELISE, 24.0)
        shoot("tocador", Look.all)
    }

    @Test
    fun `titulo comprido, outra roupagem e som parado`() {
        val longest = state.songs.maxBy { it.title.pt.length }
        play(longest.id, 40.0)
        state.deck.setSkin(Skin.CHIPTUNE)
        ready()
        state.deck.toggle()
        shoot("tocador-parado")
    }

    @Test
    fun `variacao escolhida`() {
        play(ELISE, 24.0, PlayerPanel.VARY)
        state.deck.setVariation(Variation(rhythm = RhythmChange.SAMBA, ornaments = setOf(Ornament.PASSING), seed = 7))
        ready()
        shoot("variar", Look.main + Look.ENGLISH)
    }

    @Test
    fun `uma camada calada`() {
        play(ELISE, 24.0, PlayerPanel.LAYERS)
        state.deck.setLayer(Layer.BASS, false)
        shoot("camadas")
    }

    @Test
    fun `mais devagar, mais agudo e com um trecho que se repete`() {
        play(ELISE, 24.0, PlayerPanel.TEMPO)
        state.deck.setSpeed(0.8)
        state.deck.setTranspose(2)
        val bars = TempoMap(state.deck.state.value.song!!).barStarts(state.deck.state.value.song!!.lengthTicks)
        state.deck.setLoop(bars[8], bars[16])
        shoot("andamento")
    }

    @Test
    fun `tocar junto`() {
        play(ELISE, 24.0, PlayerPanel.ALONG)
        shoot("junto")
    }

    @Test
    fun `ficha da musica`() {
        play(ELISE, 24.0, PlayerPanel.ABOUT)
        shoot("ficha", Look.main + Look.ENGLISH)
    }

    @Test
    fun `timer de dormir`() {
        play(ELISE, 24.0)
        state.sleepIn(20)
        shots.take("dormir", act = { onNodeWithContentDescription("O som para em 20 minutos. Toque para mudar.").performClick() }) { Screen() }
    }

    @Test
    fun `tocador pequeno`() {
        play(ELISE, 24.0)
        shots.take("pequeno") { Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { MiniPlayer(state, rememberSongGlow(state), onOpen = {}) } }
    }

    @Test
    fun `nenhum arquivo do celular ainda`() {
        state.shelf = Shelf.PHONE
        shoot("celular-vazio")
    }

    private companion object {
        const val ELISE = "fur-elise"
    }
}
