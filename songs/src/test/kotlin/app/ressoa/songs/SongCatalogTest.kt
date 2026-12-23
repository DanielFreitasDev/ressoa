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
            assertTrue(entry.composer.isNotBlank() && (electronic || entry.source.isNotBlank()), entry.id)
            assertEquals(electronic, entry.style.isNotBlank() && entry.bpm > 0, entry.id)
            if (!electronic) assertEquals(2, entry.sources.size, "${entry.id}: partitura e conferência em ${entry.source}")
            assertTrue(entry.sources.none { "http" in it || it.isBlank() }, "${entry.id}: a ficha mostraria ${entry.sources}")
            outline(entry, song)
        }
    }

    /** O contorno é gravado à parte: aqui aparece se a música mudou e ele ficou velho. Quem refaz é tools/musicas/contorno.py. */
    private fun outline(entry: CatalogSong, song: Song) {
        val notes = entry.outline.chunked(3)
        assertTrue(notes.size >= 4 && notes.all { it.size == 3 }, "${entry.id}: contorno com ${notes.size} notas")
        val melody = song.track(Role.MELODY)!!.notes
        val first = melody.minOf { it.start }
        for ((start, _, pitch) in notes) {
            val tick = first + start * Song.PPQ / 4
            assertTrue(melody.any { it.pitch == pitch && abs(it.start - tick) <= Song.PPQ / 8 }, "${entry.id}: o contorno não combina com a melodia no tique $tick")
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
}
