package app.ressoa.feature.factory

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.SongOrigin
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.engine.factory.FilterStyle
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.SwayStyle
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.engine.factory.ToyNote
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FactoryShots {
    @get:Rule
    val shots = Shots()

    private val bench = TestBench()
    private val state = bench.state

    /** Um timbre com alguma coisa em cada aba. As capturas não usam o inventor, que sorteia. */
    private val design = TimbreDesign.of(
        List(TimbreDesign.BARS) { i -> if (i % 7 == 6) 0f else if (i % 2 == 0) 1f / (1 + i * 0.35f) else 0.35f / (1 + i * 0.12f) },
        FilterStyle.LOW, SwayStyle.SMOOTH,
        Knob.ATTACK to 0.06f, Knob.DECAY to 0.9f, Knob.SUSTAIN to 0.55f, Knob.RELEASE to 0.7f, Knob.CUT to 2_400f, Knob.RESONANCE to 0.32f,
        Knob.SWEEP to 1.5f, Knob.VIBRATO to 0.3f, Knob.SWAY_VOLUME to 0.35f, Knob.SWAY_SPEED to 4f,
        Knob.UNISON to 3f, Knob.DIRT to 0.2f, Knob.ECHO to 0.3f,
    )

    private fun save(name: String, design: TimbreDesign) =
        runBlocking { bench.data.timbres.save(name, SavedTimbre.DESIGN, design.toJson()) }

    /** Abre [design] com o nome "Sino de papel", com a frase tocando ou não. */
    private fun put(playing: Boolean = true) {
        val id = save("Sino de papel", design)
        bench.open()
        bench.change { open(id) }
        if (playing) play()
    }

    private fun play() {
        state.toggle()
        bench.waitFor("a frase") { state.deck.playing.value && state.deck.transport.value.loop != null }
        // O relógio do teste não anda sozinho: a posição é posta à mão, em cima de uma nota.
        state.deck.seekTick(1_100.0)
        bench.hub.engine.render(4_800)
    }

    private fun shoot(name: String, looks: List<Look> = Look.main, act: ComposeTestRule.() -> Unit = {}) =
        shots.take(name, looks, act = act) { Screen() }

    @Composable
    private fun Screen() = FactoryScreen(state, null, {}, Modifier.fillMaxSize())

    @Test
    fun `aberta pela primeira vez, em silencio`() = shoot("abertura", Look.all)

    @Test
    fun `harmonicos tocando`() {
        put()
        // A tela que fecha pausa a frase: cada foto a põe para tocar de novo.
        shoot("harmonicos", Look.main + Look.ENGLISH + Look.TABLET) { listen() }
    }

    private fun ComposeTestRule.listen() {
        if (!state.deck.playing.value) play()
    }

    @Test
    fun `envelope`() {
        put()
        state.show(FactoryTab.ENVELOPE)
        shoot("envelope") { listen() }
    }

    @Test
    fun `filtro`() {
        put()
        state.show(FactoryTab.FILTER)
        shoot("filtro") { listen() }
    }

    @Test
    fun `movimento`() {
        put()
        state.show(FactoryTab.MOVEMENT)
        shoot("movimento") { listen() }
    }

    @Test
    fun `efeitos`() {
        put()
        state.show(FactoryTab.EFFECTS)
        shoot("efeitos") { listen() }
    }

    @Test
    fun `variar com um parente escolhido`() {
        put()
        val names = listOf(
            "Sino de vidro" to "Glass bell", "Sino que treme" to "Trembling bell", "Flauta fria" to "Cold flute",
            "Trovão macio" to "Soft thunder",
        )
        val kin = listOf(
            design.with(Knob.CUT, 9_000f), design.withBar(1, 1f).withBar(4, 0.9f),
            design.withBars(List(TimbreDesign.BARS) { if (it < 3) 0.8f / (it + 1) else 0f }),
            design.with(Knob.CUT, 500f).withBar(2, 1f),
        ).mapIndexed { i, d -> Relative(Bench(Craft.Drawn(d), BenchName(names[i].first, names[i].second)), d.wave(BenchSound.WAVE_POINTS)) }
        shoot("variar", Look.main + Look.ENGLISH) {
            state.showRelatives(kin)
            state.choose(1)
            listen()
        }
    }

    private fun shelf() {
        save("Baixo de garagem", design.with(Knob.CUT, 700f).with(Knob.DIRT, 0.7f))
        save("Flauta da serra ao amanhecer", design.withBars(List(TimbreDesign.BARS) { if (it < 3) 0.8f / (it + 1) else 0f }))
        put()
        bench.waitFor("a lista") { state.shelf.size == 3 }
    }

    @Test
    fun `meus timbres`() {
        shelf()
        shoot("meus", Look.main + Look.ENGLISH) {
            onNodeWithContentDescription(mine()).performClick()
            listen()
        }
    }

    private fun fromFrequency() =
        bench.openReceived(Craft.Tone(ToneSettings(listOf(ToneVoice(wave = WaveKind.SAW_UP, hz = 220.0)))), "Serra em Lá3")

    private fun mine() = ApplicationProvider.getApplicationContext<Application>().getString(R.string.mine_title)

    @Test
    fun `meus timbres sem nenhum`() =
        shoot("meus-vazio", listOf(Look.DARK, Look.BIG_TEXT)) { onNodeWithContentDescription(mine()).performClick() }

    @Test
    fun `dando um nome`() {
        put(playing = false)
        state.set(Knob.CUT to 900f)
        state.settle()
        shoot("guardar") { onNodeWithText("Guardar").performClick() }
    }

    @Test
    fun `som que veio da Frequencia`() {
        fromFrequency()
        shoot("da-frequencia")
    }

    @Test
    fun `brincadeira que virou nota`() {
        bench.openReceived(Craft.Toy(ToyNote("sirene", 700.0)), "Sirene")
        shoot("brincadeira")
    }

    @Test
    fun `timbre apagado que duas musicas usam`() {
        shelf()
        val id = state.shelf.first { it.timbre.name == "Sino de papel" }.timbre.id
        val tracks = listOf(Track(Role.MELODY, id, listOf(Note(0, 480, 60, 90))))
        runBlocking { for (n in 1..2) bench.data.songs.save(Song("m$n", "Música $n", tracks, 1_920), SongOrigin.COMPOSED) }
        shoot("meus-apagado", Look.main + Look.ENGLISH) {
            // A captura de antes já o apagou.
            runBlocking { bench.data.timbres.save("Sino de papel", SavedTimbre.DESIGN, design.toJson(), id) }
            bench.waitFor("a lista") { state.shelf.size == 3 }
            onNodeWithContentDescription(mine()).performClick()
            state.erase(state.shelf.first { it.timbre.id == id }.timbre)
            bench.waitFor("apagado") { state.erased != null && state.shelf.size == 2 }
        }
    }

    @Test
    fun `aviso antes de variar um som da Frequencia`() {
        fromFrequency()
        shoot("variar-aviso", Look.main + Look.ENGLISH) { runOnIdle { state.vary() } }
    }
}
