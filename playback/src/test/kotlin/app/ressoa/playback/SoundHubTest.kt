package app.ressoa.playback

import android.app.Application
import android.media.AudioManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.EngineOutput
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.SoundBank
import app.ressoa.shots.MuteOutput
import app.ressoa.shots.connectSpeaker
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SoundHubTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val audio = shadowOf(app.getSystemService(AudioManager::class.java))
    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    private val bank = SoundBank({ error("sem gravações") })
    private lateinit var output: Output

    /** Nasce no primeiro uso: a caixinha precisa estar ligada antes. */
    private val hub by lazy { SoundHub(app, scope, bank) { engine -> Output(MuteOutput(engine)).also { output = it } } }

    /** Uma saída que o Android pode tomar. Guarda em que modo cada abertura foi pedida, e quando fechou no relógio do app. */
    private class Output(private val real: MuteOutput) : EngineOutput by real {
        val modes = mutableListOf<Boolean>()
        var lost = false
        var stoppedAt = 0L
        override val running get() = real.running && !lost

        override fun start(live: Boolean): Boolean {
            if (modes.lastOrNull() != live) modes += live
            return !lost && real.start(live)
        }

        override fun stop() {
            stoppedAt = SystemClock.uptimeMillis()
            real.stop()
        }
    }

    /** Uma música em uma sala grande e com muito eco: a cauda dela demora a acabar. */
    private fun echoing(bars: Int = 4) = Song(
        id = "eco", title = "Eco", composer = "", lengthTicks = Song.PPQ * 4 * bars,
        tracks = listOf(
            Track(
                Role.MELODY, "lead-soft", List(bars * 4) { Note(it * Song.PPQ, 400, 60 + it % 5, 90) },
                sound = TrackSound(reverb = 0.8f, delay = 0.6f),
            ),
        ),
        master = MasterSound(reverbSize = 0.9f, delayFeedback = 0.7f),
    )

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper(10, TimeUnit.MILLISECONDS)
        }
    }

    @After
    fun fecha() {
        scope.cancel()
        hub.engine.close()
    }

    /** A nota mais forte que se ouve em meio segundo. */
    private fun peak() = hub.engine.render(24_000).maxOf(::abs)

    /** A saída do app fecha alguns segundos depois do silêncio. */
    private fun quiet(seconds: Int) = repeat(seconds) {
        hub.engine.render(48_000)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }

    @Test
    fun `na ligacao a nota nao soa, e volta a soar quando ela acaba`() {
        bank.assign(hub.engine, LiveNotes.FIRST_CHANNEL, Role.HARMONY, "organ")
        hub.note(60f)
        assertTrue(peak() > 0f)
        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        quiet(3)
        assertEquals(LiveNotes.NONE, hub.note(60f))
        assertEquals(0f, peak(), SILENCE, "nada pode soar durante a ligação")
        hub.engine.live.release(LiveNotes.NONE)
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertNotEquals(LiveNotes.NONE, hub.note(60f))
        assertTrue(peak() > 0f)
    }

    @Test
    fun `depois de uma ligacao longa o som volta`() {
        hub.playTone(true)
        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(hub.tonePlaying.value)
        quiet(40)
        // Devolver a vez no meio da ligação faria o Android não avisar quando ela acaba.
        assertNull(audio.lastAbandonedAudioFocusRequest)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(hub.tonePlaying.value)
    }

    @Test
    fun `quem pausou na ligacao continua em silencio, e a vez e devolvida`() {
        hub.playTone(true)
        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        hub.playTone(false)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(hub.tonePlaying.value)
        quiet(12)
        assertNotNull(audio.lastAbandonedAudioFocusRequest)
    }

    @Test
    fun `na ligacao o som espera, e deixa de esperar quando a pessoa pausa`() {
        hub.playTone(true)
        assertFalse(hub.waiting.value)
        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertTrue(hub.waiting.value)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(hub.waiting.value)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        hub.playTone(false)
        assertFalse(hub.waiting.value)
    }

    /** Um som cuja tela fechou, ou que não se retoma no meio. */
    private class Finished(override var canPlay: Boolean = false) : SoundSource {
        override val playing = MutableStateFlow(false)
        override val now = MutableStateFlow<NowPlaying?>(null)

        override fun onPlay() {
            playing.value = true
        }

        override fun onPause() {
            playing.value = false
        }
    }

    @Test
    fun `um som que nao pode tocar nao cala o outro app`() {
        val source = Finished()
        hub.play(source)
        assertFalse(source.playing.value)
        assertNull(audio.lastAudioFocusRequest)
    }

    @Test
    fun `um som que nao se retoma devolve a vez depois da ligacao`() {
        val source = Finished(canPlay = true)
        hub.play(source)
        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        source.canPlay = false
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(hub.waiting.value)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(source.playing.value)
        quiet(12)
        assertNotNull(audio.lastAbandonedAudioFocusRequest)
    }

    @Test
    fun `a saida dos instrumentos fecha com o app fora da tela e abre na volta`() {
        hub.warmUp()
        waitFor("a saída") { output.running }
        quiet(12)
        assertTrue(output.running, "com a tela aberta, a primeira nota não espera")
        hub.eco = true
        quiet(12)
        waitFor("a saída fechar") { !output.running }
        hub.eco = false
        waitFor("a saída de volta") { output.running }
    }

    @Test
    fun `com o app fora da tela, um tom longo passa para a saida que gasta menos e volta`() {
        hub.playTone(true)
        waitFor("a saída") { output.running }
        hub.eco = true
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertEquals(listOf(true), output.modes, "uma espiada em outro app não pode cortar o som")
        waitFor("a saída econômica") { output.modes == listOf(true, false) }
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertTrue(peak() > 0.01f, "o tom voltou depois da troca")
        hub.eco = false
        waitFor("a saída rápida") { output.modes == listOf(true, false, true) }
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertTrue(peak() > 0.01f, "o tom voltou depois da segunda troca")
    }

    @Test
    fun `a saida que o Android tomou para de fingir que toca`() {
        hub.playTone(true)
        waitFor("a saída") { output.running }
        output.lost = true
        waitFor("a tela parar") { !hub.tonePlaying.value }
        // A caixinha voltou: o próximo toque soa.
        output.lost = false
        hub.playTone(true)
        waitFor("a saída de novo") { output.running && hub.tonePlaying.value }
    }

    @Test
    fun `repetindo a mesma musica com o app fora da tela, a saida muda na virada`() {
        val song = Song(
            id = "a", title = "a", composer = "", lengthTicks = Song.PPQ * 8,
            tracks = listOf(Track(Role.MELODY, "lead-soft", List(8) { Note(it * Song.PPQ, 400, 60 + it % 5, 90) })),
        )
        val deck = SongDeck(hub, scope, {}, { 60.0 })
        deck.setOrder(PlayOrder.SAME)
        deck.open(song)
        waitFor("a música") { deck.playing.value && !deck.state.value.loading && output.running }
        hub.eco = true
        repeat(20) { play(0.1) }
        assertEquals(listOf(true), output.modes, "no meio da música a troca cortaria o som")
        assertTrue(deck.position() > 1.5)
        // Mais dois segundos de música, e o fim da última nota.
        waitFor("a saída econômica") { play(0.1); output.modes == listOf(true, false) }
        repeat(5) { play(0.1) }
        assertTrue(deck.playing.value)
        assertTrue(deck.position() < 2, "a música recomeçou, e está em ${deck.position()} s")
        assertTrue(peak() > 0.01f)
    }

    /** Deixa [seconds] de som e de relógio passarem. */
    private fun play(seconds: Double) {
        hub.engine.render((seconds * 48_000).toInt())
        ShadowLooper.idleMainLooper((seconds * 1000).toLong(), TimeUnit.MILLISECONDS)
    }

    @Test
    fun `a musica da ultima vez fica a mao dos controles, mas nao toma o lugar do que ja tocou`() {
        val last = Finished(canPlay = true)
        hub.offer(last)
        assertEquals(last, hub.current.value)
        assertFalse(last.playing.value)
        assertNull(audio.lastAudioFocusRequest, "oferecer não cala o outro app")
        hub.offer(Finished(canPlay = true))
        assertEquals(last, hub.current.value)
    }

    @Test
    fun `na caixinha sem fio a saida fecha logo depois da pausa, ate com o teclado a vista`() {
        connectSpeaker(app, "JBL Go 4")
        hub.warmUp()
        val deck = SongDeck(hub, scope, {}, { 60.0 })
        deck.open(echoing())
        waitFor("a música") { deck.playing.value && !deck.state.value.loading && output.running }
        repeat(20) { play(0.1) }
        val paused = SystemClock.uptimeMillis()
        hub.pause(deck)
        waitFor("a saída fechar") { play(0.1); !output.running }
        // Até lá, o Android diz à caixinha que a música toca, e o botão dela pediria outra pausa.
        assertTrue(output.stoppedAt - paused < 2_000, "fechou só ${output.stoppedAt - paused} ms depois da pausa")
        assertNotEquals(LiveNotes.NONE, hub.note(60f))
        waitFor("a saída de volta") { output.running }
        assertTrue(peak() > 0f)
    }

    @Test
    fun `na caixinha sem fio a tela de tocar com o dedo segura a saida por meio minuto`() {
        connectSpeaker(app, "JBL Go 4")
        hub.warmUp()
        waitFor("a saída") { output.running }
        repeat(2) {
            quiet(25)
            assertTrue(output.running, "a nota seguinte sairia atrasada")
            hub.engine.live.release(hub.note(60f))
        }
        quiet(40)
        waitFor("a saída fechar") { !output.running }
        // Quem a abre de novo com uma nota também não a deixa aberta para sempre.
        hub.engine.live.release(hub.note(60f))
        waitFor("a saída de volta") { output.running }
        quiet(40)
        waitFor("a saída fechar outra vez") { !output.running }
    }

    /** Uma música com muito eco, no instante em que o tempo de dormir a pausa. */
    private fun asleep(): SongDeck {
        val deck = SongDeck(hub, scope, {}, { 60.0 })
        deck.setOrder(PlayOrder.SAME)
        deck.open(echoing(bars = 64))
        waitFor("a música") { deck.playing.value && !deck.state.value.loading && output.running }
        hub.sleepIn(1)
        repeat(300) { play(0.2) }
        assertTrue(peak() > 0.01f, "o sono ainda não começou")
        waitFor("o fim do sono") { play(0.1); !deck.playing.value }
        return deck
    }

    @Test
    fun `depois do sono nem o resto do eco volta`() {
        asleep()
        val left = List(30) { hub.engine.render(4_800).maxOf(::abs).also { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS) } }
        left.zipWithNext { before, after -> assertTrue(after < before * 1.1f + 1e-5f, "o som voltou: $left") }
    }

    @Test
    fun `quem manda tocar logo depois do sono ouve na hora`() {
        hub.play(asleep())
        play(0.1)
        assertTrue(peak() > 0.01f, "a música voltou muda")
    }

    private companion object {
        /** −120 dB. A cauda dos filtros do motor nunca chega ao zero exato. */
        const val SILENCE = 1e-6f
    }
}
