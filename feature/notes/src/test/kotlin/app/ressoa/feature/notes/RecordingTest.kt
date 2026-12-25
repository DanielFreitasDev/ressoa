package app.ressoa.feature.notes

import android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
import android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.ressoa.design.RessoaTheme
import app.ressoa.engine.SongRenderer
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.playback.SongDeck
import app.ressoa.shots.pass
import app.ressoa.shots.readerDoes
import app.ressoa.shots.turnReaderOn
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import kotlinx.coroutines.flow.first
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Gravar, acertar, descartar e completar: o que a fita guarda e o que some e volta. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-hdpi")
class RecordingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = Bench()
    private val state = bench.state

    @Before
    fun abre() {
        state.choose("organ")
        compose.setContent { RessoaTheme { bench.Screen() } }
        compose.waitForIdle()
        bench.waitFor("o timbre") { !state.loading }
        bench.quiet()
    }

    private fun Song.seconds(ticks: Int) = ticks * 60 / tempos.first().bpm / Song.PPQ

    private fun Draft.part(role: Role, timbre: String) = song.tracks.single { it.role == role && it.timbre == timbre }

    private fun record(vararg notes: Int): Draft {
        state.toggleRecording("Gravação")
        notes.forEach { bench.play(it, 500) }
        return bench.stop()
    }

    // ---- trocar de som no meio ----

    @Test
    fun `trocar o timbre com a tecla presa acaba a nota ali, na faixa em que ela nasceu`() {
        state.toggleRecording("Gravação")
        state.hand.press(1, 60, 0.8f)
        bench.pass(500)
        state.choose("saw")
        assertTrue(!state.hand.busy, "a nota foi solta antes da troca")
        state.hand.lift(1)
        bench.pass(100)
        listOf(64, 65, 67, 69, 71, 72).forEach { bench.play(it, 500) }
        val draft = bench.stop()
        val first = draft.part(Role.MELODY, "organ").notes.single()
        assertEquals(0.5, draft.song.seconds(first.length), 0.06)
        assertEquals(6, draft.part(Role.MELODY, "saw").notes.size)
    }

    @Test
    fun `trocar o conjunto com o dedo na peca acaba a batida ali`() {
        state.choose(Kit.TR808.id)
        state.toggleRecording("Gravação")
        state.hit(1, Drum.HAT_OPEN, 0.8f)
        bench.pass(100)
        state.choose(Kit.TR909.id)
        bench.pass(400)
        repeat(6) { state.hit(1, Drum.KICK, 0.8f); bench.pass(100); state.beats.lift(1); bench.pass(400) }
        val draft = bench.stop()
        val hat = draft.part(Role.DRUMS, Kit.TR808.id).notes.single()
        assertTrue(draft.song.seconds(hat.length) < 0.2, "${draft.song.seconds(hat.length)} s")
    }

    @Test
    fun `trocar o timbre com um acorde soando acaba o acorde ali`() {
        bench.waitFor("os acordes") { state.coach.chords.size == 4 }
        state.toggleRecording("Gravação")
        state.pressChord(state.coach.chords.first())
        bench.pass(300)
        state.choose("saw")
        bench.pass(200)
        listOf(64, 65, 67, 69, 71, 72).forEach { bench.play(it, 500) }
        val draft = bench.stop()
        val chord = draft.part(Role.HARMONY, "organ").notes
        assertTrue(chord.all { draft.song.seconds(it.length) < 0.4 }, "${chord.map { draft.song.seconds(it.length) }}")
    }

    // ---- escolher de fora ----

    @Test
    fun `um timbre pedido na Bateria abre o Teclado com ele, e um conjunto abre a Bateria`() {
        state.show(NotesTab.DRUMS)
        val kit = state.kit
        state.choose("harp")
        assertEquals(NotesTab.KEYS, state.tab)
        assertEquals("harp", state.timbre)
        assertEquals(kit, state.kit)
        state.show(NotesTab.GRID)
        state.choose("saw")
        assertEquals(NotesTab.GRID, state.tab, "a Grade também toca timbres")
        state.choose(Kit.TRAP.id)
        assertEquals(NotesTab.DRUMS, state.tab)
        assertEquals("saw", state.timbre)
    }

    // ---- a fita, de ouvido ----

    @Test
    fun `em uma gravacao curta, cada gesto do leitor de tela anda um segundo da fita`() {
        val draft = record(60, 62, 64, 65)
        compose.activity.turnReaderOn()
        compose.mainClock.autoAdvance = false
        compose.mainClock.pass(500)
        val tape = compose.onNodeWithContentDescription("O que foi tocado")
        fun told() = tape.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertTrue(told().startsWith("0:00 de 0:0"), told())
        for ((gesture, at) in listOf(ACTION_SCROLL_FORWARD to 1, ACTION_SCROLL_FORWARD to 2, ACTION_SCROLL_BACKWARD to 1)) {
            tape.readerDoes(gesture)
            compose.mainClock.pass(50)
            assertTrue(told().startsWith("0:0$at"), "${told()}, em uma gravação de ${draft.song.seconds} s")
            bench.pass(20)
            compose.mainClock.pass(50)
        }
    }

    // ---- desfazer ----

    @Test
    fun `descartar deixa desfazer por alguns segundos`() {
        val draft = record(60, 62, 64, 65)
        compose.waitForIdle()
        compose.onNodeWithText("Descartar").performClick()
        compose.waitForIdle()
        assertNull(state.draft)
        compose.onNodeWithText("Desfazer").performClick()
        assertSame(draft, state.draft)
        assertNull(state.removed)
        state.discard()
        bench.pass(NotesState.UNDO_MILLIS - 500)
        assertNotNull(state.removed)
        bench.pass(1000)
        assertNull(state.removed)
    }

    @Test
    fun `gravar por cima deixa desfazer, e parar sem tocar traz a fita de volta`() {
        val draft = record(60, 62, 64, 65)
        state.toggleRecording("Outra")
        assertNull(state.draft)
        state.undoRemove()
        assertSame(draft, state.draft)
        assertTrue(!state.recording)
        state.toggleRecording("Outra")
        bench.pass(NotesState.UNDO_MILLIS + 1000)
        state.toggleRecording("Outra")
        assertSame(draft, state.draft, "ninguém tocou nada")
        state.toggleRecording("Outra")
        bench.play(72, 500)
        bench.play(74, 500)
        val other = bench.stop()
        assertEquals(listOf(72, 74), other.song.tracks.single().notes.map { it.pitch })
        assertNull(state.removed)
    }

    // ---- andamento e compasso ----

    /** Onde cada nota soa, em segundos, contado da primeira. */
    private fun Song.times(): List<Double> = tracks.single().notes.map { seconds(it.start) }.let { all -> all.map { it - all.first() } }

    @Test
    fun `mudar o andamento, a conta e o comeco muda os riscos e nao o que se ouve`() {
        val before = record(60, 60, 67, 67, 69, 69, 67, 65)
        val heard = before.song.times()
        val bpm = before.groove!!.bpm
        fun after(change: () -> Unit): Draft {
            val old = state.draft!!.song
            change()
            bench.pass(60)
            bench.waitFor("a música refeita") { state.draft!!.song !== old }
            state.draft!!.song.times().zip(heard).forEach { (now, then) -> assertEquals(then, now, 0.02) }
            return state.draft!!
        }
        assertEquals(bpm.roundToInt() + 1, after { state.nudgeTempo(1) }.song.tempos.first().bpm.roundToInt())
        assertEquals(3, after { state.count(3) }.song.meters.first().beats)
        val moved = after { state.shift(-1) }
        assertTrue(moved.song.tracks.single().notes.first().start > 0, "a primeira nota deixou de ser o tempo um")
        assertEquals(0, after { state.shift(1) }.song.tracks.single().notes.first().start)
        assertEquals(3, after { state.setTempo(bpm * 0.75) }.song.meters.first().beats, "o andamento novo guarda a conta escolhida")
    }

    @Test
    fun `bater no ritmo acha o andamento, e uma pausa recomeca a conta`() {
        val tap = TapTempo()
        assertNull(tap.tap(0.0))
        assertNull(tap.tap(0.5))
        assertEquals(120.0, tap.tap(1.0)!!, 0.01)
        assertNull(tap.tap(9.0))
        assertNull(tap.tap(9.6))
        assertEquals(100.0, tap.tap(10.2)!!, 0.01)
    }

    @Test
    fun `a gaveta do andamento abre pelo numero e conserta a conta`() {
        val bpm = record(60, 60, 67, 67, 69, 69, 67, 65).groove!!.bpm
        compose.waitForIdle()
        compose.onNodeWithContentDescription("${bpm.roundToInt()} batidas", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("3 tempos por compasso").performClick()
        bench.pass(60)
        bench.waitFor("a valsa") { state.draft!!.song.meters.first().beats == 3 }
        compose.waitForIdle()
        // Quatro toques, um a cada 0,75 s: 80 por minuto.
        repeat(4) { compose.onNodeWithContentDescription("Bater no ritmo", substring = true).performClick(); bench.pass(750) }
        bench.waitFor("o andamento batido") { abs(state.draft!!.groove!!.bpm - 80) < 6 }
        assertEquals(3, state.draft!!.groove!!.beats)
    }

    @Test
    fun `gravar outra fita com a gaveta do andamento aberta nao a traz de volta`() {
        val notes = intArrayOf(60, 60, 67, 67, 69, 69, 67, 65)
        val bpm = record(*notes).groove!!.bpm
        compose.waitForIdle()
        compose.onNodeWithContentDescription("${bpm.roundToInt()} batidas", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("3 tempos por compasso").assertExists()
        state.toggleRecording("Outra")
        compose.waitForIdle()
        notes.forEach { bench.play(it, 500) }
        assertNotNull(bench.stop().groove)
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("3 tempos por compasso").assertCountEquals(0)
    }

    // ---- sair no meio ----

    @Test
    fun `sair da area depois de Completar nao deixa a musica comecar sozinha`() {
        listOf(60, 62, 64, 65).forEach { bench.play(it, 500) }
        state.complete("Ideia")
        state.leave()
        repeat(300) { bench.pass(10); Thread.sleep(5) }
        assertTrue(!state.deck.playing.value)
        assertTrue(!state.completing)
        state.enter()
    }

    @Test
    fun `sair da area logo depois de gravar guarda a fita`() {
        state.toggleRecording("Gravação")
        listOf(60, 62, 64, 65).forEach { bench.play(it, 500) }
        state.toggleRecording("Gravação")
        state.leave()
        bench.waitFor("a fita") { state.draft != null }
        state.enter()
    }

    @Test
    fun `sair do app no meio da gravacao faz dela a fita`() {
        state.toggleRecording("Gravação")
        listOf(60, 62, 64, 65).forEach { bench.play(it, 500) }
        state.rest()
        assertTrue(!state.recording)
        bench.waitFor("a fita") { state.draft != null }
        assertEquals("Gravação", state.draft!!.song.title)
        assertEquals(listOf(60, 62, 64, 65), state.draft!!.song.tracks.single().notes.map { it.pitch })
    }

    // ---- o Android encerra o app ----

    /** O app aberto de novo sobre o mesmo disco. */
    private fun reopen(): NotesState {
        val hub = bench.hub
        val deck = SongDeck(hub, bench.scope, prepare = { hub.bank.prepare(it.song, it.transpose) }, sweetSpot = { 60.0 })
        return NotesState(hub, deck, bench.data, bench.scope, bench.sounds)
    }

    private fun drafts() = bench.read { bench.data.songs.observeDrafts().first() }.map { it.id }

    @Test
    fun `a fita volta quando o app reabre, e so abre no tocador com a area na tela`() {
        val song = record(60, 62, 64, 65).song
        bench.waitFor("a fita no disco") { bench.settings().noteStand.tape == song.id }
        val again = reopen()
        bench.waitFor("a fita de volta") { again.draft != null }
        assertEquals(song, again.draft!!.song)
        assertNull(again.deck.state.value.cue)
        again.enter()
        bench.waitFor("a fita no tocador") { again.deck.state.value.song != null }
        assertEquals(song.id, again.deck.state.value.cue?.id)
        again.leave()
    }

    @Test
    fun `o tempo da fita ainda se acerta depois de o app reabrir`() {
        record(60, 62, 64, 65)
        state.tighten(0.5f)
        // O ajuste espera o dedo parar um instante.
        bench.pass(100)
        bench.waitFor("o ajuste no disco") { bench.read { bench.data.tape.load() }?.strength == 0.5f }
        bench.waitFor("a música ajustada no disco") { bench.read { bench.data.songs.load(state.draft!!.song.id) } == state.draft!!.song }
        val again = reopen()
        bench.waitFor("a fita de volta") { again.draft != null }
        assertEquals(state.draft!!.song, again.draft!!.song)
        assertEquals(state.draft!!.groove, again.draft!!.groove)
        assertEquals(0.5f, again.draft!!.strength)

        val before = again.draft!!.song
        for (each in listOf(state, again)) each.halfTime()
        bench.pass(100)
        bench.waitFor("a metade nas duas") { listOf(state, again).all { it.draft!!.song != before } }
        assertEquals(state.draft!!.song, again.draft!!.song)
    }

    @Test
    fun `a fita descartada sai do disco quando ja nao da para desfazer`() {
        val first = record(60, 62, 64, 65).song.id
        bench.waitFor("a fita no disco") { drafts() == listOf(first) }
        state.discard()
        bench.waitFor("a fita fora das escolhas") { bench.settings().noteStand.tape == null }
        assertEquals(listOf(first), drafts(), "ainda dá para desfazer")
        bench.pass(NotesState.UNDO_MILLIS + 100)
        bench.waitFor("a fita fora do disco") { drafts().isEmpty() }
        assertNull(bench.read { bench.data.tape.load() })
    }

    @Test
    fun `a fita que vai para Criar deixa de ser rascunho e nao volta para Notas`() {
        val id = record(60, 62, 64, 65).song.id
        var sent: String? = null
        state.send { sent = it }
        bench.waitFor("Criar receber") { sent == id }
        bench.waitFor("a fita fora das escolhas") { bench.settings().noteStand.tape == null }
        bench.waitFor("a fila") { drafts().isEmpty() }
        assertEquals(listOf(id), bench.read { bench.data.songs.observeSongs().first() }.map { it.id })
    }

    @Test
    fun `a fita tocada com um timbre da pessoa chega a Criar tao forte quanto as outras`() {
        // Entra devagar: contado como um som comum, sairia bem mais fraco.
        val design = TimbreDesign().with(Knob.ATTACK, 0.6f).toJson()
        val timbre = bench.read { bench.data.timbres.save("Névoa", SavedTimbre.DESIGN, design) }
        bench.waitFor("o timbre na lista") { state.mine.any { it.id == timbre } }
        state.choose(timbre)
        bench.waitFor("o timbre") { !state.loading }
        val id = record(60, 62, 64, 65).song.id
        var sent: String? = null
        state.send { sent = it }
        bench.waitFor("Criar receber") { sent == id }
        val song = assertNotNull(bench.read { bench.data.songs.load(id) })
        assertEquals(-16f, SongRenderer(bench.hub.bank).measure(song).integrated, 1.5f)
    }

    // ---- nove mil gestos sem ordem ----

    @Test
    fun `gestos sem ordem nao deixam nada preso`() {
        val timbres = listOf("organ", "saw", "theremin", "bass-acid", "sine", "pluck", "piano")
        val kits = listOf(Kit.TR808, Kit.TR909, Kit.CHIP, Kit.ACOUSTIC).map { it.id }
        for (seed in 1..6) {
            val r = Random(seed)
            repeat(1500) {
                val f = r.nextLong(10)
                when (r.nextInt(26)) {
                    in 0..4 -> state.hand.press(f, r.nextInt(36, 90), 0.8f)
                    in 5..7 -> state.hand.slide(f, r.nextInt(36, 90), 0.8f)
                    in 8..10 -> state.hand.lift(f)
                    11, 12 -> state.hit(f, Drum.entries[r.nextInt(12)], 0.8f)
                    13 -> state.beats.lift(f)
                    14 -> state.theremin.press(f, 48 + r.nextFloat() * 24, r.nextFloat(), r.nextFloat(), state.seconds())
                    15 -> state.theremin.move(f, 48 + r.nextFloat() * 24, r.nextFloat(), state.seconds())
                    16 -> state.theremin.lift(f, state.seconds())
                    17 -> state.show(NotesTab.entries[r.nextInt(4)])
                    18 -> state.choose((if (state.tab == NotesTab.DRUMS) kits else timbres).random(r))
                    19 -> state.coach.chords.getOrNull(r.nextInt(4))?.let { state.pressChord(it) }
                    20 -> state.releaseChord()
                    21 -> state.tryOut(timbres.random(r))
                    22 -> if (r.nextInt(6) == 0) state.toggleRecording("Gravação")
                    23 -> if (r.nextInt(6) == 0) state.undoRemove()
                    24 -> if (r.nextInt(6) == 0) state.discard()
                    else -> state.pace(r.nextInt(50, 200))
                }
                bench.pass(r.nextLong(40))
                bench.hub.engine.render(480)
            }
            (0L..9L).forEach { state.hand.lift(it); state.beats.lift(it); state.theremin.lift(it, state.seconds()) }
            state.releaseChord()
            bench.pass(2000)
            if (state.recording) state.toggleRecording("Gravação")
            bench.pass(3000)
            state.discard()
            bench.quiet()
            bench.quiet()
            assertTrue(!state.hand.busy && !state.beats.busy && !state.theremin.busy && state.lit.isEmpty(), "semente $seed")
            assertTrue(bench.hub.engine.idle, "semente $seed: algo ficou soando")
        }
    }
}
