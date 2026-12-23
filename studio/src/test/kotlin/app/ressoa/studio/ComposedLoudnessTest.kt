package app.ressoa.studio

import app.ressoa.engine.SongRenderer
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** O compositor acerta o volume da música só pela estimativa. Aqui ela é tocada inteira, com os sons de verdade. */
class ComposedLoudnessTest {
    @Test
    fun `o trap calmo sai no volume das outras músicas`() {
        val studio = Studio(File(System.getProperty("ressoa.root")))
        for (seed in listOf(1, 9, 25)) {
            val song = studio.song("compor:trap:$seed")
            studio.bank.prepare(song)
            val lufs = SongRenderer(studio.bank).measure(song).integrated
            assertTrue(abs(lufs + 16) <= 1, "trap $seed: $lufs LUFS")
        }
    }
}
