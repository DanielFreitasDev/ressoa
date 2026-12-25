package app.ressoa.feature.songs

import android.app.Application
import android.media.MediaFormat
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.PhoneFile
import app.ressoa.data.RessoaData
import app.ressoa.data.SongStand
import app.ressoa.playback.FileDeck
import app.ressoa.playback.PhoneAudio
import app.ressoa.playback.PlayOrder
import app.ressoa.playback.SongDeck
import app.ressoa.shots.muteHub
import app.ressoa.shots.stopAll
import app.ressoa.songs.SongCatalog
import app.ressoa.songs.ToneCatalog
import app.ressoa.theory.skins.Skin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaExtractor
import org.robolectric.shadows.util.DataSource
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** O Android encerrou o app, e a pessoa abriu de novo: a música que estava aberta volta, parada no mesmo ponto. */
@RunWith(RobolectricTestRunner::class)
class SongStandTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val disk = CoroutineScope(Dispatchers.Main + Job())
    private val data = RessoaData(context, disk)
    private var stored = SongStand()
    private val runs = mutableListOf<Run>()

    init {
        disk.launch { data.preferences.settings.collect { stored = it.songStand } }
    }

    /** O app recém-aberto, com o disco que o anterior deixou. */
    private inner class Run {
        private val scope = CoroutineScope(Dispatchers.Main + Job())
        val hub = muteHub(context, scope)
        private val audio = PhoneAudio(context, scope)
        val state = SongsState(
            hub, SongDeck(hub, scope, {}, { 60.0 }), FileDeck(context, hub, scope, audio), SongCatalog(context.assets), data, audio, scope,
            SongDeck(hub, scope, {}, { 60.0 }), ToneCatalog(context.assets), MutableStateFlow(60.0),
        )
        val deck get() = state.deck
        val ready get() = deck.state.value.let { !it.loading && it.song != null }

        fun play(shelf: Shelf, id: String) {
            waitFor("o catálogo") { state.songs.isNotEmpty() }
            state.shelf = shelf
            val list = state.on(shelf, state.favorites.value)
            state.play(list, list.indexOfFirst { it.id == id }, english = false)
            waitFor("a música") { ready && deck.state.value.cue?.id == id }
        }

        /** Deixa [seconds] de música passarem. */
        fun pass(seconds: Double) = repeat((seconds * 10).toInt()) {
            hub.engine.render(4_800)
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        }

        fun close() {
            scope.stopAll()
            hub.engine.close()
        }
    }

    private fun start() = Run().also { runs += it }

    /** O Android encerra o app e a pessoa o abre outra vez. */
    private fun restart(): Run {
        runs.removeLast().close()
        return start()
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
    }

    @After
    fun fecha() {
        runs.forEach { it.close() }
        disk.cancel()
    }

    @Test
    fun `a musica volta parada, no mesmo ponto e do jeito que tocava`() {
        val before = start()
        before.play(Shelf.BRAZIL, "ciranda-cirandinha")
        before.deck.setSkin(Skin.MUSIC_BOX)
        waitFor("a roupagem") { before.ready }
        before.deck.setSpeed(0.75)
        before.deck.setTranspose(-2)
        before.deck.setOrder(PlayOrder.SHUFFLE)
        before.deck.seek(12.0)
        before.pass(0.5)
        // O app saiu da tela tocando. É a última notícia que se tem dele.
        before.state.flush()
        waitFor("guardar o ponto") { stored.place > 0 }
        val at = before.deck.position()

        val after = restart()
        waitFor("a aba") { after.state.shelf == Shelf.BRAZIL }
        assertNull(after.deck.state.value.cue, "a abertura do app não espera pela música")
        assertNull(after.hub.current.value)
        after.state.recall(english = false)
        waitFor("a música de volta") { after.ready }
        assertEquals("ciranda-cirandinha", after.deck.state.value.cue?.id)
        assertEquals("Ciranda, Cirandinha", after.deck.now.value?.title)
        assertFalse(after.deck.playing.value)
        assertFalse(after.state.open, "a lista aparece, com a música no tocador pequeno")
        assertEquals(at, after.deck.position(), 0.2)
        assertEquals(Skin.MUSIC_BOX, after.deck.state.value.skin)
        assertEquals(PlayOrder.SHUFFLE, after.deck.order.value)
        assertEquals(0.75, after.deck.transport.value.speed)
        assertEquals(-2, after.deck.transport.value.transpose)
        assertSame(after.deck, after.hub.current.value, "o botão da caixinha já encontra o que tocar")

        after.deck.toggle()
        after.pass(1.0)
        assertEquals(at + 0.75, after.deck.position(), 0.3)
        val queue = after.state.on(Shelf.BRAZIL, emptySet()).map { it.id }
        after.deck.next()
        assertTrue(after.deck.state.value.cue!!.id in queue - "ciranda-cirandinha", "a fila é a da aba")
    }

    @Test
    fun `a pausa e a troca de musica ja ficam guardadas`() {
        val run = start()
        run.play(Shelf.CLASSICAL, "fur-elise")
        waitFor("guardar a música") { stored.song == "fur-elise" && stored.shelf == "CLASSICAL" }
        run.pass(3.0)
        run.deck.toggle()
        waitFor("guardar o ponto") { stored.place > 0 }
        run.play(Shelf.ELECTRONIC, "ea05-subsolo")
        waitFor("guardar a outra") { stored.song == "ea05-subsolo" && stored.shelf == "ELECTRONIC" }
    }

    @Test
    fun `a musica que acabou volta do comeco`() {
        val before = start()
        before.play(Shelf.CLASSICAL, "fur-elise")
        before.deck.seek(10_000.0)
        before.state.flush()
        waitFor("guardar") { stored.song == "fur-elise" }
        before.deck.toggle()
        waitFor("guardar a pausa") { stored.place == 0.0 }
        val after = restart()
        after.state.recall(english = false)
        waitFor("a música de volta") { after.ready }
        assertEquals(0.0, after.deck.position())
    }

    @Test
    fun `a favorita desmarcada volta pela aba da familia dela`() {
        val before = start()
        before.state.toggleFavorite("odeon")
        waitFor("a favorita") { "odeon" in before.state.favorites.value }
        before.play(Shelf.FAVORITES, "odeon")
        waitFor("guardar") { stored.song == "odeon" && stored.shelf == "FAVORITES" }
        before.state.toggleFavorite("odeon")
        waitFor("desmarcar") { before.state.favorites.value.isEmpty() }
        val after = restart()
        after.state.recall(english = false)
        waitFor("a música de volta") { after.ready }
        assertEquals("odeon", after.deck.state.value.cue?.id)
        waitFor("a aba nova") { stored.shelf == "BRAZIL" }
    }

    @Test
    fun `quem escolhe outra musica antes fica com ela`() {
        val before = start()
        before.play(Shelf.CLASSICAL, "fur-elise")
        waitFor("guardar") { stored.song == "fur-elise" }
        val after = restart()
        waitFor("o catálogo") { after.state.songs.isNotEmpty() }
        after.state.recall(english = false)
        after.play(Shelf.BRAZIL, "odeon")
        repeat(20) { after.pass(0.1); Thread.sleep(5) }
        assertEquals("odeon", after.deck.state.value.cue?.id)
        assertTrue(after.deck.playing.value)
    }

    @Test
    fun `o botao da caixinha continua a musica com o app recem-nascido`() {
        val before = start()
        before.play(Shelf.CLASSICAL, "fur-elise")
        before.deck.seek(20.0)
        before.deck.toggle()
        waitFor("guardar") { stored.place > 0 }
        val after = restart()
        val told = mutableListOf<Boolean>()
        after.state.resume(english = false) { told += it }
        waitFor("a resposta") { told.isNotEmpty() }
        assertEquals(listOf(true), told)
        waitFor("a música") { after.ready }
        after.pass(1.0)
        assertTrue(after.deck.playing.value)
        assertEquals(21.0, after.deck.position(), 0.4)
    }

    @Test
    fun `sem nada guardado, o botao da caixinha nao liga nada`() {
        val run = start()
        val told = mutableListOf<Boolean>()
        run.state.resume(english = false) { told += it }
        waitFor("a resposta") { told.isNotEmpty() }
        assertEquals(listOf(false), told)
        assertNull(run.hub.current.value)
    }

    @Test
    fun `o arquivo do celular tambem volta`() {
        val before = start()
        val file = before.phoneFile("sanfona", seconds = 30)
        before.state.play(file)
        waitFor("o arquivo") { before.state.files.state.value.let { it.cue?.uri == file.uri && !it.loading } }
        before.state.files.seek(12.0)
        before.state.files.toggle()
        waitFor("guardar") { stored.shelf == "PHONE" && stored.place == 12.0 }
        val after = restart()
        after.state.recall(english = false)
        val files = after.state.files
        waitFor("o arquivo de volta") { files.state.value.let { it.cue?.uri == file.uri && !it.loading } }
        assertEquals(12.0, files.position())
        assertFalse(files.playing.value)
        assertSame(files, after.hub.current.value)
        assertSame(files, after.state.front)
    }

    private fun Run.phoneFile(name: String, seconds: Int): PhoneFile {
        val uri = Uri.parse("content://teste/$name")
        val samples = ByteBuffer.allocate(48_000 * seconds * 4).order(ByteOrder.nativeOrder())
        repeat(48_000 * seconds) { samples.putFloat((0.3 * sin(2 * PI * 440 * it / 48_000)).toFloat()) }
        val format = MediaFormat.createAudioFormat("audio/teste", 48_000, 1)
        format.setLong(MediaFormat.KEY_DURATION, seconds * 1_000_000L)
        ShadowMediaExtractor.addTrack(DataSource.toDataSource(context, uri, null), format, samples.array())
        ShadowMediaCodec.addDecoder("audio/teste", ShadowMediaCodec.CodecConfig(8192, 8192) { input, output -> output.put(input) })
        disk.launch { data.phoneFiles.add(uri.toString(), name, "", seconds * 1000L) }
        waitFor("o arquivo na lista") { state.phone.value.isNotEmpty() }
        return state.phone.value.single()
    }
}
