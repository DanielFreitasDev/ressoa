package app.ressoa.feature.notes

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.ressoa.design.AreaBar
import app.ressoa.design.AreaTab
import app.ressoa.design.RessoaIcons
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.shots.pass
import app.ressoa.theory.Kit
import app.ressoa.theory.Pitch
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class NotesShots {
    @get:Rule
    val shots = Shots()

    private val bench = Bench()
    private val state = bench.state

    /** O alto e a barra das áreas do app, para a tela ter a altura que terá de verdade. */
    @Composable
    private fun Shell() {
        val glow = rememberNotesGlow(state)
        val tabs = listOf(
            AreaTab("Frequência", RessoaIcons.Frequency), AreaTab("Notas", RessoaIcons.Notes), AreaTab("Criar", RessoaIcons.Create),
            AreaTab("Músicas", RessoaIcons.Songs),
        )
        val screen: @Composable (Modifier) -> Unit = { NotesScreen(state, glow, {}, {}, {}, it) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth <= 600.dp && maxHeight <= 400.dp) {
                // Tela dividida: o tamanho já é o do miolo, sem o alto e sem a barra.
                screen(Modifier)
            } else if (maxHeight < 560.dp || maxWidth >= 840.dp) {
                Row {
                    AreaBar(tabs, 1, {}, glow, vertical = true)
                    Column(Modifier.weight(1f)) { Spacer(Modifier.height(48.dp)); screen(Modifier.weight(1f)) }
                }
            } else {
                Column {
                    Spacer(Modifier.height(80.dp))
                    screen(Modifier.weight(1f))
                    AreaBar(tabs, 1, {}, glow, vertical = false)
                }
            }
        }
    }

    private fun pass(millis: Long) = ShadowLooper.idleMainLooper(millis, TimeUnit.MILLISECONDS)

    private fun play(vararg notes: Int) = notes.forEach {
        state.hand.press(1, it, 0.8f)
        pass(460)
        state.hand.lift(1)
        pass(40)
    }

    /** Um dedo que fica na nota [midi], com o nome dela em qualquer das línguas. */
    private fun ComposeTestRule.hold(midi: Int) =
        onAllNodes(hasContentDescription(Pitch.name(midi)) or hasContentDescription(Pitch.name(midi, english = true))).onFirst()
            .performTouchInput { down(center) }

    private fun shoot(name: String, looks: List<Look> = Look.main, act: ComposeTestRule.() -> Unit = {}) {
        bench.waitFor("os desenhos") { !state.loading }
        shots.take(name, looks, act = { act(); Thread.sleep(400) }) { Shell() }
    }

    @Test
    fun teclado() = shoot("teclado", Look.all + Look.split)

    @Test
    fun `teclado com sugestoes`() = shoot("sugestoes", Look.main + Look.ENGLISH) {
        // As sugestões olham a frase inteira: a da foto anterior precisa ficar para trás, com o dedo já fora da tecla.
        state.hand.liftAll()
        pass(6_000)
        play(60, 62, 64, 67)
        hold(60)
        bench.advised()
    }

    @Test
    fun grade() {
        state.show(NotesTab.GRID)
        state.tune(Scale(2, ScaleKind.NORTHEASTERN))
        play(62, 66, 69)
        bench.advised()
        shoot("grade", Look.all + Look.split)
    }

    @Test
    fun escala() {
        state.show(NotesTab.GRID)
        shoot("escala") { onNodeWithContentDescription("Escala", substring = true).performClick() }
    }

    @Test
    fun teremim() {
        state.show(NotesTab.THEREMIN)
        shoot("teremim", Look.all + Look.split) { hold(64) }
    }

    @Test
    fun bateria() {
        state.show(NotesTab.DRUMS)
        shoot("bateria", Look.all + Look.split)
    }

    @Test
    fun `bateria brasileira`() {
        state.show(NotesTab.DRUMS)
        state.choose(Kit.BRAZIL.id)
        shoot("bateria-brasil", listOf(Look.DARK, Look.LIGHT))
    }

    @Test
    fun timbres() = shoot("timbres") {
        // O destaque tem a cor da nota que soa: a prova da foto anterior acaba antes, e a desta para na última nota.
        bench.waitFor("o silêncio") { bench.pass(50); state.heard == null }
        onNodeWithContentDescription("Timbre", substring = true).performClick()
        mainClock.pass(800)
        // Com a máquina ocupada, a gaveta demora mais a chegar.
        bench.waitFor("a gaveta") { mainClock.pass(20); onAllNodesWithText("Cravo").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Cravo").performClick()
        bench.waitFor("a última nota da prova") { bench.pass(20); state.heard?.mod(12) == 7 }
    }

    @Test
    fun gravando() = shoot("gravando", listOf(Look.DARK, Look.LIGHT)) {
        if (!state.recording) onNodeWithContentDescription("Gravar").performClick()
        // No meio de um segundo, para um quadro a mais ou a menos não mudar o contador da foto.
        val passed = state.seconds() - state.recordedFrom!!
        pass((((8.5 - passed) % 4 + 4) % 4 * 1000).toLong())
    }

    @Test
    fun gravado() {
        state.toggleRecording("Gravação")
        play(60, 60, 67, 67, 69, 69, 67, 65, 65, 64, 64, 62, 62, 60)
        state.toggleRecording("Gravação")
        bench.waitFor("a fita") { state.draft != null }
        shoot("gravado", Look.all + Look.split)
    }

    @Test
    fun andamento() {
        state.toggleRecording("Gravação")
        play(60, 60, 67, 67, 69, 69, 67, 65, 65, 64, 64, 62, 62, 60)
        state.toggleRecording("Gravação")
        bench.waitFor("a fita") { state.draft != null }
        shoot("andamento", Look.main + Look.ENGLISH + Look.TABLET + Look.split) {
            onNodeWithContentDescription("120", substring = true).performClick()
            mainClock.pass(800)
        }
    }

    @Test
    fun descartado() {
        state.toggleRecording("Gravação")
        play(60, 67, 69, 67)
        state.toggleRecording("Gravação")
        bench.waitFor("a fita") { state.draft != null }
        shoot("descartado", listOf(Look.DARK, Look.LIGHT, Look.BIG_TEXT, Look.LANDSCAPE)) { state.undoRemove(); state.discard() }
    }
}
