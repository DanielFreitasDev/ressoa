package app.ressoa.playback

import android.app.Application
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.SoundBank
import app.ressoa.shots.MuteOutput
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.skins.Skin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaExtractor
import org.robolectric.shadows.util.DataSource
import org.robolectric.util.ReflectionHelpers
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O leitor simulado do Robolectric só anda para a frente. Este também pula e diz onde está, como o do celular. */
@Implements(MediaExtractor::class)
class SeekingExtractor : ShadowMediaExtractor() {
    private val places: IntArray get() = ReflectionHelpers.getField(this, "trackSampleReadPositions")

    @Implementation
    fun seekTo(micros: Long, @Suppress("UNUSED_PARAMETER") mode: Int) {
        places[0] = (micros * RATE / 1_000_000).toInt() * FRAME_BYTES
    }

    @Implementation
    fun getSampleTime(): Long = places[0] / FRAME_BYTES * 1_000_000L / RATE

    @Implementation
    fun release() = Thread.sleep(slowToClose)

    companion object {
        const val RATE = 48_000
        const val FRAME_BYTES = 4

        /** Quantos milésimos de segundo o Android leva para largar um arquivo. */
        @Volatile
        var slowToClose = 0L
    }
}

/** O que acontece quando uma música ou um arquivo não abre, demora ou vem vazio. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SeekingExtractor::class])
class DeckFailureTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    private val hub = SoundHub(app, scope, SoundBank({ error("sem gravações") }), ::MuteOutput)
    private var full = false
    private val deck = SongDeck(hub, scope, { if (full) error("sem lugar") }, { 60.0 })
    private val phone = PhoneAudio(app, scope)
    private val files = FileDeck(app, hub, scope, phone)

    @After
    fun fecha() {
        SeekingExtractor.slowToClose = 0
        scope.cancel()
        hub.engine.close()
    }

    /** O arquivo é lido em outra thread, no relógio de verdade; a tela anda no relógio do Robolectric. */
    private fun waitFor(what: String, seconds: Int = 40, condition: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        // A condição só é olhada uma vez por volta: medir o som consome meio segundo dele.
        while (!condition()) {
            assertTrue(
                System.nanoTime() < end,
                "não aconteceu: $what. Música: ${deck.state.value.brief()}. Arquivo: ${files.state.value}, tocando ${files.playing.value}",
            )
            hub.engine.render(2_400)
            shadowOf(app.mainLooper).idleFor(Duration.ofMillis(50))
            Thread.sleep(4)
            ShadowLooper.idleMainLooper()
        }
    }

    private fun DeckState.brief() = "${cue?.id}, abrindo $loading, falhou $failed"

    private fun loudness(): Double = hub.engine.render(24_000).let { out -> sqrt(out.sumOf { it.toDouble() * it } / out.size) }

    private fun good(id: String, bars: Int = 8) = Cue(id, id, "") {
        Song(
            id = id, title = id, composer = "", lengthTicks = Song.PPQ * 4 * bars,
            tracks = listOf(Track(Role.MELODY, "lead-soft", List(bars * 4) { Note(it * Song.PPQ, 400, 60 + it % 5, 90) })),
        )
    }

    private var broken = true
    private var tries = 0

    private fun failing(id: String) = Cue(id, id, "") {
        tries++
        if (broken) error("não abriu")
        good(id).open()
    }

    @Test
    fun `tocar depois da falha abre a musica outra vez`() {
        deck.open(listOf(failing("x")), 0)
        waitFor("a falha") { deck.state.value.failed }
        assertFalse(deck.playing.value)

        broken = false
        deck.toggle()
        waitFor("a música soando") { deck.state.value.song != null && deck.playing.value && loudness() > 0.001 }
        assertFalse(deck.state.value.failed)
    }

    @Test
    fun `a fila pula a musica quebrada e diz qual foi`() {
        deck.open(listOf(good("a", bars = 1), failing("quebrada"), good("c")), 0)
        waitFor("chegar na terceira") { deck.state.value.cue?.id == "c" && deck.state.value.song != null }
        assertEquals("quebrada", deck.state.value.skipped?.id)
        assertTrue(deck.playing.value)
        waitFor("a terceira soando") { loudness() > 0.001 }
    }

    @Test
    fun `uma fila toda quebrada para no fim`() {
        deck.open(listOf(good("a", bars = 1), failing("b"), failing("c"), failing("d")), 0)
        waitFor("a parada") { deck.state.value.failed }
        assertEquals("d", deck.state.value.cue?.id)
        assertEquals(3, tries)
        assertFalse(deck.playing.value)
    }

    @Test
    fun `a musica escolhida que nao abre fica na tela em vez de dar lugar a outra`() {
        deck.open(listOf(failing("x"), good("b")), 0)
        waitFor("a falha") { deck.state.value.failed }
        assertEquals("x", deck.state.value.cue?.id)
        assertNull(deck.state.value.skipped)
    }

    @Test
    fun `uma roupagem que nao abre vira aviso em vez de derrubar o app`() {
        deck.open(listOf(good("a")), 0)
        waitFor("a música") { deck.state.value.song != null && !deck.state.value.loading }
        full = true
        deck.setSkin(Skin.CHIPTUNE)
        waitFor("a falha") { deck.state.value.failed }
        assertFalse(deck.playing.value)

        full = false
        deck.toggle()
        waitFor("a música soando") { deck.state.value.song != null && deck.playing.value && loudness() > 0.001 }
    }

    private fun file(name: String, seconds: Double, mime: String): PhoneCue {
        val uri = Uri.parse("content://teste/$name")
        val n = (SeekingExtractor.RATE * seconds).toInt()
        val bytes = ByteBuffer.allocate(n * SeekingExtractor.FRAME_BYTES).order(ByteOrder.nativeOrder())
        repeat(n) { bytes.putFloat((0.3 * sin(2 * PI * 440 * it / SeekingExtractor.RATE)).toFloat()) }
        val format = MediaFormat.createAudioFormat(mime, SeekingExtractor.RATE, 1)
            .apply { setLong(MediaFormat.KEY_DURATION, (seconds * 1e6).toLong()) }
        ShadowMediaExtractor.addTrack(DataSource.toDataSource(app, uri, null), format, bytes.array())
        return PhoneCue(uri.toString(), name, "", seconds)
    }

    private fun codec(mime: String, before: () -> Unit = {}) =
        ShadowMediaCodec.addDecoder(mime, ShadowMediaCodec.CodecConfig(8192, 8192) { input, output -> before(); output.put(input) })

    @Test
    fun `um arquivo lento que ficou para tras nao corta o que esta tocando`() {
        val gate = CountDownLatch(1)
        // O arquivo entra duas vezes no decodificador: primeiro para medir o volume, depois para tocar. A corrida é com a segunda.
        val entered = CountDownLatch(2)
        codec("audio/lento") {
            entered.countDown()
            gate.await(30, TimeUnit.SECONDS)
        }
        codec("audio/bom")
        files.open(listOf(file("a", 5.0, "audio/lento"), file("b", 5.0, "audio/bom"), file("c", 60.0, "audio/bom")), 0)
        waitFor("o primeiro no decodificador") { entered.count == 0L }
        files.next()
        files.next()
        waitFor("o terceiro soando") { files.state.value.cue?.title == "c" && !files.state.value.loading && loudness() > 0.01 }

        gate.countDown()
        val before = files.position()
        waitFor("mais dois segundos do terceiro") { files.position() > before + 2 }
        waitFor("o terceiro ainda soando") { loudness() > 0.01 }
        assertTrue(files.playing.value)
    }

    @Test
    fun `ao trocar de arquivo o anterior se cala na hora`() {
        codec("audio/bom")
        files.open(listOf(file("a", 20.0, "audio/bom"), file("b", 20.0, "audio/bom")), 0)
        waitFor("o primeiro soando") { !files.state.value.loading && loudness() > 0.01 }
        files.next()
        // O relógio da tela está parado: vale só o que mudou no próprio toque.
        hub.engine.render(4_800)
        val left = loudness()
        assertTrue(left < 0.001, "o anterior ainda soa: $left")
        waitFor("o segundo soando") { files.state.value.cue?.title == "b" && !files.state.value.loading && loudness() > 0.01 }
    }

    @Test
    fun `tocar depois da falha abre o arquivo outra vez`() {
        val lost = PhoneCue("content://teste/volta", "volta", "", 3.0)
        files.open(listOf(lost), 0)
        waitFor("a falha") { files.state.value.failed }
        assertFalse(files.playing.value)

        codec("audio/bom")
        file("volta", 20.0, "audio/bom")
        files.toggle()
        waitFor("o arquivo soando") { files.playing.value && !files.state.value.failed && loudness() > 0.01 }
    }

    @Test
    fun `o desenho de um arquivo que falhou e tentado de novo`() {
        val uri = "content://teste/cartao"
        val drawn = mutableListOf<FileSketch?>()
        scope.launch { drawn += phone.sketch(uri) }
        waitFor("a falha") { drawn.size == 1 }
        assertNull(drawn[0])

        // O cartão voltou.
        codec("audio/bom")
        file("cartao", 2.0, "audio/bom")
        scope.launch { drawn += phone.sketch(uri) }
        waitFor("o desenho") { drawn.size == 2 }
        assertTrue(drawn[1] != null, "a falha ficou guardada")
    }

    @Test
    fun `um arquivo sem som dentro vira falha com motivo`() {
        codec("audio/vazio")
        files.open(listOf(file("vazio", 0.0, "audio/vazio")), 0)
        waitFor("a falha") { files.state.value.failed }
        assertTrue(files.state.value.empty)
        assertFalse(files.playing.value)
        assertFalse(files.state.value.loading)
    }

    @Test
    fun `tirar da lista o arquivo que toca para o som e deixa o seguinte pronto`() {
        codec("audio/bom")
        val (a, b, c) = listOf("a", "b", "c").map { file(it, 20.0, "audio/bom") }
        files.open(listOf(a, b, c), 1)
        waitFor("o segundo soando") { files.state.value.cue?.title == "b" && loudness() > 0.01 }
        files.renew(listOf(b, c))
        assertTrue(files.playing.value, "sair outro não interrompe nada")
        assertEquals("b", files.state.value.cue?.title)

        files.renew(listOf(c))
        assertFalse(files.playing.value)
        waitFor("o seguinte pronto") { files.state.value.let { it.cue?.title == "c" && !it.loading } }
        assertFalse(files.playing.value)
        files.renew(emptyList())
        assertNull(files.state.value.cue)
        assertNull(files.now.value)
    }

    @Test
    fun `o arquivo da ultima vez abre parado no mesmo ponto e segue dali`() {
        codec("audio/bom")
        files.open(listOf(file("a", 20.0, "audio/bom")), 0, play = false, seconds = 12.0)
        waitFor("o arquivo pronto") { files.state.value.let { it.cue?.title == "a" && !it.loading } }
        assertFalse(files.playing.value)
        assertEquals(12.0, files.position())
        assertTrue(loudness() < 0.001)
        files.toggle()
        val before = hub.engine.frames
        waitFor("o arquivo andando") { files.position() > 13 }
        val played = (hub.engine.frames - before) / 48_000.0
        assertTrue(played < 3, "tocou $played s até chegar aos 13 s: não começou dos 12 s")
    }

    @Test
    fun `repetindo o mesmo arquivo, ele recomeca sozinho`() {
        codec("audio/bom")
        files.setOrder(PlayOrder.SAME)
        files.open(listOf(file("a", 2.0, "audio/bom")), 0)
        waitFor("perto do fim") { files.position() > 1.5 }
        waitFor("a volta") { files.position() < 1 }
        waitFor("soando de novo") { files.playing.value && loudness() > 0.01 }
        waitFor("a segunda volta") { files.position() > 1.5 }
    }

    @Test
    fun `a fila anda um arquivo por vez, mesmo se o anterior demora a fechar`() {
        SeekingExtractor.slowToClose = 300
        codec("audio/bom")
        files.open(listOf(file("a", 1.0, "audio/bom"), file("b", 20.0, "audio/bom"), file("c", 20.0, "audio/bom")), 0)
        waitFor("o seguinte soando") { files.state.value.let { it.cue?.title != "a" && !it.loading } && loudness() > 0.01 }
        assertEquals("b", files.state.value.cue?.title)
    }

    @Test
    fun `a fila pula o arquivo que sumiu`() {
        codec("audio/bom")
        files.open(
            listOf(file("a", 1.0, "audio/bom"), PhoneCue("content://teste/sumiu", "sumiu", "", 3.0), file("c", 20.0, "audio/bom")), 0,
        )
        waitFor("chegar no terceiro") { files.state.value.cue?.title == "c" && loudness() > 0.01 }
        assertEquals("sumiu", files.state.value.skipped?.title)
    }
}
