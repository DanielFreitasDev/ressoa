package app.ressoa.engine.factory

import app.ressoa.engine.Instrument
import app.ressoa.theory.compose.Rng
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimbreDesignTest {
    private fun designs(count: Int, seed: Long = 11) = Rng(seed).let { rng -> List(count) { FactoryLab.random(rng) } }

    @Test
    fun `o JSON vai e volta identico`() {
        (designs(300) + TimbreDesign()).forEach {
            assertEquals(it, TimbreDesign.fromJson(it.toJson()))
            // Também pelo serializador, como um campo de outra classe.
            assertEquals(it, Json.decodeFromString(TimbreDesign.serializer(), Json.encodeToString(TimbreDesign.serializer(), it)))
        }
    }

    @Test
    fun `campo desconhecido e ignorado e campo que falta fica no padrao`() {
        val d = TimbreDesign.fromJson("""{"v":9,"futuro":{"a":[1,2]},"bars":[1,0.5],"attack":0.3}""")!!
        assertEquals(0.3f, d[Knob.ATTACK])
        assertEquals(Knob.DECAY.base, d[Knob.DECAY])
        assertEquals(listOf(1f, 0.5f, 0f), d.bars.take(3))
        assertEquals(TimbreDesign(), TimbreDesign.fromJson("{}"))
    }

    @Test
    fun `valor estranho nunca derruba nem sai da faixa`() {
        val bad = listOf(
            "null", "1e40", "-1e40", "\"NaN\"", "\"Infinity\"", "\"-Infinity\"", "\"abacate\"", "[]", "{}", "true",
            "1e-45", "99999999999999999999",
        )
        val texts = bad.map { v -> Knob.entries.joinToString(",", "{", ",\"bars\":$v,\"filter\":$v,\"sway\":$v}") { "\"${it.key}\":$v" } } +
            bad.map { """{"bars":[$it,$it],"cut":$it}""" } + """{"bars":[]}""" + """{"bars":[${List(500) { 1 }.joinToString(",")}]}"""
        texts.forEach { text ->
            val d = assertNotNull(TimbreDesign.fromJson(text), text)
            assertEquals(TimbreDesign.BARS, d.bars.size)
            assertTrue(d.bars.all { it in 0f..1f }, text)
            Knob.entries.forEach { assertTrue(d[it] in it.low..it.high, "$it em $text") }
            assertEquals(emptyList(), d.patch().outOfRange(), text)
            assertTrue(d.wave().all { it.isFinite() }, text)
            assertEquals(d, TimbreDesign.fromJson(d.toJson()))
        }
        listOf("", "nada", "[1,2]", "null", "3", "{\"bars\":", "\"texto\"").forEach { assertNull(TimbreDesign.fromJson(it), it) }
        assertNull(SavedTimbre.patch("de outra versão", "{}"))
        assertNotNull(SavedTimbre.patch(SavedTimbre.DESIGN, "{}"))
    }

    @Test
    fun `cada controle vai e volta entre valor e posicao`() {
        Knob.entries.forEach { knob ->
            assertEquals(knob, Knob.byKey(knob.key))
            assertEquals(knob.low, knob.at(0f), "$knob")
            assertEquals(knob.high, knob.at(1f), abs(knob.high) * 1e-5f, "$knob")
            assertEquals(knob.base, knob.at(knob.position(knob.base)), abs(knob.base) * 1e-4f + 1e-6f, "$knob")
            assertEquals(knob.base, knob.fit(Float.NaN))
        }
        assertEquals(Knob.entries.size, Knob.entries.map { it.key }.toSet().size)
    }

    @Test
    fun `nenhum desenho passa das faixas do motor`() {
        designs(300, seed = 4).forEach { assertEquals(emptyList(), it.patch().outOfRange(), it.toJson()) }
    }

    @Test
    fun `mexer em um desenho nao muda o original`() {
        val d = TimbreDesign()
        val json = d.toJson()
        assertNotEquals(d, d.with(Knob.CUT, 200f))
        assertNotEquals(d, d.withBar(3, 1f))
        assertNotEquals(d, d.with(FilterStyle.BAND))
        assertEquals(json, d.toJson())
    }

    /**
     * Quanto a onda da tela difere da que o motor toca, em fração do valor eficaz, já descontados o volume e o começo do ciclo.
     * Com [phases] falso, compara só a força de cada harmônico.
     */
    private fun waveError(d: TimbreDesign, hz: Double, phases: Boolean = true): Double {
        val still = d.with(Knob.SUSTAIN, 1f).with(Knob.UNISON, 1f).with(Knob.METAL, 0f).with(Knob.BREATH, 0f).with(Knob.VIBRATO, 0f)
            .with(Knob.SWAY_VOLUME, 0f).with(Knob.SWAY_BRIGHT, 0f).with(Knob.SWEEP, 0f).with(Knob.ATTACK, 0.01f)
        val instrument = Instrument.synth(still.patch())
        val sound = instrument.play(60f, 0.8f, 1.5f, 1.5f)
        instrument.retire()
        val drawn = still.wave(2048)
        // Compara harmônico por harmônico: a defasagem é uma só, tirada do primeiro que soa.
        val from = 24_000
        val n = 44_032
        fun played(k: Int): Pair<Double, Double> {
            var re = 0.0
            var im = 0.0
            var weight = 0.0
            for (i in 0 until n) {
                val w = 0.5 - 0.5 * cos(2 * PI * i / n)
                val a = 2 * PI * hz * k * (from + i) / 48_000
                re += w * sound[(from + i) * 2] * cos(a)
                im -= w * sound[(from + i) * 2] * sin(a)
                weight += w
            }
            return re / weight to im / weight
        }
        fun shown(k: Int): Pair<Double, Double> {
            var re = 0.0
            var im = 0.0
            for (i in drawn.indices) {
                re += drawn[i] * cos(2 * PI * k * i / drawn.size)
                im -= drawn[i] * sin(2 * PI * k * i / drawn.size)
            }
            return re / drawn.size to im / drawn.size
        }
        val harmonics = 1..64
        val a = harmonics.map(::played)
        val b = harmonics.map(::shown)
        if (!phases) {
            val x = a.map { hypot(it.first, it.second) }
            val y = b.map { hypot(it.first, it.second) }
            val cross = x.indices.sumOf { x[it] * y[it] }
            return sqrt(max(0.0, 1 - cross * cross / x.sumOf { it * it } / y.sumOf { it * it }))
        }
        var best = Double.MAX_VALUE
        // A nota começa no zero do ciclo; sobra só o atraso de poucas amostras do motor, procurado aqui.
        for (step in -400..400) {
            val lag = step * 0.01 * hz / 48_000 * 2 * PI
            var cross = 0.0
            var power = 0.0
            var total = 0.0
            for (i in harmonics.indices()) {
                val turn = lag * (i + 1)
                val re = b[i].first * cos(turn) - b[i].second * sin(turn)
                val im = b[i].first * sin(turn) + b[i].second * cos(turn)
                cross += re * a[i].first + im * a[i].second
                power += re * re + im * im
                total += a[i].first * a[i].first + a[i].second * a[i].second
            }
            best = minOf(best, sqrt(max(0.0, 1 - cross * cross / (power * total))))
        }
        return best
    }

    private fun IntRange.indices() = 0 until count()

    @Test
    fun `a onda desenhada e a que o motor toca`() {
        val hz = DesignSound.midiHz(60.0)
        var worst = 0.0
        designs(40, seed = 21).forEach { d ->
            val clean = waveError(d.with(FilterStyle.OFF).with(Knob.DIRT, 0f), hz)
            assertTrue(clean < 0.02, "sem filtro: erro ${clean * 100} % em ${d.toJson()}")
            worst = maxOf(worst, clean)
        }
        println("onda sem filtro: pior erro RMS %.3f %%".format(worst * 100))
        // O anti-serrilhado da distorção e o filtro atrasam cada harmônico um pouco: a forma difere, e o que se ouve, não.
        for ((name, change) in mapOf<String, (TimbreDesign) -> TimbreDesign>(
            "com sujeira" to { it.with(FilterStyle.OFF).with(Knob.DIRT, 0.5f) },
            "com filtro" to { it.with(Knob.DIRT, 0f) },
        )) {
            val made = designs(25, seed = 22).map(change)
            val shape = made.maxOf { waveError(it, hz) }
            val force = made.map { waveError(it, hz, phases = false) }
            println("onda $name: pior erro RMS %.2f %% na forma e %.2f %% na força dos harmônicos".format(shape * 100, force.max() * 100))
            assertTrue(force.max() < 0.02, "$name: ${force.max()}")
        }
    }

    @Test
    fun `a onda cabe em um quadro da tela`() {
        val some = designs(60)
        some.forEach { it.wave() }
        val clock = java.lang.management.ManagementFactory.getThreadMXBean()
        val each = some.map { d ->
            val fresh = d.withBar(31, 0.37f)
            val from = clock.currentThreadCpuTime
            fresh.wave()
            (clock.currentThreadCpuTime - from) / 1e6
        }.sorted()
        println("wave(): mediana %.2f ms, pior %.2f ms".format(each[30], each.last()))
        assertTrue(each[57] < 4.0, "95%: ${each[57]} ms")
    }
}
