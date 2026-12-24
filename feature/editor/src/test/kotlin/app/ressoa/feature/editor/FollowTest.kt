package app.ressoa.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.shots.pass
import app.ressoa.theory.Role
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** A placa acompanha a altura do que soa: a nota aparece inteira, e a placa só se mexe quando precisa. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w1300dp-h900dp-mdpi")
class FollowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val bench = Bench()
    private val state = bench.state
    private val view = state.view

    private fun start(size: DpSize) {
        bench.open(ELISE)
        compose.setContent {
            RessoaTheme(ThemeChoice.DARK) {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                    Box(Modifier.requiredSize(size.width, size.height), Alignment.Center) { bench.Screen(ELISE) }
                }
            }
        }
        compose.waitForIdle()
    }

    /** O que a placa fez com a música tocando. [seen] é a parte do tempo com a nota à vista, e [still], a que uma placa parada teria. */
    private class Ride(val seen: Double, val still: Double, val moves: Int, val fastest: Float, val notes: Int)

    /** Toca [seconds] quadro a quadro. */
    private fun play(seconds: Double): Ride {
        compose.mainClock.autoAdvance = false
        if (!bench.deck.playing.value) compose.runOnUiThread { bench.deck.toggle() }
        var sounding = 0
        var seen = 0
        var moves = 0
        var fastest = 0f
        var resting = true
        val played = HashSet<Int>()
        val time = IntArray(128)
        val frames = (seconds * 60).toInt()
        repeat(frames) {
            val before = view.top
            bench.hub.engine.render(800)
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            compose.mainClock.pass(16)
            val step = abs(view.top - before)
            if (step > 0.001f && resting) moves++
            resting = step <= 0.001f
            fastest = maxOf(fastest, step)
            val marks = state.marks(state.track)
            val now = state.cursor().toDouble()
            marks.between(now, now + 1) { i ->
                played += i
                sounding++
                time[marks.pitch[i]]++
                if (view.sees(marks.pitch[i]..marks.pitch[i])) seen++
            }
        }
        assertTrue(sounding * 2 > frames, "só $sounding de $frames quadros com nota")
        // O melhor lugar em que ela poderia ficar o tempo todo.
        val still = (0..128 - view.rows).maxOf { low -> time.slice(low until low + view.rows).sum() }
        return Ride(seen.toDouble() / sounding, still.toDouble() / sounding, moves, fastest, played.size)
    }

    private fun assertOpensWhole() {
        val marks = state.marks(state.track)
        marks.between(view.left, view.right) {
            assertTrue(view.sees(marks.pitch[it]..marks.pitch[it]), "a nota ${marks.pitch[it]} abre cortada: ${view.whole}")
        }
    }

    @Test
    fun `deitado, a placa abre com as notas inteiras e a que soa nunca sai da vista`() {
        start(LYING)
        assertOpensWhole()
        val ride = play(20.0)
        assertEquals(1.0, ride.seen, "parte do tempo a nota ficou fora da vista")
        assertTrue(ride.moves * 4 < ride.notes, "${ride.moves} movimentos em ${ride.notes} notas")
    }

    @Test
    fun `em uma tira, a placa segue as notas sem tranco e sem pular a cada uma`() {
        start(STRIP)
        val ride = play(30.0)
        // A melodia passa de uma oitava em um tempo só, e na tira cabem seis linhas: ver tudo pediria um pulo a cada nota.
        assertTrue(ride.seen > 0.75 && ride.seen > ride.still, "à vista em ${ride.seen} do tempo; parada, seria ${ride.still}")
        assertTrue(ride.moves * 4 < ride.notes, "${ride.moves} movimentos em ${ride.notes} notas")
        // Uma oitava em um quadro só seria um pulo; em meia linha por quadro o olho acompanha.
        assertTrue(ride.fastest < 0.8f, "andou ${ride.fastest} linhas em um quadro")
    }

    private val board: SemanticsNodeInteraction get() = compose.onNode(
        hasContentDescription("compasso", substring = true) and hasContentDescription(" de ${state.bars.count}.", substring = true),
    )

    /** Leva a placa com o dedo, pelas teclas, para longe das notas. */
    private fun scrollAway(): Float {
        val left = board.fetchSemanticsNode().size.let { Offset(it.width - view.width, it.height - view.height) }
        board.performTouchInput {
            down(Offset(left.x / 2, left.y + 10))
            repeat(8) { moveBy(Offset(0f, 12f), 20) }
            // Parado antes de sair: a placa não continua rolando sozinha.
            repeat(5) { moveBy(Offset.Zero, 40) }
            up()
        }
        compose.mainClock.pass(300)
        return view.top
    }

    @Test
    fun `quem rolou com o dedo fica onde quis ate a musica voltar ao comeco`() {
        start(STRIP)
        play(2.0)
        val before = view.top
        val chosen = scrollAway()
        assertTrue(chosen > before + 3, "o dedo não levou a placa: de $before para $chosen")
        compose.runOnUiThread { state.seek(state.bars.starts[6]) }
        play(4.0)
        assertEquals(chosen, view.top, "a placa saiu de onde a pessoa pôs")
        compose.runOnUiThread { state.seek(0) }
        val ride = play(4.0)
        assertNotEquals(chosen, view.top)
        assertTrue(ride.seen > 0.7, "de volta ao começo, a nota só esteve à vista em ${ride.seen} do tempo")
    }

    @Test
    fun `tocar em outra faixa leva a placa ate as notas dela`() {
        start(STRIP)
        play(1.0)
        val chosen = scrollAway()
        compose.runOnUiThread { bench.show(Role.BASS) }
        play(2.0)
        assertTrue(view.top < chosen - 5, "a placa ficou em ${view.top}")
    }

    private companion object {
        val LYING = DpSize(832.dp, 384.dp)
        val STRIP = DpSize(384.dp, 400.dp)
    }
}
