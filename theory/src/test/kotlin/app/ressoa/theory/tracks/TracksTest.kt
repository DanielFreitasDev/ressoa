package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Critic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** As 30 faixas eletrônicas do catálogo, lidas dos arquivos que vão para o app. */
class TracksTest {
    private val folder = File("..", Tracks.FOLDER)
    private val songs: List<Pair<Score, Song>> = Tracks.all.map { it to Song.decode(File(folder, "${it.id}.json").readText()) }

    private fun melody(song: Song): List<Note> = song.track(Role.MELODY)!!.notes

    @Test
    fun `são 30, uma por estilo, na ordem do pedido`() {
        assertEquals((1..30).toList(), Tracks.all.map { it.number })
        assertEquals(ClubStyles.all.map { it.id }, Tracks.all.map { it.style.id })
        Tracks.all.forEach { assertTrue(it.id.startsWith("ea%02d-".format(it.number)), it.id) }
        listOf(Tracks.all.map { it.id }, Tracks.all.map { it.pt }, Tracks.all.map { it.en }).forEach { assertEquals(30,
            it.distinct().size) }
    }

    @Test
    fun `os arquivos são os que o gerador escreve`() {
        // O catálogo fica no teste seguinte: ele recebe depois outros campos e outras faixas.
        (Tracks.files() - Tracks.CATALOG).forEach { (name, text) ->
            assertTrue(File(folder, name).readText() == text, "$name está desatualizado: rode o `gravar` de Tracks.kt")
        }
    }

    @Test
    fun `o catálogo segue o contrato do app e bate com as faixas`() {
        val saved = catalog(File(folder, Tracks.CATALOG).readText()).associateBy { it.getValue("id") }
        catalog(Tracks.files().getValue(Tracks.CATALOG)).forEach { wanted ->
            // Só as versões de músicas sem autor dizem o país.
            assertEquals(FIELDS, wanted.keys.toList() - "country")
            val id = wanted.getValue("id")
            // O contorno é gravado depois, por tools/musicas/contorno.py, e tem teste próprio em `:songs`.
            assertEquals<Map<String, JsonElement>>(wanted, assertNotNull(saved[id], "$id fora do catálogo") - "outline")
        }
    }

    private fun catalog(text: String): List<JsonObject> = Json.parseToJsonElement(text).jsonArray.map { it.jsonObject }

    @Test
    fun `passam em todas as regras`() {
        val problems = songs.flatMap { (score, song) -> Critic.failures(song).map { "${score.id}: ${it.rule} (${it.detail})" } }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `têm a duração, o andamento e o tamanho combinados`() {
        val bpm = listOf(
            122, 120, 125, 130, 138, 124, 126, 138, 145, 126, 128, 128, 124, 140, 150, 175, 174, 165, 132, 132, 140, 145, 150, 128, 120,
                100,
            130, 122, 112, 85,
        )
        songs.zip(bpm).forEach { (pair, wanted) ->
            val (score, song) = pair
            assertEquals(wanted.toDouble(), song.tempos.single().bpm, score.id)
            assertTrue(Tracks.seconds(song) in 120.0..240.0, "${score.id}: ${Tracks.seconds(song)} s")
            assertTrue(song.tracks.size in 6..16, "${score.id}: ${song.tracks.size} faixas")
            assertTrue(File(folder, "${score.id}.json").length() < 300_000, score.id)
        }
    }

    @Test
    fun `usam timbres que existem, dentro da faixa de cada um`() {
        songs.forEach { (score, song) ->
            song.tracks.forEach { t ->
                val where = "${score.id}, ${t.timbre}"
                if (t.role == Role.DRUMS) {
                    assertNotNull(Kit.byId(t.timbre), where)
                    assertTrue(t.notes.all { Drum.byMidi(it.pitch) != null }, where)
                } else {
                    val info = assertNotNull(Timbres[t.timbre], where)
                    assertTrue(!info.sampled || t.timbre == "piano", "$where: a faixa eletrônica é de síntese")
                    assertTrue(t.notes.all { it.pitch in info.low..info.high }, "$where sai da faixa")
                }
                assertTrue(t.notes.all { it.velocity in 1..127 && it.length > 0 && it.start >= 0 && it.end <= song.lengthTicks }, where)
            }
        }
    }

    @Test
    fun `a bateria e a percussão são de síntese, nas 50`() {
        val recorded = Tracks.entries.flatMap { entry ->
            entry.song.tracks.filter { it.role == Role.DRUMS && Kit.byId(it.timbre)?.recorded != false }.map { "${entry.id}: ${it.timbre}" }
        }
        assertEquals(emptyList(), recorded)
    }

    @Test
    fun `nenhum tema se repete, nem transposto`() {
        val openings = songs.map { (_, song) ->
            // Ritmo e intervalos das 8 primeiras notas: é o que se assobia.
            melody(song).take(8).zipWithNext { a, b -> (b.start - a.start) to (b.pitch - a.pitch) }
        }
        assertEquals(30, openings.distinct().size)
        assertEquals(30, songs.map { (_, s) -> melody(s).map { it.start to it.pitch } }.distinct().size)
    }

    @Test
    fun `têm harmonia e forma próprias`() {
        val shapes = songs.map { (_, s) -> s.sections.map { it.kind to it.tick } }
        assertEquals(30, shapes.distinct().size)
        val harmonies = songs.map { (_, s) -> s.key to s.chords.take(12).map { it.chord } }
        assertEquals(30, harmonies.distinct().size)
    }

    @Test
    fun `a mesa se move em todas elas e o último drop tem mais notas que o primeiro`() {
        songs.forEach { (score, song) ->
            val moving = song.tracks.flatMap { t -> t.automation.filter { lane -> lane.points.map { it.value }.distinct().size > 2 } }
            assertTrue(moving.any { it.target == AutomationTarget.LOW_PASS_HZ }, "${score.id} sem filtro em movimento")
            fun density(index: Int): Double {
                val from = song.sections[index].tick
                val to = song.sections.getOrNull(index + 1)?.tick ?: song.lengthTicks
                return song.tracks.sumOf { t -> t.notes.count { it.start in from until to } } / (to - from).toDouble()
            }
            val drops = song.sections.indices.filter { song.sections[it].kind == SectionKind.DROP }
            assertTrue(drops.maxOf { density(it) } > density(drops.first()), "${score.id}: o drop não cresce")
        }
    }

    @Test
    fun `a cada 8 compassos entra ou sai uma camada, nas 50`() {
        val still = Tracks.entries.flatMap { entry ->
            blocks(entry.song).zipWithNext().filter { (before, now) -> layers(entry.song, before) == layers(entry.song, now) }
                .map { (_, now) -> "${entry.id}: compassos ${now.first / BAR + 1} a ${(now.last + 1) / BAR}" }
        }
        assertEquals(emptyList(), still)
    }

    /** Trechos de 8 compassos, contados do começo de cada parte. */
    private fun blocks(song: Song): List<IntRange> = (song.sections.map { it.tick } + song.lengthTicks).zipWithNext()
        .flatMap { (from, to) -> (from until to step 8 * BAR).map { it until minOf(it + 8 * BAR, to) } }

    /**
     * As camadas de [span]: as faixas que soam em mais de um quarto dos compassos dele e, na bateria, as peças batidas em mais de um
     * quarto. Um prato no primeiro tempo ou um efeito de passagem marca a virada, mas não muda o arranjo.
     */
    private fun layers(song: Song, span: IntRange): Set<Pair<Int, Int>> {
        val bars = (span.last + 1 - span.first) / BAR
        return song.tracks.flatMapIndexed { i, track ->
            val drums = track.role == Role.DRUMS
            track.notes.filter { it.start <= span.last && (if (drums) it.start + 1 else it.end) > span.first }.flatMap { n ->
                val last = if (drums) n.start else n.end - 1
                ((maxOf(n.start, span.first) - span.first) / BAR..(minOf(last, span.last) - span.first) / BAR)
                    .map { bar -> (i to if (drums) n.pitch else 0) to bar }
            }
        }.distinct().groupingBy { it.first }.eachCount().filterValues { it * 4 > bars }.keys
    }

    @Test
    fun `cada drop traz um gancho novo, o último é maior e o baixo fica na fundamental`() {
        val problems = songs.flatMap { (score, song) -> Drops(song).problems().map { "${score.id}: $it" } }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `nenhum drop repete a harmonia de outro`() {
        val same = songs.groupBy({ (_, song) -> Drops(song).harmony }, { (score, _) -> score.id }).values.filter { it.size > 1 }
        assertTrue(same.isEmpty(), same.joinToString("\n"))
    }

    @Test
    fun `na pausa a melodia recua e o baixo sai`() {
        songs.forEach { (score, song) ->
            song.sections.forEachIndexed { i, s ->
                if (s.kind != SectionKind.BREAK) return@forEachIndexed
                val span = s.tick until (song.sections.getOrNull(i + 1)?.tick ?: song.lengthTicks)
                assertTrue(song.track(Role.BASS)!!.notes.none { it.start in span }, "${score.id}: baixo na pausa do tique ${s.tick}")
                val level = song.track(Role.MELODY)!!.automation.first { it.target == AutomationTarget.GAIN_DB }.points
                val here = level.last { it.tick <= s.tick }.value
                assertTrue(level.maxOf { it.value } - here >= 4, "${score.id}: a melodia não recua na pausa do tique ${s.tick}")
            }
        }
    }

    @Test
    fun `as frases não terminam quase todas do mesmo jeito, nas 50`() {
        val same = Tracks.entries.mapNotNull { entry ->
            val song = entry.song
            // As duas últimas notas de cada frase, em graus: por qualquer caminho que chegue, a mesma queda faz as frases parecerem uma só.
            // Quem repete as três últimas também repete estas duas, então olhar para duas já recusa os dois casos.
            val endings = blocks(song).map { span -> melody(song).filter { it.start in span } }.filter { it.size >= 6 }
                .map { phrase -> phrase.takeLast(2).map { (it.pitch - song.key.tonic).mod(12) } }
            val top = endings.groupingBy { it }.eachCount().maxBy { it.value }
            if (top.value > 0.6 * endings.size) "${entry.id}: ${top.value} de ${endings.size} frases em ${top.key}" else null
        }
        assertTrue(same.isEmpty(), same.joinToString("\n"))
    }

    private companion object {
        /** Tiques de um compasso: as eletrônicas são todas em quatro por quatro. */
        const val BAR = 1920
        val FIELDS = listOf(
            "numero", "id", "title", "composer", "year", "category", "curiosity", "source", "sourceLicense", "seconds", "key", "style",
            "bpm",
        )
    }
}
