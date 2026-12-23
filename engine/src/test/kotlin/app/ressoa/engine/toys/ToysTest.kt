package app.ressoa.engine.toys

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.ToneParam
import java.lang.management.ManagementFactory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToysTest {
    /** Confere todas e mostra de uma vez as que falharam, em vez de parar na primeira. */
    private fun everyToy(problem: (Toy) -> String?) {
        val problems = Toys.all.mapNotNull { toy -> problem(toy)?.let { "${toy.id}: $it" } }
        assertTrue(problems.isEmpty(), problems.joinToString("\n", prefix = "\n"))
    }

    @Test
    fun `ha pelo menos 60, com nomes curtos e unicos nas duas linguas`() {
        assertTrue(Toys.all.size >= 60, "${Toys.all.size}")
        listOf<(Toy) -> String>({ it.id }, { it.pt }, { it.en }, { it.spokenPt }, { it.spokenEn }).forEach { text ->
            val repeated = Toys.all.groupBy(text).filter { it.value.size > 1 }.keys
            assertTrue(repeated.isEmpty(), "repetidos: $repeated")
        }
        everyToy { toy ->
            when {
                !toy.id.matches(Regex("[a-z-]+")) -> "id fora do padrão"
                toy.pt.length !in 3..14 || toy.en.length !in 3..14 -> "nome com mais de 14 letras: ${toy.pt} / ${toy.en}"
                toy.spokenPt.length !in 10..70 || toy.spokenEn.length !in 10..70 -> "frase de leitor de tela fora do tamanho"
                toy.layers.isEmpty() || toy.layers.size > ToneParam.LAYERS -> "${toy.layers.size} camadas"
                else -> null
            }
        }
        ToyGroup.entries.forEach { assertTrue(Toys.of(it).size >= 6, "$it tem ${Toys.of(it).size}") }
        assertNull(Toys["nao-existe"])
    }

    @Test
    fun `os sons pedidos estao todos la`() {
        val asked = "terremoto trovao motor helicoptero coracao trem abelha grilo ronronar baleia sapo passarinho nave laser radar robo " +
            "sirene campainha telefone apito despertador"
        asked.split(' ').forEach { assertNotNull(Toys[it], it) }
    }

    @Test
    fun `todas soam igualmente fortes, sem estourar nem machucar`() = everyToy { toy ->
        val take = toy.record()
        val level = take.level(toy)
        val peak = truePeakDb(take.sound)
        when {
            take.sound.any { !it.isFinite() } -> "saiu do número"
            level !in -20.0..-17.0 -> "volume %.1f LUFS".format(level)
            peak > -1.0 -> "pico de %.2f dBTP".format(peak)
            take.limiter < 0.84f -> "o limitador segurou %.1f dB".format(20 * log10(take.limiter))
            take.loudness.quietest(6.0) < -45 -> "muda por 6 s"
            take.phoneLevel(toy) < -32 -> "some no alto-falante do celular: %.1f LUFS".format(take.phoneLevel(toy))
            shareAbove8k(take.sound) > 0.12 -> "%.0f%% da energia acima de 8 kHz".format(100 * shareAbove8k(take.sound))
            else -> null
        }
    }

    @Test
    fun `continuam boas da metade ao dobro da frequencia`() = everyToy { toy ->
        listOf(toy.minHz, toy.maxHz).firstNotNullOfOrNull { hz ->
            val take = toy.record(7.0, hz)
            val level = take.level(toy)
            when {
                take.sound.any { !it.isFinite() } -> "$hz Hz: saiu do número"
                level !in -27.0..-14.0 -> "$hz Hz: volume %.1f LUFS".format(level)
                truePeakDb(take.sound) > -1.0 -> "$hz Hz: pico alto"
                take.loudness.quietest(6.0) < -50 -> "$hz Hz: muda por 6 s"
                else -> null
            }
        }
    }

    @Test
    fun `girar a roda leva a cena inteira na mesma proporcao, sem recomecar`() {
        everyToy { toy ->
            val up = toy.layersAt(toy.maxHz).map { it.getValue(ToneParam.TRANSPOSE) }
            val still = toy.layersAt(toy.baseHz).map { it.getValue(ToneParam.TRANSPOSE) }
            when {
                still.any { it != 0f } -> "sai do lugar na própria base"
                up.max() != 12f -> "nenhuma camada segue a roda por inteiro"
                up.any { it !in 0f..12f } -> "camada na contramão"
                else -> null
            }
        }
        // O dobro da frequência no parâmetro vale o dobro no som.
        val glass = checkNotNull(Toys["taca"])
        assertEquals(12f, glass.transpose(0, 5000.0), "não passa do limite")
        assertEquals(740.0, loudestHz(glass.record(2.0).sound), 6.0)
        assertEquals(1480.0, loudestHz(glass.record(2.0, glass.maxHz).sound), 6.0)
    }

    @Test
    fun `comecam e param sem estalo`() = everyToy { toy ->
        AudioEngine().use { engine ->
            engine.setToneRamp(Toys.RAMP_SECONDS)
            engine.loadScene(toy.layers)
            engine.playTone(true)
            val start = engine.render(960)
            val body = engine.render(48_000 * 4)
            engine.playTone(false)
            val stop = engine.render(4_800)
            val after = engine.render(4_800)
            // Estalo é quina: a curvatura da onda ao ligar e desligar não pode passar da que o próprio som já tem.
            val natural = bend(body)
            when {
                abs(start[0]) > 1e-4 -> "começa no meio da onda"
                bend(start) > natural * 1.05f -> "estala ao começar"
                bend(stop) > natural * 1.05f -> "estala ao parar"
                after.any { abs(it) > 1e-5 } -> "não para"
                else -> null
            }
        }
    }

    @Test
    fun `cada retrato mostra um som diferente`() {
        val portraits = Toys.all.associateWith { ToyPortrait.of(it) }
        everyToy { toy ->
            val values = portraits.getValue(toy).values
            val lit = values.count { it > 0.25f }
            when {
                values.size != ToyPortrait.COLUMNS * ToyPortrait.BANDS || values.any { it !in 0f..1f } -> "fora da grade"
                values.max() < 0.999f -> "apagado"
                lit < 20 -> "só $lit pontos acesos"
                !values.contentEquals(ToyPortrait.of(toy).values) -> "muda de uma vez para outra"
                else -> null
            }
        }
        val pairs = Toys.all.flatMapIndexed { i, a -> Toys.all.drop(i + 1).map { b -> a to b } }
        fun apart(pair: Pair<Toy, Toy>) = distance(portraits.getValue(pair.first), portraits.getValue(pair.second))
        val alike = pairs.minBy(::apart)
        val closest = apart(alike)
        assertTrue(closest > 0.09, "${alike.first.id} e ${alike.second.id} são quase iguais: %.3f".format(closest))
    }

    @Test
    fun `o retrato fica pronto depressa`() {
        val clock = ManagementFactory.getThreadMXBean()
        fun cost(toy: Toy) = (0 until 5).minOf {
            val before = clock.currentThreadCpuTime
            ToyPortrait.of(toy)
            (clock.currentThreadCpuTime - before) / 1e6
        }
        Toys.all.take(20).forEach { cost(it) }
        val costs = Toys.all.associate { it.id to cost(it) }
        val slow = costs.entries.sortedByDescending { it.value }.take(5).joinToString { "%s %.1f".format(it.key, it.value) }
        println("retrato: média de %.1f ms de processador; mais lentos: %s".format(costs.values.average(), slow))
        assertTrue(costs.values.average() < 15, "média de ${costs.values.average()} ms")
    }

    private fun distance(a: ToyPortrait, b: ToyPortrait): Double =
        sqrt(a.values.indices.sumOf { val d = (a.values[it] - b.values[it]).toDouble(); d * d } / a.values.size)

    /** Maior segunda diferença entre amostras vizinhas do mesmo lado. */
    private fun bend(sound: FloatArray): Float {
        var most = 0f
        for (i in 4 until sound.size) most = max(most, abs(sound[i] - 2 * sound[i - 2] + sound[i - 4]))
        return most
    }

    private fun shareAbove8k(sound: FloatArray): Double {
        // Dois cortes em série: 24 dB por oitava bastam para separar os lados.
        val w = 2 * PI * 8_000 / 48_000
        var all = 0.0
        var high = 0.0
        for (side in 0..1) {
            val filters = listOf(0.5412, 1.3066).map { q ->
                val alpha = sin(w) / (2 * q)
                val a0 = 1 + alpha
                val b = (1 + cos(w)) / 2 / a0
                Loudness.Biquad(b, -2 * b, b, -2 * cos(w) / a0, (1 - alpha) / a0)
            }
            for (i in side until sound.size step 2) {
                val x = sound[i].toDouble()
                val y = filters.fold(x) { v, f -> f.tick(v) }
                all += x * x
                high += y * y
            }
        }
        return high / all
    }

    /** Pico entre as amostras, reconstruído em quatro pontos por amostra perto dos trechos altos. */
    private fun truePeakDb(sound: FloatArray): Double {
        var peak = 0.0
        for (i in 32 until sound.size - 32) {
            val here = abs(sound[i]).toDouble()
            peak = max(peak, here)
            if (here < 0.6) continue
            for (phase in 1..3) {
                var sum = 0.0
                for (k in -15..15) {
                    val x = k - phase / 4.0
                    sum += sound[i + k * 2] * sin(PI * x) / (PI * x) * (0.5 + 0.5 * cos(PI * x / 16.5))
                }
                peak = max(peak, abs(sum))
            }
        }
        return 20 * log10(peak)
    }

    private fun loudestHz(sound: FloatArray): Double = generateSequence(200.0) { it + 4 }.takeWhile { it < 1600 }.maxBy { hz ->
        var re = 0.0
        var im = 0.0
        for (i in 0 until sound.size / 2) {
            re += sound[i * 2] * cos(2 * PI * hz * i / 48_000)
            im += sound[i * 2] * sin(2 * PI * hz * i / 48_000)
        }
        re * re + im * im
    }
}
