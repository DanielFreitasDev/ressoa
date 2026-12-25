package app.ressoa.feature.create

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import app.ressoa.design.RessoaTheme
import app.ressoa.playback.Layer
import app.ressoa.shots.pass
import app.ressoa.shots.turnReaderOn
import app.ressoa.sound.ui.rememberDeckGlow
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** O caminho de quem usa, só pelos toques, com o motor e o compositor de verdade. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-night-hdpi")
class CreateUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = App(seed = 5)
    private val state = app.state
    private var edited: String? = null
    private var shared: Song? = null

    @Before
    fun abre() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RessoaTheme { CreateScreen(state, rememberDeckGlow(state.deck), {}, { edited = it }, { shared = it }, Modifier.fillMaxSize()) }
        }
        app.ready("a música de abertura")
        settle()
    }

    @After
    fun fecha() = app.close()

    private fun settle() = compose.mainClock.pass(1_000)

    private fun node(name: String): SemanticsNodeInteraction {
        // O que tem descrição se acha por ela: a casa vazia de número 4 também mostra "4".
        val all = listOf(hasContentDescription(name), hasText(name)).map { compose.onAllNodes(it) }
            .firstOrNull { it.fetchSemanticsNodes().isNotEmpty() }
        return assertNotNull(all, "não está na tela: $name. Há ${words()}").onLast()
    }

    private fun words() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
        .flatMap { it.config[SemanticsProperties.Text] }

    private fun tap(name: String) {
        node(name).performClick()
        settle()
    }

    private fun wait(what: String, condition: () -> Boolean) {
        waitFor(what, condition)
        settle()
    }

    @Test
    fun `escolher estilo e clima, compor, tocar e voltar`() {
        val opening = app.song.id
        tap("Ver todos os estilos")
        tap("Samba")
        tap("Triste")
        assertEquals("samba" to Mood.SAD, state.style.id to state.mood)
        tap("Compor")
        wait("compor") { state.song?.id != opening }
        app.ready()
        assertEquals("samba", app.song.style)
        assertTrue(app.deck.playing.value)
        node("Samba, triste")
        tap("Pausar")
        assertTrue(!app.deck.playing.value)
        tap("Voltar à música de antes")
        wait("voltar") { state.song?.id == opening }
        tap("Avançar para a música seguinte")
        wait("avançar") { state.song?.id != opening }
    }

    @Test
    fun `travar tudo impede refazer, e com a melodia travada so o resto muda`() {
        tap("Camadas")
        val layers = Layer.entries.filter { it.isIn(app.song) }
        val names = Layer.entries.zip(listOf("Melodia", "Acordes", "Baixo", "Bateria", "Enfeites")).toMap()
        layers.forEach { tap("Travar ${names[it]}") }
        node("Refazer").assertIsNotEnabled()
        layers.drop(1).forEach { tap("Travar ${names[it]}") }
        node("Travar Melodia").assertIsOn()
        val before = app.song
        tap("Refazer")
        wait("refazer") { state.song?.id != before.id }
        fun Song.melody() = tracks.filter { it.role in Layer.MELODY.roles }
        assertEquals(before.melody(), app.song.melody())
        assertNotEquals(before.tracks, app.song.tracks)
        tap("Editar")
        assertEquals(app.song.id, edited)
    }

    @Test
    fun `quatro notas digitadas viram musica`() {
        tap("Compor a partir de 4 notas suas")
        tap("Digitar")
        for (hz in listOf("440", "494", "523", "440")) {
            hz.forEach { tap("$it") }
            tap("Próxima")
        }
        assertEquals(listOf(69, 71, 72, 69), state.picker?.notes)
        val before = app.song.id
        tap("Compor")
        wait("compor das notas") { state.song?.id != before }
        assertEquals(listOf(69, 71, 72, 69), state.recipe?.notes)
        assertNotNull(SeedMarks.find(app.song, listOf(69, 71, 72, 69)))
        node("A melodia começa pelas suas notas: Lá4, Si4, Dó5, Lá4")
    }

    @Test
    fun `parecidas, ouvir uma e ficar com ela`() {
        val base = app.song.id
        tap("Parecidas")
        wait("as parecidas") { state.similar!!.options.any { it != null } }
        wait("a primeira") { state.similar!!.options[0] != null || state.similar!!.missing[0] }
        val index = state.similar!!.options.indexOfFirst { it != null }
        val option = state.similar!!.options[index]!!
        tap("Parecida ${index + 1}")
        waitFor("ouvir") { state.preview.state.value.cue?.id == option.id }
        node("Ficar com esta")
        assertEquals(base, app.song.id)
        state.take(option)
        wait("ficar com ela") { state.song?.id == option.id }
    }

    @Test
    fun `salvar com nome, gostar, compartilhar, renomear, duplicar, apagar e desfazer`() {
        tap("Salvar")
        compose.onNode(hasSetTextAction()).performTextReplacement("Beira do rio")
        tap("Pronto")
        wait("salvar") { app.library.singleOrNull()?.title == "Beira do rio" }
        node("Beira do rio")
        tap("Gostei")
        wait("gostar") { app.library.single().liked }
        node("Gostei").assertIsOn()
        tap("Compartilhar")
        assertEquals("Beira do rio", shared?.title)

        tap("Minhas músicas")
        tap("Mais ações para Beira do rio")
        tap("Duplicar")
        wait("duplicar") { app.library.size == 2 }
        tap("Mais ações para Beira do rio (cópia)")
        tap("Renomear")
        compose.onNode(hasSetTextAction()).performTextReplacement("Foz")
        tap("Pronto")
        wait("renomear") { app.library.any { it.title == "Foz" } }
        tap("Mais ações para Foz")
        tap("Apagar")
        wait("apagar") { app.library.size == 1 }
        node("Foz apagada")
        tap("Desfazer")
        wait("desfazer") { app.library.size == 2 }
        node("Foz")
    }

    /** A peça em que o leitor de tela está. */
    private fun reading() = compose.onNode(isFocused())

    @Test
    fun `com o leitor de tela, dar um nome comeca pelo campo e continua pelo titulo`() {
        compose.activity.turnReaderOn()
        settle()
        node("Salvar").performClick()
        compose.mainClock.pass(150)
        val field = compose.onNode(hasSetTextAction())
        field.assertIsNotFocused()
        settle()
        field.assertIsFocused()
        field.performTextReplacement("Beira do rio")
        tap("Pronto")
        wait("salvar") { app.library.singleOrNull()?.title == "Beira do rio" }
        reading().assertTextEquals("Beira do rio")
    }

    @Test
    fun `com o leitor de tela, as 4 notas comecam pela primeira, e fechar volta para quem as abriu`() {
        compose.activity.turnReaderOn()
        settle()
        val opener = "Compor a partir de 4 notas suas"
        tap(opener)
        reading().assertContentDescriptionContains("Nota 1", substring = true)
        tap("Fechar")
        reading().assertContentDescriptionEquals(opener)
    }

    @Test
    fun `renomear outra musica com o campo aberto mostra o nome dela`() {
        tap("Salvar")
        compose.onNode(hasSetTextAction()).performTextReplacement("Beira do rio")
        tap("Pronto")
        wait("salvar") { app.library.singleOrNull()?.title == "Beira do rio" }
        tap("Minhas músicas")
        tap("Mais ações para Beira do rio")
        tap("Duplicar")
        wait("duplicar") { app.library.size == 2 }
        tap("Mais ações para Beira do rio")
        tap("Renomear")
        compose.onNode(hasSetTextAction()).performTextReplacement("Foz")
        settle()
        tap("Mais ações para Beira do rio (cópia)")
        tap("Renomear")
        compose.onNode(hasSetTextAction() and hasText("Beira do rio (cópia)")).assertExists()
    }

    @Test
    fun `o espaco volta a tocar e parar depois de dar um nome`() {
        tap("Salvar")
        tap("Pronto")
        wait("salvar") { app.library.isNotEmpty() }
        for (on in listOf(true, false)) {
            compose.onAllNodes(isRoot())[0].performKeyInput { pressKey(Key.Spacebar) }
            settle()
            assertEquals(on, app.deck.playing.value)
        }
    }

    @Test
    fun `volume e liga e desliga de cada camada`() {
        tap("Camadas")
        val slides = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
        compose.onAllNodes(hasContentDescription("Melodia", substring = true) and slides)[0]
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        settle()
        assertEquals(-12f, app.song.gain(Layer.MELODY), 0.1f)
        tap("Melodia")
        assertTrue(Layer.MELODY in app.deck.state.value.silent)

        // Calada ou travada, a camada continua assim com a aba fechada, e a aba conta.
        app.state.lock(Layer.MELODY, true)
        app.state.lock(Layer.BASS, true)
        settle()
        val said = compose.onNodeWithText("Camadas").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        assertEquals("3 mudanças", said)
    }

    @Test
    fun `trocar o timbre de uma camada`() {
        val mine = app.design("Sino da varanda")
        tap("Camadas")
        tap("Trocar o timbre de Melodia")
        // A fila de abas começa na família do timbre de agora, com "Meus" fora da vista.
        compose.onAllNodes(hasText("Meus"))[0].performSemanticsAction(SemanticsActions.OnClick)
        settle()
        settle()
        tap("Sino da varanda")
        assertNotEquals(mine, app.song.track(Role.MELODY)!!.timbre, "o primeiro toque só deixa ouvir")
        tap("Usar Sino da varanda")
        wait("trocar") { app.song.track(Role.MELODY)!!.timbre == mine }
        app.ready()
        settle()
        val slides = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
        compose.onNode(hasContentDescription("Melodia, Sino da varanda") and slides).assertExists()
    }

    @Test
    fun `o nome escrito durante a composicao vai para a musica que estava na tela`() {
        val named = app.song.id
        tap("Compor")
        tap("Salvar")
        compose.onNode(hasSetTextAction()).performTextReplacement("A de antes")
        wait("a nova abrir") { state.writing == null && state.song?.id != named }
        app.ready()
        settle()
        val fresh = app.song.title
        tap("Pronto")
        wait("salvar") { app.library.isNotEmpty() }
        assertEquals(listOf(named to "A de antes"), app.library.map { it.id to it.title })
        assertEquals(fresh, app.song.title)
        assertNotNull(app.await { songs.recipe(named) })
    }

    @Test
    fun `um nome longo demais se encurta aos poucos`() {
        val long = "Marchinha da grande viagem do trem que nunca chega na estação"
        state.save(long)
        wait("salvar") { app.library.singleOrNull()?.title == long }
        tap("Já está em Minhas músicas. Mudar o nome")
        val field = compose.onNode(hasSetTextAction())
        fun write(name: String, shown: String = name) {
            field.performTextReplacement(name)
            settle()
            field.assertTextEquals(shown)
        }
        write(long.dropLast(1))
        write("$long!", shown = long.dropLast(1))
        write(long.take(45))
        write(long.take(12))
        write(long.take(41), shown = long.take(12))
        tap("Pronto")
        wait("o nome curto") { app.library.single().title == long.take(12).trim() }
    }

    @Test
    fun `o caminho para todos os estilos fica a vista com qualquer estilo escolhido`() {
        for (style in listOf(Styles.songs.last(), ClubStyles.all.last(), Styles.songs.first())) {
            state.choose(style)
            // A faixa anda sozinha até a casa escolhida.
            repeat(4) { settle() }
            compose.onNodeWithText(style.pt).assertIsDisplayed()
            compose.onNodeWithContentDescription("Ver todos os estilos").assertIsDisplayed()
        }
    }

    @Test
    fun `sem melodia, refazer continua ligado mesmo com o resto travado`() {
        app.deck.replace(app.song.run { copy(tracks = tracks.map { if (it.role == Role.MELODY) it.copy(notes = emptyList()) else it }) })
        app.ready()
        tap("Camadas")
        Layer.entries.filter { it.isIn(app.song) }.forEach { state.lock(it, true) }
        settle()
        node("Refazer escreve a melodia")
        val before = app.song.id
        tap("Refazer")
        wait("refazer") { state.song?.id != before }
        assertTrue(app.song.track(Role.MELODY)!!.notes.isNotEmpty())
    }
}
