package app.ressoa.visual.lab

import app.ressoa.engine.SoundBank
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.lab.StageScene.Companion.FPS
import org.junit.AfterClass
import org.junit.BeforeClass
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals

/** Com o celular deitado, os controles ficam dos dois lados do palco. O fio do Rio passava por trás deles, de borda a borda. */
class LyingTest {
    /** Onde estão as letras e as teclas: cada área coberta tem em volta uma folga de 8 dp, em que um grão ainda pode parar. */
    private val controls = listOf(
        floatArrayOf(0f, 0f, 118f, 540f), floatArrayOf(129f, 0f, 259f, 83f), floatArrayOf(663f, 0f, 1170f, 540f),
    )

    @Test
    fun `nenhum efeito passa por tras dos controles`() {
        val wrong = ArrayList<String>()
        for (id in EffectId.entries) for (theme in StageTheme.entries) StageScene(gl, id, theme, lying = true).use { scene ->
            SongSource(TestSongs.electronic(), SoundBank({ error("$it: as músicas de teste não usam gravações") })).use { song ->
                val behind = FloatArray(controls.size)
                var stage = 0f
                // No começo a areia ainda está saindo de baixo dos controles.
                scene.frames(song, 2 * FPS)
                repeat(TIMES) {
                    scene.frames(song, FPS / 2)
                    val image = scene.image()
                    controls.forEachIndexed { i, it -> behind[i] += matter(image, it) / TIMES }
                    stage = max(stage, matter(image, scene.free))
                }
                val most = behind.max()
                println("$id $theme: matéria em %.2f%% do palco e, em média, em %.3f%% dos controles".format(stage * 100, most * 100))
                // Vale a média. Atrás do nome, que é pequeno, uns grãos que passam voando dão 0,5% em um quadro, conforme o sorteio. O fio
                // de borda a borda dava 0,8% no claro e 1,2% no escuro, o tempo todo.
                if (most > 0.001f || stage < 0.01f) wrong += "$id $theme: $stage do palco, $most dos controles"
            }
        }
        assertEquals(emptyList(), wrong)
    }

    companion object {
        private const val TIMES = 12
        private lateinit var context: LabContext
        private lateinit var gl: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            context.needsCard()
            gl = LabGl()
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
