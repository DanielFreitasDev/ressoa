package app.ressoa.playback

import android.app.Application
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.SongPhase
import app.ressoa.engine.SoundBank
import app.ressoa.shots.MuteOutput
import app.ressoa.shots.stopAll
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.ModeChange
import app.ressoa.theory.vary.Variation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SongDeckTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    private val hub = SoundHub(app, scope, SoundBank({ error("sem gravações") }), ::MuteOutput)
    private val prepared = mutableListOf<String>()
    private val tuned = mutableListOf<Int>()
    private val deck = SongDeck(hub, scope, { prepared += it.song.id; tuned += it.transpose }, { 60.0 })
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
        scope.stopAll()
        hub.engine.close()
    }

    /** Espera o que roda em outras threads e deixa [seconds] de música passarem. */
    private fun pass(seconds: Double = 0.0) {
        repeat(if (seconds == 0.0) 1 else (seconds / 0.1).toInt()) {
            if (seconds > 0) hub.engine.render(4_800)
            idle(100)
        }
    }

    /** Deixa a música andar até algo acontecer, no máximo [seconds]. */
    private fun passUntil(what: String, seconds: Double, condition: () -> Boolean) {
        repeat((seconds / 0.1).toInt()) { if (!condition()) pass(0.1) }
        assertTrue(condition(), "não aconteceu em $seconds s: $what")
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
        // Três segundos que faltam e, no máximo, mais três até o eco da última nota sumir.
        passUntil("a próxima da fila", 6.0) { deck.state.value.cue?.id == "b" }
        ready("b")
        assertTrue(deck.playing.value)
        passUntil("o fim da fila", 7.0) { !deck.playing.value }
        assertEquals("b", deck.state.value.cue?.id)
        assertEquals(listOf("a", "b"), started)
        // Tocar de novo depois do fim volta ao começo.
        deck.toggle()
        pass(0.5)
        assertEquals(0.5, deck.position(), 0.1)
    }

    @Test
    fun `mudar o tom abre as gravacoes do tom em que a pessoa parou`() {
        deck.open(listOf(cue("a")), 0)
        ready("a")
        // Quem procura o tom arrasta o botão: os do caminho não abrem nada.
        for (semitones in 1..5) {
            deck.setTranspose(semitones)
            idle(40)
        }
        idle(400)
        assertEquals(listOf(0, 5), tuned)
        // A roupagem nova chega no tom em que a música está.
        deck.setSkin(Skin.CHIPTUNE)
        waitFor("a roupagem") { tuned.size == 3 }
        assertEquals(5, tuned.last())
    }

    @Test
    fun `cada roupagem toca no volume medido para ela`() {
        val song = song("a", bars = 4)
        deck.open(listOf(Cue(song.id, song.title, song.composer, { if (it == Skin.CHIPTUNE) -9f else -3f }) { song }), 0)
        ready("a")
        assertEquals(-3f, deck.state.value.song!!.master.gainDb)
        deck.setSkin(Skin.CHIPTUNE)
        waitFor("a roupagem") { deck.state.value.let { !it.loading && it.song!!.master.gainDb == -9f } }
    }

    @Test
    fun `a musica sai do tocador como se ouve`() {
        val drums = Track(Role.DRUMS, "drums-acoustic", List(16) { Note(it * 480, 100, 36, 90) })
        val song = song("a", bars = 4).let { it.copy(tracks = it.tracks + drums) }
        deck.open(listOf(Cue(song.id, song.title, song.composer) { song }), 0)
        ready("a")
        assertEquals(Changes(), deck.heard(song).changes)
        assertEquals(song, deck.heard(song).song)

        deck.setSpeed(0.8)
        deck.setTranspose(2)
        deck.setLayer(Layer.BASS, false)
        pass(0.1)
        val shown = song.copy(title = "Outro nome", tracks = song.tracks.filter { it.role != Role.BASS })
        val heard = deck.heard(shown)
        assertEquals(Changes(speed = 0.8, semitones = 2, silent = setOf(Layer.BASS)), heard.changes)
        assertEquals("Outro nome", heard.song.title)
        assertEquals(song.seconds / 0.8, heard.song.seconds, 0.01)
        assertEquals(song.tracks[0].notes.map { it.pitch + 2 }, heard.song.track(Role.MELODY)!!.notes.map { it.pitch })
        assertEquals(drums.notes, heard.song.track(Role.DRUMS)!!.notes, "a bateria não tem tom")
        val alone = Heard(song.copy(tracks = song.tracks.filter { it.role == Role.MELODY }), Changes()).leveled().song
        assertTrue(alone.master.gainDb > Heard(song, Changes()).leveled().song.master.gainDb + 1, "a melodia sozinha saiu fraca")

        deck.setSkin(Skin.CHIPTUNE)
        waitFor("a roupagem") { deck.state.value.let { !it.loading && it.song?.tracks != it.original?.tracks } }
        assertEquals(Skin.CHIPTUNE, deck.heard(deck.state.value.song!!).changes.skin)
        // A lista compartilha a original, e outra música não tem nada com o que está tocando.
        assertEquals(Changes(), deck.heard(song).changes)
        assertEquals(Changes(), deck.heard(song("b")).changes)
    }

    @Test
    fun `trocar a roupagem, variar ou editar continua do mesmo ponto, com o mesmo trecho e as mesmas camadas`() {
        deck.open(listOf(song("a", bars = 8)).map { s -> Cue(s.id, s.title, s.composer) { s } }, 0)
        ready("a")
        pass(5.0)
        deck.setLoop(bar * 2, bar * 4)
        deck.setLayer(Layer.BASS, false)
        val before = deck.position()
        deck.setSkin(Skin.CHIPTUNE)
        waitFor("roupa nova") { deck.state.value.let { !it.loading && it.song?.tracks != it.original?.tracks } }
        pass(0.1)
        assertEquals(before, deck.position(), 0.3)
        assertTrue(deck.playing.value)
        assertEquals(bar * 2 until bar * 4, hub.engine.song.state.value.loop)
        val song = deck.state.value.song!!
        assertEquals(
            song.tracks.indices.filter { Layer.of(song.tracks[it].role) == Layer.BASS }.toSet(),
            hub.engine.song.state.value.mutedTracks,
        )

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
    fun `calar faixas uma a uma vale ate abrir outra musica, e a copia editada toma o lugar da original`() {
        deck.open(song("a", bars = 8))
        ready("a")
        pass(3.0)
        deck.setSilentTracks(setOf(1, 2))
        assertEquals(setOf(1, 2), hub.engine.song.state.value.mutedTracks)
        val before = deck.position()
        deck.replace(song("copia", bars = 8))
        ready("copia")
        assertEquals(before, deck.position(), 0.3)
        assertTrue(deck.playing.value)
        assertEquals(setOf(1, 2), hub.engine.song.state.value.mutedTracks)
        assertEquals("Música copia", deck.now.value?.title)
        deck.setSilentTracks(emptySet())
        assertEquals(emptySet(), hub.engine.song.state.value.mutedTracks)
        deck.setSilentTracks(setOf(0))
        deck.open(song("b"))
        ready("b")
        assertEquals(emptySet(), hub.engine.song.state.value.mutedTracks)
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
    fun `dois tocadores dividem o motor, e cada musica volta de onde estava e do jeito que estava`() {
        val other = SongDeck(hub, scope, {}, { 60.0 })
        deck.open(song("a", bars = 8))
        ready("a")
        deck.setSpeed(0.5)
        deck.setTranspose(3)
        deck.setLoop(0, bar * 4)
        deck.setLayer(Layer.BASS, false)
        pass(4.0)
        val place = deck.position()
        assertEquals(2.0, place, 0.2)

        // Abrir sem tocar deixa a outra música em paz.
        other.open(song("b", bars = 8), play = false)
        waitFor("b pronta") { other.state.value.let { !it.loading && it.song != null } }
        other.seek(6.0)
        pass(0.5)
        assertTrue(deck.playing.value)
        assertEquals("a", hub.engine.song.state.value.song?.id)
        assertEquals(6.0, other.position(), 0.01)

        other.toggle()
        assertFalse(deck.playing.value)
        assertEquals("b", hub.engine.song.state.value.song?.id)
        assertEquals(1.0, other.transport.value.speed)
        assertEquals(0, hub.engine.song.state.value.transpose)
        pass(1.0)
        assertEquals(7.0, other.position(), 0.15)
        val left = deck.position()
        assertEquals(0.5, deck.transport.value.speed)
        deck.setSpeed(2.0)
        assertEquals(1.0, hub.engine.song.state.value.speed, "mexer em uma não muda a outra")

        deck.toggle()
        assertFalse(other.playing.value)
        val engine = hub.engine.song.state.value
        assertEquals("a", engine.song?.id)
        assertEquals(2.0, engine.speed)
        assertEquals(3, engine.transpose)
        assertEquals(0 until bar * 4, engine.loop)
        assertEquals(1, engine.mutedTracks.size)
        pass(0.5)
        assertEquals(left + 1.0, deck.position(), 0.2)
        assertEquals(7.0, other.position(), 0.15)
    }

    @Test
    fun `a musica da ultima vez abre parada no mesmo ponto e segue dali`() {
        deck.setSkin(Skin.CHIPTUNE)
        deck.setSpeed(0.5)
        deck.open(listOf(song("a", bars = 8)).map { s -> Cue(s.id, s.title, s.composer) { s } }, 0, play = false, tick = bar * 3.0)
        ready("a")
        assertFalse(deck.playing.value)
        assertEquals(6.0, deck.position(), 0.01)
        assertEquals(0f, hub.engine.render(4_800).maxOf(::abs))

        deck.toggle()
        pass(1.0)
        assertEquals(6.5, deck.position(), 0.15)
        assertEquals(0.5, deck.transport.value.speed)
        assertEquals(Skin.CHIPTUNE, deck.state.value.skin)
        deck.next()
        ready("a")
        pass(0.1)
        assertTrue(deck.position() < 0.5, "a próxima começa do começo")
    }

    @Test
    fun `com a musica parada, soltar o drop comeca nele`() {
        val sections = listOf(SectionMark(0, SectionKind.INTRO), SectionMark(bar, SectionKind.DROP), SectionMark(bar * 2, SectionKind.OUTRO))
        val club = song("pista", bars = 3).copy(sections = sections)
        deck.jumpToDrop()
        assertFalse(deck.playing.value, "sem música não há o que soltar")

        // Recém-aberta, antes de o motor recebê-la.
        deck.open(club, play = false)
        ready("pista")
        deck.jumpToDrop()
        assertTrue(deck.playing.value)
        pass(0.2)
        assertEquals(2.1, deck.position(), 0.2)

        // Em pausa depois do último drop, e repetindo um trecho longe dele: volta ao primeiro e larga o trecho.
        deck.seek(4.5)
        deck.setLoop(bar * 2, bar * 3)
        pass(0.2)
        hub.pause(deck)
        pass(0.5)
        deck.jumpToDrop()
        pass(0.2)
        assertTrue(deck.playing.value)
        assertEquals(2.1, deck.position(), 0.2)
        assertEquals(null, deck.transport.value.loop)
    }

    @Test
    fun `o ponto novo da caixinha muda o baixo de oitava, e so no Treme-caixa`() {
        var spot = 60.0
        val shaker = SongDeck(hub, scope, {}, { spot })
        fun bass() = shaker.state.value.song!!.tracks.filter { Layer.BASS == Layer.of(it.role) }.flatMap { it.notes }.maxOf { it.pitch }
        shaker.open(song("a", bars = 8))
        waitFor("a música") { shaker.state.value.let { !it.loading && it.song != null } }
        val plain = shaker.state.value.song
        spot = 120.0
        shaker.respot()
        assertFalse(shaker.state.value.loading)
        assertSame(plain, shaker.state.value.song)

        spot = 60.0
        shaker.setSkin(Skin.SPEAKER_SHAKER)
        waitFor("o Treme-caixa") { shaker.state.value.let { !it.loading && it.song !== plain } }
        val dressed = shaker.state.value.song
        val low = bass()
        pass(1.0)
        spot = 120.0
        shaker.respot()
        waitFor("a oitava nova") { shaker.state.value.let { !it.loading && it.song !== dressed } }
        assertEquals(low + 12, bass())
        assertTrue(shaker.playing.value)
        assertTrue(shaker.position() > 0.5, "a música seguiu do mesmo ponto")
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

    /** Quanto a música soa, em meio segundo. */
    private fun loudness(): Double = hub.engine.render(24_000).let { out -> sqrt(out.sumOf { it.toDouble() * it } / out.size) }

    @Test
    fun `mudar o volume soa na hora, sem parar nem recarregar, e vale depois de outro tocador usar o motor`() {
        deck.open(song("a", bars = 16))
        ready("a")
        pass(1.0)
        val full = loudness()
        val compiled = deck.state.value.compiled
        fun Song.at(db: Float) = copy(tracks = tracks.map { it.copy(sound = it.sound.copy(gainDb = db)) })
        val before = deck.state.value.original!!
        deck.remix(before.at(-40f))
        assertFalse(deck.state.value.loading)
        assertSame(compiled, deck.state.value.compiled)
        loudness()
        val low = loudness()
        assertTrue(low < full / 8, "baixou de $full para $low")
        assertTrue(deck.playing.value)

        val other = SongDeck(hub, scope, {}, { 60.0 })
        other.open(song("b"))
        waitFor("a outra") { !other.state.value.loading }
        pass(0.3)
        deck.toggle()
        pass(1.0)
        assertTrue(loudness() < full / 8, "o motor voltou com o volume antigo")
    }

    @Test
    fun `a versao nova leva o nome dela para a fila e para a tela bloqueada`() {
        deck.open(song("a"))
        ready("a")
        deck.replace(song("nova"))
        waitFor("trocar") { deck.state.value.let { !it.loading && it.song?.id == "nova" } }
        assertEquals("nova", deck.state.value.cue?.id)
        assertEquals("Música nova", deck.now.value?.title)
    }

    /** Segura as threads que preparam a música: sem isso, uma curta às vezes fica pronta antes de [act] mexer nela. */
    private fun whilePreparing(act: () -> Unit) {
        val threads = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val held = CountDownLatch(threads)
        val go = CountDownLatch(1)
        repeat(threads) {
            CoroutineScope(Dispatchers.Default).launch {
                held.countDown()
                go.await(30, TimeUnit.SECONDS)
            }
        }
        try {
            assertTrue(held.await(30, TimeUnit.SECONDS), "as threads não ficaram ocupadas")
            act()
        } finally {
            go.countDown()
        }
    }

    @Test
    fun `o volume mexido enquanto a musica prepara entra junto com ela`() {
        deck.open(song("a", bars = 8))
        ready("a")
        pass(0.5)
        loudness()
        val full = loudness()
        val quiet = song("a", bars = 8).let {
            it.copy(tracks = it.tracks.map { track -> track.copy(sound = track.sound.copy(gainDb = -40f)) })
        }
        whilePreparing {
            deck.replace(song("a", bars = 8))
            assertTrue(deck.state.value.loading)
            deck.remix(quiet)
        }
        ready("a")
        assertEquals(-40f, deck.state.value.song!!.tracks[0].sound.gainDb)
        assertEquals(-40f, deck.state.value.original!!.tracks[0].sound.gainDb)
        pass(0.5)
        loudness()
        val low = loudness()
        assertTrue(low < full / 8, "tocou com o volume antigo: $low de $full")
    }

    @Test
    fun `trocar a roupagem antes de a musica abrir nao a comeca pelo meio`() {
        deck.open(song("a", bars = 8))
        ready("a")
        pass(6.0)
        assertTrue(deck.position() > 5)
        val started = mutableListOf<String>()
        deck.onStarted = { started += it.id }
        whilePreparing {
            deck.open(song("b", bars = 8))
            waitFor("a partitura") { deck.state.value.original?.id == "b" }
            deck.setSkin(Skin.CHIPTUNE)
        }
        ready("b")
        assertEquals(0.0, deck.position(), 0.2)
        assertEquals(Skin.CHIPTUNE, deck.state.value.skin)
        assertEquals(listOf("b"), started)
        pass(1.0)
        assertTrue(deck.position() in 0.5..1.5, "${deck.position()} s")
    }

    @Test
    fun `a tela bloqueada recebe a velocidade da musica`() {
        val session = SessionPlayer(hub, scope)
        deck.open(song("a", bars = 8))
        ready("a")
        assertEquals(1f, session.playbackParameters.speed)
        deck.setSpeed(1.5)
        pass(0.2)
        assertEquals(1.5f, session.playbackParameters.speed)
    }
}
