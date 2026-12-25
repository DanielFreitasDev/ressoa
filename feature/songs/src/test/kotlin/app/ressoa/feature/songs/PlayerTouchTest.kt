package app.ressoa.feature.songs

import android.app.Application
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.design.RessoaTheme
import app.ressoa.design.RessoaType
import app.ressoa.design.SongShape
import app.ressoa.design.ThemeChoice
import app.ressoa.design.fittingNames
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.OutputParam
import app.ressoa.playback.FileDeck
import app.ressoa.playback.Layer
import app.ressoa.playback.PhoneAudio
import app.ressoa.playback.SongDeck
import app.ressoa.shots.muteHub
import app.ressoa.shots.pass
import app.ressoa.shots.turnReaderOn
import app.ressoa.songs.SongCatalog
import app.ressoa.songs.ToneCatalog
import app.ressoa.sound.ui.clock
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.ModeChange
import app.ressoa.theory.vary.Ornament
import app.ressoa.theory.vary.RhythmChange
import app.ressoa.theory.vary.Variation
import java.util.concurrent.TimeUnit
import kotlin.math.log10
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** O que o dedo e o leitor de tela encontram em Músicas. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w1300dp-h900dp-mdpi")
class PlayerTouchTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val hub = muteHub(context, scope)
    private val audio = PhoneAudio(context, scope)
    private val catalog = SongCatalog(context.assets)
    private val shakeHz = MutableStateFlow(60.0)
    private val state = SongsState(
        hub, SongDeck(hub, scope, {}, { 60.0 }), FileDeck(context, hub, scope, audio), catalog, RessoaData(context, scope), audio, scope,
        toneDeck = SongDeck(hub, scope, {}, { 60.0 }), ToneCatalog(context.assets), shakeHz,
    )
    private var size by mutableStateOf(DpSize(384.dp, 680.dp))

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
    }

    private fun open() {
        waitFor("o catálogo") { state.songs.isNotEmpty() }
        compose.setContent {
            RessoaTheme(ThemeChoice.DARK) {
                Box(Modifier.requiredSize(size.width, size.height)) {
                    SongsScreen(state, rememberSongGlow(state) { null }, onFullScreen = {}, onShare = {}, onRingtone = { _, _ -> })
                }
            }
        }
        compose.waitForIdle()
    }

    /** Abre a música parada: com som, a tela nunca fica ociosa. */
    private fun openPlayer(panel: PlayerPanel, song: String = "fur-elise") {
        waitFor("o catálogo") { state.songs.isNotEmpty() }
        state.panel = panel
        state.play(state.songs, state.songs.indexOfFirst { it.id == song }, english = false)
        waitFor("a música") { state.deck.state.value.let { !it.loading && it.song != null } }
        state.deck.toggle()
        hub.engine.render(48_000)
        open()
    }

    /** Quanto de um sub sozinho chega à saída, em dB. */
    private fun bass(): Double {
        hub.bank.assign(hub.engine, LiveNotes.FIRST_CHANNEL, Role.BASS, "sub")
        hub.engine.render(96_000)
        val note = hub.note(33f)
        hub.engine.render(24_000)
        val power = hub.engine.render(24_000).sumOf { it.toDouble() * it } / 48_000
        hub.engine.live.release(note)
        return 10 * log10(power)
    }

    /** Abre [song] e a deixa parada, com o tocador ainda no comando da saída. */
    private fun load(song: String) {
        state.play(state.songs, state.songs.indexOfFirst { it.id == song }, english = false)
        waitFor(song) { state.deck.state.value.let { !it.loading && it.cue?.id == song && it.song != null } }
        state.deck.toggle()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun `com o leitor de tela, abrir uma musica segue pelo titulo, e voltar segue pela linha dela`() {
        shadowOf(compose.activity.getSystemService(AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        open()
        // Com música tocando, a tela nunca para: o relógio anda à mão.
        compose.mainClock.autoAdvance = false
        val name = "Für Elise"
        fun reading() = compose.onNode(isFocused())

        compose.onNodeWithText(name).performClick()
        waitFor("a música") { state.deck.state.value.let { !it.loading && it.song != null } }
        compose.mainClock.pass(1_000)
        reading().assertTextEquals(name).assertHasNoClickAction()

        compose.onNodeWithContentDescription(context.getString(R.string.player_list)).performClick()
        compose.mainClock.pass(1_000)
        reading().assertTextContains(name).assertHasClickAction()
    }

    @Test
    fun `a aba aberta continua a mesma peca quando a primeira favorita traz outra`() {
        open()
        fun tab() = compose.onNodeWithText(context.getString(R.string.shelf_christmas))
        tab().performClick()
        compose.waitForIdle()
        val before = tab().fetchSemanticsNode().id
        state.toggleFavorite("fur-elise")
        waitFor("a favorita") { state.favorites.value.isNotEmpty() }
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.shelf_favorites)).assertExists()
        // Se virasse outra peça, o leitor de tela largaria a estrela em que a pessoa estava e iria para as abas.
        assertEquals(before, tab().fetchSemanticsNode().id)
    }

    @Test
    fun `o teclado de Junto acompanha a melodia, menos com o leitor de tela`() {
        openPlayer(PlayerPanel.ALONG)
        compose.mainClock.autoAdvance = false
        state.deck.toggle()
        val total = state.deck.state.value.song!!.seconds
        val keys = (21..108).associateBy { Pitch.name(it) }
        val named = SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)

        /** A tecla mais grave à vista em cada ponto da música. */
        fun lowest() = (1..20).map { part ->
            state.deck.seek(total * part / 21)
            hub.engine.render(4_800)
            ShadowLooper.idleMainLooper(40, TimeUnit.MILLISECONDS)
            compose.mainClock.pass(100)
            compose.onAllNodes(named).fetchSemanticsNodes()
                .mapNotNull { keys[it.config[SemanticsProperties.ContentDescription].single()] }.min()
        }.toSet()
        assertTrue(lowest().size > 1, "o teclado ficou parado")
        compose.activity.turnReaderOn()
        compose.mainClock.pass(300)
        assertEquals(1, lowest().size, "a tecla em que a pessoa estava virou outra")
    }

    @Test
    fun `a fita diz o lugar da musica, e pula com ela`() {
        openPlayer(PlayerPanel.SKIN)
        val tape = compose.onNodeWithContentDescription("Lugar na música")
        val total = state.deck.state.value.song!!.seconds
        fun told() = tape.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("0:00 de ${clock(total.toInt())}", told())

        tape.performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        assertEquals(total / 2, state.deck.position(), 3.0)
        assertEquals("${clock((state.deck.position() + 0.01).toInt())} de ${clock(total.toInt())}", told())
    }

    @Test
    fun `o grave cortado na mesa nao segue para a musica que nao tem mesa`() {
        waitFor("o catálogo") { state.songs.isNotEmpty() }
        load("ea05-subsolo")
        val before = bass()
        state.setLive(OutputParam.BASS_DB, -12f)
        state.setLive(OutputParam.DJ_FILTER, 0.9f)
        assertTrue(bass() < before - 8, "a mesa não cortou o grave: ${bass()} contra $before")
        load("fur-elise")
        assertEquals(before, bass(), 0.5, "a valsa ficou sem grave")
        // De volta à pista: o grave fica como a pessoa deixou, e o filtro, que era um gesto daquela música, abre.
        load("ea01-piano-na-janela")
        assertEquals(-12f, state.live(OutputParam.BASS_DB))
        assertEquals(0f, state.live(OutputParam.DJ_FILTER))
        assertTrue(bass() < before - 8)
    }

    @Test
    fun `o reforco do grave segue o ponto da caixinha em uso`() {
        val plain = bass()
        state.shake(true)
        val shaken = bass()
        assertTrue(shaken > plain + 4, "o reforço não chegou: $shaken contra $plain")
        shakeHz.value = 160.0
        ShadowLooper.idleMainLooper()
        assertTrue(bass() < shaken - 3, "o reforço continuou no ponto da outra caixinha")
    }

    private fun drag(label: String, from: Float, to: Float) {
        compose.onNodeWithContentDescription(label).performTouchInput {
            swipe(Offset(width * from, height * 0.7f), Offset(width * to, height * 0.7f), 200)
        }
        compose.waitForIdle()
    }

    @Test
    fun `o grave e o tom voltam ao meio arrastando`() {
        openPlayer(PlayerPanel.LIVE, "ea05-subsolo")
        drag("Grave", 0.5f, 0.9f)
        assertTrue(state.live(OutputParam.BASS_DB) > 6f, "o grave ficou em ${state.live(OutputParam.BASS_DB)}")
        drag("Grave", 0.9f, 0.5f)
        assertEquals(0f, state.live(OutputParam.BASS_DB))
        state.panel = PlayerPanel.TEMPO
        compose.waitForIdle()
        drag("Tom", 0.5f, 0.9f)
        waitFor("o tom subir") { state.deck.transport.value.transpose > 6 }
        compose.waitForIdle()
        drag("Tom", 0.9f, 0.5f)
        waitFor("o tom voltar") { state.deck.transport.value.transpose == 0 }
    }

    private fun SemanticsNode.selected() = config.getOrNull(SemanticsProperties.Selected)

    /** Quanto da aba aparece, de 0 a 1. */
    private fun shown(tab: String): Float =
        compose.onNodeWithText(tab).fetchSemanticsNode().let { it.boundsInRoot.width.coerceAtLeast(0f) / it.size.width }

    /** Quando as abas não cabem, a beirada cai no meio de um nome: é ele que diz que há mais para o lado. */
    @Test
    fun `a beirada corta o nome de uma aba, e as que faltam nao somem sem aviso`() {
        open()
        val parts = listOf("Clássicos", "Natal", "Brasil", "Mundo", "Eletrônica", "Toques", "Do meu celular").map(::shown)
        assertTrue(parts.first { it < 0.95f } in 0.15f..0.85f, "das abas aparece $parts")
    }

    @Test
    fun `em uma janela larga e baixa, a beirada corta uma aba em vez de esconder as ultimas`() {
        size = DpSize(600.dp, 384.dp)
        openPlayer(PlayerPanel.SKIN)
        val parts = listOf("Camadas", "Andamento", "Junto", "Ficha").map(::shown)
        assertTrue(parts.all { it > 0.95f } || parts.any { it in 0.15f..0.9f }, "das abas aparece $parts")
    }

    @Test
    fun `cada aba conta o que ficou mudado nela`() {
        openPlayer(PlayerPanel.SKIN, "ea01-piano-na-janela")
        fun said(tab: String) = compose.onNodeWithText(tab).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        val tabs = listOf("Ao vivo", "Roupagem", "Variar", "Camadas", "Andamento")
        assertEquals(tabs.map { null }, tabs.map(::said))

        val before = state.deck.state.value.song
        compose.runOnIdle {
            state.setLive(OutputParam.DJ_FILTER, -0.5f)
            state.deck.setSkin(Skin.CHIPTUNE)
            state.deck.setVariation(Variation(rhythm = RhythmChange.SAMBA, ornaments = setOf(Ornament.PASSING), seed = 7))
            state.deck.setLayer(Layer.DRUMS, false)
            state.deck.setSpeed(0.8)
            state.deck.setTranspose(2)
        }
        waitFor("a música mudada") { state.deck.state.value.let { !it.loading && it.song !== before } }
        assertEquals(listOf("1 mudança", Skin.CHIPTUNE.pt, "2 mudanças", "1 mudança", "2 mudanças"), tabs.map(::said))
    }

    @Test
    fun `so diz se esta escolhido onde ha escolha`() {
        openPlayer(PlayerPanel.VARY)
        for (name in listOf("Próxima música", "Música anterior", "Parar o som sozinho")) {
            assertNull(compose.onNodeWithContentDescription(name).fetchSemanticsNode().selected(), name)
        }
        assertNull(compose.onNodeWithText("Sortear").fetchSemanticsNode().selected())
        assertEquals(false, compose.onNodeWithText("Valsa").fetchSemanticsNode().selected())
    }

    @Test
    fun `a faixa de variar rola ate o ritmo escolhido`() {
        openPlayer(PlayerPanel.VARY)
        state.deck.setVariation(Variation(rhythm = RhythmChange.SYNCOPATED))
        waitFor("a variação") { !state.deck.state.value.loading }
        compose.waitForIdle()
        val cell = compose.onNodeWithText("Sincopado").fetchSemanticsNode()
        assertEquals(cell.size.width.toFloat(), cell.boundsInRoot.width, 1f)
    }

    @Test
    fun `o timer de dormir aberto continua ao girar`() {
        openPlayer(PlayerPanel.SKIN)
        compose.onNodeWithContentDescription("Parar o som sozinho").performClick()
        compose.onNodeWithText("Daqui a 30 minutos").assertExists()
        size = DpSize(780.dp, 330.dp)
        compose.waitForIdle()
        compose.onNodeWithText("Daqui a 30 minutos").assertExists()
    }

    @Test
    fun `a rolagem da ficha continua ao girar`() {
        size = DpSize(300.dp, 420.dp)
        waitFor("o catálogo") { state.songs.isNotEmpty() }
        // A ficha mais comprida, para ter o que rolar também com a tela deitada.
        val song = state.songs.maxBy { it.curiosity.get(false).length }
        openPlayer(PlayerPanel.ABOUT, song.id)
        val scroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasScrollAction()
        val sheet = compose.onNode(scroll and hasAnyDescendant(hasText(song.curiosity.get(false))))
        fun range() = sheet.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        fun at() = range().value()
        sheet.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 20f) }
        compose.waitForIdle()
        assertTrue(at() > 0f, "a ficha não rolou; dá para rolar ${range().maxValue()}")
        size = DpSize(700.dp, 330.dp)
        compose.waitForIdle()
        assertTrue(at() > 0f, "a ficha voltou ao começo; dá para rolar ${range().maxValue()}")
    }

    /**
     * Os outros testes usam sempre as mesmas poucas músicas. Aqui cada uma do app abre em todas as abas, já com outra roupagem e
     * variada.
     */
    @Test
    fun `toda musica abre em todas as abas do tocador`() {
        openPlayer(PlayerPanel.SKIN)
        val random = Random(3)
        for (entry in state.songs) {
            load(entry.id)
            val plain = state.deck.state.value.song
            state.deck.setSkin(Skin.entries.random(random))
            state.deck.setVariation(
                Variation(
                    RhythmChange.entries.drop(1).random(random), ModeChange.entries.random(random),
                    Ornament.entries.filter { random.nextBoolean() }.toSet(), random.nextLong(),
                ),
            )
            waitFor("${entry.id} mudada") { state.deck.state.value.let { !it.loading && it.song !== plain } }
            for (panel in PlayerPanel.entries) {
                state.panel = panel
                compose.waitForIdle()
            }
        }
    }

    /** Na largura da fita em um celular de 384 dp. */
    @Test
    fun `a maior parte das secoes mostra um nome que se entende`() {
        waitFor("o catálogo") { state.songs.isNotEmpty() }
        lateinit var measurer: TextMeasurer
        var density = 1f
        compose.setContent {
            measurer = rememberTextMeasurer(0)
            density = LocalDensity.current.density
        }
        compose.waitForIdle()
        for (english in listOf(false, true)) {
            var all = 0
            var named = 0
            var before = 0
            val poor = mutableListOf<String>()
            for (entry in state.songs) {
                val shape = SongShape.of(runBlocking { catalog.load(entry.id) }, english)
                val names = shape.fittingNames(measurer, 264 * density, 4 * density)
                // Só o nome completo, na letra normal e com a folga antiga: a regra de antes, na mesma régua.
                before += shape.sections.count {
                    measurer.measure(it.names.first(), RessoaType.tiny, maxLines = 1).size.width + 6 * density <=
                        (it.to - it.from) * 264 * density
                }
                all += names.size
                named += names.count { it != null }
                if (names.isNotEmpty() && names.count { it != null } * 2 < names.size) poor += entry.id
            }
            println("seções com nome (${if (english) "en" else "pt"}): $named de $all, antes $before; músicas com menos da metade: $poor")
            assertTrue(named * 2 > all, "só $named de $all")
        }
    }
}
