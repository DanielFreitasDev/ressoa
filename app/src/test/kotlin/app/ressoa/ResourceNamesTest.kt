package app.ressoa

import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * No app montado, dois recursos com o mesmo nome viram um só, e a tecla de uma tela aparece com a palavra de outra. O teste de cada
 * módulo não vê isso, porque nele só existem os nomes daquele módulo.
 */
class ResourceNamesTest {
    @Test
    fun `cada recurso tem um nome so no app inteiro`() {
        val folders = File("..").walkTopDown()
            .onEnter { it.name == ".." || !it.name.startsWith(".") && it.name !in setOf("build", "fontes") }
            .filter { it.isDirectory && it.path.endsWith("src/main/res") }
            .toList()
        assertTrue(folders.size > 8, "só achei ${folders.size} pastas de recursos")
        val owners = HashMap<String, MutableSet<String>>()
        for (res in folders) {
            val module = res.path.removePrefix("../").removeSuffix("/src/main/res")
            for (file in res.walkTopDown().filter { it.isFile }) {
                val kind = file.parentFile.name.substringBefore('-')
                val names = if (kind == "values") declared(file) else listOf("$kind/${file.name.substringBefore('.')}")
                names.forEach { owners.getOrPut(it, ::HashSet) += module }
            }
        }
        assertTrue(owners.size > 600, "só li ${owners.size} recursos")
        assertEquals(emptyMap(), owners.filterValues { it.size > 1 }, "nomes repetidos entre módulos")
    }

    private fun declared(file: File): List<String> {
        val items = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.childNodes
        return (0 until items.length).map(items::item).filterIsInstance<Element>().map { "${it.tagName}/${it.getAttribute("name")}" }
    }
}
