package app.ressoa.playback

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpeakerCatalogTest {
    @Test
    fun `reconhece a caixinha pelo nome do Bluetooth`() {
        assertEquals(60.0, SpeakerCatalog.match("JBL Flip 7")?.lowHz)
        assertEquals(90.0, SpeakerCatalog.match("JBL Go 4")?.lowHz)
        assertEquals(180.0, SpeakerCatalog.match("JBL GO")?.lowHz)
        assertEquals(44.0, SpeakerCatalog.match("Sala JBL Xtreme 4")?.lowHz)
        assertEquals(60.0, SpeakerCatalog.match("EMBERTON II")?.lowHz)
        assertEquals(50.0, SpeakerCatalog.match("JBL PartyBox On-The-Go")?.lowHz)
    }

    @Test
    fun `nome desconhecido ou parecido nao casa`() {
        assertNull(SpeakerCatalog.match("Galaxy Buds3 Pro"))
        assertNull(SpeakerCatalog.match("Fone de Ana"))
        assertNull(SpeakerCatalog.match("JBL Tune 520BT"))
    }

    @Test
    fun `os numeros sao os das fontes guardadas`() {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "docs/fontes/caixinhas.json") }
            .first { it.exists() }
        val sources = Json.parseToJsonElement(file.readText()).jsonArray.map { it.jsonObject }
            .mapNotNull { row ->
                row.getValue("grave_hz").jsonPrimitive.content.toDoubleOrNull()?.let { row.getValue("modelo").jsonPrimitive.content to it }
            }
            .toMap()
        val checked = SpeakerCatalog.models.count { model ->
            val source = sources.entries.filter { model.name.endsWith(it.key) }.maxByOrNull { it.key.length } ?: return@count false
            assertEquals(source.value, model.lowHz, model.name)
            true
        }
        assertTrue(checked >= 55, "só $checked modelos com fonte")
    }
}
