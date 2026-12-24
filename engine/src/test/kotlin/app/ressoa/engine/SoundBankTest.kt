package app.ressoa.engine

import app.ressoa.engine.factory.ToyNote
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SoundBankTest {
    private val bank = SoundBank({ error("não deveria abrir $it") })

    @Test
    fun `cada som tem um numero so dele, e o numero leva de volta ao id`() {
        val ids = Timbres.all.map { it.id } + Kit.entries.map { it.id }
        val shapes = ids.map(SoundShape::of)
        assertEquals(ids.size, shapes.toSet().size)
        assertEquals(ids, shapes.map(SoundShape::id))
        assertTrue(shapes.all { it > WaveKind.entries.size }, "um timbre se passaria por uma onda da área Frequência")
        assertEquals(SoundShape.CUSTOM, SoundShape.of("user:1"))
        assertNull(SoundShape.id(SoundShape.CUSTOM))
        assertNull(SoundShape.id(0))
    }

    @Test
    fun `timbres e baterias de sintese tocam, e um id desconhecido tambem`() {
        val song = Song(
            id = "banco", title = "Banco", lengthTicks = Song.PPQ * 4,
            tracks = listOf(
                Track(Role.MELODY, "supersaw", listOf(Note(0, 400, 69, 100))),
                Track(Role.PAD, "user:apagado", listOf(Note(480, 400, 60, 100))),
                Track(Role.DRUMS, Kit.TR909.id, listOf(Note(960, 60, 36, 110))),
            ),
        )
        assertTrue(bank.prepare(song).complete)
        AudioEngine(bank).use { engine ->
            assertTrue(engine.song.load(song))
            engine.song.play()
            val snapshot = FloatArray(AudioEngine.SNAPSHOT_MAX * AudioEngine.SNAPSHOT_STRIDE)
            fun heard(seconds: Double): Set<Int> {
                assertTrue(engine.render((seconds * 48_000).toInt()).any { abs(it) > 0.02f }, "mudo")
                val n = engine.snapshot(engine.frames, snapshot)
                return (0 until n).map { snapshot[it * AudioEngine.SNAPSHOT_STRIDE + 2].toInt() }.toSet()
            }
            assertTrue(SoundShape.of("supersaw") in heard(0.2))
            engine.render(12_000)
            assertTrue(SoundShape.CUSTOM in heard(0.2))
        }
    }

    @Test
    fun `o som nasce uma vez, e trocar o do usuario vale so para o proximo`() {
        assertSame(bank.sound("supersaw"), bank.sound("supersaw"))
        bank.put("user:1", patch { osc(0) { wave = OscWave.SAW } })
        val first = bank.sound("user:1")
        bank.put("user:1", patch { osc(0) { wave = OscWave.SQUARE } })
        assertNotSame(first, bank.sound("user:1"))
        assertTrue(first.play(60f, held = 0.1f).any { abs(it) > 0.02f }, "quem ainda toca o antigo não pode perdê-lo")
    }

    @Test
    fun `o timbre que chega enquanto o som antigo e montado fica no lugar dele`() {
        // Um instrumento gravado lê arquivos ao nascer: é a hora de o timbre da pessoa chegar. O antigo, sem gravações, é mudo.
        lateinit var late: SoundBank
        late = SoundBank({
            late.put("piano", ToyNote("laser", 700.0))
            """{"zones": []}""".byteInputStream()
        })
        repeat(2) { assertTrue(late.sound("piano").play(60f, held = 0.5f).any { abs(it) > 0.02f }, "o som antigo ficou no lugar do novo") }
    }
}
