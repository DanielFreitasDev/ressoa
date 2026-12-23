package app.ressoa.share

import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class ExcerptTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bar = 4 * Song.PPQ

    @Test
    fun `musica curta vai inteira`() = assertEquals(Excerpt(0, 15 * bar), Excerpt.best(tune(15)))

    @Test
    fun `eletronica comeca no drop, em grupos de quatro compassos`() {
        val song = tune(
            80,
            sections = listOf(
                section(0, SectionKind.INTRO), section(8, SectionKind.A), section(32, SectionKind.DROP), section(64, SectionKind.OUTRO),
            ),
        )
        assertEquals(Excerpt(32 * bar, 44 * bar), Excerpt.best(song))
    }

    @Test
    fun `nas outras vale o tema, na primeira vez que aparece`() {
        val song = tune(
            60,
            sections = listOf(
                section(0, SectionKind.INTRO), section(4, SectionKind.A), section(20, SectionKind.B), section(36, SectionKind.A),
            ),
        )
        assertEquals(Excerpt(4 * bar, 16 * bar), Excerpt.best(song))
    }

    @Test
    fun `secao colada no fim nao vira um toque curto demais`() {
        val song = tune(40, sections = listOf(section(0, SectionKind.B), section(38, SectionKind.DROP)))
        val best = Excerpt.best(song)
        assertEquals(0, best.from)
        assertTrue(TempoMap(song).seconds(best.to) in 8.0..30.0)
    }

    @Test
    fun `sem secoes ainda cabe em trinta segundos`() {
        val best = Excerpt.best(tune(50))
        assertTrue(best.from % bar == 0 && best.to % bar == 0)
        assertEquals(12 * bar, best.to - best.from)
    }

    @Test
    fun `o toque comeca e termina em silencio e emenda sem buraco nem estalo`() {
        val song = tune(4)
        val loop = loopOf(song, Excerpt(0, song.lengthTicks), synthBank())
        assertEquals(8 * 48_000, loop.size / 2, "a volta precisa durar um número exato de compassos")
        fun volume(from: Int, count: Int) =
            sqrt((from until from + count).sumOf { loop[it.mod(loop.size / 2) * 2].toDouble().pow(2) } / count)
        val whole = volume(0, loop.size / 2)
        assertTrue(whole > 0.01, "o toque saiu mudo")
        assertTrue(abs(loop.first()) < 1e-4 && abs(loop[loop.size - 2]) < 1e-4)

        val biggest = (1 until loop.size / 2).maxOf { abs(loop[it * 2] - loop[it * 2 - 2]) }
        assertTrue(abs(loop[0] - loop[loop.size - 2]) < biggest / 10, "estalo na emenda")
        // Na emenda, como em qualquer outra virada de compasso, o som só respira por um instante.
        assertTrue(volume(-4_800, 9_600) > whole * 0.4, "buraco na emenda")
        // A nota do primeiro tempo ataca logo depois do corte, inteira.
        assertTrue(volume(2_160, 4_800) > whole * 0.7, "o primeiro tempo saiu apagado")
    }

    @Test
    fun `o toque sai em WAV de 16 bits`() {
        val file = folder.newFile("toque.wav")
        exporter().writeRingtone(tune(2), file) {}
        val facts = probe(file, "a:0", "stream=codec_name,sample_rate,duration")
        assertEquals("pcm_s16le", facts["codec_name"])
        assertEquals(4.0, facts.getValue("duration").toDouble(), 1e-6)
    }
}
