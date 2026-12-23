package app.ressoa.feature.editor

import android.app.Application
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import app.ressoa.design.SongShape
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.Song
import app.ressoa.theory.compose.ComposeRequest
import app.ressoa.theory.compose.Composer
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A régua e a fita ficam uma embaixo da outra: a mesma parte tem o mesmo nome nas duas. */
@RunWith(RobolectricTestRunner::class)
class RulerNamesTest {
    private val catalog = SongCatalog { File("../../songs/src/main/assets", it).inputStream() }
    private fun song(id: String): Song = runBlocking { catalog.load(id) }

    private fun ruler(song: Song, english: Boolean): List<String> {
        val resolver = createFontFamilyResolver(ApplicationProvider.getApplicationContext<Application>())
        val text = RulerText(
            song, Bars(song), english, TextMeasurer(resolver, Density(2f), LayoutDirection.Ltr, 0), TextStyle(fontSize = 11.sp),
            TextStyle(fontSize = 12.sp),
        )
        return text.sections.map { it.layoutInput.text.text }
    }

    @Test
    fun `cada parte tem na regua o nome que tem na fita, nos dois idiomas`() {
        val songs = listOf(
            song(Bench.ELISE), song(Bench.FIRST_LIGHT), Composer.compose(ComposeRequest(Styles.CIRANDA, Mood.HAPPY, 90, 21)),
        )
        for (song in songs) for (english in listOf(false, true)) {
            val names = ruler(song, english)
            assertTrue(names.isNotEmpty(), "${song.id} não tem partes")
            assertEquals(SongShape.of(song, english).sections.map { it.label }, names, "${song.id}, inglês: $english")
            assertTrue(names.none { Regex("[A-Z]'*").matches(it) }, "letra de análise na régua: $names")
        }
        assertTrue("Drop" in ruler(songs[1], english = false))
        assertTrue("Theme" in ruler(songs[0], english = true))
    }
}
