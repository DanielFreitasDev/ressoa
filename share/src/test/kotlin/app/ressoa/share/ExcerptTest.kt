package app.ressoa.share

import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SoundBank
import app.ressoa.samples.Recordings
import app.ressoa.songs.SongCatalog
import app.ressoa.songs.ToneCatalog
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs
import kotlin.math.log10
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
    fun `uma notificacao fica nos primeiros compassos do melhor trecho`() {
        val song = tune(60, sections = listOf(section(0, SectionKind.INTRO), section(8, SectionKind.A), section(40, SectionKind.OUTRO)))
        assertEquals(Excerpt(8 * bar, 12 * bar), Excerpt.best(song, Excerpt.SHORT_SECONDS))
    }

    @Test
    fun `o toque emenda sem estalo nem buraco, com o primeiro tempo inteiro`() {
        val song = tune(4)
        val loop = loopOf(song, Excerpt(0, song.lengthTicks), synthBank())
        assertEquals(8 * 48_000, loop.size / 2, "a volta precisa durar um número exato de compassos")
        fun volume(from: Int, count: Int) =
            sqrt((from until from + count).sumOf { loop[it.mod(loop.size / 2) * 2].toDouble().pow(2) } / count)
        val whole = volume(0, loop.size / 2)
        assertTrue(whole > 0.01, "o toque saiu mudo")
        assertTrue(jump(loop) < -60, "a emenda salta ${jump(loop)} dBFS")
        // Na emenda, como em qualquer outra virada de compasso, o som só respira por um instante.
        assertTrue(volume(-4_800, 9_600) > whole * 0.4, "buraco na emenda")
        assertTrue(volume(960, 4_800) > whole * 0.7, "o primeiro tempo saiu apagado")
    }

    @Test
    fun `os 40 toques do app e trechos de musicas saem sem emenda, fortes e sem estourar`() = runBlocking {
        val assets = context.assets
        val bank = SoundBank(Recordings.source(assets))
        val tones = ToneCatalog(assets)
        val songs = SongCatalog(assets)
        val faults = mutableListOf<String>()
        val jumps = mutableMapOf<String, Double>()

        fun check(id: String, song: Song, loops: Boolean, own: Boolean) {
            check(bank.prepare(song).complete) { id }
            val best = Excerpt.best(song, if (loops) Excerpt.MAX_SECONDS else Excerpt.SHORT_SECONDS)
            val sound = if (loops) loopOf(song, best, bank) else onceOf(song, best, bank)
            if (loops) {
                jumps[id] = jump(sound)
                if (jump(sound) > -60) faults += "$id: a emenda salta %.1f dBFS".format(jump(sound))
            } else {
                val end = (sound.size - 960 until sound.size).maxOf { abs(sound[it]) }
                if (end > 1e-3f) faults += "$id: acaba em $end, e não em silêncio"
            }
            val before = sound.copyOf()
            raise(sound, loops)
            val change = 20 * log10(sound.maxOf { abs(it) } / before.maxOf { abs(it) })
            // Os do app já foram gravados no volume certo.
            if (own && change > 1.5f) faults += "$id: subiu $change dB"
            val limit = if (loops) Excerpt.MAX_SECONDS else Excerpt.SHORT_SECONDS + 4
            if (sound.size / 2 > limit * 48_000 + 1) faults += "$id: dura ${sound.size / 96_000.0} s"
            val loudness = LoudnessMeter().use { meter ->
                repeat(2) { meter.add(sound) }
                meter.read()
            }
            if (loudness.truePeakDb > -0.9f) faults += "$id: pico de ${loudness.truePeakDb} dBTP"
            if (loops && loudness.integrated < -15 && loudness.truePeakDb < -1.1f) faults += "$id: baixo, ${loudness.integrated} LUFS"
        }

        assertEquals(40, tones.tones().size)
        for (tone in tones.tones()) check(tone.id, tones.load(tone.id), tone.kind.loops, own = true)
        for (id in listOf("fur-elise", "clair-de-lune", "odeon", "ea10-primeira-luz", "ea16-motor-a-mil")) {
            check(id, songs.load(id), loops = true, own = false)
            check(id, songs.load(id), loops = false, own = false)
        }
        println("piores emendas: ${jumps.entries.sortedByDescending { it.value }.take(5)}")
        assertTrue(faults.isEmpty(), faults.joinToString("\n"))
    }

    @Test
    fun `o toque sai em WAV de 16 bits`() {
        val file = folder.newFile("toque.wav")
        exporter().writeRingtone(tune(2), RingtoneKind.CALL, file) {}
        val facts = probe(file, "a:0", "stream=codec_name,sample_rate,duration")
        assertEquals("pcm_s16le", facts["codec_name"])
        assertEquals("48000", facts["sample_rate"])
        assertEquals(4.0, facts.getValue("duration").toDouble(), 1e-6)
    }
}
