package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import app.ressoa.theory.compose.Critic
import app.ressoa.theory.compose.Rule
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** As 20 versões eletrônicas, lidas dos arquivos que vão para o app e comparadas com a música conferida de onde o tema saiu. */
class VersionsTest {
    private val songs: List<Pair<Version, Song>> = Versions.all.map { it to read(it.id) }

    private fun read(id: String): Song = Song.decode(File(Tracks.folder, "$id.json").readText())

    private fun melody(song: Song): List<Note> = song.track(Role.MELODY)!!.notes.sortedBy { it.start }

    /** Um lugar da versão em que uma frase do original aparece inteira. */
    private class Match(val phrase: List<Note>, val copy: List<Note>, val likeness: Double)

    /**
     * Procura a frase na melodia pelos intervalos e pelas distâncias entre os ataques, sem saber o tom, a velocidade nem o lugar que o
     * gerador usou: só exige que a velocidade seja a mesma do começo ao fim da frase.
     */
    private fun find(phrase: List<Note>, line: List<Note>): List<Match> {
        val span = phrase.last().start - phrase.first().start
        return (0..line.size - phrase.size).map { at ->
            val copy = line.subList(at, at + phrase.size)
            val rate = (copy.last().start - copy.first().start) / span.toDouble()
            val same = (1 until phrase.size).count { i ->
                val interval = phrase[i].pitch - phrase[i - 1].pitch == copy[i].pitch - copy[i - 1].pitch
                val rhythm = abs((phrase[i].start - phrase[i - 1].start) * rate - (copy[i].start - copy[i - 1].start)) <= 2
                interval && rhythm
            }
            Match(phrase, copy, same / (phrase.size - 1.0))
        }
    }

    /** Frases com menos de quatro notas não provam nada sozinhas. */
    private fun matches(version: Version, song: Song): List<List<Match>> {
        val source = Source(version.from)
        return version.themes.values.flatten().map { source.notes(it) }.filter { it.size >= 4 }.map { find(it, melody(song)) }
    }

    @Test
    fun `são 20, na ordem do pedido`() {
        assertEquals((31..50).toList(), Versions.all.map { it.number })
        Versions.all.forEach { assertTrue(it.id.startsWith("eb%02d-".format(it.number)), it.id) }
        listOf(Versions.all.map { it.from }, Versions.all.map { it.pt }, Versions.all.map { it.en }, Versions.all.map { it.factPt })
            .forEach { assertEquals(20, it.distinct().size) }
    }

    @Test
    fun `o tema é o da partitura conferida`() {
        songs.forEach { (version, song) ->
            val found = matches(version, song)
            found.forEach { places ->
                val best = places.maxOf { it.likeness }
                val first = places.first().phrase.first()
                assertTrue(best >= 0.98, "${version.id}: frase do tique ${first.start} só ${"%.0f".format(best * 100)} % igual")
            }
            // E o contrário: quase nada da melodia vem de outro lugar.
            val copied = found.flatten().filter { it.likeness >= 0.98 }.flatMap { it.copy }.toSet()
            val share = melody(song).count { it in copied } / melody(song).size.toDouble()
            println("tema ${version.id}: menor semelhança ${"%.3f".format(found.minOf { p -> p.maxOf { it.likeness } })}, " +
                "melodia copiada ${"%.3f".format(share)}")
            assertTrue(share >= 0.98, "${version.id}: só ${"%.0f".format(share * 100)} % da melodia vem do original")
        }
    }

    @Test
    fun `o tema volta inteiro nos dois drops e se ouve sem bateria`() {
        songs.forEach { (version, song) ->
            val phrases = matches(version, song).flatten().filter { it.likeness >= 0.98 }.map { it.copy.first().start }
            val drums = song.tracks.filter { it.role == Role.DRUMS }.flatMap { it.notes }.map { it.start / Source.BAR }.toSet()
            song.sections.forEachIndexed { i, mark ->
                val end = song.sections.getOrNull(i + 1)?.tick ?: song.lengthTicks
                if (mark.kind == SectionKind.DROP) {
                    assertTrue(phrases.any { it in mark.tick until end }, "${version.id}: drop do tique ${mark.tick} sem tema")
                }
            }
            val bare = melody(song).map { it.start / Source.BAR }.distinct().count { it !in drums }
            assertTrue(bare >= 4, "${version.id}: tema nunca fica nu")
        }
    }

    /** A mistura só acerta o volume entre as camadas; quem faz o drop crescer é o recuo do que vem antes dele. */
    @Test
    fun `a parte A e a subida recuam antes do primeiro drop`() {
        songs.forEach { (version, song) ->
            val drop = song.sections.first { it.kind == SectionKind.DROP }.tick
            song.tracks.filter { it.role != Role.EFFECTS }.forEach { t ->
                val lane = assertNotNull(t.automation.firstOrNull { it.target == AutomationTarget.GAIN_DB }, "${version.id}, ${t.timbre}")
                val full = lane.points.last { it.tick <= drop }.value
                song.sections.zipWithNext().filter { (s, _) -> s.tick < drop && s.kind in HELD }.forEach { (s, next) ->
                    val end = lane.points.last { it.tick < next.tick }.value
                    assertTrue(end <= full - 1.9f, "${version.id}, ${t.timbre}: ${s.kind} termina em $end e o drop entra em $full")
                }
            }
        }
    }

    @Test
    fun `os acordes servem ao tema tão bem quanto os do original`() {
        val worse = mutableListOf<String>()
        songs.forEach { (version, song) ->
            val origin = Source(version.from).song
            fun fit(song: Song, note: Note): Double {
                val ticks = (note.start until note.end step 40).toList()
                val inside = ticks.count { at -> song.chords.lastOrNull { it.tick <= at }?.chord?.contains(note.pitch) ?: false }
                return inside / ticks.size.toDouble()
            }
            val pairs = matches(version, song).flatten().filter { it.likeness >= 0.98 }.flatMap { it.phrase.zip(it.copy) }
            val weight = pairs.sumOf { it.second.length }.toDouble()
            val before = pairs.sumOf { (a, b) -> fit(origin, a) * b.length } / weight
            val after = pairs.sumOf { (_, b) -> fit(song, b) * b.length } / weight
            println("acordes ${version.id}: original ${"%.2f".format(before)}, versão ${"%.2f".format(after)}")
            if (after < before - 0.05) worse += "${version.id}: ${"%.2f".format(after)} contra ${"%.2f".format(before)} no original"
        }
        assertTrue(worse.isEmpty(), worse.joinToString("\n"))
    }

    @Test
    fun `passam nas regras do arranjo`() {
        val problems = songs.flatMap { (version, song) ->
            Critic.failures(song).filter { it.rule !in THEME_RULES }.map { "${version.id}: ${it.rule} (${it.detail})" }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `têm a duração, o andamento e o tamanho combinados`() {
        val bpm = listOf(135, 138, 174, 128, 122, 90, 150, 140, 130, 126, 140, 128, 165, 140, 124, 108, 150, 155, 126, 130)
        songs.zip(bpm).forEach { (pair, wanted) ->
            val (version, song) = pair
            assertEquals(wanted.toDouble(), song.tempos.first().bpm, version.id)
            // Só o Rei da Montanha acelera, como no original.
            assertEquals(if (version.number == 39) 150.0 else wanted.toDouble(), song.tempos.last().bpm, version.id)
            assertTrue(song.tempos.zipWithNext().all { (a, b) -> b.bpm >= a.bpm }, version.id)
            assertTrue(Tracks.seconds(song) in 120.0..240.0, "${version.id}: ${Tracks.seconds(song)} s")
            assertTrue(song.tracks.size in 6..16, "${version.id}: ${song.tracks.size} faixas")
            assertTrue(File(Tracks.folder, "${version.id}.json").length() < 300_000, version.id)
        }
    }

    @Test
    fun `usam timbres de síntese, dentro da faixa de cada um`() {
        songs.forEach { (version, song) ->
            song.tracks.forEach { t ->
                val where = "${version.id}, ${t.timbre}"
                if (t.role == Role.DRUMS) {
                    assertNotNull(Kit.byId(t.timbre), where)
                    assertTrue(t.notes.all { Drum.byMidi(it.pitch) != null }, where)
                } else {
                    val info = assertNotNull(Timbres[t.timbre], where)
                    assertTrue(!info.sampled || t.timbre == "piano", "$where: a versão eletrônica é de síntese")
                    assertTrue(t.notes.all { it.pitch in info.low..info.high }, "$where sai da faixa")
                }
                assertTrue(t.notes.all { it.velocity in 1..127 && it.length > 0 && it.start >= 0 && it.end <= song.lengthTicks }, where)
            }
        }
    }

    private companion object {
        val HELD = setOf(SectionKind.A, SectionKind.B, SectionKind.C, SectionKind.BUILD)

        /**
         * Estas regras julgam uma melodia inventada: motivo que se transforma, cadência a cada 4 compassos, salto compensado, um ápice por
         * trecho, contraste entre A e B, nota do acorde em todo tempo forte. Aqui a melodia é citação literal e não pode ser corrigida; no
         * lugar delas valem a semelhança com a partitura e o encaixe dos acordes, medidos acima.
         */
        val THEME_RULES = setOf(Rule.MOTIF, Rule.PHRASES, Rule.CONTRAST, Rule.STRONG_BEATS, Rule.LEAPS, Rule.CLIMAX)
    }
}
