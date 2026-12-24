package app.ressoa.feature.create

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import app.ressoa.data.SongOrigin
import app.ressoa.playback.Layer
import app.ressoa.shots.Look
import app.ressoa.shots.Place
import app.ressoa.shots.Shots
import app.ressoa.shots.pass
import app.ressoa.sound.ui.rememberDeckGlow
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CreateShots {
    @get:Rule
    val shots = Shots(Place.AREA)

    private val app = App(seed = 3).enter()
    private val state = app.state

    @After
    fun fecha() = app.close()

    private fun compose(style: String, mood: Mood, notes: List<Int> = emptyList()) {
        val before = state.song?.id
        state.choose(Styles[style]!!, mood, 90)
        state.compose(notes)
        waitFor("a música nova") { state.song?.id != before }
        app.ready()
    }

    private fun shoot(
        name: String, looks: List<Look> = Look.main, settle: Long = 900, act: ComposeTestRule.() -> Unit = {},
    ) = shots.take(name, looks, settle, act) { Screen() }

    @Composable
    private fun Screen() = CreateScreen(state, rememberDeckGlow(state.deck), {}, {}, {}, Modifier.fillMaxSize())

    @Test
    fun `compor, tocando`() {
        compose("samba", Mood.HAPPY)
        app.pass(9.0)
        shoot("compor", Look.all)
    }

    @Test
    fun `composta de quatro notas`() {
        compose(Styles.songs[0].id, Mood.DREAMY, listOf(60, 67, 64, 72))
        app.pass(3.0)
        shoot("compor-das-notas")
    }

    @Test
    fun `gravada em Notas`() {
        val notes = listOf(60, 64, 67, 72, 67, 64, 60).mapIndexed { i, midi -> Note(i * Song.PPQ, Song.PPQ, midi, 90) }
        val tape = Track(Role.MELODY, "mallet", notes)
        val song = Song("gravada", "Gravação 23/12/2026 23:22", listOf(tape), lengthTicks = Song.PPQ * 8)
        app.await { songs.save(song, SongOrigin.RECORDED) }
        state.play(song.id)
        waitFor("a gravação") { state.song?.id == song.id }
        app.ready()
        shoot("gravada", listOf(Look.DARK, Look.LIGHT, Look.ENGLISH, Look.BIG_TEXT))
    }

    /** Dois compassos de bateria, sem melodia nenhuma. */
    private fun beat(): Song {
        val half = Song.PPQ / 2
        fun line(piece: Drum, vararg at: Int) = at.map { Note(it * half, 60, piece.midi, 100) }
        val hits = line(Drum.KICK, 0, 5, 8, 13) + line(Drum.SNARE, 2, 6, 10, 14) + line(Drum.HAT_CLOSED, *IntArray(16) { it })
        val tape = Track(Role.DRUMS, Kit.TR808.id, hits.sortedBy { it.start })
        return Song("batuque", "Batuque da noite", listOf(tape), lengthTicks = Song.PPQ * 8)
    }

    @Test
    fun `so a bateria gravada`() {
        app.await { songs.save(beat(), SongOrigin.RECORDED) }
        state.play("batuque")
        waitFor("a gravação") { state.song?.id == "batuque" }
        app.ready()
        state.panel = CreatePanel.LIBRARY
        shoot("lista-bateria", listOf(Look.DARK, Look.LIGHT))
    }

    @Test
    fun `todos os estilos`() = shoot("estilos", Look.main + Look.TABLET + Look.LANDSCAPE_BIG_TEXT) {
        // Na troca de aparência a gaveta continua aberta, e abrir de novo não muda nada.
        onNodeWithContentDescription("Ver todos os estilos").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.pass(960)
        onNodeWithText("Para cantar e dançar").assertIsDisplayed()
    }

    @Test
    fun `camadas travadas e uma calada`() {
        compose("samba", Mood.HAPPY)
        app.pass(5.0)
        state.panel = CreatePanel.LAYERS
        state.lock(Layer.MELODY, true)
        state.setLayer(Layer.CHORDS, false)
        shoot("camadas", Look.main + Look.ENGLISH)
    }

    @Test
    fun `timbre de uma camada`() {
        compose("samba", Mood.HAPPY)
        val mine = app.design("Sino da varanda")
        state.setTimbre(Layer.MELODY, mine)
        waitFor("a troca de timbre") { app.song.track(Role.MELODY)!!.timbre == mine }
        app.ready()
        state.panel = CreatePanel.LAYERS
        shoot("camada-timbre", listOf(Look.DARK, Look.LIGHT, Look.LANDSCAPE)) {
            onNodeWithContentDescription("Trocar o timbre de Melodia").performSemanticsAction(SemanticsActions.OnClick)
            mainClock.pass(960)
        }
    }

    @Test
    fun `quatro notas no teclado`() {
        // A escolha se fecha com a tela, então cada foto abre a sua.
        shoot("notas-teclado") {
            state.openPicker()
            state.picker!!.run { listOf(60, 67, 64).forEach { press(1, it, 0.8f); release(1) } }
        }
    }

    @Test
    fun `quatro notas digitadas`() {
        shoot("notas-digitadas") {
            state.openPicker()
            state.picker!!.run {
                type(true)
                "60".forEach(::digit)
                next()
                "261.63".forEach(::digit)
                next()
                "443".forEach(::digit)
            }
        }
    }

    @Test
    fun parecidas() {
        compose("samba", Mood.HAPPY)
        shoot("parecidas") {
            state.findSimilar()
            waitFor("as parecidas") { state.similar!!.let { s -> s.options.indices.all { s.options[it] != null || s.missing[it] } } }
            state.hear(state.similar!!.options.first { it != null }!!)
            waitFor("ouvir") { state.preview.state.value.let { !it.loading && it.song != null } }
            app.pass(3.0)
        }
    }

    @Test
    fun `lista vazia`() {
        state.panel = CreatePanel.LIBRARY
        shoot("lista-vazia")
    }

    private fun fill() {
        val songs = listOf(
            "samba" to Mood.HAPPY, Styles.songs[3].id to Mood.SAD, Styles.all[20].id to Mood.RESTLESS, Styles.songs[7].id to Mood.CALM,
            Styles.songs[9].id to Mood.FUNNY, Styles.all[30].id to Mood.HEROIC,
        )
        for ((style, mood) in songs) {
            compose(style, mood)
            state.save(freeTitle(app.song.title, app.library.map { it.title }))
            waitFor("salvar") { app.library.any { it.id == app.song.id } }
        }
        state.like(true)
        waitFor("gostar") { app.library.any { it.liked } }
        state.panel = CreatePanel.LIBRARY
        app.pass(4.0)
    }

    @Test
    fun `lista cheia`() {
        fill()
        shoot("lista", Look.main + Look.ENGLISH)
    }

    /** Sem toque: a ondulação dele é sorteada e mudaria a captura a cada vez. */
    private fun ComposeTestRule.openActions(title: String) {
        val more = hasContentDescription("Mais ações para $title")
        // `performScrollToNode` esperaria a rolagem acabar, e com o relógio parado ela nunca acaba.
        val row = app.library.indexOfFirst { it.title == title }
        if (onAllNodes(more).fetchSemanticsNodes().isEmpty()) {
            onNode(hasScrollToNodeAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(row) }
            mainClock.pass(300)
        }
        onNode(more).performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun `acoes de uma musica da lista`() {
        fill()
        val title = app.library[1].title
        shoot("lista-acoes") { openActions(title) }
    }

    @Test
    fun `acoes de uma linha baixa sobem para a vista`() {
        fill()
        val title = app.library[2].title
        shoot("lista-acoes-baixa") { openActions(title) }
    }

    @Test
    fun `apagada com desfazer`() {
        fill()
        shoot("lista-apagada", settle = 1_800) {
            state.removed ?: state.delete(app.library[1])
            waitFor("apagar") { state.removed?.let { gone -> app.library.none { it.id == gone.info.id } } == true }
            app.ready()
        }
    }

    @Test
    fun `dando nome`() = shoot("salvar") { onNodeWithText("Salvar").performClick() }
}
