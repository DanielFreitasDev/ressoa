package app.ressoa.songs

import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import app.ressoa.theory.skins.Skin
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SongCatalogTest {
    private val folder = File("src/main/assets")
    private val catalog = SongCatalog { File(folder, it).inputStream() }

    @Test
    fun `cada linha do catalogo abre uma musica que combina com ela`() = runTest {
        val songs = catalog.songs()
        assertTrue(songs.isNotEmpty())
        assertEquals(songs.size, songs.map { it.id }.toSet().size, "id repetido")
        // As eletrônicas têm numeração própria.
        assertEquals(songs.size, songs.map { (it.category == SongCategory.ELECTRONIC) to it.number }.toSet().size, "número repetido")
        for (entry in songs) {
            val song = catalog.load(entry.id)
            assertEquals(entry.id, song.id)
            assertEquals(entry.key, song.key, entry.id)
            assertTrue(abs(entry.seconds - song.seconds) < 1.0, "${entry.id}: ${entry.seconds} s no catálogo e ${song.seconds} s na música")
            assertTrue(song.tracks.any { it.role == Role.MELODY }, entry.id)
            song.tracks.forEach { assertNotNull(Timbres[it.timbre] ?: Kit.byId(it.timbre), "${entry.id}: timbre ${it.timbre}") }
            for (text in listOf(entry.title, entry.curiosity)) assertTrue(text.pt.isNotBlank() && text.en.isNotBlank(), entry.id)
            val electronic = entry.category == SongCategory.ELECTRONIC
            assertTrue(
                entry.composer.pt.isNotBlank() && entry.composer.en.isNotBlank() && (electronic || entry.source.isNotBlank()), entry.id,
            )
            assertEquals(electronic, entry.style.isNotBlank() && entry.bpm > 0, entry.id)
            if (!electronic) assertEquals(2, entry.sources.size, "${entry.id}: partitura e conferência em ${entry.source}")
            assertTrue(entry.sources.none { "http" in it || it.isBlank() }, "${entry.id}: a ficha mostraria ${entry.sources}")
            outline(entry, song)
        }
    }

    /** A lista mostra autor, país e ano numa linha só, em português e em inglês. */
    @Test
    fun `autor pais e ano servem para as duas linguas`() = runTest {
        for (entry in catalog.songs()) {
            val (pt, en) = entry.year.pt to entry.year.en
            val understood = if (CENTURY_PT.matches(pt)) CENTURY_EN.matches(en) else pt == en && (pt.isEmpty() || YEAR.matches(pt))
            assertTrue(understood, "${entry.id}: ano $pt em português e $en em inglês")
            val nobody = entry.composer.pt == "Tradicional"
            assertEquals(nobody, entry.composer.en == "Traditional", entry.id)
            // Hava Nagila e o canto dos marinheiros não têm um país só.
            assertEquals(
                nobody && entry.id !in setOf("hava-nagila", "drunken-sailor"), entry.country != null, "${entry.id}: país só sem autor",
            )
            for (english in listOf(false, true)) {
                val credit = entry.credit(english)
                assertTrue(credit.length <= 48 && "(" !in credit, "${entry.id}: $credit")
                assertTrue(
                    entry.curiosity.get(english).length <= 170,
                    "${entry.id}: curiosidade com ${entry.curiosity.get(english).length} letras",
                )
            }
            assertTrue(
                entry.sources.none { WORDS_IN_ONE_LANGUAGE.containsMatchIn(it) },
                "${entry.id}: a fonte aparece igual nas duas línguas: ${entry.sources}",
            )
        }
    }

    @Test
    fun `a linha da lista mostra so o que se sabe`() = runTest {
        val songs = catalog.songs().associateBy { it.id }
        assertEquals("Edvard Grieg, 1875", songs.getValue("amanhecer").credit(false))
        assertEquals("Edvard Grieg, 1875", songs.getValue("amanhecer").credit(true))
        assertEquals("Tradicional, Brasil", songs.getValue("cai-cai-balao").credit(false))
        assertEquals("Traditional, Brazil", songs.getValue("cai-cai-balao").credit(true))
        assertEquals("Traditional, England, 1580", songs.getValue("greensleeves").credit(true))
    }

    /** O contorno é gravado à parte: aqui aparece se a música mudou e ele ficou velho. Quem refaz é tools/musicas/contorno.py. */
    private fun outline(entry: CatalogSong, song: Song) {
        val notes = entry.outline.chunked(3)
        assertTrue(notes.size >= 4 && notes.all { it.size == 3 }, "${entry.id}: contorno com ${notes.size} notas")
        val melody = song.track(Role.MELODY)!!.notes
        val first = melody.minOf { it.start }
        for ((start, _, pitch) in notes) {
            val tick = first + start * Song.PPQ / 4
            assertTrue(
                melody.any { it.pitch == pitch && abs(it.start - tick) <= Song.PPQ / 8 },
                "${entry.id}: o contorno não combina com a melodia no tique $tick",
            )
        }
    }

    @Test
    fun `nenhum arquivo de musica fica fora do catalogo`() = runTest {
        val listed = catalog.songs().map { "${it.id}.json" }.toSet()
        val files = File(folder, "songs").list()!!.toSet() - setOf("catalogo.json", "eletronica.json", "volumes.json")
        assertEquals(files, listed)
    }

    /** Sem a medida, uma música nova tocaria mais forte ou mais fraca que as outras. Quem mede é `tools/estudio.sh volumes`. */
    @Test
    fun `toda musica tem o volume medido nas seis roupagens`() = runTest {
        val missing = catalog.songs().filter { song -> Skin.entries.any { catalog.level(song.id, it) == null } }.map { it.id }
        assertTrue(missing.isEmpty(), "sem volume: $missing")
        assertEquals(catalog.level("fur-elise", Skin.INSTRUMENTS), catalog.load("fur-elise").master.gainDb)
    }

    /** O motor recusa a música com mais de 16 faixas, e o tocador cairia ao trocar de roupagem. */
    @Test
    fun `toda musica cabe no motor nas seis roupagens`() = runTest {
        val heavy = catalog.songs().flatMap { entry ->
            val song = catalog.load(entry.id)
            Skin.entries.map { it to it.dress(song).tracks.size }.filter { it.second !in 1..16 }.map { "${entry.id} $it" }
        }
        assertTrue(heavy.isEmpty(), "$heavy")
    }

    private companion object {
        /** "1808", "c. 1700" ou "1788–1790": sem palavra para traduzir. */
        val YEAR = Regex("""(c\. )?\d{4}(–\d{4})?""")

        /** Quando só se sabe o século, ele vai escrito em cada língua. */
        val CENTURY_PT = Regex("""século [IVX]+""")
        val CENTURY_EN = Regex("""\d{1,2}(st|nd|rd|th) century""")
        val WORDS_IN_ONE_LANGUAGE = Regex("""\(|Wikipédia|Biblioteca do|acervo de""")
    }
}
