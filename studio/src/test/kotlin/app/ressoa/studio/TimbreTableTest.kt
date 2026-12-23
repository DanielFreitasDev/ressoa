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
    private val number = Regex("""-?\d+\.\d+""")

    @Test
    fun `a tabela de volumes é a dos sons de hoje`() {
        val written = File(root, "theory/src/main/kotlin/app/ressoa/theory/mix/MeasuredLevels.kt").readLines().filter { " | " in it }
        val bank = SoundBank({ File(root, "samples/src/main/assets/samples/$it").inputStream().buffered() }, maxBytes = 1L shl 30)
        val measured = TimbreProbe(bank).table().lines()
        assertEquals(written.map { it.substringBefore(' ') }, measured.map { it.substringBefore(' ') })
        written.zip(measured).forEach { (old, new) ->
            val worst = number.findAll(old).zip(number.findAll(new)).maxOf { (a, b) -> abs(a.value.toDouble() - b.value.toDouble()) }
            assertTrue(worst < 0.5, "${old.substringBefore(' ')} mudou $worst dB")
        }
    }
}
