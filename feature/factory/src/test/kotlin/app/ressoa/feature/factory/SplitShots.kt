package app.ressoa.feature.factory

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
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
    private val bench = TestBench()

    @Test
    fun `fabrica com a tela dividida`() = shots.take("dividida-abertura", Look.split) { FactoryScreen(bench.state, null, {}, Modifier.fillMaxSize()) }
}
