package app.ressoa.feature.songs

import android.app.Application
import android.media.MediaFormat
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.PhoneFile
import app.ressoa.data.RessoaData
import app.ressoa.playback.FileDeck
import app.ressoa.playback.Layer
import app.ressoa.playback.PhoneAudio
import app.ressoa.playback.SongDeck
import app.ressoa.shots.Look
import app.ressoa.shots.Place
import app.ressoa.shots.Shots
import app.ressoa.shots.muteHub
import app.ressoa.shots.pass
import app.ressoa.songs.SongCatalog
import app.ressoa.songs.ToneCatalog
import app.ressoa.songs.ToneKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.Ornament
import app.ressoa.theory.vary.RhythmChange
import app.ressoa.theory.vary.Variation
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaExtractor
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
class SongsShots {
    @get:Rule
    val shots = Shots(Place.AREA)

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val data = RessoaData(context, scope)
    private val hub = muteHub(context, scope)
    private val audio = PhoneAudio(context, scope)
    private val state = SongsState(
        hub, SongDeck(hub, scope, {}, { 60.0 }), FileDeck(context, hub, scope, audio), SongCatalog(context.assets), data, audio, scope,
        SongDeck(hub, scope, {}, { 60.0 }), ToneCatalog(context.assets), MutableStateFlow(60.0),
    ).also { state -> waitFor("o catálogo") { state.songs.isNotEmpty() && state.tones.isNotEmpty() } }

    private var shared: Song? = null
    private var used: Pair<Song, ToneKind>? = null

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
        // O tocador relê a posição a cada 33 ms.
        ShadowLooper.idleMainLooper(40, TimeUnit.MILLISECONDS)
    }

    /** Muda a roupagem ou a variação e espera a música nova entrar. O aviso de que ela está abrindo ainda não acendeu neste ponto. */
    private fun dress(change: SongDeck.() -> Unit) {
        val before = state.deck.state.value.song
        state.deck.change()
        waitFor("a música mudada") { state.deck.state.value.song !== before }
    }

    private fun shoot(name: String, looks: List<Look> = Look.main) = shots.take(name, looks) { Screen() }

    @Composable
    private fun Screen() = SongsScreen(
        state, rememberSongGlow(state) { 64 }, onFullScreen = {}, onShare = { shared = it },
        onRingtone = { song, kind -> used = song to kind },
        Modifier.fillMaxSize(),
    )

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
        dress { setSkin(Skin.CHIPTUNE) }
        state.deck.toggle()
        shoot("tocador-parado")
    }

    @Test
    fun `variacao escolhida`() {
        play(ELISE, 24.0, PlayerPanel.VARY)
        dress { setVariation(Variation(rhythm = RhythmChange.SAMBA, ornaments = setOf(Ornament.PASSING), seed = 7)) }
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

    /** O que muda o som não some da vista ao trocar de aba. */
    @Test
    fun `graos debaixo das abas em que algo mudou`() {
        play(ELISE, 24.0, PlayerPanel.SKIN)
        state.deck.setLayer(Layer.BASS, false)
        state.deck.setSpeed(0.8)
        state.deck.setTranspose(2)
        dress { setVariation(Variation(rhythm = RhythmChange.SAMBA, ornaments = setOf(Ornament.PASSING), seed = 7)) }
        shoot("abas-mudadas")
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
    fun `ficha com sustenido no tom`() {
        play("sonata-ao-luar", 24.0, PlayerPanel.ABOUT)
        shoot("ficha-sustenido", listOf(Look.LIGHT, Look.DARK))
    }

    @Test
    fun `timer de dormir`() {
        play(ELISE, 24.0)
        state.sleepIn(20)
        shots.take("dormir", act = { onNodeWithContentDescription("O som para em 20 minutos. Toque para mudar.").performClick() }) {
            Screen()
        }
    }

    @Test
    fun `tocador pequeno`() {
        play(ELISE, 24.0)
        shots.take("pequeno") {
            Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { MiniPlayer(state, rememberSongGlow(state) { 64 }, onOpen = {}) }
        }
    }

    @Test
    fun `toques de celular`() {
        state.shelf = Shelf.TONES
        shoot("toques", Look.all)
    }

    @Test
    fun `toque soando, com o que fazer dele`() {
        state.shelf = Shelf.TONES
        val tone = state.tones[1]
        state.hear(tone, english = false)
        waitFor("o toque abrir") { state.toneDeck.state.value.let { !it.loading && it.song != null } }
        state.toneDeck.seek(tone.seconds / 3)
        hub.engine.render(4_800)
        shoot("toque-soando", Look.main + Look.ENGLISH)
    }

    @Test
    fun `usar um toque entrega a partitura dele, e tocar de novo o para`() {
        state.shelf = Shelf.TONES
        val tone = state.tones[0]
        shots.take("toque-usado", listOf(Look.DARK), act = {
            onNodeWithText(tone.title.pt).performClick()
            waitFor("o toque soar") { mainClock.pass(50); state.toneDeck.playing.value && state.toneDeck.state.value.song != null }
            mainClock.pass(600)
            onNodeWithText("Alarme").performClick()
            waitFor("o pedido") { mainClock.pass(50); used != null }
            onNodeWithText(tone.title.pt).performClick()
        }) { Screen() }
        assertEquals(tone.title.pt to ToneKind.ALARM, used?.let { it.first.title to it.second })
        assertFalse(state.toneDeck.playing.value)
    }

    @Test
    fun `compartilhar pela ficha manda a musica como ela se ouve`() {
        play(ELISE, 24.0, PlayerPanel.ABOUT)
        dress { setSkin(Skin.CHIPTUNE) }
        state.deck.setLayer(Layer.BASS, false)
        shots.take("ficha-enviada", listOf(Look.DARK), act = { onNodeWithContentDescription("Compartilhar").performClick() }) { Screen() }
        val heard = state.deck.state.value.song!!
        val sent = shared!!
        assertEquals("Für Elise", sent.title)
        assertEquals(heard.master.gainDb, sent.master.gainDb)
        assertEquals(heard.tracks.filter { Layer.of(it.role) != Layer.BASS }, sent.tracks)
    }

    @Test
    fun `nenhum arquivo do celular ainda`() {
        state.shelf = Shelf.PHONE
        shoot("celular-vazio")
    }

    @Test
    fun `mesa ao vivo de uma eletronica`() {
        play("ea05-subsolo", 66.0, PlayerPanel.LIVE)
        shoot("ao-vivo", Look.main + Look.ENGLISH)
    }

    /** Um arquivo de áudio que não existe no computador: o Android de mentira entrega estas amostras no lugar dele. */
    private fun phoneFile(name: String, title: String, artist: String, seconds: Int, force: (part: Double) -> Double): PhoneFile {
        val uri = Uri.parse("content://capturas/$name")
        val rate = 8_000
        val bytes = ByteBuffer.allocate(rate * seconds * 4).order(ByteOrder.nativeOrder())
        repeat(rate * seconds) { i ->
            val t = i.toDouble() / rate
            // Uma batida por meio segundo sobre um tom, para o desenho ter o serrilhado de uma música.
            val beat = 0.55 + 0.45 * exp(-5 * (t % 0.5))
            bytes.putFloat((0.5 * force(t / seconds) * beat * sin(2 * PI * 330 * t)).toFloat())
        }
        val format = MediaFormat.createAudioFormat(PCM, rate, 1).apply { setLong(MediaFormat.KEY_DURATION, seconds * 1_000_000L) }
        ShadowMediaExtractor.addTrack(DataSource.toDataSource(context, uri, null), format, bytes.array())
        ShadowMediaCodec.addDecoder(PCM, ShadowMediaCodec.CodecConfig(8192, 8192) { input, output -> output.put(input) })
        runBlocking { data.phoneFiles.add(uri.toString(), title, artist, seconds * 1000L) }
        waitFor("o arquivo na lista") { state.phone.value.any { it.uri == uri.toString() } }
        // O desenho do volume chega de outra thread: medido antes, ele está em todas as fotos.
        val measured = scope.async { state.sketch(uri.toString()) }
        waitFor("o desenho do volume") { measured.isCompleted }
        return state.phone.value.first { it.uri == uri.toString() }
    }

    @Test
    fun `arquivos do celular, na lista e no tocador`() {
        state.shelf = Shelf.PHONE
        phoneFile("sanfona", "Forró da Serra", "Trio Pé de Moleque", 187) { 0.5 + 0.5 * abs(sin(it * 9)) }
        phoneFile("calmo", "Chuva no Telhado", "", 242) { 0.15 + 0.85 * it }
        val club = phoneFile("festa", "Noite na Laje", "DJ Vizinho", 214) { if ((it * 6).toInt() % 3 == 1) 0.25 else 0.95 }
        shoot("celular-lista", Look.all)
        state.play(club)
        waitFor("o arquivo tocar") { state.files.state.value.let { !it.loading && !it.failed && it.cue != null } }
        state.files.seek(78.0)
        waitFor("o ponto do arquivo") { hub.engine.render(2_400); state.files.state.value.seconds > 77 }
        shoot("celular-tocador", Look.all)
        state.open = false
        shoot("celular-lista-tocando")
    }

    /** O título e o disco inteiros, e o resto rolando, com o app em metade da tela ou menos. */
    @Test
    fun `tocador com a tela dividida`() {
        play(ELISE, 24.0)
        shoot("dividida-tocador", Look.split)
        state.panel = PlayerPanel.ALONG
        shoot("dividida-junto", Look.split)
        state.open = false
        shoot("dividida-lista", Look.split)
    }

    private companion object {
        const val PCM = "audio/capturas"
        const val ELISE = "fur-elise"
    }
}
