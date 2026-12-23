package app.ressoa.studio

import app.ressoa.engine.SoundBank
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Quem muda um timbre precisa medir de novo (`tools/estudio.sh timbres`), senão o app erra o volume de quem o usa. */
class TimbreTableTest {
    private val root = File(System.getProperty("ressoa.root"))
    private val written = File(root, "theory/src/main/kotlin/app/ressoa/theory/mix/MeasuredLevels.kt").readText()
    private val bank = SoundBank({ File(root, "samples/src/main/assets/samples/$it").inputStream().buffered() }, maxBytes = 1L shl 30)
    private val probe = TimbreProbe(bank)

    /** As linhas de uma das tabelas do arquivo. */
    private fun table(name: String) = written.substringAfter("$name = \"\"\"\n").substringBefore("\n\"\"\"").lines()

    private fun assertSame(written: List<String>, measured: List<String>, slack: Double, numbers: (String) -> List<Double>) {
        assertEquals(written.map { it.substringBefore(' ') }, measured.map { it.substringBefore(' ') })
        written.zip(measured).forEach { (old, new) ->
            val before = numbers(old)
            val now = numbers(new)
            assertEquals(before.size, now.size, "${old.substringBefore(' ')} tem outras medidas")
            val worst = before.zip(now).maxOf { (a, b) -> abs(a - b) }
            assertTrue(worst < slack, "${old.substringBefore(' ')} mudou $worst dB")
        }
    }

    @Test
    fun `a tabela de volumes é a dos sons de hoje`() {
        val number = Regex("""-?\d+\.\d+""")
        assertSame(table("LEVELS"), probe.table().lines(), 0.5) { line -> number.findAll(line).map { it.value.toDouble() }.toList() }
    }

    /** Cada altura tem a sua lista de faixas, e a lista acaba onde o som acaba. O que falta vale o mesmo que nada. */
    @Test
    fun `a tabela de cores é a dos sons de hoje`() {
        assertSame(table("COLORS"), probe.colors().lines(), 2.0) { line ->
            line.split(" | ").drop(1).flatMap { bands ->
                val written = bands.split(' ').filter { it.isNotEmpty() }.map { it.toDouble() }
                List(20) { (written.getOrNull(it) ?: 50.0).coerceAtMost(30.0) }
            }
        }
    }
}
