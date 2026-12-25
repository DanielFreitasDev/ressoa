package app.ressoa.visual.lab

import app.ressoa.engine.SoundBank
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.lab.StageScene.Companion.FPS
import app.ressoa.visual.lab.StageScene.Companion.HEIGHT
import app.ressoa.visual.lab.StageScene.Companion.PANEL
import app.ressoa.visual.lab.StageScene.Companion.WIDTH
import org.junit.AfterClass
import org.junit.BeforeClass
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Dois toques no palco abrem a tela cheia, e os textos saem dela como uma cortina. A cena precisa aparecer pronta por baixo: com música, a
 * areia demorava mais de dois segundos para chegar ao lugar que se abria, ou o enchia em um quadro só.
 */
class CurtainTest {
    /** Um quadro da troca de tela: até onde a cortina chegou, a cena no que ela já mostra e a que sobra atrás dela. */
    private class Moment(val curtain: Float, image: BufferedImage) {
        val shown = image.matter(PANEL + EDGE, curtain - EDGE)
        val behind = image.matter(curtain + EDGE, HEIGHT.toFloat())
        override fun toString() = "até $curtain: $shown, atrás: $behind"
    }

    @Test
    fun `com musica, a cena aparece pronta por baixo da cortina, e sai da frente dos controles com ela`() {
        val bank = SoundBank({ error("$it: as músicas de teste não usam gravações") })
        val wrong = EffectId.entries.flatMap { id ->
            StageTheme.entries.flatMap { theme ->
                SongSource(TestSongs.electronic(), bank).use { song ->
                    StageScene(gl, id, theme).use { scene -> check(scene, song, id).map { "$id $theme: $it" } }
                }
            }
        }
        assertEquals(emptyList(), wrong)
    }

    private fun check(scene: StageScene, song: SongSource, id: EffectId): List<String> {
        fun change() = List(FPS * 2 / 5) {
            scene.frames(song, 1)
            Moment(scene.curtain, scene.image())
        }
        scene.play(song, 3)
        val before = Moment(PANEL, scene.image()).behind!!
        scene.fullScreen()
        val opens = change()
        val playing = List(16) { scene.frames(song, FPS / 8); scene.image() }
        scene.controls()
        val closes = change()

        // Um objeto que cresce no caminho só dá para comparar no fim dele.
        val shares = opens.mapNotNull { now ->
            now.shown?.let { it / playing.map { image -> image.matter(PANEL + EDGE, now.curtain - EDGE)!! }.average().toFloat() }
        }
        val share = if (id in SURFACES) shares.min() else shares.last()
        val whole = playing.map { it.matter(PANEL + EDGE, HEIGHT.toFloat())!! }.average().toFloat()
        val behind = (opens + closes).mapNotNull { it.behind }.max()
        val left = closes.last().behind!!
        println("$id: a cena ocupa %.1f%% do lugar, e a cortina mostra pelo menos %.0f%% dela".format(whole * 100, share * 100))
        println("    atrás dos controles há até %.2f%%, e no fim %.2f%%".format(behind * 100, left * 100))
        return buildList {
            if (share < 0.6f) add("a cortina mostra um pedaço vazio, $share da cena: $opens")
            if (behind > whole * 0.25f) add("há matéria demais na frente dos controles: $opens $closes")
            if (left > before + LEAST) add("a matéria não sai da frente dos controles: $closes")
        }
    }

    companion object {
        /** O que cobre a tela de lado a lado, e não muda de tamanho quando ela abre. */
        private val SURFACES = listOf(EffectId.PLATE, EffectId.WATER, EffectId.AURORA, EffectId.DUNES)

        /** Perto da borda da cortina a matéria já rareia. */
        private const val EDGE = 30f

        /** Uma faixa da tela de lado a lado. Onde ela é fina demais, um grão a mais ou a menos mudaria a conta. */
        private fun BufferedImage.matter(from: Float, to: Float) =
            if (to - from < HEIGHT / 12f) null else matter(this, floatArrayOf(0f, from, WIDTH.toFloat(), to))

        private const val LEAST = 0.002f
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
