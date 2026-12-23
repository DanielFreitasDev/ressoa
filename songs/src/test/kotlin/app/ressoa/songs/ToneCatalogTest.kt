package app.ressoa.songs

import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ToneCatalogTest {
    private val folder = File("src/main/assets")
    private var opened = 0
    private val catalog = ToneCatalog { opened++; File(folder, it).inputStream() }

    @Test
    fun `cada linha abre um toque que combina com ela`() = runTest {
        for (entry in catalog.tones()) {
            val song = catalog.load(entry.id)
            assertEquals(entry.id, song.id)
            assertEquals(entry.title.pt, song.title)
            assertTrue(entry.title.en.isNotBlank(), entry.id)
            assertTrue(
                abs(entry.seconds - song.seconds) < 0.001,
                "${entry.id}: ${entry.seconds} s no catálogo e ${song.seconds} s na partitura",
            )
            val notes = entry.outline.chunked(3)
            assertTrue(notes.size >= 2 && notes.all { it.size == 3 }, "${entry.id}: contorno com ${notes.size} traços")
            assertTrue(notes.all { (start, length, midi) -> start >= 0 && length > 0 && midi in 60..110 }, entry.id)
            assertTrue(notes.all { (start, length) -> start + length <= entry.seconds * 100 + 1 }, entry.id)
        }
    }

    @Test
    fun `a lista é lida uma vez só`() = runTest {
        assertSame(catalog.tones(), catalog.tones())
        assertEquals(1, opened)
    }

    @Test
    fun `só o aviso não se repete`() {
        assertEquals(listOf(ToneKind.CALL, ToneKind.ALARM), ToneKind.entries.filter { it.loops })
    }
}
