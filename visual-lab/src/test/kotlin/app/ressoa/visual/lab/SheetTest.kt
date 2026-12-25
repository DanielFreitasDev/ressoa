package app.ressoa.visual.lab

import app.ressoa.engine.SoundBank
import app.ressoa.theory.Song
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.lab.StageScene.Companion.FPS
import app.ressoa.visual.lab.StageScene.Companion.HEIGHT
import app.ressoa.visual.lab.StageScene.Companion.OPEN
import app.ressoa.visual.lab.StageScene.Companion.PANEL
import app.ressoa.visual.lab.StageScene.Companion.WIDTH
import org.junit.AfterClass
import org.junit.BeforeClass
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Uma gaveta sobe por cima do palco, e a parte livre muda a cada quadro durante uns 20 quadros. O desenho acompanha, e nenhum efeito
 * pode recomeçar por causa disso: a Constelação apagava as estrelas de quem tinha acabado de tocar.
 */
class SheetTest {
    /** A gaveta sobe ou desce com a mola do app, e [see] olha cada quadro. */
    private fun StageScene.sheet(source: SoundSource, opens: Boolean, see: () -> Unit = {}) {
        for (i in 1..FPS / 2) {
            val left = spring(i.toFloat() / FPS)
            endAt(min(PANEL, OPEN + (if (opens) left else 1f - left) * (HEIGHT - OPEN)))
            frames(source, 1)
            see()
        }
        endAt(if (opens) OPEN else PANEL)
    }

    /** O caminho de 1 a 0 da mola de `PlateSheet`. */
    private fun spring(t: Float): Float {
        val fast = sqrt(480f)
        val decay = 0.86f * fast
        val turn = fast * sqrt(1f - 0.86f * 0.86f)
        return exp(-decay * t) * (cos(turn * t) + decay / turn * sin(turn * t))
    }

    /**
     * Quando a tela cheia abre, os controles saem como uma cortina, e a areia parada enchia o lugar deles de um quadro para o outro. A cada
     * quadro, o palco precisa ter a areia de quem já nasceu daquele tamanho. Ela só pode sobrar um pouco: a linha que se desfiava perto do
     * texto leva um instante para se juntar. Quem abre a tela cheia é um toque no palco, e o dedo também não pode atrasar a arrumação.
     */
    @Test
    fun `em silencio, a areia ja esta no lugar que a cortina mostra`() {
        val opened = floatArrayOf(0f, PANEL + 30f, WIDTH.toFloat(), HEIGHT.toFloat())
        for (theme in StageTheme.entries) StageScene(gl, EffectId.PLATE, theme).use { scene ->
            assertTrue(matter(scene.wait(3), opened) < 0.001f, "$theme: há areia atrás dos controles")
            scene.tap(FPS / 15)
            // Na ida, o defeito é a cortina mostrar um lugar vazio. Na volta, é a areia ficar por cima dos controles.
            for ((change, hole, dirt) in listOf(Triple(scene::fullScreen, 0.004f, 0.025f), Triple(scene::controls, 0.010f, 0.002f))) {
                /** A areia deste palco e a de um que nasce agora, do mesmo tamanho. */
                fun next(frames: Int): Pair<Float, Float> {
                    val here = matter(scene.still(frames), opened)
                    return here to StageScene(gl, EffectId.PLATE, theme).use { born -> born.copy(scene); matter(born.still(1), opened) }
                }
                change()
                val path = List(FPS / 2) { next(1) }
                val less = path.maxOf { (here, born) -> born - here }
                val more = path.maxOf { (here, born) -> here - born }
                val end = next(FPS / 2).let { (here, born) -> abs(here - born) }
                val (first, last) = path.first().first to path.last().first
                println(
                    "$theme, ${change.name}: a areia cobre de %.1f%% a %.1f%% do lugar. ".format(first * 100, last * 100) +
                        "Faltam até %.2f%%, sobram até %.2f%%, e no fim %.2f%%".format(less * 100, more * 100, end * 100),
                )
                assertTrue(path.maxOf { it.second } > 0.04f, "$theme, ${change.name}: não há areia para comparar")
                assertTrue(less < hole, "$theme, ${change.name}: falta areia no caminho: $path")
                assertTrue(more < dirt, "$theme, ${change.name}: sobra areia no caminho: $path")
                assertTrue(end < 0.003f, "$theme, ${change.name}: em um segundo a areia ainda não está no lugar: $end")
            }
        }
    }

    /** Com "Reduzir efeitos" a tela cheia é um corte. A areia que já estava ficava mais grossa que a nova, e se via onde a tela acabava. */
    @Test
    fun `com efeitos reduzidos, a areia troca de uma vez so`() {
        for (theme in StageTheme.entries) StageScene(gl, EffectId.PLATE, theme, reduced = true).use { scene ->
            for (change in listOf(scene::fullScreen, scene::controls)) {
                val before = blocks(scene.wait(1))
                change()
                val cut = blocks(scene.still(1))
                val moved = apart(cut, blocks(scene.wait(2))) / apart(before, cut)
                println("$theme, ${change.name}: depois do corte a figura ainda muda %.2f%%".format(moved * 100))
                assertTrue(moved < 0.01f, "$theme, ${change.name}: a areia ainda se arruma depois do corte: ${moved * 100}%")
            }
        }
    }

    /** Deitada com poeira demais em volta da linha, ela passava o primeiro segundo se varrendo, sem som nenhum. */
    @Test
    fun `em silencio, a figura nova ja nasce arrumada`() {
        for (theme in StageTheme.entries) StageScene(gl, EffectId.PLATE, theme).use { scene ->
            scene.wait(1, hz = 220.0)
            val born = blocks(scene.still(1, hz = 60.0))
            val later = blocks(scene.wait(2, hz = 60.0))
            val moved = apart(born, later) / apart(born, blocks(scene.wait(1, hz = 220.0)))
            println("$theme: em dois segundos parada, a figura muda %.2f%%".format(moved * 100))
            assertTrue(moved < 0.01f, "$theme: a areia ainda se mexe em silêncio: ${moved * 100}%")
        }
    }

    private fun song(song: Song) = SongSource(song, SoundBank({ error("$it: as músicas de teste não usam gravações") }))

    @Test
    fun `as estrelas de quem tocou continuam acesas com a gaveta aberta e depois dela`() {
        for (theme in StageTheme.entries) StageScene(gl, EffectId.CONSTELLATION, theme).use { scene ->
            ToneSource().use { tone ->
                fun rest() = blocks(scene.play(tone, 5))
                scene.endAt(OPEN)
                val emptyOpen = rest()
                scene.endAt(PANEL)
                val empty = rest()
                tone.act("play", null)
                for (hz in listOf(220, 330, 262, 392, 523, 294)) {
                    tone.act("hz", "$hz")
                    scene.play(tone, 1)
                }
                tone.act("stop", null)
                val before = rest()
                scene.sheet(tone, opens = true)
                val open = rest()
                scene.sheet(tone, opens = false)
                val after = rest()
                val (stars, left, changed) = Triple(apart(before, empty), apart(open, emptyOpen), apart(after, before))
                println("$theme: as estrelas mudam o céu em %.2f, e em %.2f com a gaveta aberta. Fechada, a figura muda %.2f"
                    .format(stars, left, changed))
                assertTrue(left > stars * 0.4f, "$theme: a gaveta apagou as estrelas")
                assertTrue(changed < stars * 0.15f, "$theme: fechada a gaveta, a figura é outra")
            }
        }
    }

    /** Conta o que vai para a placa de vídeo. */
    private class SendCounter(private val real: Gl) : Gl by real {
        val sent = ArrayList<Long>()

        override fun bufferSubData(target: Int, offsetBytes: Int, data: FloatBuffer) {
            sent += data.remaining() * 4L
            real.bufferSubData(target, offsetBytes, data)
        }
    }

    @Test
    fun `com partitura, o ceu encolhe sem ser montado de novo, e fica como se a gaveta sempre estivesse ali`() {
        for (theme in StageTheme.entries) {
            val counter = SendCounter(gl)
            fun scene(end: Float, see: (StageScene, SoundSource) -> Unit) {
                StageScene(counter, EffectId.CONSTELLATION, theme).use { scene ->
                    song(TestSongs.calm()).use { song ->
                        scene.endAt(end)
                        scene.play(song, 12)
                        song.act("pause", null)
                        scene.play(song, 5)
                        see(scene, song)
                    }
                }
            }
            lateinit var before: List<Float>
            lateinit var open: List<Float>
            lateinit var after: List<Float>
            lateinit var always: List<Float>
            scene(PANEL) { scene, song ->
                before = blocks(scene.image())
                val sky = counter.sent.max()
                counter.sent.clear()
                scene.sheet(song, opens = true)
                assertEquals(emptyList(), counter.sent, "$theme: o céu foi refeito no meio do caminho")
                open = blocks(scene.play(song, 5))
                println("$theme: o céu inteiro pesa ${sky / 1024} kB, e a gaveta mandou ${counter.sent.map { it / 1024 }} kB")
                assertTrue(counter.sent.size == 1 && counter.sent.sum() < sky * 0.6, "$theme: a gaveta mandou ${counter.sent} de $sky")
                scene.sheet(song, opens = false)
                after = blocks(scene.play(song, 5))
            }
            scene(OPEN) { scene, _ -> always = blocks(scene.image()) }
            val moved = apart(before, always)
            println("$theme: a gaveta muda a figura em %.2f. Com ela aberta, longe do esperado %.2f; fechada, %.2f"
                .format(moved, apart(open, always), apart(after, before)))
            assertTrue(apart(open, always) < moved * 0.15f, "$theme: com a gaveta, o céu não é o que cabe ali")
            assertTrue(apart(after, before) < moved * 0.15f, "$theme: fechada a gaveta, a figura é outra")
        }
    }

    @Test
    fun `nenhum efeito some nem pisca enquanto a gaveta sobe e desce`() {
        val wrong = ArrayList<String>()
        for (id in EffectId.entries) for (theme in StageTheme.entries) StageScene(gl, id, theme).use { scene ->
            song(TestSongs.calm()).use { song ->
                val watch = LightWatch()
                var seconds = 0.0
                var least = 1f
                fun see() {
                    seconds += 1.0 / FPS
                    val image = scene.image()
                    watch.see(image, seconds)
                    least = min(least, matter(image, scene.free))
                }
                val calm = listOf(PANEL, OPEN).map { end ->
                    scene.endAt(end)
                    matter(scene.play(song, 3), scene.free)
                }
                scene.endAt(PANEL)
                scene.play(song, 1)
                scene.sheet(song, opens = true, ::see)
                repeat(FPS / 2) { scene.frames(song, 1); see() }
                scene.sheet(song, opens = false, ::see)
                repeat(FPS / 2) { scene.frames(song, 1); see() }
                println("$id $theme: matéria em %.3f do palco inteiro e em %.3f do menor; no caminho, pelo menos %.3f; clarões: %d"
                    .format(calm[0], calm[1], least, watch.worst))
                if (least < calm.min() * 0.4f) wrong += "$id $theme quase some: $least, de $calm"
                if (watch.worst > 1) wrong += "$id $theme pisca ${watch.worst} vezes em um segundo"
            }
        }
        assertEquals(emptyList(), wrong)
    }

    companion object {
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
