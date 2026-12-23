package app.ressoa.feature.editor

import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** O disco e o assunto da tela inteiros com o app em metade da tela ou menos. */
@RunWith(RobolectricTestRunner::class)
class SplitShots {
    @get:Rule
    val shots = Shots()
    private val bench = Bench()

    @Test
    fun `editor com a tela dividida`() {
        bench.open(Bench.ELISE)
        shots.take("dividida-rolo", Look.split, act = { bench.waitFor("a música abrir") { bench.state.song?.id == Bench.ELISE } }) { bench.Screen(Bench.ELISE) }
    }
}
