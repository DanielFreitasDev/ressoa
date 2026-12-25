package app.ressoa.feature.play

import app.ressoa.engine.Instrument
import app.ressoa.engine.patch
import app.ressoa.playback.NowPlaying
import app.ressoa.playback.SoundSource
import app.ressoa.visual.StageTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs
import kotlin.math.hypot

/** A saída, os dedos e os três jogos. */
@RunWith(RobolectricTestRunner::class)
class PlayStateTest {
    private fun Rig.corner(finger: Long, side: Int) = state.arc.cornerCenter(side).let { state.down(finger, it.x, it.y) }

    @Test
    fun `so os dois cantos por dois segundos abrem a saida`() {
        val rig = Rig()
        rig.open()
        rig.corner(1, 0)
        rig.run(3f)
        assertFalse("um canto só não sai", rig.state.leaving)

        rig.corner(2, 1)
        rig.run(1.8f)
        assertFalse("antes dos dois segundos não sai", rig.state.leaving)
        rig.state.up(2)
        rig.run(0.6f)
        assertEquals("soltar esvazia o anel", 0f, rig.state.hold, 0f)

        rig.corner(2, 1)
        rig.run(1f)
        rig.state.move(2, rig.width / 2, rig.height / 2)
        rig.run(1.5f)
        assertFalse("escorregar para fora do canto não sai", rig.state.leaving)
        rig.state.up(2)

        rig.corner(2, 1)
        rig.run(2.1f)
        assertTrue("os dois cantos por dois segundos saem", rig.state.leaving)
    }

    @Test
    fun `o mouse, que e um so, sai segurando um canto`() {
        for (side in 0..1) {
            val rig = Rig()
            rig.open()
            val at = rig.state.arc.cornerCenter(side)
            rig.state.down(1, at.x, at.y, mouse = true)
            rig.run(1.8f)
            assertFalse("antes dos dois segundos não sai", rig.state.leaving)
            rig.state.move(1, rig.width / 2, rig.height / 2)
            rig.run(1.5f)
            assertFalse("escorregar para fora do canto não sai", rig.state.leaving)
            rig.state.up(1)

            rig.state.down(1, at.x, at.y, mouse = true)
            rig.run(2.1f)
            assertTrue("o canto $side por dois segundos sai", rig.state.leaving)
        }
    }

    @Test
    fun `cantos embaixo, toques no arco e o gesto de voltar nao saem`() {
        val rig = Rig()
        rig.open()
        rig.state.down(1, 10f, rig.height - 10)
        rig.state.down(2, rig.width - 10, rig.height - 10)
        rig.state.showWayOut()
        rig.run(3f)
        assertFalse(rig.state.leaving)
        rig.state.showWayOut()
        rig.run(0.5f)
        assertTrue("o gesto de voltar mostra os anéis", rig.state.cornersShown > 0.9f)
    }

    @Test
    fun `os cantos nao soam`() {
        val rig = Rig()
        rig.open()
        rig.run(4f)
        rig.notes.clear()
        rig.corner(1, 0)
        rig.corner(2, 1)
        rig.run(1f)
        assertTrue(rig.notes.isEmpty())
    }

    /** A onda começa sempre no mesmo ponto: duas notas iguais têm o mesmo pico. */
    private val steady = Instrument.synth(patch { osc(0) { fixedPhase() }; amp { attack = 0.01f; sustain = 0.8f; release = 0.1f } })

    @Test
    fun `abrir cala o que tocava e fechar devolve o volume`() {
        val rig = Rig()
        val song = object : SoundSource {
            override val playing = MutableStateFlow(false)
            override val now = MutableStateFlow<NowPlaying?>(null)
            override fun onPlay() { playing.value = true }
            override fun onPause() { playing.value = false }
        }
        fun loudness(): Float {
            val id = rig.hub.note(60f, 0.8f)
            val sound = FloatArray(48_000)
            rig.engine.render(24_000).copyInto(sound)
            rig.engine.live.release(id)
            rig.engine.render(96_000)
            return sound.maxOf(::abs)
        }
        rig.engine.setInstrument(16, steady.handle)
        rig.hub.play(song)
        val before = loudness()
        assertTrue("a medida ouviu a nota", before > 0.02f)
        rig.open()
        assertFalse("a música parou", song.playing.value)
        rig.state.close()
        rig.run(4f)
        assertEquals("o volume voltou", before, loudness(), before * 0.05f)
    }

    @Test
    fun `reabrir durante a saida continua no modo infantil e com som`() {
        val rig = Rig()
        rig.open(Place.DRUMS)
        rig.state.close()
        rig.run(0.2f)
        rig.state.open()
        rig.run(0.2f)
        rig.tap(200f, 600f)
        assertTrue(rig.run(0.4f).maxOf(::abs) > 0.05f)
    }

    @Test
    fun `o arco cabe nas telas e os alvos tem 56 dp`() {
        for ((w, h) in listOf(360f to 740f, 384f to 832f, 832f to 384f, 740f to 360f, 1280f to 800f, 800f to 1280f)) {
            val arc = Arc()
            arc.resize(w, h, 1f, 0f, 0f, 0f)
            for (a in Place.entries.indices) {
                assertTrue("${Place.entries[a]} sai de $w x $h", arc.x[a] in 28f..w - 28 && arc.y[a] >= 28)
                assertEquals("canto por cima da figura em $w x $h", -1, arc.cornerAt(arc.x[a], arc.y[a]))
                for (b in 0 until a) {
                    val apart = hypot(arc.x[a] - arc.x[b], arc.y[a] - arc.y[b])
                    assertTrue("${Place.entries[a]} e ${Place.entries[b]} a $apart em $w x $h", apart >= 56)
                }
                assertEquals(Place.entries[a], arc.at(arc.x[a], arc.y[a]))
            }
        }
    }

    @Test
    fun `a areia abre espaco em volta das figuras do arco`() {
        val mesh = GrainMesh(16)
        mesh.arc = Arc().apply { resize(384f, 832f, 1f, 0f, 0f, 0f) }
        val arc = checkNotNull(mesh.arc)
        for (i in Place.entries.indices) mesh.dot(arc.x[i] + 8, arc.y[i] - 8, 2f, -1)
        assertEquals("grão em cima de uma figura", 0, mesh.count)
        mesh.dot(192f, 500f, 2f, -1)
        assertEquals(1, mesh.count)
    }

    @Test
    fun `quem entra ve os dois cantos por onde se sai`() {
        val rig = Rig()
        rig.open()
        rig.run(1f)
        assertTrue(rig.state.cornersShown > 0.9f)
        rig.run(6f)
        assertEquals(0f, rig.state.cornersShown, 0.05f)
    }

    @Test
    fun `girar o celular no meio da brincadeira nao perde a cena`() {
        for (place in Place.entries) {
            val rig = Rig()
            rig.open(place)
            rig.state.down(1, 100f, 500f)
            rig.state.resize(832f, 384f, 1f, 0f, 0f, 0f, StageTheme.LIGHT, reduced = true)
            rig.run(0.5f)
            rig.state.up(1)
            rig.tap(400f, 300f)
            rig.run(0.5f)
            assertEquals(place, rig.state.place)
        }
    }

    private fun Rig.tap(stone: Stone) = tap(stone.x, stone.y)

    private fun Rig.until(what: String, ready: () -> Boolean) {
        var seconds = 0f
        while (!ready()) {
            run(0.1f)
            seconds += 0.1f
            assertTrue("esperou demais: $what", seconds < 15)
        }
    }

    @Test
    fun `repita a sequencia vai ate cinco acertos, com um erro no meio`() {
        val rig = Rig()
        rig.open(Place.SEQUENCE)
        val game = rig.state.world as SequenceGame
        for (round in 1..5) {
            rig.until("a vez da criança") { game.waiting }
            assertEquals("a fila cresce de uma em uma", round, game.length)
            if (round == 3) {
                rig.tap(checkNotNull(game.expected))
                val right = checkNotNull(game.expected)
                rig.tap(game.stones.first { it !== right })
                rig.notes.clear()
                rig.run(1.2f)
                assertEquals("a certa soa de novo", listOf(right.midi.toFloat()), rig.notes.map { it.first })
                assertEquals("e o jogo espera no mesmo lugar", right, game.expected)
                assertEquals(round - 1, game.wins)
            }
            while (game.expected != null) {
                rig.tap(checkNotNull(game.expected))
                rig.run(0.2f)
            }
            assertEquals(round, game.wins)
        }
        rig.until("a sexta rodada") { game.waiting }
        assertEquals("depois de quatro acertos entra a quinta forma", 5, game.stones.size)
    }

    @Test
    fun `grave ou agudo vai ate cinco acertos, com um erro no meio`() {
        val rig = Rig()
        rig.open(Place.HIGH_LOW)
        val game = rig.state.world as HighLowGame
        val seen = HashSet<Boolean>()
        for (round in 1..5) {
            rig.until("a vez da criança") { game.waiting }
            seen += game.low
            if (round == 2) {
                val (x, y) = game.place(right = false)
                rig.tap(x, y)
                rig.run(0.5f)
                rig.notes.clear()
                rig.run(1f)
                assertEquals("o som da vez toca de novo", 1, rig.notes.size)
                assertTrue(game.waiting)
                assertEquals(1, game.wins)
            }
            val (x, y) = game.place(right = true)
            rig.tap(x, y)
            assertEquals(round, game.wins)
        }
        assertEquals("os dois sons apareceram", 2, seen.size)
    }

    @Test
    fun `ache a nota vai ate cinco acertos, com um erro no meio`() {
        val rig = Rig()
        rig.open(Place.FIND)
        val game = rig.state.world as FindGame
        for (round in 1..5) {
            rig.until("a vez da criança") { game.waiting }
            assertEquals("as notas são todas diferentes", game.choices.size, game.choices.map { it.midi }.toSet().size)
            if (round == 1) assertEquals(3, game.choices.size)
            if (round == 3) {
                rig.tap(game.choices.first { it !== game.right })
                rig.run(0.4f)
                rig.notes.clear()
                rig.run(1f)
                assertEquals("a nota certa soa de novo", listOf(game.right.midi.toFloat()), rig.notes.map { it.first })
                assertEquals(2, game.wins)
            }
            rig.tap(game.right)
            assertEquals(round, game.wins)
        }
        rig.until("a sexta rodada") { game.waiting }
        assertEquals("depois de três acertos entra mais uma", 4, game.choices.size)
    }

    @Test
    fun `sem ninguem tocar, a mao ensina e o jogo descansa`() {
        val rig = Rig()
        rig.open(Place.SEQUENCE)
        val game = rig.state.world as SequenceGame
        rig.until("a vez da criança") { game.waiting }
        rig.notes.clear()
        rig.run(8f)
        assertTrue("a nota da vez foi lembrada", rig.notes.isNotEmpty() && rig.notes.all { it.first == game.expected?.midi?.toFloat() })
        assertTrue("lembrar não conta como resposta", game.waiting && game.wins == 0)
    }
}
