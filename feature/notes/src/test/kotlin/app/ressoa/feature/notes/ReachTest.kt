package app.ressoa.feature.notes

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.ressoa.design.Material
import app.ressoa.design.RessoaTheme
import app.ressoa.shots.pass
import app.ressoa.theory.Pitch
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.Timbres
import app.ressoa.visual.StageTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A tela para quem toca com o dedo, com o leitor de tela e com a letra grande. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-hdpi")
class ReachTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = Bench()
    private val state = bench.state
    private var turned by mutableStateOf(false)

    @Before
    fun abre() {
        state.choose("organ")
        compose.setContent {
            val size = if (turned) Modifier.requiredSize(832.dp, 384.dp) else Modifier.requiredSize(384.dp, 832.dp)
            RessoaTheme { Box(size) { bench.Screen() } }
        }
        compose.waitForIdle()
        bench.waitFor("o timbre") { !state.loading }
        bench.quiet()
    }

    private fun bounds(name: String) = compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot
    private fun state(name: String) =
        compose.onNodeWithContentDescription(name).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    @Test
    fun `o dedo parado continua na tecla dele enquanto a regua anda`() {
        state.toggleRecording("Gravação")
        val before = state("Região do teclado")
        val key = bounds("Dó4")
        val map = bounds("Região do teclado").center - key.topLeft
        val finger = Offset(key.width / 2, key.height * 0.8f)
        compose.onNodeWithContentDescription("Dó4").performTouchInput {
            down(0, finger)
            down(1, map)
            repeat(10) { moveTo(1, map + Offset(it * 12f, 0f)); moveTo(0, finger + Offset(0f, it % 2f)) }
            up(1)
        }
        compose.waitForIdle()
        assertTrue(state("Região do teclado") != before, "a região andou")
        compose.onNodeWithContentDescription("Região do teclado").performTouchInput { up(0) }
        compose.waitForIdle()
        bench.pass(300)
        assertEquals(listOf(60), bench.stop().song.tracks.single().notes.map { it.pitch })
    }

    @Test
    fun `a regua anda de oitava em oitava, por toque e pelo leitor de tela`() {
        val node = compose.onNodeWithContentDescription("Região do teclado")
        assertTrue(bounds("Região do teclado").height / compose.density.density >= 47.5f, "altura de um dedo")
        val before = state("Região do teclado")
        val range = node.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        node.performSemanticsAction(SemanticsActions.SetProgress) { it(range.current + 1) }
        compose.waitForIdle()
        val up = state("Região do teclado")
        assertTrue(up != null && up != before, "$before → $up")
        node.performTouchInput { click(Offset(width * 0.08f, height / 2f)) }
        compose.waitForIdle()
        assertTrue(state("Região do teclado") !in listOf(up, before), "um toque no começo leva aos graves")
    }

    @Test
    fun `girar com a tecla tocada pelo leitor de tela solta a nota`() {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Dó4").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.pass(100)
        assertTrue(state.hand.busy)
        turned = true
        repeat(20) { compose.mainClock.pass(100); bench.pass(100) }
        assertTrue(!state.hand.busy)
        bench.quiet()
        assertTrue(bench.hub.engine.idle)
    }

    @Test
    fun `o relogio da gravacao nao volta a zero ao girar`() {
        fun clock(): String = compose.onAllNodes(
            SemanticsMatcher("relógio") { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { Regex("\\d+:\\d\\d").matches(it.text) } == true
            }, useUnmergedTree = true,
        ).fetchSemanticsNodes().single().config[SemanticsProperties.Text].single().text
        compose.runOnIdle { state.toggleRecording("Gravação") }
        bench.pass(6200)
        compose.mainClock.advanceTimeBy(6200)
        compose.waitForIdle()
        turned = true
        compose.waitForIdle()
        assertTrue(clock() >= "0:06", clock())
    }

    @Test
    fun `o leitor de tela sabe o que esta aceso e o que esta desligado`() {
        compose.onNodeWithContentDescription("Completar com mais quatro compassos").assertIsNotEnabled()
        bench.play(60, 500)
        bench.waitFor("as próximas") { state.coach.hints.isNotEmpty() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Completar com mais quatro compassos").assertIsEnabled()
        val next = state.coach.hints.first { it in 60..80 }
        assertEquals("combina agora", state(Pitch.name(next)))
        bench.advised()
        compose.runOnIdle { state.pressChord(state.coach.chords.first()) }
        compose.waitForIdle()
        val sounding = state.lit.first { it in 60..76 && it !in state.coach.hints }
        assertNull(state(Pitch.name(sounding)), "o leitor falaria por cima do acorde")
        state.releaseChord()
    }

    @Test
    fun `num baixo, as proximas notas acendem abaixo do Do2`() {
        for (midi in listOf(33, 31, 28, 31)) bench.play(midi, 300)
        bench.advised()
        assertTrue(state.coach.hints.any { it < 36 }, "${state.coach.hints}")
    }

    @Test
    fun `o gesto de voltar do Android nao rouba as pontas do teclado nem do teremim`() {
        fun views(view: View): List<View> =
            listOf(view) + if (view is ViewGroup) (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()

        for (tab in listOf(NotesTab.KEYS, NotesTab.THEREMIN)) {
            state.show(tab)
            compose.waitForIdle()
            val rects = compose.runOnIdle { views(compose.activity.window.decorView).flatMap { it.systemGestureExclusionRects } }
            val wide = 384 * compose.density.density
            assertTrue(rects.any { it.left <= 1 } && rects.any { it.right >= wide - 1 }, "$tab: $rects")
            // Mais do que isto por lado, o Android ignora.
            for (side in rects.groupBy { it.left <= 1 }.values) {
                assertTrue(side.sumOf { it.height() } <= 200 * compose.density.density + 1, "$tab: $rects")
            }
        }
    }

    @Test
    fun `os quatro acordes tambem estao na Grade`() {
        state.tune(Scale(2, ScaleKind.NORTHEASTERN))
        state.show(NotesTab.GRID)
        bench.pass(400)
        bench.waitFor("os acordes") {
            state.coach.chords.size == 4 && state.coach.chords.all { it.chord.pitchClasses.all { n -> n in state.scale } }
        }
        compose.waitForIdle()
        val chord = state.coach.chords.first()
        compose.onNodeWithContentDescription(chord.chord.label(state.coach.key), substring = true).performClick()
        assertEquals(chord.voicing.toSet(), state.lit)
        bench.pass(1500)
    }

    @Test
    fun `os contornos da grade e os riscos do teremim se veem nos dois temas`() {
        fun contrast(m: Material): Float {
            val (a, b) = listOf(m.wire.luminance(), m.plate.luminance())
            return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
        }
        val themes = listOf(StageTheme.DARK, StageTheme.LIGHT).map { contrast(Material(it)) }
        assertTrue(themes.all { it >= 3f }, "$themes")
    }

    @Test
    fun `a Grade nao tem celula muda em nenhum timbre`() {
        // A área da grade em pé, com os acordes, deitada e no tablet.
        val sizes = listOf(372 to 478, 376 to 270, 724 to 752)
        val bad = ArrayList<String>()
        for ((wide, tall) in sizes) for (timbre in Timbres.all) for (kind in ScaleKind.entries) for (tonic in 0..11) {
            val map = GridMap.of(Scale(tonic, kind), timbre, wide.dp, tall.dp)
            val notes = (0 until map.columns * map.rows).map { map.midi(it % map.columns, it / map.columns) }
            if (notes.any { it !in timbre.low..timbre.high || it !in 21..108 }) bad += "${timbre.id} $kind $tonic"
            if (map.rows < 2 || map.columns < 3) bad += "${timbre.id} $kind $tonic: ${map.columns}x${map.rows}"
        }
        assertTrue(bad.isEmpty(), "${bad.size}: ${bad.take(8)}")
    }
}
