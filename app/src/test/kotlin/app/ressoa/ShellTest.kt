package app.ressoa

import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import app.ressoa.shots.pass
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StillSound
import app.ressoa.visual.android.StageRequest
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** O app montado, com o motor, o banco e a interface de verdade. */
@RunWith(RobolectricTestRunner::class)
@Config(application = RessoaApp::class, qualifiers = "pt-rBR-w384dp-h832dp", shadows = [SilentOutput::class])
class ShellTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<RessoaApp>()
    private val stage get() = app.container.stage
    private var open by mutableStateOf(true)
    private lateinit var back: OnBackPressedDispatcher
    private lateinit var view: View

    @Before
    fun abre() {
        // Com som, a tela nunca sossega: o relógio só anda quando o teste manda.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            view = LocalView.current
            if (open) RessoaRoot(app.container)
        }
        waitFor("o app abrir") { effectButton() }
    }

    @After
    fun fecha() {
        // A tela sai antes do motor que ela consulta.
        open = false
        waitFor("a tela sair") { !effectButton() }
        app.scope.cancel()
        app.container.hub.engine.close()
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 60_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
            compose.mainClock.pass(50)
        }
    }

    private fun effectButton() = compose.onAllNodes(hasContentDescription("Efeito: ", substring = true)).fetchSemanticsNodes().isNotEmpty()

    /** Com o celular travado, os dois toques chegam antes de a tela mudar. */
    @Test
    fun `voltar duas vezes no mesmo quadro para em Frequencia`() {
        compose.onNodeWithContentDescription("Ajustes").performClick()
        waitFor("Ajustes por cima") { !effectButton() }
        compose.runOnUiThread { repeat(2) { back.onBackPressed() } }
        waitFor("a volta") { effectButton() }
    }

    @Test
    fun `a prancheta de desenhar toma o lugar do palco e o devolve`() {
        assertFalse(stage.request.paused)
        compose.runOnUiThread { app.container.frequency.startDrawing() }
        waitFor("o palco parar") { stage.request.paused }
        assertFalse(effectButton(), "por trás da prancheta não há efeito para escolher")
        compose.onNodeWithText("Pronto").performClick()
        waitFor("o palco voltar") { !stage.request.paused && effectButton() }
    }

    /** O nome da música fica logo abaixo do retrato: o de outra tela, ali, parece ser o dela. */
    @Test
    fun `em Criar, a musica de outra tela nao fica parada no palco`() {
        val create = app.container.create
        val songs = app.container.songs
        compose.onNodeWithText("Criar").performClick()
        waitFor("a primeira música de Criar") { create.deck.state.value.compiled != null }
        assertEquals(StillSound.NONE, stage.request.still, "nada tocou ainda")

        create.deck.toggle()
        waitFor("a de Criar no motor") { stage.request.still == StillSound.SONG }
        create.deck.toggle()
        songs.deck.open(other)
        waitFor("a de Músicas no motor") { stage.request.still == StillSound.NONE }
        compose.onNodeWithText("Músicas").performClick()
        waitFor("a área dela") { stage.request.still == StillSound.SONG }
        compose.onNodeWithText("Frequência").performClick()
        waitFor("uma área de ondas") { stage.request.still == StillSound.LAST }
    }

    private fun SemanticsNode.name() =
        (config.getOrNull(SemanticsProperties.ContentDescription) ?: config.getOrNull(SemanticsProperties.Text))?.joinToString()

    /** Tudo o que se toca, com o lugar de cada um. O palco também se toca, e não é tecla. */
    private fun keys(): Set<Pair<String?, Rect>> = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        .filter { it.name()?.startsWith("Palco") != true && it.size.height > 0 }.map { it.name() to it.boundsInRoot }.toSet()

    private fun go(area: String) {
        compose.onNodeWithText(area).performClick()
        compose.mainClock.pass(1_500)
    }

    /** Enquanto Criar escreve a primeira música, a linha de cima dela é outra, e a estrela fica em outro lugar. */
    private fun openFirstSong() {
        go("Criar")
        waitFor("a primeira música de Criar") { app.container.create.deck.state.value.compiled != null }
    }

    private fun pauseOther() {
        val deck = app.container.songs.deck
        deck.open(other)
        waitFor("a música chegar") { deck.state.value.compiled != null }
        deck.toggle()
        compose.mainClock.pass(1_500)
    }

    /** Deitado, cada linha conta: a música em pausa já tirou das teclas a altura que elas não tinham. */
    @Test
    @Config(qualifiers = LYING)
    fun `deitado, a musica de outra tela nao muda nenhuma tecla de lugar`() {
        openFirstSong()
        val before = AREAS.associateWith { go(it); keys() }
        pauseOther()
        for (area in AREAS) {
            go(area)
            val moved = before.getValue(area) - keys()
            assertTrue(moved.isEmpty(), "em $area, saiu do lugar: $moved")
        }
    }

    /**
     * A areia fica onde não há nada para ler nem tocar, e nenhuma faixa limpa parte a figura em duas. Em tela baixa pode não haver
     * palco.
     */
    private fun checkSand(low: Boolean = false) {
        val dp = app.resources.displayMetrics.density
        val wrong = ArrayList<String>()
        for (paused in listOf(false, true)) {
            if (paused) pauseOther()
            for (area in AREAS.dropLast(1)) {
                go(area)
                val where = if (paused) "$area com música em pausa" else area
                if (stage.crowded && low && paused) continue
                assertFalse(stage.crowded, "$where: não sobrou palco")
                val focus = assertNotNull(stage.request.focus, "$where: o palco não diz onde está")
                val asked = stage.request.covered.values.distinct()
                val covered = asked.filter { r -> asked.none { it != r && it.intersect(r) == r } }
                if (covered.size > StageSettings.COVERS) wrong += "$where: ${covered.size} áreas limpas, mais do que os efeitos aceitam"
                for (rect in covered) {
                    val cut = rect.intersect(focus)
                    if (minOf(cut.width, cut.height) > 12 * dp) wrong += "$where: $rect atravessa o palco $focus"
                }
                // O disco de gravar é um corpo opaco, e a areia encosta nele como em uma pedra.
                for ((name, place) in keys()) if (name != "Gravar" && covered.none { it.contains(place.center) }) {
                    wrong += "$where: \"$name\" em cima da areia, em $place"
                }
            }
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test
    fun `em pe, a areia desvia de tudo o que se toca`() = checkSand()

    @Test
    @Config(qualifiers = LYING)
    fun `deitado, a areia desvia de tudo o que se toca`() = checkSand()

    @Test
    @Config(qualifiers = "pt-rBR-w1280dp-h752dp-land")
    fun `no tablet, a areia desvia de tudo o que se toca`() = checkSand()

    /** A parte maior de uma tela dividida: ainda há palco, e ele é baixo. */
    @Test
    @Config(qualifiers = "pt-rBR-w384dp-h551dp")
    fun `em dois tercos da tela, a areia desvia de tudo o que se toca`() = checkSand(low = true)

    /** As formas passavam por cima dos nomes da bateria: sem área livre, o palco usava a janela inteira. */
    @Test
    @Config(qualifiers = HALF)
    fun `em meia tela, nada se desenha por tras do que se le`() {
        for (area in AREAS.dropLast(1)) {
            go(area)
            assertTrue(stage.request.paused, "em $area, o palco segue desenhando")
        }
        go("Notas")
        for ((tab, drawn) in listOf("Bateria" to false, "Grade" to true, "Teremim" to true, "Teclado" to false)) {
            go(tab)
            assertEquals(!drawn, stage.request.paused, "$tab: a grade e o teremim são tocados em cima do desenho, e o resto não")
        }
        go("Frequência")
        compose.onNodeWithContentDescription("Ver em tela cheia").performClick()
        compose.mainClock.pass(1_500)
        assertFalse(stage.request.paused, "em tela cheia ele volta")
    }

    /** As barras do Android, em pixels: elas somem e voltam andando. */
    private fun bars(size: Int) = compose.runOnUiThread {
        val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, size, 0, size)).build()
        ViewCompat.dispatchApplyWindowInsets(view, insets)
    }

    /**
     * Por um quadro, a figura pulava para o meio da tela e voltava: a área que sumia seguia as barras do Android e se dizia dona do
     * palco.
     */
    @Test
    fun `em tela cheia, a area que some nao toma o palco de volta`() {
        bars(90)
        go("Frequência")
        val area = assertNotNull(stage.request.place)
        doubleTapStage()
        val owners = (80 downTo 0 step 10).map { size ->
            bars(size)
            compose.mainClock.pass(16)
            stage.request.place!!
        }
        val whole = compose.onNodeWithContentDescription("Sair da tela cheia").fetchSemanticsNode().boundsInRoot
        assertTrue(area.height < whole.height / 2)
        assertEquals(setOf(whole), owners.toSet())
    }

    private fun openPlay() {
        compose.onNodeWithContentDescription("Brincar").performClick()
        compose.mainClock.pass(1_500)
        compose.onNodeWithText("Começar").performClick()
        compose.mainClock.pass(1_500)
    }

    private fun leavePlay() = compose.onNodeWithContentDescription("Sair de Brincar").performSemanticsAction(SemanticsActions.OnClick)

    /** Enquanto sumia, a cena da criança se espremia entre o alto e a barra das áreas. */
    private fun checkLeavingPlay() {
        fun places() = listOf("Sair de Brincar", "Fogos", "Tambores", "Jogo: ache a nota")
            .associateWith { compose.onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
        bars(90)
        go("Frequência")
        openPlay()
        val before = places()
        leavePlay()
        compose.mainClock.pass(48)
        assertEquals(before, places())
        compose.mainClock.pass(1_500)
        assertTrue(effectButton(), "a área não voltou")
    }

    @Test
    fun `o Brincar some do tamanho em que estava`() = checkLeavingPlay()

    @Test
    @Config(qualifiers = LYING)
    fun `deitado, o Brincar some do tamanho em que estava`() = checkLeavingPlay()

    @Test
    @Config(qualifiers = HALF)
    fun `em meia tela, sair do Brincar nao acorda o palco atras dos controles`() {
        go("Notas")
        openPlay()
        assertTrue(stage.request.paused, "com o Brincar aberto, ninguém vê o palco")
        leavePlay()
        compose.mainClock.pass(1_500)
        assertTrue(stage.request.paused)
    }

    /** No caminho, as palavras da gaveta passavam por trás das palavras da barra. */
    @Test
    fun `a gaveta de uma area nao passa por tras da barra de baixo`() {
        go("Notas")
        val bar = compose.onNodeWithText("Criar").fetchSemanticsNode().boundsInRoot.top
        val inside = hasAnyAncestor(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Timbres"))
        compose.onNode(hasContentDescription("Timbre: ", substring = true)).performClick()
        var seen = 0
        repeat(40) {
            compose.mainClock.pass(16)
            val pieces = compose.onAllNodes(inside).fetchSemanticsNodes().filter { it.boundsInRoot.height > 0f }
            seen = maxOf(seen, pieces.size)
            val behind = pieces.filter { it.boundsInRoot.bottom > bar + 1f }.map { it.name() }
            assertEquals(emptyList(), behind, "no quadro $it")
        }
        assertTrue(seen > 5, "a gaveta não abriu")
    }

    private fun openEffects(area: String = "Frequência"): Rect {
        compose.onNode(hasContentDescription("Efeito: ", substring = true)).performClick()
        compose.mainClock.pass(1_500)
        val sheet = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Efeito em $area")
        return compose.onNode(sheet).fetchSemanticsNode().boundsInRoot
    }

    /** O lado do palco que a gaveta move, a cada quadro do que [action] começa. */
    private fun follow(side: (Rect) -> Float, action: () -> Unit): List<Float> {
        val path = arrayListOf(side(stage.request.focus!!))
        action()
        repeat(90) {
            compose.mainClock.pass(16)
            path += side(stage.request.focus!!)
        }
        return path
    }

    /** Uma gaveta corre e chega devagar. Depois do passo maior, um passo que volta a crescer é o desenho dando um salto. */
    private fun assertGlides(path: List<Float>) {
        val steps = path.zipWithNext { a, b -> abs(b - a) / compose.density.density }
        val fastest = steps.indices.maxBy { steps[it] }
        assertTrue(steps[fastest] > 1f, "o palco não se mexeu")
        val jumps = (fastest + 1..steps.lastIndex).filter { steps[it] > steps[it - 1] + 3 }
        assertTrue(jumps.isEmpty(), "salto nos quadros $jumps. Passos, em dp: ${steps.joinToString(" ") { "%.1f".format(it) }}")
    }

    /** Quem escolhe um efeito quer vê-lo inteiro: o cone aparecia cortado ao meio pela gaveta. */
    @Test
    fun `a gaveta empurra o desenho para cima dela, e fechada o devolve`() {
        go("Frequência")
        val whole = assertNotNull(stage.request.focus)
        val sheet = openEffects()
        assertTrue(sheet.top < whole.bottom, "a gaveta nem chega ao palco")
        val left = assertNotNull(stage.request.focus)
        assertEquals(whole.copy(bottom = left.bottom), left, "só o lado de baixo muda")
        assertTrue(left.bottom < sheet.top && left.height > whole.height / 2, "sobrou $left de $whole, com a gaveta em $sheet")
        compose.onNodeWithContentDescription("Fechar").performClick()
        compose.mainClock.pass(1_500)
        assertEquals(whole, stage.request.focus)
    }

    @Test
    @Config(qualifiers = LYING)
    fun `deitado, a gaveta fica do lado, e o desenho nao se mexe`() {
        go("Frequência")
        val whole = assertNotNull(stage.request.focus)
        openEffects()
        assertEquals(whole, stage.request.focus)
    }

    /** O palco das Notas vai de um lado ao outro da tela deitada, e a gaveta fica na frente da metade direita. */
    @Test
    @Config(qualifiers = LYING)
    fun `deitado, em Notas, o desenho passa para o lado da gaveta`() {
        go("Notas")
        val whole = assertNotNull(stage.request.focus)
        val sheet = openEffects("Notas")
        assertTrue(sheet.left < whole.center.x, "a gaveta nem chega ao meio do palco")
        val left = assertNotNull(stage.request.focus)
        assertEquals(whole.copy(right = left.right), left, "só o lado direito muda")
        assertTrue(left.right < sheet.left && left.right > sheet.left - whole.width / 10, "sobrou $left de $whole, com a gaveta em $sheet")
        assertGlides(follow(Rect::right) { compose.onNodeWithContentDescription("Fechar").performClick() })
        assertEquals(whole, stage.request.focus)
        assertGlides(follow(Rect::right) { compose.onNode(hasContentDescription("Efeito: ", substring = true)).performClick() })
    }

    @Test
    fun `a gaveta que desce na tela cheia nao da um salto no fim`() {
        go("Frequência")
        openEffects()
        val shown = compose.onNode(hasContentDescription("Palco", substring = true))
        assertGlides(follow(Rect::bottom) { shown.performTouchInput { doubleClick(topCenter + Offset(0f, height / 4f)) } })
        assertEquals(compose.onNodeWithContentDescription("Sair da tela cheia").fetchSemanticsNode().boundsInRoot, stage.request.focus)
    }

    /**
     * O lugar dos controles ficava vazio até eles acabarem de sumir. O palco precisa saber no mesmo quadro que os textos vão sair, ou que
     * vão voltar: é com a tela que a areia anda.
     */
    @Test
    fun `os textos saem do palco no quadro em que a tela cheia abre, e voltam no quadro em que ela fecha`() {
        go("Frequência")
        val texts = stage.request.covered.values.toSet()
        val area = stage.request.place
        assertTrue(texts.size > 1)

        /** O que o palco sabia no quadro em que trocou de tela. */
        fun change(from: Rect?): StageRequest {
            for (frame in 1..10) {
                compose.mainClock.pass(16)
                if (stage.request.place != from) return stage.request
            }
            error("o palco não trocou de tela")
        }
        doubleTapStage()
        val whole = change(area)
        assertEquals(emptyMap(), whole.covered)
        compose.onNodeWithContentDescription("Roda de frequência", substring = true).assertExists("os controles ainda estariam sumindo")
        compose.mainClock.pass(600)
        assertEquals(emptyMap(), stage.request.covered)

        doubleTapStage("Sair da tela cheia")
        val back = change(whole.place)
        assertEquals(area, back.place)
        // A largura do número só se sabe ao desenhá-lo, e o palco ainda o espera por três quadros.
        val late = texts - back.covered.values.toSet()
        assertTrue(late.size <= 1, "ainda faltam $late")
        compose.mainClock.pass(32)
        assertEquals(texts, stage.request.covered.values.toSet())
    }

    /** O dedo entra pela borda, arrasta e solta: a tela de trás aparece enquanto ele anda. */
    private fun swipeBack() {
        pull()
        compose.runOnUiThread { back.onBackPressed() }
    }

    private fun pull() {
        compose.runOnUiThread { back.dispatchOnBackStarted(BackEventCompat(0f, 900f, 0f, BackEventCompat.EDGE_LEFT)) }
        for (step in 1..4) {
            compose.mainClock.pass(32)
            val here = BackEventCompat(60f * step, 900f, step / 10f, BackEventCompat.EDGE_LEFT)
            compose.runOnUiThread { back.dispatchOnBackProgressed(here) }
        }
        compose.mainClock.pass(32)
    }

    /**
     * A área que o gesto mostra vinha sem o alto e sem a barra, e tudo saltava quando o dedo soltava. A tela que sai encolhia entre os dois
     * enquanto sumia.
     */
    private fun checkPreview() {
        openFirstSong()
        pauseOther()
        for (area in AREAS) {
            go(area)
            val home = keys()
            compose.onNodeWithContentDescription("Ajustes").performClick()
            compose.mainClock.pass(48)
            assertEquals(emptySet(), home - keys(), "$area, enquanto Ajustes chega")
            compose.mainClock.pass(1_500)
            val settings = keys()
            pull()
            assertEquals(emptySet(), home - keys(), "$area, com o dedo no meio do gesto")
            compose.runOnUiThread { back.onBackPressed() }
            compose.mainClock.pass(48)
            assertEquals(emptySet(), home + settings - keys(), "$area, com Ajustes saindo")
            compose.mainClock.pass(1_500)
            assertEquals(home, keys(), "$area, no fim")
        }
    }

    @Test
    fun `em pe, a volta mostra a area ja no lugar`() = checkPreview()

    @Test
    @Config(qualifiers = LYING)
    fun `deitado, a volta mostra a area ja no lugar`() = checkPreview()

    @Test
    fun `dois toques seguidos na seta voltam uma tela so`() {
        go("Notas")
        compose.onNodeWithContentDescription("Ajustes").performClick()
        compose.mainClock.pass(1_500)
        val arrow = compose.onNodeWithContentDescription("Voltar").fetchSemanticsNode().boundsInRoot.center
        for (wait in listOf(48L, 1_500L)) {
            compose.onRoot().performTouchInput { click(arrow) }
            compose.mainClock.pass(wait)
        }
        assertTrue(hears("Notas"))
    }

    private fun hears(area: String) =
        compose.onNodeWithText(area).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true

    /** O toque duplo que abre a tela cheia, em um pedaço do palco sem texto nenhum por cima. */
    private fun doubleTapStage(name: String = "Palco") = compose.onNode(hasContentDescription(name, substring = true))
        .performTouchInput { doubleClick(topCenter + Offset(0f, height / 4f)) }

    @Test
    fun `voltar no meio da troca de area leva a Frequencia`() {
        for (wait in listOf(16L, 60L, 120L, 200L, 300L)) {
            go("Criar")
            compose.onNodeWithText("Notas").performClick()
            compose.mainClock.pass(wait)
            swipeBack()
            compose.mainClock.pass(1_500)
            assertTrue(hears("Frequência"), "voltando $wait ms depois de tocar em Notas")
        }
    }

    /** O toque que cai no quadro em que a troca de antes acaba. `ScreensTest` passa por todos os quadros. */
    @Test
    fun `tocar em outra area no fim da troca nao derruba o app`() {
        go("Criar")
        for (wait in 176L..272L step 16) {
            compose.onNodeWithText("Notas").performClick()
            compose.mainClock.pass(wait)
            compose.onNodeWithText("Criar").performClick()
            compose.mainClock.pass(800)
            assertTrue(hears("Criar"), "tocando em Criar $wait ms depois de Notas")
        }
    }

    private companion object {
        /** A janela do S24 Ultra deitado, sem as barras do Android. */
        const val LYING = "pt-rBR-w832dp-h336dp-land"

        /** Metade da tela dela em pé, sem a barra de gestos. */
        const val HALF = "pt-rBR-w384dp-h387dp"
        val AREAS = listOf("Notas", "Criar", "Frequência", "Músicas")
        val other = Song("outra", "Outra", listOf(Track(Role.MELODY, "sine", listOf(Note(0, 480, 60, 90)))), lengthTicks = 1_920)
    }
}
