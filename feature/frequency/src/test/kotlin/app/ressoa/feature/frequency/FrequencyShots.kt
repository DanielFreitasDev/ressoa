package app.ressoa.feature.frequency

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.design.Ressoa
import app.ressoa.engine.WaveKind
import app.ressoa.engine.toys.Toys
import app.ressoa.shots.Look
import app.ressoa.shots.Place
import app.ressoa.shots.Shots
import app.ressoa.shots.muteHub
import app.ressoa.shots.pass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
class FrequencyShots {
    @get:Rule
    val shots = Shots(Place.AREA)

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val data = RessoaData(context, scope)

    private fun state() = FrequencyState(muteHub(context, scope), data, scope)

    private fun shoot(name: String, looks: List<Look> = Look.main, state: FrequencyState = state()) =
        shots.take(name, looks) { Screen(state) }

    @Composable
    private fun Screen(state: FrequencyState) =
        FrequencyScreen(state, rememberFrequencyGlow(state), onFullScreen = {}, onToNote = {}, Modifier.fillMaxSize())

    @Test
    fun `tela de abertura`() = shoot("abertura", Look.all)

    @Test
    fun `onda quadrada tocando em 440 Hz`() = shoot("tocando", state = state().apply { setHz(440.0); setWave(WaveKind.SQUARE); play() })

    /** Com a placa lisa de sempre, uma beirada pintada com a cor dela não aparece. Aqui atrás há riscos, como os do metal escovado. */
    @Test
    fun `a ponta da faixa some sem tapar o metal de tras`() {
        val state = state().apply { setHz(440.0); play() }
        shots.take("metal", listOf(Look.LIGHT, Look.DARK, Look.SPLIT_SMALL, Look.SPLIT_SQUARE)) {
            val m = Ressoa.material
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(lerp(m.plate, m.resting, 0.25f))
                    for (y in 0..size.height.toInt() step 6) drawLine(m.resting, Offset(0f, y.toFloat()), Offset(size.width, y.toFloat()))
                },
            ) { Screen(state) }
        }
    }

    @Test
    fun `quatro ondas misturadas`() = shoot(
        "misturar", state = state().apply { panel = Panel.MIX; repeat(3) { addVoice() }; play() },
    )

    @Test
    fun `graos debaixo das abas com algo ligado`() = shoot(
        "abas-ligadas",
        state = state().apply { repeat(2) { addVoice() }; tapMotion(MotionKind.VIBRATO); play() },
    )

    @Test
    fun `varredura com os ajustes ao lado do botao`() = shoot(
        "movimento", Look.main + Look.ENGLISH, state().apply { panel = Panel.MOTION; tapMotion(MotionKind.SWEEP) },
    )

    @Test
    fun `prancheta de desenhar a onda`() = shoot("desenhar", state = state().apply { startDrawing() })

    @Test
    fun `prancheta com uma linha reta`() = shoot(
        "desenhar-reta", listOf(Look.LIGHT, Look.BIG_TEXT, Look.SPLIT_WIDE),
        state().apply { startDrawing(); draw(List(FrequencyState.DRAWN_POINTS) { 1f }) },
    )

    @Test
    fun `nome da onda desenhada`() {
        val state = state().apply { startDrawing() }
        shots.take("salvar-onda", act = { onNodeWithText("Salvar").performClick() }) { Screen(state) }
    }

    /** Salvar com o nome de outra onda troca o desenho dela. A tecla avisa por extenso, mesmo onde "Salvar" é só um ícone. */
    @Test
    fun `nome de outra onda desenhada`() {
        runBlocking { data.drawings.save("Onda 1", List(FrequencyState.DRAWN_POINTS) { if (it < 40) 1f else -1f }) }
        val state = state().apply { startDrawing() }
        shots.take("trocar-onda", listOf(Look.LIGHT, Look.BIG_TEXT) + Look.split, act = {
            waitUntil(5_000) { ShadowLooper.idleMainLooper(); state.drawings.value.isNotEmpty() }
            runOnIdle { state.draw(List(FrequencyState.DRAWN_POINTS) { if (it < 80) 1f else -1f }) }
            mainClock.pass(100)
            onNode(hasText("Salvar") or hasContentDescription("Salvar")).performClick()
            mainClock.pass(100)
            onNodeWithText("Onda 2").performTextReplacement("Onda 1")
        }) { Screen(state) }
    }

    @Test
    fun `ondas guardadas na faixa`() {
        runBlocking {
            data.drawings.save("Serrote", List(256) { i -> (i % 64) / 32f - 1f })
            data.drawings.save("Sino da igreja", List(256) { i -> sin(i / 256f * 2 * PI).toFloat() * cos(i / 256f * 14 * PI).toFloat() })
        }
        val state = state()
        val choose = { state.drawings.value.firstOrNull()?.let { state.setDrawing(it.points) } }
        shots.take("guardadas", settle = 1500, act = { runOnIdle { choose() } }) { Screen(state) }
    }

    @Test
    fun `aviso de grave demais e frequencia favorita`() {
        val state = state().apply { setHz(45.0); play(); toggleFavorite("45 Hz") }
        // Sem deixar o Android entregar a resposta do banco, a espera só dava certo quando ele respondia antes dela.
        val saved = { ShadowLooper.idleMainLooper(); state.favorite.value != null }
        shots.take("aviso", Look.main + Look.ENGLISH, act = { waitUntil(5_000, saved) }) { Screen(state) }
    }

    @Test
    fun `brincadeira tocando`() {
        portraits()
        val state = state().apply { panel = Panel.TOYS; play(Toys["passarinho"]!!) }
        shots.take("brincadeiras", Look.main + Look.ENGLISH) { Screen(state) }
    }

    @Test
    fun `todas as brincadeiras`() {
        portraits()
        val state = state().apply { panel = Panel.TOYS; play(Toys["terremoto"]!!) }
        shots.take("brincadeiras-todas", act = { onNodeWithContentDescription("Ver todas as brincadeiras").performClick() }) {
            Screen(state)
        }
    }

    /** Os retratos se fazem em outra thread, que o relógio da foto não espera. */
    private fun portraits() = runBlocking { Toys.all.forEach { Portraits.of(it) } }

    @Test
    fun `teclado numerico`() {
        val state = state()
        shots.take("digitar", act = { onNodeWithContentDescription("60", substring = true).performClick() }) { Screen(state) }
    }

    /** O número e o disco inteiros, e o resto rolando, com o app em metade da tela ou menos. */
    @Test
    fun `tela dividida com outro app`() {
        shoot("dividida-abertura", Look.split, state().apply { setHz(440.0); play() })
        shoot("dividida-varredura", Look.split, state().apply { panel = Panel.MOTION; tapMotion(MotionKind.SWEEP) })
        shoot("dividida-desenhar", Look.split, state().apply { startDrawing() })
    }

    @Test
    fun `teclado numerico com a tela dividida`() {
        val state = state()
        shots.take("dividida-digitar", Look.split, act = { onNodeWithContentDescription("60", substring = true).performClick() }) {
            Screen(state)
        }
    }

    /** O fim da parte que rola: a roda e as teclas de oitava continuam ao alcance. */
    @Test
    fun `tela dividida rolada ate o fim`() {
        val state = state()
        shots.take("dividida-rolada", listOf(Look.SPLIT_SMALL, Look.SPLIT_TINY), act = {
            mainClock.autoAdvance = true
            onNodeWithContentDescription("Uma oitava abaixo").performScrollTo()
            mainClock.autoAdvance = false
        }) { Screen(state) }
    }
}
