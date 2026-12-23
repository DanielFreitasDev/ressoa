package app.ressoa.theory

import app.ressoa.theory.compose.ComposeRequest
import app.ressoa.theory.compose.Composer
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.Ornament
import app.ressoa.theory.vary.RhythmChange
import app.ressoa.theory.vary.Variation
import app.ressoa.theory.vary.vary
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Nome de faixa em português na tela em inglês é defeito: aqui se junta tudo o que o app escreve. */
class TrackNamesTest {
    private val folder = File("../songs/src/main/assets")
    private val catalog = folder.walk().filter { it.extension == "json" }.map { it.readText() }
        .filter { it.trimStart().startsWith("{") && "\"tracks\"" in it }.map(Song::decode).toList()

    private fun assertKnown(songs: List<Song>, where: String) {
        val names = songs.flatMap { it.tracks }.map { it.name }.filter { it.isNotEmpty() }.toSet()
        assertEquals(emptySet(), names - TrackNames.english.keys, "$where: faltam no dicionário")
    }

    @Test
    fun `o dicionário tem todos os nomes do catálogo`() {
        assertTrue(catalog.size > 50, "só ${catalog.size} músicas em ${folder.absolutePath}")
        assertKnown(catalog, "catálogo")
    }

    @Test
    fun `tem os nomes que as roupagens e as variações dão`() {
        val variations = RhythmChange.entries.map { Variation(rhythm = it) } + Variation(ornaments = Ornament.entries.toSet())
        // Uma melodia sozinha faz o app inventar todas as outras faixas.
        val alone = catalog.first().let { song -> song.copy(tracks = song.tracks.filter { it.role == Role.MELODY }) }
        for (song in catalog.take(6) + alone) {
            assertKnown(Skin.entries.map { it.dress(song) }, "roupagens de ${song.id}")
            assertKnown(variations.map { song.vary(it) }, "variações de ${song.id}")
        }
    }

    @Test
    fun `tem os nomes que o compositor dá`() {
        for (style in Styles.all) {
            assertKnown(listOf(Composer.compose(ComposeRequest(style, Mood.entries.first(), seconds = 60, seed = 1))), style.id)
        }
    }

    @Test
    fun `em português nada muda, e em inglês só muda o que o app escreveu`() {
        for (name in TrackNames.english.keys + "Minha faixa" + "") assertEquals(name, TrackNames.shown(name, english = false))
        assertEquals("Cello, the carnation", TrackNames.shown("Violoncelo, o cravo", english = true))
        assertEquals("Round bass", TrackNames.shown("Baixo redondo", english = true))
        assertEquals("Minha faixa", TrackNames.shown("Minha faixa", english = true))
        assertEquals("", TrackNames.shown("", english = true))
    }

    @Test
    fun `nenhuma tradução ficou em português`() {
        val portuguese = Regex(
            """(?U)\b(e|o|os|um|uma|de|da|do|das|dos|em|com|mão|voz|vozes|canto|baixos?|cordas|bumbo|caixa""" +
                """|pratos?|palmas|ganzá|bloco|violão|flautas?|harpa|sinos?|órgão|acordes|segund[oa]|primeir[oa])\b""",
            RegexOption.IGNORE_CASE,
        )
        for ((name, english) in TrackNames.english) {
            assertTrue(english.isNotBlank() && !portuguese.containsMatchIn(english), "$name: $english")
        }
        // Estes se escrevem igual nas duas línguas; qualquer outro nome repetido é tradução esquecida.
        val factory = Timbres.all.map { it.pt } + Kit.entries.map { it.pt }
        val same = TrackNames.english.filter { (name, english) -> name == english }.keys - factory.toSet()
        val shared = setOf(
            "Sopranos", "Violas", "Viola, tenor", "Trombones", "Bayan", "Banjo", "Banjo (cavaquinho)", "Cavaquinho", "Guitarrón", "Vihuela",
        )
        assertEquals(shared, same)
    }
}
