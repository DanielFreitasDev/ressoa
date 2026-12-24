package app.ressoa.feature.editor

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import app.ressoa.data.SongOrigin
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.engine.factory.FilterStyle
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.shots.pass
import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditorShots {
    @get:Rule
    val shots = Shots()
    private val bench = Bench()

    private fun shoot(name: String, id: String, looks: List<Look> = Look.main, act: ComposeTestRule.() -> Unit = {}) = shots.take(
        name, looks,
        act = {
            // Cada foto abre a tela de novo, e a música que não é da pessoa volta a ser a original.
            bench.waitFor("a música abrir") { bench.state.song?.id == id }
            act()
        },
    ) { bench.Screen(id) }

    @Test
    fun `rolo de notas tocando`() {
        bench.open(ELISE)
        bench.playFrom(12)
        shoot("rolo", ELISE, Look.all)
    }

    @Test
    fun `musica cheia de faixas`() {
        bench.open(FIRST_LIGHT)
        bench.playFrom(40)
        shoot("rolo-cheio", FIRST_LIGHT)
    }

    @Test
    fun `bateria em passos`() {
        bench.open(FIRST_LIGHT)
        bench.show(Role.DRUMS)
        bench.playFrom(40)
        shoot("bateria", FIRST_LIGHT, Look.main + Look.LANDSCAPE_LIGHT + Look.TABLET)
    }

    @Test
    fun `bateria tocada a mao`() {
        fun played(piece: Drum, vararg at: Int) = at.map { Note(it, 60, piece.midi, 96) }
        val hits = played(Drum.KICK, 0, 975, 1_905) + played(Drum.SNARE, 472, 1_446) + played(Drum.HAT_CLOSED, 4, 236, 490, 715, 966, 1_195)
        val song = Song("batuque", "Batuque", listOf(Track(Role.DRUMS, "kit-808", hits.sortedBy { it.start })), lengthTicks = 3_840)
        bench.await { bench.data.songs.save(song, SongOrigin.RECORDED) }
        bench.open(song.id)
        shoot("bateria-tocada", song.id, listOf(Look.DARK, Look.LIGHT))
    }

    @Test
    fun `area escolhida`() {
        bench.open(ELISE)
        bench.state.seek(bench.state.bars.starts[4])
        val state = bench.state
        shoot("selecao", ELISE, Look.main + Look.LANDSCAPE_LIGHT) {
            // A placa só sabe o que mostra depois de medida.
            runOnIdle {
                state.view.moveTo(state.bars.starts[4].toDouble())
                val area = Area(state.bars.starts[4], state.bars.starts[6], 64, 90)
                state.selectArea(area)
                state.view.area = area
            }
        }
    }

    @Test
    fun `aviso de copia com faixas unidas`() {
        bench.open(FIRST_LIGHT)
        shoot("copia", FIRST_LIGHT, listOf(Look.DARK, Look.LANDSCAPE_LIGHT, Look.BIG_TEXT)) {
            runOnIdle {
                bench.state.addNote(480, 72)
                bench.state.clearSelection()
            }
        }
    }

    @Test
    fun `mesa das faixas`() {
        bench.open(ELISE)
        shoot("faixas", ELISE, Look.main + Look.LANDSCAPE_LIGHT) {
            runOnIdle { bench.state.toggleSilent(1) }
            onNodeWithText("Faixas").performClick()
        }
    }

    @Test
    fun `ajustes de uma faixa`() {
        bench.open(ELISE)
        shoot("faixa", ELISE) { onNodeWithText("Melodia").performClick() }
    }

    /** Uma gaveta ou página nova só existe depois de alguns quadros. */
    private fun ComposeTestRule.settle() = mainClock.pass(600)

    @Test
    fun `gaveta de timbres com os da pessoa`() {
        val bell = bench.design(
            "Sino da varanda", TimbreDesign().with(Knob.SUSTAIN, 0f).with(Knob.DECAY, 3f).withBars(listOf(1f, 0f, 0.6f, 0f, 0f, 0.4f)),
        )
        bench.design("Névoa", TimbreDesign().with(Knob.ATTACK, 0.6f).with(FilterStyle.OFF).withBars(listOf(1f, 0.8f, 0.6f, 0.5f)))
        bench.tone("Zumbido 60 Hz", ToneSettings(listOf(ToneVoice(hz = 60.0), ToneVoice(wave = WaveKind.SQUARE, hz = 90.0))))
        bench.open(ELISE)
        shoot("timbres", ELISE, Look.main + Look.SPLIT_SQUARE) {
            // A música pode ter acabado de abrir, sem quadro nenhum desenhado com ela.
            settle()
            runOnIdle { bench.state.setTimbre(0, bell) }
            bench.waitFor("a troca de timbre") { bench.song.tracks[0].timbre == bell }
            settle()
            onNode(hasText("Melodia") and hasClickAction()).performClick()
            settle()
            // Na tira da tela dividida, a linha do timbre fica embaixo da borda da gaveta.
            onNode(hasText("Timbre") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
            settle()
        }
    }

    @Test
    fun `timbre apagado`() {
        bench.open(ELISE)
        shoot("timbre-apagado", ELISE, listOf(Look.DARK)) {
            runOnIdle { bench.state.setTimbre(0, "user:apagado") }
            onNodeWithText("Melodia").performClick()
        }
    }

    @Test
    fun `faixas em ingles`() {
        bench.open(ROSE)
        shoot("faixas", ROSE, listOf(Look.ENGLISH)) { onNodeWithText("Tracks").performClick() }
    }

    @Test
    fun `papel da faixa nova`() {
        bench.open(ELISE)
        // Com a letra grande a célula fica fora da vista, no fim da fila.
        shoot(
            "faixa-nova", ELISE, listOf(Look.DARK, Look.BIG_TEXT)
        ) { onNodeWithText("Nova").performSemanticsAction(SemanticsActions.OnClick) }
    }

    @Test
    fun `musica inteira`() {
        bench.open(ELISE)
        shoot("musica", ELISE, Look.main + Look.LANDSCAPE_LIGHT) { onNodeWithText("Música").performClick() }
    }

    private companion object {
        /** Os nomes das faixas contam a história: só existem em português na música. */
        const val ROSE = "o-cravo-e-a-rosa"
    }
}
