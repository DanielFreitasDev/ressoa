package app.ressoa.feature.editor

import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.toSize
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.shots.pass
import app.ressoa.shots.turnReaderOn
import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Timbres
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Cada gesto e cada comando, na tela de verdade e em cima de músicas do catálogo. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-xhdpi")
class EditorGesturesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val bench = Bench()
    private val state = bench.state
    private val view = state.view

    private fun start(id: String, role: Role? = null) {
        bench.open(id)
        role?.let(bench::show)
        compose.activityRule.scenario.onActivity { it.setContent { RessoaTheme(ThemeChoice.DARK) { bench.Screen(id) } } }
        compose.waitForIdle()
    }

    private val board: SemanticsNodeInteraction get() = compose.onNode(
        hasContentDescription("compasso", substring = true) and hasContentDescription(" de ${state.bars.count}.", substring = true)
    )

    /** O canto das notas dentro da placa: a régua e as teclas ficam antes dele. */
    private val corner: Offset get() = board.fetchSemanticsNode().size.let { Offset(it.width - view.width, it.height - view.height) }

    private fun at(tick: Int, pitch: Int) = corner + Offset(view.x(tick) + 1, view.y(pitch) + view.row / 2)
    private fun middle(note: Note) = at(note.start + note.length / 3, note.pitch)
    private fun at(drum: Drum, bar: Int, column: Int) = corner + Offset(
        view.x(
            state.bars.starts[bar] + column * state.grid.ticks + state.grid.ticks / 2
        ), (state.rows().indexOf(drum) + 0.5f) * view.stepRow - view.down,
    )

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        board.performTouchInput(block)
        compose.waitForIdle()
    }

    private fun keys(block: KeyInjectionScope.() -> Unit) {
        compose.onAllNodes(isRoot())[0].performKeyInput(block)
        compose.waitForIdle()
    }

    private fun press(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun pressIcon(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.waitForIdle()
    }

    private val notes: List<Note> get() = checkNotNull(state.current).notes

    /** Uma nota à vista, longe das bordas, com o lugar logo depois dela livre. */
    private fun visibleNote(): Note = notes.first { note ->
        note.start > view.left + 100 && view.x(note.end) < view.width * 0.6f && note.length >= 240 &&
            view.y(note.pitch) in view.height * 0.2f..view.height * 0.8f &&
            notes.none { it !== note && it.pitch == note.pitch && it.start < note.end + 300 && it.end > note.start - 60 }
    }

    /** Um lugar vazio à vista: tique na grade e altura. */
    private fun emptySpot(ticks: Int = 480): Pair<Int, Int> {
        val pitch = view.pitchAt(view.height * 0.3f)
        for (tick in generateSequence(
            state.bars.floor(view.left.toInt() + 240, state.grid)
        ) { it + 120 }.takeWhile { view.x(it + ticks) < view.width }) {
            for (high in pitch downTo pitch - 12) {
                if (notes.none { it.pitch in high - 1..high + 1 && it.start < tick + ticks && it.end > tick - 120 }) return tick to high
            }
        }
        error("nenhum lugar vazio à vista")
    }

    @Test
    fun `tocar no vazio poe uma nota, tocar nela apaga, e desfazer volta ao comeco`() {
        start(ELISE)
        val before = notes
        val (tick, pitch) = emptySpot()
        touch { click(at(tick, pitch)) }
        val added = state.chosen.single()
        assertEquals(tick to pitch, added.start to added.pitch)
        assertEquals(before.size + 1, notes.size)

        touch { click(middle(added)) }
        assertEquals(before, notes)

        val undo = compose.onNodeWithContentDescription("Desfazer")
        repeat(2) { undo.performClick() }
        compose.waitForIdle()
        assertEquals(before, notes)
        undo.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Refazer").assertIsEnabled()
    }

    @Test
    fun `arrastar do vazio risca uma nota do tamanho do gesto`() {
        start(ELISE)
        val (tick, pitch) = emptySpot(ticks = 720)
        touch { swipe(at(tick, pitch), at(tick + 480, pitch), 300) }
        assertEquals(Note(tick, 480, pitch, EditorState.VELOCITY), state.chosen.single())
        assertEquals(1, undoSteps())
    }

    @Test
    fun `arrastar uma nota muda o tempo e a altura em um passo so`() {
        start(ELISE)
        val note = visibleNote()
        val from = middle(note)
        touch { swipe(from, from + Offset(240 * view.scale, -2 * view.row), 300) }
        val moved = state.chosen.single()
        assertEquals(note.pitch + 2, moved.pitch)
        assertEquals(state.bars.snap(note.start + 240, state.grid), moved.start)
        assertEquals(note.length, moved.length)
        assertEquals(1, undoSteps())
    }

    @Test
    fun `puxar a ponta estica a nota`() {
        start(ELISE)
        val note = visibleNote()
        val tip = corner + Offset(view.x(note.end) - 3, view.y(note.pitch) + view.row / 2)
        touch { swipe(tip, tip + Offset(240 * view.scale, 0f), 300) }
        val longer = state.chosen.single()
        assertEquals(note.start to note.pitch, longer.start to longer.pitch)
        assertEquals(state.bars.snap(note.end + 240, state.grid), longer.end)
    }

    @Test
    fun `segurar e arrastar escolhe uma area, e os botoes agem sobre ela`() {
        start(ELISE)
        val before = notes
        val from = corner + Offset(view.width * 0.1f, view.height * 0.1f)
        val to = corner + Offset(view.width * 0.7f, view.height * 0.9f)
        touch {
            down(from)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveTo(from + (to - from) * ((it + 1) / 10f)) }
            up()
        }
        val chosen = state.chosen
        assertTrue(chosen.size > 1)
        assertEquals(null, view.area)

        pressIcon("Copiar")
        assertEquals(chosen.size, state.clip?.notes?.size)
        assertTrue(state.chosen.isEmpty())
        state.seekBar(12)
        press("Colar")
        assertEquals(before.size + chosen.size, notes.size + overlapped(before, chosen))

        pressIcon("Apagar")
        repeat(2) { state.undo() }
        assertEquals(before, notes)
    }

    /** Colar por cima de uma nota igual a substitui. */
    private fun overlapped(before: List<Note>, pasted: Set<Note>) = before.size + pasted.size - notes.size

    @Test
    fun `dois dedos andam e aproximam cada direcao por si, sem mexer nas notas`() {
        start(ELISE)
        val before = bench.song
        val scale = view.scale
        val row = view.row
        val middle = corner + Offset(view.width / 2, view.height / 2)
        fun spread(from: Offset, to: Offset) = touch {
            down(0, middle - from)
            down(1, middle + from)
            repeat(10) {
                val now = from + (to - from) * ((it + 1) / 10f)
                updatePointerTo(0, middle - now)
                updatePointerTo(1, middle + now)
                move()
            }
            advanceEventTime(200)
            up(0)
            up(1)
        }
        spread(Offset(120f, 10f), Offset(240f, 10f))
        assertEquals(scale * 2, view.scale, scale * 0.1f)
        assertEquals(row, view.row)
        spread(Offset(10f, 120f), Offset(10f, 180f))
        assertEquals(scale * 2, view.scale, scale * 0.1f)
        assertEquals(row * 1.5f, view.row, row * 0.1f)

        val left = view.left
        val top = view.top
        touch {
            down(0, middle)
            down(1, middle + Offset(60f, 0f))
            repeat(10) {
                updatePointerBy(0, Offset(-30f, 10f))
                updatePointerBy(1, Offset(-30f, 10f))
                move()
            }
            up(0)
            up(1)
        }
        assertTrue(view.left > left)
        assertTrue(view.top > top)
        assertEquals(before, bench.song)
        assertTrue(state.editor?.canUndo == false)
    }

    @Test
    fun `segundo dedo no meio de um arrasto desiste dele`() {
        start(ELISE)
        val note = visibleNote()
        val before = notes
        touch {
            down(0, middle(note))
            repeat(6) { moveBy(0, Offset(30f, 0f)) }
            down(1, middle(note) + Offset(0f, 200f))
            move()
            up(0)
            up(1)
        }
        assertEquals(before, notes)
        assertFalse(checkNotNull(state.editor).canUndo)
    }

    @Test
    fun `mouse escolhe, apaga com o botao direito, rola e aproxima`() {
        start(ELISE)
        val note = visibleNote()
        board.performMouseInput { click(middle(note)) }
        compose.waitForIdle()
        assertEquals(setOf(note), state.chosen)
        board.performMouseInput {
            moveTo(middle(note))
            press(MouseButton.Secondary)
            release(MouseButton.Secondary)
        }
        compose.waitForIdle()
        assertFalse(note in notes)

        val top = view.top
        board.performMouseInput { scroll(2f) }
        compose.waitForIdle()
        assertTrue(view.top < top)
    }

    @Test
    fun `caneta com o botao apertado apaga por onde passa`() {
        start(ELISE)
        val bar = state.bars.starts[1] until state.bars.starts[2]
        val row = notes.filter { it.start in bar }.groupBy { it.pitch }.values.maxBy { it.size }
        val from = middle(row.first())
        val to = middle(row.last()) + Offset(6f, 0f)
        val origin = board.fetchSemanticsNode().positionInWindow
        val pen = MotionEvent.PointerProperties().apply { toolType = MotionEvent.TOOL_TYPE_STYLUS }
        fun send(action: Int, at: Offset, millis: Long) {
            val coords = MotionEvent.PointerCoords().apply {
                x = origin.x + at.x
                y = origin.y + at.y
                pressure = 1f
            }
            val event = MotionEvent.obtain(
                0, millis, action, 1, arrayOf(pen), arrayOf(coords), 0, MotionEvent.BUTTON_STYLUS_PRIMARY, 1f, 1f, 0, 0,
                InputDevice.SOURCE_STYLUS, 0,
            )
            compose.activity.window.decorView.dispatchTouchEvent(event)
        }
        compose.runOnIdle {
            send(MotionEvent.ACTION_DOWN, from, 0)
            for (i in 1..20) send(MotionEvent.ACTION_MOVE, from + (to - from) * (i / 20f), i * 16L)
            send(MotionEvent.ACTION_UP, to, 340)
        }
        compose.waitForIdle()
        assertTrue(row.none { it in notes })
        assertEquals(1, undoSteps())
    }

    @Test
    fun `mudar leva a tela para a copia, e abrir a original de novo mostra a original`() {
        start(ELISE)
        state.addNote(0, 90)
        compose.waitForIdle()
        assertNotEquals(ELISE, bench.song.id)
        compose.activityRule.scenario.onActivity { it.setContent {} }
        compose.waitForIdle()
        compose.activityRule.scenario.onActivity { it.setContent { RessoaTheme(ThemeChoice.DARK) { bench.Screen(ELISE) } } }
        compose.waitForIdle()
        bench.waitFor("abrir a original") { state.song?.id == ELISE }
        compose.waitForIdle()
        assertEquals(ELISE, bench.song.id)
    }

    @Test
    fun `regua leva a agulha`() {
        start(ELISE)
        val bar = state.bars.starts[2]
        touch { click(Offset(corner.x + view.x(bar) + 2, corner.y / 2)) }
        assertEquals(bar, state.cursor())
    }

    @Test
    fun `bateria, tocar liga e desliga, arrastar pinta e subir muda a forca`() {
        start(FIRST_LIGHT, Role.DRUMS)
        val bar = state.bars.index(view.left.toInt())
        val shown = state.rows().filter { at(it, bar, 0).y < corner.y + view.height }
        val free = shown.first { drum -> (0..7).all { state.step(drum, bar, it) == 0 } }
        touch { click(at(free, bar, 1)) }
        assertEquals(EditorState.VELOCITY, state.step(free, bar, 1))
        touch { click(at(free, bar, 1)) }
        assertEquals(0, state.step(free, bar, 1))

        touch { swipe(at(free, bar, 0), at(free, bar, 5), 400) }
        assertEquals(List(6) { EditorState.VELOCITY }, (0..5).map { state.step(free, bar, it) })
        touch { swipe(at(free, bar, 5), at(free, bar, 3), 400) }
        assertEquals(listOf(true, true, true, false, false, false), (0..5).map { state.step(free, bar, it) > 0 })

        touch { swipe(at(free, bar, 0), at(free, bar, 0) + Offset(0f, 150f), 300) }
        assertTrue(state.step(free, bar, 0) in 1 until EditorState.VELOCITY)
        val soft = state.step(free, bar, 0)
        touch {
            down(at(free, bar, 0))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(0f, -20f)) }
            up()
        }
        assertTrue(state.step(free, bar, 0) > soft)
    }

    @Test
    fun `teclado toca, move, copia, cola, apaga e desfaz`() {
        start(ELISE)
        val before = notes
        val note = visibleNote()
        touch { click(middle(note)) }
        keys { pressKey(Key.DirectionUp) }
        assertEquals(note.pitch + 1, state.chosen.single().pitch)
        keys { withKeyDown(Key.ShiftLeft) { pressKey(Key.DirectionDown) } }
        assertEquals(note.pitch - 11, state.chosen.single().pitch)
        keys { pressKey(Key.DirectionRight) }
        assertEquals(note.start + state.grid.ticks, state.chosen.single().start)
        repeat(3) { keys { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } } }
        assertEquals(before, notes)
        keys { withKeyDown(Key.CtrlLeft) { pressKey(Key.Y) } }
        assertNotEquals(before, notes)
        keys { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }

        state.select(listOf(note))
        keys { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
        keys { pressKey(Key.Delete) }
        assertFalse(note in notes)
        keys { withKeyDown(Key.CtrlLeft) { pressKey(Key.V) } }
        assertEquals(state.bars.floor(state.cursor(), state.grid), state.chosen.single().start)
        keys { withKeyDown(Key.CtrlLeft) { pressKey(Key.A) } }
        assertEquals(notes.toSet(), state.chosen)
        keys { pressKey(Key.Escape) }
        assertTrue(state.chosen.isEmpty())

        compose.mainClock.autoAdvance = false
        compose.onAllNodes(isRoot())[0].performKeyInput { pressKey(Key.Spacebar) }
        bench.waitFor("tocar") { bench.deck.playing.value }
        compose.onAllNodes(isRoot())[0].performKeyInput { pressKey(Key.Spacebar) }
        bench.waitFor("parar") { !bench.deck.playing.value }
    }

    @Test
    fun `duplicar o compasso e trocar a grade`() {
        start(ELISE)
        val length = bench.song.lengthTicks
        state.seekBar(3)
        press("Duplicar")
        assertEquals(length + state.bars.ticks(3), bench.song.lengthTicks)
        press("1/8")
        assertEquals(Grid.EIGHTH, state.grid)
        press("Tercina")
        assertEquals(Grid.TRIPLET, state.grid)
    }

    @Test
    fun `faixas, criar, trocar o timbre, renomear, volume, lado e apagar`() {
        start(ELISE)
        val before = bench.song
        press("Faixas")
        pressIcon("Só Melodia")
        assertTrue(state.isAlone(state.track))
        assertEquals(before, bench.song)
        pressIcon("Só Melodia")
        assertTrue(state.silent.isEmpty())
        pressIcon("Calar Melodia")
        assertEquals(setOf(0), state.silent)

        press("Nova faixa")
        // A fila de faixas, atrás da gaveta, também tem um Baixo.
        compose.onAllNodesWithText("Baixo").onLast().performClick()
        compose.waitForIdle()
        assertEquals(before.tracks.size + 1, bench.song.tracks.size)
        assertEquals(Role.BASS, state.current?.role)
        press("Timbre")
        press("Baixo saltitante")
        assertEquals("Baixo redondo", soundOf(state.track), "o primeiro toque só deixa ouvir")
        press("Baixo saltitante")
        assertEquals("Baixo saltitante", soundOf(state.track))
        pressIcon("Renomear")
        compose.onNode(hasSetTextAction()).performTextReplacement("Grave da casa")
        pressIcon("Salvar nome")
        assertEquals("Grave da casa", state.current?.name)
        val sound = bench.song.tracks[state.track].sound
        for (name in listOf("Volume, Grave da casa", "Lado")) {
            compose.onNodeWithContentDescription(name).performSemanticsAction(SemanticsActions.SetProgress) { it(0.25f) }
            compose.waitForIdle()
        }
        bench.waitFor("os controles assentarem") { state.editor?.isDragging == false }
        assertTrue(bench.song.tracks[state.track].sound.gainDb < sound.gainDb)
        assertEquals(-0.5f, bench.song.tracks[state.track].sound.pan, 0.01f)
        press("Apagar faixa")
        assertEquals(before.tracks.size, bench.song.tracks.size)
        assertEquals(setOf(0), state.silent)
    }

    @Test
    fun `com o leitor de tela, renomear a faixa comeca pelo campo e continua pela tecla de renomear`() {
        compose.activity.turnReaderOn()
        start(ELISE)
        press("Melodia")
        fun reading() = compose.onNode(isFocused())
        pressIcon("Renomear")
        compose.mainClock.pass(1_000)
        reading().assert(hasSetTextAction())
        reading().performTextReplacement("Canto")
        pressIcon("Salvar nome")
        compose.mainClock.pass(1_000)
        assertEquals("Canto", state.current?.name)
        reading().assertContentDescriptionEquals("Renomear")
    }

    @Test
    fun `com o leitor de tela, largar o nome aberto nao puxa a leitura na faixa seguinte`() {
        compose.activity.turnReaderOn()
        start(ELISE)
        press("Melodia")
        pressIcon("Renomear")
        compose.mainClock.pass(1_000)
        pressIcon("Página anterior")
        compose.mainClock.pass(2_000)
        compose.onAllNodesWithText("Melodia").onLast().performClick()
        compose.mainClock.pass(1_000)
        compose.onNodeWithContentDescription("Renomear").assertIsNotFocused()
    }

    @Test
    fun `um timbre da pessoa entra na faixa e, apagado, a tela diz`() {
        val mine = bench.design("Sino da varanda")
        start(ELISE)
        press("Melodia")
        press("Timbre")
        // A aba; o título da prateleira, com o mesmo nome, vem depois.
        compose.onAllNodesWithText("Meus").onFirst().performClick()
        compose.waitForIdle()
        press("Sino da varanda")
        pressIcon("Usar Sino da varanda")
        bench.waitFor("a medida do timbre novo") { bench.song.tracks[0].timbre == mine }
        compose.waitForIdle()
        compose.onNodeWithText("Sino da varanda").assertExists()
        bench.await { bench.data.timbres.delete(mine) }
        bench.waitFor("a lista mudar") { state.mine?.isEmpty() == true }
        compose.waitForIdle()
        compose.onNodeWithText("Timbre apagado").assertExists()
        assertEquals(mine, bench.song.tracks[0].timbre)
    }

    @Test
    @Config(qualifiers = "en-rUS-w384dp-h832dp-port-night-xhdpi")
    fun `em ingles, abrir e fechar o nome traduzido nao o escreve na musica`() {
        start("o-cravo-e-a-rosa")
        val before = bench.song
        press("Tracks")
        compose.onAllNodesWithText("Violin, the rose").onLast().performClick()
        compose.waitForIdle()
        pressIcon("Rename")
        pressIcon("Save name")
        assertEquals(before, bench.song)
    }

    private fun soundOf(track: Int) = Timbres[bench.song.tracks[track].timbre]?.pt

    @Test
    fun `musica inteira, andamento, tom e suingue`() {
        start(ELISE)
        val before = bench.song
        press("Música")
        val bpm = before.tempos.first().bpm
        compose.onNodeWithContentDescription("Mais rápido").performClick()
        compose.waitForIdle()
        assertEquals(bpm + 1, bench.song.tempos.first().bpm, 0.51)
        compose.onNodeWithContentDescription("Suingue").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.waitForIdle()
        assertEquals(0.5f, bench.song.swing, 0.01f)
        press("Si")
        assertEquals(11, bench.song.key.tonic.mod(12))
        val shift = bench.song.tracks[0].notes[0].pitch - before.tracks[0].notes[0].pitch
        assertEquals(before.tracks[0].notes.map { it.pitch + shift }, bench.song.tracks[0].notes.map { it.pitch })
        bench.waitFor("os controles assentarem") { state.editor?.isDragging == false }
        while (state.editor?.canUndo == true) state.undo()
        assertEquals(before.tracks, bench.song.tracks)
        assertEquals(before.tempos, bench.song.tempos)
        assertEquals(before.swing, bench.song.swing)
    }

    private val spots get() = compose.onAllNodes(hasContentDescription("no tempo", substring = true))

    private fun barNotes(): List<Note> {
        val bar = state.barAtCursor
        return notes.filter { it.start in state.bars.starts[bar] until state.bars.end(bar) }
    }

    /** Escolhe [label] no menu de ações de [node], como faz o leitor de tela. */
    private fun ask(node: SemanticsNode, label: String) {
        val action = node.config[SemanticsActions.CustomActions].single { it.label == label }
        compose.runOnIdle { action.action() }
        compose.waitForIdle()
    }

    private fun withReader(id: String, role: Role? = null) {
        shadowOf(compose.activity.getSystemService(AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        start(id, role)
    }

    @Test
    fun `leitor de tela ouve as notas do compasso e apaga uma`() {
        withReader(ELISE)
        val spoken = board.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        val bar = state.barAtCursor
        val inBar = barNotes()
        assertTrue(inBar.isNotEmpty() && "${inBar.size} notas: " in spoken, spoken)

        ask(spots[0].fetchSemanticsNode(), "Apagar")
        assertEquals(inBar.size - 1, barNotes().size)

        ask(board.fetchSemanticsNode(), "Próximo compasso")
        assertEquals(bar + 1, state.barAtCursor)
    }

    @Test
    fun `leitor de tela alcanca todas as notas do compasso, mesmo fora da vista, em alvos do tamanho do dedo`() {
        withReader(FIRST_LIGHT)
        val density = compose.density.density
        var hidden = 0
        var most = 0
        val starts = state.bars.starts
        fun size(track: Int, bar: Int) = state.song!!.tracks[track].notes.count { it.start in starts[bar] until state.bars.end(bar) }
        // De cada faixa, o primeiro compasso e o mais cheio.
        val places = state.song!!.tracks.indices.filter { state.song!!.tracks[it].role != Role.DRUMS }
            .flatMap { track -> listOf(0, starts.indices.maxBy { size(track, it) }).map { track to it } }
        for ((track, bar) in places) {
            compose.runOnIdle {
                state.show(track)
                state.seek(starts[bar])
                // A placa olha para outro canto: nada do compasso está à vista.
                view.center(100..110)
            }
            compose.waitForIdle()
            val inBar = barNotes()
            hidden += inBar.count { !view.sees(it.pitch..it.pitch) }
            most = maxOf(most, inBar.size)
            val nodes = spots.fetchSemanticsNodes()
            assertEquals(inBar.size, nodes.size, "faixa $track, compasso $bar")
            nodes.forEach {
                assertTrue(it.size.width >= 48 * density - 1 && it.size.height >= 48 * density - 1, "alvo de ${it.size}")
                assertEquals(1, it.config[SemanticsProperties.ContentDescription].size)
            }
            nodes.forEachIndexed { i, a ->
                val over = nodes.drop(i + 1).count { b ->
                    val both = Rect(a.positionInRoot, a.size.toSize()).deflate(1f).intersect(Rect(b.positionInRoot, b.size.toSize()))
                    both.width > 0 && both.height > 0
                }
                assertEquals(0, over, "um alvo cobre o outro na faixa $track, compasso $bar")
            }
        }
        assertTrue(hidden > 0 && most > 8, "o teste não achou nota escondida ($hidden) nem compasso cheio ($most)")
    }

    @Test
    fun `leitor de tela poe, ouve, muda e apaga uma nota so pelo menu de acoes`() {
        withReader(ELISE)
        compose.runOnIdle { state.seekBar(3) }
        compose.waitForIdle()
        val before = barNotes().size
        ask(board.fetchSemanticsNode(), "Pôr nota na agulha")
        assertEquals(before + 1, barNotes().size)
        fun mine() = compose.onNode(hasContentDescription("no tempo", substring = true) and isSelected()).fetchSemanticsNode()
        val id = mine().id
        assertEquals(LiveRegionMode.Polite, mine().config[SemanticsProperties.LiveRegion])

        val step = state.grid.ticks
        val changes = listOf<Pair<String, (Note) -> Note>>(
            "Subir meio tom" to { it.copy(pitch = it.pitch + 1) },
            "Descer meio tom" to { it.copy(pitch = it.pitch - 1) },
            "Mais tarde" to { it.copy(start = it.start + step) },
            "Mais cedo" to { it.copy(start = it.start - step) },
            "Mais longa" to { it.copy(length = it.length + step) },
            "Mais curta" to { it.copy(length = it.length - step) },
        )
        for ((label, change) in changes) {
            val now = state.chosen.single()
            val said = mine().config[SemanticsProperties.ContentDescription]
            ask(mine(), label)
            assertEquals(change(now), state.chosen.single(), label)
            assertNotEquals(said, mine().config[SemanticsProperties.ContentDescription], label)
            assertEquals(id, mine().id, "o foco do leitor não acompanhou a nota em \"$label\"")
        }

        val hear = mine().config[SemanticsActions.OnClick]
        assertEquals("ouvir", hear.label)
        compose.runOnIdle { hear.action!!() }

        val at = state.chosen.single()
        ask(mine(), "Pôr nota depois desta")
        assertEquals(state.bars.snap(at.end, state.grid), state.chosen.single().start)
        ask(mine(), "Apagar")
        ask(board.fetchSemanticsNode(), "Compasso anterior")
        ask(board.fetchSemanticsNode(), "Próximo compasso")
        assertEquals(before + 1, barNotes().size)
    }

    @Test
    fun `nota que sai do compasso leva o leitor de tela com ela`() {
        withReader(ELISE)
        compose.runOnIdle { state.seekBar(3) }
        compose.waitForIdle()
        val bar = state.barAtCursor
        val last = spots.fetchSemanticsNodes().last()
        repeat(16) {
            if (state.barAtCursor == bar) {
                val now = spots.fetchSemanticsNodes().single { it.id == last.id }
                ask(now, "Mais tarde")
            }
        }
        assertEquals(bar + 1, state.barAtCursor)
        assertTrue(state.chosen.single() in barNotes())
    }

    @Test
    fun `leitor de tela alcanca todos os passos de todas as pecas, em alvos do tamanho do dedo`() {
        withReader(FIRST_LIGHT, Role.DRUMS)
        compose.runOnIdle { state.allDrums = true }
        compose.waitForIdle()
        val density = compose.density.density
        val drums = state.rows()
        val bar = state.barAtCursor
        val steps = state.bars.ticks(bar) / state.grid.ticks
        assertTrue(drums.size * view.stepRow > view.height * 1.5f, "nenhuma peça ficou fora da vista")
        val spots = compose.onAllNodes(hasContentDescription(", passo ", substring = true))
        val nodes = spots.fetchSemanticsNodes()
        assertEquals(drums.size * steps, nodes.size)
        nodes.forEach { assertTrue(it.size.width >= 48 * density - 1 && it.size.height >= 48 * density - 1, "alvo de ${it.size}") }
        val places = nodes.map { Rect(it.positionInRoot, it.size.toSize()).deflate(1f) }
        places.forEachIndexed { i, a -> assertTrue(places.drop(i + 1).none { it.overlaps(a) }, "um alvo cobre o outro") }

        val last = drums.last()
        val before = state.step(last, bar, steps - 1) > 0
        compose.onNode(hasContentDescription("${last.pt}, passo $steps")).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(!before, state.step(last, bar, steps - 1) > 0)
        assertTrue(at(last, bar, 0).y < corner.y + view.height, "a peça mudada não veio para a vista")
    }

    @Test
    fun `musica que ja acabou abre no comeco, com a agulha e a placa juntas`() {
        val song = bench.song(ELISE)
        val deck = bench.deck
        deck.open(song)
        bench.waitFor("tocar") { deck.playing.value && deck.state.value.song != null && !deck.state.value.loading }
        deck.seekTick(song.lengthTicks - 200.0)
        bench.waitFor("acabar") {
            bench.hub.engine.render(4_800)
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            !deck.playing.value
        }
        assertTrue(deck.place.value.tick > song.lengthTicks / 2)
        start(ELISE)
        assertEquals(0, state.cursor())
        assertEquals(0.0, view.left)
    }

    @Test
    fun `musica parada no meio abre com a agulha a vista`() {
        val song = bench.song(ELISE)
        val deck = bench.deck
        deck.open(song, play = false)
        bench.waitFor("carregar") { deck.state.value.song != null && !deck.state.value.loading }
        deck.seekTick(song.lengthTicks * 0.6)
        start(ELISE)
        assertTrue(state.cursor() > song.lengthTicks / 2)
        val needle = view.x(state.cursor())
        assertTrue(needle in 0f..view.width * 0.9f, "a agulha está em $needle, e a placa tem ${view.width}")
    }

    private fun undoSteps(): Int {
        var steps = 0
        while (state.editor?.canUndo == true) {
            state.undo()
            steps++
        }
        return steps
    }
}
