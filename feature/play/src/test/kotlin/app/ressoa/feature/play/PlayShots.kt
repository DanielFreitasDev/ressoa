package app.ressoa.feature.play

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.ressoa.design.LocalReducedEffects
import app.ressoa.shots.Look
import app.ressoa.shots.Place as Room
import app.ressoa.shots.Shots
import app.ressoa.shots.muteHub
import app.ressoa.shots.pass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Fotos de Brincar em ação: dedos de verdade na tela e o relógio andando. */
@RunWith(RobolectricTestRunner::class)
class PlayShots {
    @get:Rule
    val shots = Shots(Room.WINDOW)

    private val looks = listOf(Look.DARK, Look.LIGHT, Look.LANDSCAPE, Look.LANDSCAPE_LIGHT, Look.TABLET)

    private lateinit var state: PlayState

    private fun shoot(
        name: String, place: Place, looks: List<Look> = this.looks, reduced: Boolean = false, act: ComposeTestRule.() -> Unit,
    ) =
        shots.take(name, looks, settle = 48, act = {
            state.go(place)
            wait(400)
            act()
        }) {
            state = remember { fresh() }
            CompositionLocalProvider(LocalReducedEffects provides reduced) { PlayScreen(state, onExit = {}) }
        }

    private fun fresh(): PlayState {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(Dispatchers.Main)
        return PlayState(muteHub(context, scope), sharedData(context), scope)
    }

    private fun ComposeTestRule.wait(millis: Long) = mainClock.pass(millis)

    /** [x] e [y] são frações da área livre, abaixo do arco. */
    private fun ComposeTestRule.press(finger: Int, x: Float, y: Float) = onRoot().performTouchInput { down(finger, spot(x, y)) }
    private fun ComposeTestRule.drag(finger: Int, x: Float, y: Float) = onRoot().performTouchInput { moveTo(finger, spot(x, y)) }
    private fun ComposeTestRule.lift(finger: Int) = onRoot().performTouchInput { up(finger) }
    private fun TouchInjectionScope.spot(x: Float, y: Float) =
        Offset(width * x, state.arc.bottom + (height - state.arc.bottom) * y)

    private fun ComposeTestRule.tap(x: Float, y: Float) {
        press(8, x, y)
        wait(32)
        lift(8)
    }

    /** Arrasta passando por [points], um quadro por ponto intermediário. */
    private fun ComposeTestRule.sweep(finger: Int, vararg points: Pair<Float, Float>, millis: Long = 500) {
        val steps = (millis / 16 / (points.size - 1)).toInt()
        for (k in 1 until points.size) for (i in 1..steps) {
            val t = i / steps.toFloat()
            drag(finger, lerp(points[k - 1].first, points[k].first, t), lerp(points[k - 1].second, points[k].second, t))
            wait(16)
        }
    }

    @Test
    fun `a abertura`() = shots.take("abertura", Look.all, settle = 420) {
        state = remember { fresh() }
        PlayScreen(state, onExit = {})
    }

    @Test
    fun `fogos abrindo em quatro formas`() = shoot("fogos", Place.FIREWORKS) {
        tap(0.62f, 0.62f)
        wait(700)
        tap(0.15f, 0.42f)
        wait(180)
        tap(0.38f, 0.18f)
        wait(130)
        tap(0.86f, 0.30f)
        wait(330)
        tap(0.55f, 0.36f)
        wait(200)
    }

    /** Menos grãos e menos balanço, mas nenhuma forma some. */
    @Test
    fun `fogos e bichos com efeitos reduzidos`() {
        val looks = listOf(Look.DARK, Look.LIGHT)
        shoot("fogos-reduzido", Place.FIREWORKS, looks, reduced = true) {
            tap(0.62f, 0.62f)
            wait(330)
            tap(0.30f, 0.30f)
            wait(330)
        }
        shoot("bichos-reduzido", Place.ANIMALS, looks, reduced = true) {
            press(0, 0.25f, 0.12f)
            press(1, 0.75f, 0.62f)
            wait(380)
        }
    }

    @Test
    fun `mar com os quatro bichos`() = shoot("mar", Place.SEA) {
        press(0, 0.30f, 0.90f)
        press(1, 0.74f, 0.62f)
        press(2, 0.28f, 0.38f)
        press(3, 0.72f, 0.10f)
        wait(200)
        sweep(2, 0.28f to 0.38f, 0.36f to 0.36f, millis = 300)
        wait(450)
    }

    @Test
    fun `espaco com planetas e foguete`() = shoot("espaco", Place.SPACE) {
        tap(0.80f, 0.12f)
        wait(500)
        tap(0.15f, 0.55f)
        tap(0.85f, 0.86f)
        press(0, 0.30f, 0.76f)
        press(1, 0.76f, 0.56f)
        wait(900)
        press(2, 0.16f, 0.42f)
        sweep(2, 0.16f to 0.42f, 0.34f to 0.20f, 0.58f to 0.26f, millis = 560)
        tap(0.24f, 0.08f)
        wait(120)
    }

    @Test
    fun `bichos falando`() = shoot("bichos", Place.ANIMALS) {
        wait(900)
        press(0, 0.25f, 0.12f)
        wait(180)
        press(1, 0.75f, 0.62f)
        wait(200)
    }

    @Test
    fun `bolhas crescendo e estourando`() = shoot("bolhas", Place.BUBBLES) {
        press(0, 0.72f, 0.62f)
        wait(500)
        lift(0)
        press(0, 0.30f, 0.60f)
        wait(1_100)
        press(1, 0.62f, 0.30f)
        wait(300)
        press(2, 0.18f, 0.26f)
        lift(2)
        wait(60)
        press(2, 0.70f, 0.48f)
        wait(120)
    }

    @Test
    fun `tambores com figuras`() = shoot("tambores", Place.DRUMS) {
        tap(0.62f, 0.86f)
        wait(150)
        tap(0.26f, 0.40f)
        wait(300)
        tap(0.72f, 0.42f)
        wait(550)
        tap(0.14f, 0.12f)
        wait(120)
        tap(0.42f, 0.80f)
        wait(420)
    }

    @Test
    fun `sequencia sendo mostrada`() = shoot("sequencia", Place.SEQUENCE) { wait(320) }

    @Test
    fun `sequencia com a mao`() = shoot("sequencia-mao", Place.SEQUENCE, Look.main - Look.BIG_TEXT) { wait(2_300) }

    @Test
    fun `sequencia em festa`() = shoot("sequencia-festa", Place.SEQUENCE) {
        wait(900)
        val game = state.world as SequenceGame
        game.expected?.let { state.down(5, it.x, it.y) }
        state.up(5)
        wait(900)
    }

    @Test
    fun `grave ou agudo perguntando`() = shoot("grave-agudo", Place.HIGH_LOW) { wait(1_000) }

    @Test
    fun `grave ou agudo em festa`() = shoot("grave-agudo-festa", Place.HIGH_LOW) {
        wait(2_600)
        val (x, y) = (state.world as HighLowGame).place(right = true)
        state.down(5, x, y)
        state.up(5)
        wait(700)
    }

    @Test
    fun `ache a nota perguntando`() = shoot("ache", Place.FIND) { wait(700) }

    @Test
    fun `ache a nota depois de um erro`() = shoot("ache-erro", Place.FIND, listOf(Look.DARK, Look.LIGHT)) {
        wait(1_300)
        val game = state.world as FindGame
        val wrong = game.choices.first { it !== game.right }
        state.down(5, wrong.x, wrong.y)
        state.up(5)
        wait(150)
    }

    @Test
    fun `saida enchendo os dois cantos`() = shoot("saida", Place.BUBBLES, listOf(Look.DARK, Look.LIGHT, Look.LANDSCAPE)) {
        state.down(1, state.arc.cornerCenter(0).x, state.arc.cornerCenter(0).y)
        state.down(2, state.arc.cornerCenter(1).x, state.arc.cornerCenter(1).y)
        wait(1_300)
    }
}
