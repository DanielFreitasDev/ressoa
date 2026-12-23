package app.ressoa.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import app.ressoa.design.RessoaTheme
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import androidx.activity.compose.setContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Músicas sem nada dentro, ou montadas de um jeito que o app não faz: a tela abre assim mesmo. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-xhdpi")
class OddSongTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val melody = Track(Role.MELODY, "piano", listOf(Note(0, 480, 60, 100)))
    private val plain = Song("estranha", "Estranha", listOf(melody), lengthTicks = 4 * Song.PPQ * 4)

    /** Abre e desenha a tela toda, e leva a agulha um compasso para a frente pela fita. */
    private fun open(song: Song): Bench {
        val bench = Bench(song)
        bench.state.open(song.id) { it }
        bench.waitFor("abrir") { bench.state.song != null }
        compose.activityRule.scenario.onActivity { it.setContent { RessoaTheme { bench.Screen(song.id) } } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Música inteira").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.waitForIdle()
        return bench
    }

    @Test
    fun `musica sem faixa nenhuma`() {
        val bench = open(plain.copy(tracks = emptyList()))
        bench.state.addTrack(Role.MELODY)
        assertEquals(1, bench.song.tracks.size)
    }

    @Test
    fun `musica sem duracao`() {
        val bench = open(plain.copy(tracks = listOf(melody.copy(notes = emptyList())), lengthTicks = 0))
        assertEquals(1, bench.state.bars.count)
        bench.state.addNote(0, 60)
        assertEquals(1, bench.song.noteCount)
    }

    @Test
    fun `compasso marcado so depois do fim`() {
        val bench = open(plain.copy(meters = listOf(MeterMark(plain.lengthTicks * 2, 3, 4))))
        assertEquals(0, bench.state.bars.starts.first())
    }

    @Test
    fun `apagar todas as notas deixa a tela de pe`() {
        val bench = open(plain)
        bench.state.select(bench.song.tracks[0].notes)
        bench.state.eraseSelection()
        compose.waitForIdle()
        assertEquals(0, bench.song.noteCount)
    }
}
