package app.ressoa.feature.notes

import android.app.Application
import android.media.AudioManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.SongOrigin
import app.ressoa.design.RessoaTheme
import app.ressoa.engine.EventKind
import app.ressoa.engine.EventReader
import app.ressoa.engine.SoundBank
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.ToneTimbre
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import kotlinx.coroutines.flow.first
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bateria, sugestões, gravação e o que a tela lembra. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-hdpi")
class PlayingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = Bench()
    private val state = bench.state
    private var sent: String? = null

    @Before
    fun abre() {
        state.choose("organ")
        compose.setContent { RessoaTheme { bench.Screen(onToCreate = { sent = it }) } }
        compose.waitForIdle()
        bench.waitFor("o timbre") { !state.loading }
        bench.quiet()
    }

    /** Deixa o relógio dos toques andar. */
    private fun pass(millis: Long) = ShadowLooper.idleMainLooper(millis, java.util.concurrent.TimeUnit.MILLISECONDS)

    private fun play(midi: Int, millis: Long, gap: Long = 0, force: Float = 0.8f) {
        state.hand.press(1, midi, force)
        pass(millis - gap)
        state.hand.lift(1)
        pass(gap)
    }

    // ---- bateria ----

    @Test
    fun `todo conjunto tem doze pecas diferentes e todas soam`() {
        for (kit in Kit.entries) assertEquals(12, pieces(kit).toSet().size, kit.id)
        state.show(NotesTab.DRUMS)
        for (kit in Kit.entries - SoundBank.RECORDED) {
            state.choose(kit.id)
            pieces(kit).forEachIndexed { i, drum ->
                bench.quiet()
                state.hit(i.toLong(), drum, 0.9f)
                assertTrue(bench.hear(0.15).db() > -50, "${kit.id} ${drum.pt}")
                state.beats.lift(i.toLong())
            }
        }
    }

    @Test
    fun `dois dedos batem duas pecas e segurar faz a rajada no andamento`() {
        state.choose("organ")
        compose.onNodeWithText("Bateria").performClick()
        compose.waitForIdle()
        state.choose(Kit.TR808.id)
        state.pace(120)
        state.rollBy(4)
        val before = state.hits
        val snare = compose.onNodeWithContentDescription("Caixa").fetchSemanticsNode().boundsInRoot
        val kick = compose.onNodeWithContentDescription("Bumbo").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription("Bumbo").performTouchInput { down(0, center); down(1, snare.center - kick.topLeft) }
        assertEquals(before + 2, state.hits)
        compose.onNodeWithContentDescription("Bumbo").performTouchInput { up(0) }
        // A 120, quatro por tempo são oito batidas por segundo.
        bench.live(1040)
        val rolled = state.hits - before - 2
        assertTrue(rolled in 7..8, "$rolled batidas da rajada em um segundo")
        compose.onNodeWithContentDescription("Bumbo").performTouchInput { up(1) }
        val after = state.hits
        bench.live(1000)
        assertEquals(after, state.hits, "soltar para a rajada")
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    /** As amostras em que as batidas da bateria saíram do motor desde a última leitura. */
    private fun EventReader.beats(): List<Long> = buildList {
        while (bench.hub.engine.events(this@beats) > 0) {
            for (i in 0 until count) if (type(i) == EventKind.NOTE_ON && channel(i) == Beats.CHANNEL) add(frames[i])
        }
    }

    @Test
    fun `a rajada cai na amostra certa mesmo com a tela engasgando`() {
        state.show(NotesTab.DRUMS)
        state.choose(Kit.TR808.id)
        state.pace(110)
        state.rollBy(6)
        val step = 60.0 / 110 / 6
        for ((burst, stall) in listOf(4L to 0L, 20L to 240L, 40L to 60L)) {
            val reader = EventReader().also { it.beats() }
            val told = state.hits
            state.hit(1, Drum.HAT_CLOSED, 0.9f)
            bench.live(3000, burst, stall)
            state.beats.lift(1)
            bench.live(500, burst)
            val beats = reader.beats()
            // A rajada começa na primeira batida depois de 230 ms, que aqui é a terceira.
            val ideal = (listOf(0) + (3..40)).map { beats.first() + (it * step * Sound.RATE).roundToLong() }.take(beats.size)
            assertEquals(ideal, beats, "saída em blocos de $burst ms, tela parada por $stall")
            assertTrue(beats.size in 30..32, "${beats.size} batidas em três segundos")
            assertEquals(beats.size, state.hits - told, "a tela conta as mesmas que soaram")
            bench.quiet()
        }
    }

    @Test
    fun `uma parada longa da tela deixa um vao na rajada, e nao um monte de batidas juntas`() {
        state.show(NotesTab.DRUMS)
        state.choose(Kit.TR808.id)
        state.pace(120)
        state.rollBy(4)
        val reader = EventReader().also { it.beats() }
        state.hit(1, Drum.SNARE, 0.9f)
        bench.live(4000, burst = 20, stall = 900, every = 1000)
        state.beats.lift(1)
        val beats = reader.beats()
        val gaps = beats.zipWithNext { a, b -> b - a }
        assertTrue(gaps.all { it > 0 && it % 6000 == 0L }, "$gaps")
        assertTrue(gaps.drop(1).any { it > 6000 }, "a tela nem chegou a atrasar: $gaps")
    }

    @Test
    fun `a gravacao guarda a rajada com o intervalo exato`() {
        state.show(NotesTab.DRUMS)
        state.pace(120)
        state.rollBy(4)
        state.toggleRecording("Gravação")
        state.hit(1, Drum.SNARE, 0.9f)
        bench.live(2000, burst = 40, stall = 60)
        state.beats.lift(1)
        val starts = bench.stop().tape()!!.parts.single().take.notes.map { it.start }
        assertTrue(starts.size >= 14, "$starts")
        starts.drop(1).zipWithNext { a, b -> assertEquals(0.125, b - a, 1e-6) }
    }

    @Test
    fun `uma ligacao no meio da rajada cala as batidas marcadas, e a gravacao nao as conta`() {
        state.show(NotesTab.DRUMS)
        state.choose(Kit.TR808.id)
        state.pace(120)
        state.rollBy(8)
        val reader = EventReader().also { it.beats() }
        state.toggleRecording("Gravação")
        state.hit(1, Drum.SNARE, 0.9f)
        bench.live(1000)
        val audio = shadowOf(ApplicationProvider.getApplicationContext<Application>().getSystemService(AudioManager::class.java))
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        assertNotNull(audio.lastAudioFocusRequest?.listener).onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        bench.live(1000)
        state.beats.lift(1)
        val beats = reader.beats().size
        assertTrue(beats in 12..16, "$beats batidas em um segundo")
        assertEquals(beats, bench.stop().tape()!!.parts.single().take.notes.size)
    }

    // ---- sugestões ----

    @Test
    fun `depois de uma nota, as proximas acendem em menos de um decimo de segundo`() {
        assertTrue(state.coach.hints.isEmpty())
        // As primeiras contas esquentam o código, como em um app já aberto.
        repeat(20) { play(60 + it % 5, 50); bench.waitFor("aquecer") { state.coach.hints.isNotEmpty() } }
        pass(6000)
        // Uma oitava acima das que aqueceram: as sugestões são outras, e a troca se vê.
        state.hand.press(1, 72, 0.8f)
        val start = System.nanoTime()
        val old = state.coach.hints
        bench.waitFor("as próximas notas") { state.coach.hints !== old }
        val millis = (System.nanoTime() - start) / 1e6
        assertTrue(millis < 100, "$millis ms")
        assertTrue(state.coach.hints.size in 3..5)
        state.hand.lift(1)
        bench.advised()
        assertEquals(4, state.coach.chords.map { it.chord.root }.toSet().size)
    }

    @Test
    fun `na grade as sugestoes ficam na escala`() {
        state.tune(Scale(9, ScaleKind.HIRAJOSHI))
        state.show(NotesTab.GRID)
        play(69, 200)
        bench.waitFor("as notas") { state.coach.hints.isNotEmpty() }
        assertTrue(state.coach.hints.all { it in state.scale }, "${state.coach.hints}")
    }

    @Test
    fun `o acorde da faixa toca as notas dele e acaba sozinho`() {
        bench.waitFor("os acordes") { state.coach.chords.size == 4 }
        val first = state.coach.chords.first()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(first.chord.label(), substring = true).performClick()
        assertEquals(first.voicing.toSet(), state.lit)
        bench.hear(0.2)
        assertTrue(bench.hear(0.3).db() > -50)
        pass(1000)
        assertTrue(state.lit.isEmpty())
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    @Test
    fun `completar escreve quatro compassos depois do que foi tocado e toca dali`() {
        listOf(60, 62, 64, 65, 67, 67, 69, 67).forEach { play(it, 500, 40) }
        state.complete("Ideia")
        bench.waitFor("a continuação") { state.draft != null && state.deck.playing.value }
        val song = state.draft!!.song
        val bar = song.meters.first().barTicks
        val played = song.tracks.first { it.role == Role.MELODY }.notes
        assertEquals(listOf(60, 62, 64, 65, 67, 67, 69, 67), played.take(8).map { it.pitch }, "o que foi tocado continua lá")
        val from = played[7].end
        val reaches = song.lengthTicks - from >= 3 * bar && played.any { it.start >= song.lengthTicks - bar }
        assertTrue(reaches, "a melodia anda pelos compassos novos")
        assertTrue(state.deck.place.value.tick >= from - bar / 2, "começa a ouvir pela parte nova")
        assertNotNull(song.track(Role.HARMONY))
        state.discard()
        assertNull(state.draft)
    }

    // ---- gravar ----

    @Test
    fun `uma frase gravada volta com as mesmas notas e o tempo se acerta`() {
        val phrase = listOf(60, 60, 67, 67, 69, 69, 67)
        // Tocada a 120, com a mão um pouco solta.
        val late = listOf(0L, 18, -14, 22, -9, 15, 0)
        compose.onNodeWithContentDescription("Gravar").performClick()
        assertTrue(state.recording)
        pass(700)
        phrase.forEachIndexed { i, midi ->
            val length = 500 + (late.getOrElse(i + 1) { 0 } - late[i])
            play(midi, length, 60)
        }
        compose.onNodeWithContentDescription("Parar de gravar").performClick()
        bench.waitFor("a gravação") { state.draft != null }
        compose.waitForIdle()
        val loose = state.draft!!
        assertEquals(phrase, loose.song.tracks.single().notes.map { it.pitch })
        assertEquals("organ", loose.song.tracks.single().timbre)
        val grid = { draft: Draft -> draft.song.tracks.single().notes.map { note -> note.start % 240 }.map { minOf(it, 240 - it) } }
        assertTrue(grid(loose).any { it > 5 }, "solta, guarda o jeito de quem tocou")

        state.tighten(1f)
        bench.waitForSong { state.draft!!.strength == 1f && state.draft!!.song !== loose.song }
        assertTrue(grid(state.draft!!).all { it == 0 }, "acertada, cada nota cai na grade: ${grid(state.draft!!)}")

        val tempo = state.draft!!.song.tempos.first().bpm
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Contar no dobro do andamento").performClick()
        bench.waitForSong { abs(state.draft!!.song.tempos.first().bpm - tempo * 2) < 0.01 }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Contar na metade do andamento").performClick()
        bench.waitForSong { abs(state.draft!!.song.tempos.first().bpm - tempo) < 0.01 }

        val id = state.draft!!.song.id
        compose.waitForIdle()
        compose.onNodeWithText("Mandar para Criar").performClick()
        bench.waitFor("guardar") { sent != null }
        assertEquals(id, sent)
        val saved = bench.read { bench.data.songs.load(id)!! }
        assertEquals(phrase, saved.tracks.single().notes.map { it.pitch })
        assertEquals(SongOrigin.RECORDED, bench.read { bench.data.songs.observeSongs().first() }.single { it.id == id }.origin)
        assertNull(state.draft)
    }

    private fun Bench.waitForSong(condition: () -> Boolean) {
        pass(60)
        waitFor("a música refeita", condition)
    }

    @Test
    fun `a gravacao junta teclado, teremim e bateria no mesmo tempo`() {
        state.toggleRecording("Tudo")
        repeat(4) { play(60 + it, 500, 50) }
        state.show(NotesTab.DRUMS)
        repeat(4) { state.hit(1, if (it % 2 == 0) Drum.KICK else Drum.SNARE, 0.9f); pass(100); state.beats.lift(1); pass(400) }
        state.show(NotesTab.THEREMIN)
        state.theremin.press(1, 67.1f, 0.5f, 1f, state.seconds())
        pass(300)
        // Sobe até o Lá, demorando nele, e só o que durou vira nota.
        listOf(67.8f, 68.4f, 69f).forEach { state.theremin.move(1, it, 0.5f, state.seconds()); pass(10) }
        pass(300)
        state.theremin.lift(1, state.seconds())
        state.toggleRecording("Tudo")
        bench.waitFor("a gravação") { state.draft != null }
        val song = state.draft!!.song
        val drums = assertNotNull(song.track(Role.DRUMS))
        assertEquals(listOf(36, 38, 36, 38), drums.notes.map { it.pitch })
        assertEquals(listOf(60, 61, 62, 63), song.tracks.first { it.timbre == "organ" }.notes.map { it.pitch })
        assertEquals(listOf(67, 69), song.tracks.first { it.timbre == "theremin" }.notes.map { it.pitch })
        assertTrue(drums.notes.first().start >= song.tracks.first { it.timbre == "organ" }.notes.last().start)
    }

    @Test
    fun `a gravacao leva no nome a hora do toque, e nao a de quando a tela apareceu`() {
        val home = TimeZone.getDefault()
        fun hour() = SimpleDateFormat("HH:", Locale.ROOT).format(Date())
        try {
            // Trocar o fuso adianta o relógio cinco horas de uma vez, com a tela já aberta.
            TimeZone.setDefault(SimpleTimeZone(home.rawOffset + 5 * 3_600_000, "cinco horas depois"))
            val before = hour()
            compose.onNodeWithContentDescription("Gravar").performClick()
            val after = hour()
            play(60, 500)
            bench.stop()
            val title = state.draft!!.song.title
            assertTrue(title.startsWith("Gravação ") && (" $before" in title || " $after" in title), "tocada às $before, ficou \"$title\"")
        } finally {
            TimeZone.setDefault(home)
        }
    }

    @Test
    fun `gravar sem tocar nada nao deixa fita`() {
        state.toggleRecording("Vazia")
        pass(500)
        state.toggleRecording("Vazia")
        pass(500)
        assertNull(state.draft)
    }

    // ---- o que a tela lembra ----

    @Test
    fun `um timbre que chega de outra area se apresenta uma vez`() {
        state.leave()
        bench.quiet()
        val id = bench.read { bench.data.timbres.save("Zumbido", SavedTimbre.TONE, ToneTimbre.toJson(ToneSettings())) }
        state.show(NotesTab.DRUMS)
        state.welcome(id)
        assertEquals(NotesTab.KEYS, state.tab)
        assertEquals(id, state.current)
        assertTrue(bench.hear(0.5).db() < -80, "tocou antes de a tela abrir")
        state.enter()
        bench.waitFor("a primeira nota") { state.heard != null }
        assertTrue(bench.hear(0.2).db() > -40, "chegou mudo")
        bench.waitFor("as três notas") { bench.pass(50); state.heard == null }
        bench.quiet()
        state.leave()
        state.enter()
        bench.pass(500)
        assertTrue(bench.hear(0.5).db() < -80, "tocou de novo ao voltar para a tela")
    }

    @Test
    fun `as escolhas voltam na proxima abertura`() {
        state.choose("harp")
        state.tune(Scale(5, ScaleKind.BLUES))
        state.show(NotesTab.DRUMS)
        state.choose(Kit.TRAP.id)
        state.show(NotesTab.THEREMIN)
        state.choose("violin")
        state.snapTo(0.8f)
        state.settle()
        bench.waitFor("gravar as escolhas") { bench.settings().noteStand.snap == 0.8f }
        val again = NotesState(bench.hub, bench.deck, bench.data, bench.scope, bench.sounds)
        bench.waitFor("ler as escolhas") { again.tab == NotesTab.THEREMIN }
        assertEquals("harp", again.timbre)
        assertEquals("violin", again.thereminTimbre)
        assertEquals(Kit.TRAP, again.kit)
        assertEquals(Scale(5, ScaleKind.BLUES), again.scale)
        assertEquals(0.8f, again.snap)
    }

    // ---- desempenho ----

    @OptIn(InternalComposeTracingApi::class)
    @Test
    fun `tocar depressa nao recompoe a tela inteira`() {
        val counts = HashMap<String, Int>()
        val spots = listOf("Dó4", "Mi4", "Sol4").map { compose.onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventEnd() = Unit
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                val name = info.substringBefore(" (")
                counts[name] = (counts[name] ?: 0) + 1
            }
        })
        try {
            repeat(30) { i ->
                compose.onNodeWithContentDescription("Dó4").performTouchInput {
                    val spot = spots[i % 3].let { Offset(it.center.x, it.bottom - 20) } - spots[0].topLeft
                    down(0, spot); advanceEventTime(30); up(0)
                }
                compose.waitForIdle()
            }
        } finally {
            Composer.setTracer(null)
        }
        fun times(name: String) = counts.filterKeys { it.endsWith(".$name") }.values.sum()
        assertTrue(counts.isNotEmpty(), "o contador está ligado")
        for (name in listOf("NotesScreen", "Headline", "StageFrame", "PlateTabs", "PianoMap")) {
            assertTrue(times(name) <= 2, "$name recompôs ${times(name)} vezes em 30 notas: $counts")
        }
    }
}
