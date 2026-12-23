package app.ressoa.playback

import android.app.Application
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.SongPhase
import app.ressoa.engine.SoundBank
import app.ressoa.shots.MuteOutput
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.ModeChange
import app.ressoa.theory.vary.Variation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SongDeckTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    private val hub = SoundHub(app, scope, SoundBank({ error("sem gravações") }), ::MuteOutput)
    private val prepared = mutableListOf<String>()
    private val deck = SongDeck(hub, scope, { prepared += it.id }, { 60.0 })
    private val bar = Song.PPQ * 4

    /** Dois compassos a 120 BPM: quatro segundos. */
    private fun song(id: String, bars: Int = 2) = Song(
        id = id, title = "Música $id", composer = "Alguém", lengthTicks = bar * bars,
        tracks = listOf(
            Track(Role.MELODY, "lead-soft", List(bars * 4) { Note(it * 480, 400, 60 + it % 5, 90) }),
            Track(Role.HARMONY, "organ", List(bars) { Note(it * bar, bar - 40, 48, 70) }),
            Track(Role.BASS, "bass-round", List(bars) { Note(it * bar, bar - 40, 36, 90) }),
        ),
    )

    private fun cue(id: String) = song(id).let { Cue(id, it.title, it.composer) { it } }

    @After
    fun fecha() {
        scope.cancel()
        hub.engine.close()
    }

    /** Espera o que roda em outras threads e deixa [seconds] de música passarem. */
    private fun pass(seconds: Double = 0.0) {
        repeat(if (seconds == 0.0) 1 else (seconds / 0.1).toInt()) {
            if (seconds > 0) hub.engine.render(4_800)
            idle(100)
        }
    }

    private fun idle(millis: Long) = shadowOf(app.mainLooper).idleFor(Duration.ofMillis(millis))

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
    }

    private fun ready(id: String) = waitFor("$id pronta") { deck.state.value.let { it.cue?.id == id && !it.loading && it.song != null } }

    @Test
    fun `abre, prepara, toca e passa para a proxima sozinha`() {
        val started = mutableListOf<String>()
        deck.onStarted = { started += it.id }
        deck.open(listOf(cue("a"), cue("b")), 0)
        assertTrue(deck.playing.value, "o pedido aparece antes do som")
        ready("a")
        assertEquals(listOf("a"), prepared)
        assertEquals("Música a", deck.now.value?.title)
        assertEquals(4.0, deck.now.value!!.seconds!!, 0.01)
        assertTrue(deck.now.value!!.canSkip)
        pass(1.0)
        assertEquals(1.0, deck.position(), 0.1)
        pass(4.5)
        ready("b")
        assertTrue(deck.playing.value)
        pass(6.0)
        assertFalse(deck.playing.value, "a fila acabou")
        assertEquals("b", deck.state.value.cue?.id)
        assertEquals(listOf("a", "b"), started)
        // Tocar de novo depois do fim volta ao começo.
        deck.toggle()
        pass(0.5)
        assertEquals(0.5, deck.position(), 0.1)
    }

    @Test
    fun `trocar a roupagem, variar ou editar continua do mesmo ponto, com o mesmo trecho e as mesmas camadas`() {
        deck.open(listOf(song("a", bars = 8)).map { s -> Cue(s.id, s.title, s.composer) { s } }, 0)
        ready("a")
        pass(5.0)
        hub.engine.song.setLoop(bar * 2, bar * 4)
        deck.setLayer(Layer.BASS, false)
        val before = deck.position()
        deck.setSkin(Skin.CHIPTUNE)
        waitFor("roupa nova") { deck.state.value.let { !it.loading && it.song?.tracks != it.original?.tracks } }
        pass(0.1)
        assertEquals(before, deck.position(), 0.3)
        assertTrue(deck.playing.value)
        assertEquals(bar * 2 until bar * 4, hub.engine.song.state.value.loop)
        val song = deck.state.value.song!!
        assertEquals(song.tracks.indices.filter { Layer.of(song.tracks[it].role) == Layer.BASS }.toSet(), hub.engine.song.state.value.mutedTracks)

        val dressed = deck.state.value.song
        deck.setVariation(Variation(mode = ModeChange.MINOR))
        waitFor("variação") { deck.state.value.let { !it.loading && it.song != dressed } }
        deck.setVariation(null)
        waitFor("original de volta") { deck.state.value.let { !it.loading && it.variation == null && it.song == dressed } }
        deck.replace(deck.state.value.original!!.copy(title = "Outra"))
        waitFor("editada") { deck.state.value.let { !it.loading && it.original?.title == "Outra" } }
        assertEquals(before, deck.position(), 1.0)
    }

    @Test
    fun `so um som por vez, e a ligacao pausa e devolve`() {
        val audio = shadowOf(app.getSystemService(AudioManager::class.java))
        deck.open(listOf(cue("a")), 0)
        ready("a")
        hub.playTone(true)
        assertFalse(deck.playing.value)
        assertTrue(hub.tonePlaying.value)
        deck.toggle()
        assertFalse(hub.tonePlaying.value)
        assertTrue(deck.playing.value)

        val focus = assertNotNull(audio.lastAudioFocusRequest?.listener)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(deck.playing.value)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(deck.playing.value, "a ligação acabou: volta")
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        hub.pause(deck)
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(deck.playing.value, "a pessoa pausou durante a ligação: não volta sozinho")
        focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS)
        deck.toggle()
        assertTrue(deck.playing.value, "tocar de novo pede o foco outra vez")
    }

    @Test
    fun `o sono abaixa devagar, para e devolve o volume`() {
        deck.open(listOf(cue("a")), 0)
        ready("a")
        deck.setOrder(PlayOrder.SAME)
        hub.sleepIn(1)
        assertNotNull(hub.sleepAt.value)
        idle(59_000)
        assertTrue(deck.playing.value)
        idle(20_000)
        assertFalse(deck.playing.value)
        assertEquals(null, hub.sleepAt.value)
        deck.toggle()
        pass(0.5)
        assertTrue(hub.engine.render(4_800).any { it > 0.01f }, "o volume não voltou")
    }

    @Test
    fun `musica que nao abre avisa e para`() {
        deck.open(listOf(Cue("x", "Quebrada", "") { error("arquivo ruim") }), 0)
        waitFor("falha") { deck.state.value.failed }
        assertFalse(deck.playing.value)
        assertEquals(SongPhase.STOPPED, hub.engine.song.state.value.phase)
    }
}
