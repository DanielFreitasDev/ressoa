package app.ressoa.theory

import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.mix.LoudnessModel
import app.ressoa.theory.mix.Voice
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** As músicas prontas vêm de tools/musicas, e as eletrônicas, do compositor; aqui o app prova que consegue ler cada uma. */
class SongCatalogTest {
    private val folder = File("../songs/src/main/assets/songs")
    private val songs = folder.listFiles { file -> file.extension == "json" && file.name !in CATALOGS + "volumes.json" }.orEmpty()
        .sortedBy { it.name }
        .associate { it.nameWithoutExtension to Song.decode(it.readText()) }
    private val catalog = CATALOGS.flatMap(::entries)

    private fun entries(file: String) = Song.json.parseToJsonElement(File(folder, file).readText()).jsonArray.map { it.jsonObject }

    @Test
    fun `o catálogo e os arquivos falam das mesmas músicas`() {
        assertTrue(songs.isNotEmpty(), "nenhuma música em ${folder.absolutePath}")
        assertEquals(songs.keys, catalog.map { it.getValue("id").jsonPrimitive.content }.toSet())
        songs.forEach { (file, song) -> assertEquals(file, song.id) }
    }

    @Test
    fun `cada música usa timbres que existem e respeita a faixa deles`() {
        for (song in songs.values) for (track in song.tracks) {
            assertTrue(track.notes.isNotEmpty(), "${song.id}: ${track.name} está vazia")
            if (track.role == Role.DRUMS) {
                assertNotNull(Kit.byId(track.timbre), "${song.id}: ${track.timbre}")
                continue
            }
            val timbre = assertNotNull(Timbres[track.timbre], "${song.id}: ${track.timbre}")
            assertTrue(track.notes.all { it.pitch in timbre.low..timbre.high }, "${song.id}: ${track.name} sai da faixa")
        }
    }

    @Test
    fun `os compassos fecham e nenhuma nota passa do fim`() {
        for (song in songs.values) {
            val ends = song.meters.drop(1).map { it.tick } + song.lengthTicks
            song.meters.zip(ends).forEach { (meter, end) -> assertEquals(0, (end - meter.tick) % meter.barTicks, song.id) }
            assertTrue(song.tracks.all { track -> track.notes.all { it.start + it.length <= song.lengthTicks } }, song.id)
            assertEquals(SectionKind.OUTRO, song.sections.last().kind, song.id)
        }
    }

    @Test
    fun `o catálogo diz a duração certa e a música sobrevive à gravação`() {
        for (entry in catalog) {
            val song = songs.getValue(entry.getValue("id").jsonPrimitive.content)
            assertEquals(entry.getValue("seconds").jsonPrimitive.int.toDouble(), TempoMap(song).seconds(song.lengthTicks), 1.0, song.id)
            assertEquals(song, Song.decode(song.encode()))
        }
    }

    /** Nas eletrônicas a melodia entra e sai de propósito, e o estúdio as mede por outra régua. */
    @Test
    fun `em toda música do catálogo a melodia fica na frente do resto`() {
        val covered = entries(CATALOGS.first()).map { songs.getValue(it.getValue("id").jsonPrimitive.content) }.associate { song ->
            song.id to AutoMix.lead(song.tracks.map { Voice(it.role, it.timbre, LoudnessModel.moments(song, it)) }).covered
        }
        assertEquals(emptyMap(), covered.filterValues { it > 0.3 }, "rode tools/estudio.sh misturar e gere as músicas de novo")
    }

    private companion object {
        val CATALOGS = listOf("catalogo.json", "eletronica.json")
    }
}
