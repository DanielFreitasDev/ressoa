package app.ressoa.engine.factory

import app.ressoa.engine.Instrument
import app.ressoa.engine.LoudnessMeter
import app.ressoa.theory.compose.Rng
import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class InventorTest {
    private val clock = ManagementFactory.getThreadMXBean()

    private fun measure(d: TimbreDesign, note: Float, velocity: Float = 0.8f) =
        SoundCheck.of(d.patch(), note, DesignSound.steady(d), DesignSound.holdSeconds(d), velocity)

    @Test
    fun `quinhentas invencoes ficam dentro das medidas`() {
        val loudness = ArrayList<Float>()
        val peaks = ArrayList<Float>()
        val cents = ArrayList<Float>()
        val recipes = HashMap<Recipe, Int>()
        val refused = HashMap<Inventor.Refusal, Int>()
        var tried = 0
        for (seed in 0L until 500) {
            val inventor = Inventor(seed)
            val made = inventor.invent()
            tried += inventor.tried
            inventor.refused.forEach { (why, n) -> refused.merge(why, n, Int::plus) }
            val d = made.design
            val recipe = Recipe.closest(d)
            recipes.merge(recipe, 1, Int::plus)
            val label = "semente $seed, ${made.pt} ($recipe): ${d.toJson()}"
            assertEquals(recipe.family, made.family, label)
            assertTrue(made.pt.isNotBlank() && made.en.isNotBlank(), label)
            for (note in recipe.notes) {
                val soft = measure(d, note)
                loudness += soft.loudness
                cents += soft.cents
                assertEquals(-18f, soft.loudness, 2f, "volume na nota $note, $label")
                assertEquals(0f, soft.cents, 5f, "afinação na nota $note, $label")
                assertTrue(soft.offsetDb < -50, "contínua ${soft.offsetDb} na nota $note, $label")
                assertTrue(soft.clickDb < 6, "estalo ${soft.clickDb} na nota $note, $label")
                assertTrue(soft.peakDb < -3, "pico ${soft.peakDb} com força 0,8 na nota $note, $label")
                if (note == recipe.middle) {
                    assertTrue(soft.center in recipe.center, "centro ${soft.center} fora de ${recipe.center}, $label")
                }
                val hard = measure(d, note, 1f)
                peaks += hard.peakDb
                assertTrue(hard.peakDb < -1, "pico ${hard.peakDb} com força 1,0 na nota $note, $label")
            }
        }
        println("500 invenções: $tried sorteios, descarte %.0f %% $refused".format(100.0 * (tried - 500) / tried))
        println("volume %.1f a %.1f LUFS; pico com força 1,0 até %.1f dBTP; afinação até %.1f cents"
            .format(loudness.min(), loudness.max(), peaks.max(), cents.maxOf { abs(it) }))
        println("receitas $recipes")
        assertEquals(Recipe.entries.toSet(), recipes.keys, "alguma receita nunca sai")
        assertTrue(recipes.values.max() < 500 / 5, "uma receita domina: $recipes")
    }

    @Test
    fun `a mesma semente inventa sempre o mesmo`() {
        fun story(seed: Long) = Inventor(seed).let { i -> List(6) { i.invent() }.let { it + i.relatives(it[2].design) + i.invent() } }
        for (seed in listOf(0L, 7L, -3L, Long.MAX_VALUE)) assertEquals(story(seed), story(seed))
        assertNotEquals(story(1).map { it.design }, story(2).map { it.design })
    }

    @Test
    fun `invencoes seguidas mudam de jeito e nao repetem nome`() {
        val inventor = Inventor(77)
        val made = List(80) { inventor.invent() }
        made.windowed(11).forEach { near ->
            assertEquals(11, near.map { Recipe.closest(it.design) }.toSet().size, near.map { it.pt }.toString())
        }
        made.windowed(20).forEach { near -> assertEquals(20, near.map { it.pt }.toSet().size, near.map { it.pt }.toString()) }
        assertEquals(
            Recipe.entries.toSet(), made.take(40).map { Recipe.closest(it.design) }.toSet(), "em 40 toques, todos os jeitos aparecem",
        )
        made.zipWithNext { a, b -> assertNotEquals(a.pt, b.pt); assertNotEquals(a.en, b.en) }
    }

    @Test
    fun `nada do que a sessao ja mostrou volta, e a sessao longa nao trava`() {
        val inventor = Inventor(77)
        val shown = ArrayList<SoundCheck>()
        val near = ArrayList<Float>()
        val cost = ArrayList<Double>()
        repeat(200) { i ->
            val from = clock.currentThreadCpuTime
            val made = inventor.invent()
            cost += (clock.currentThreadCpuTime - from) / 1e6
            val check = measure(made.design, made.note.toFloat())
            shown.minOfOrNull(check::distance)?.let(near::add)
            shown += check
            if (i % 20 == 0) shown += inventor.relatives(made.design).map { measure(it.design, it.note.toFloat()) }
        }
        val early = near.take(60)
        println("distância ao que já apareceu: menor em 60 %.1f, em 200 %.1f; últimos 50: 95%% em %.0f ms"
            .format(early.min(), near.min(), cost.takeLast(50).sorted()[47]))
        assertTrue(early.min() >= Inventor.LEAST_OLD - 0.5f, "repetiu nos 60 primeiros: ${early.min()} dB")
        assertTrue(near.min() >= Inventor.LEAST_KIN, "repetiu na sessão longa: ${near.min()} dB")
        assertTrue(cost.takeLast(50).sorted()[47] < 600, "a sessão longa ficou lenta: ${cost.takeLast(50).sorted()}")
    }

    @Test
    fun `os quatro parentes diferem na medida certa`() {
        val near = ArrayList<Float>()
        val between = ArrayList<Float>()
        val strangers = ArrayList<Float>()
        val hand = Rng(8)
        for (seed in 0L until 30) {
            val inventor = Inventor(seed)
            // Metade parte de uma invenção e metade de um desenho feito à mão, sem gosto nenhum.
            val of = if (seed % 2 == 0L) inventor.invent().design else FactoryLab.random(hand)
            val note = Recipe.closest(of).middle
            val origin = measure(of, note)
            val kin = inventor.relatives(of)
            assertEquals(4, kin.size)
            assertEquals(5, (kin.map { it.design } + of).toSet().size, "parentes iguais, semente $seed")
            assertEquals(4, kin.map { it.pt }.toSet().size, "nomes iguais, semente $seed")
            val checks = kin.map { measure(it.design, note) }
            checks.forEachIndexed { i, a ->
                near += a.distance(origin)
                for (j in 0 until i) between += a.distance(checks[j])
            }
            strangers += measure(Inventor(seed + 1000).invent().design, note).distance(measure(Inventor(seed + 2000).invent().design, note))
        }
        for ((name, all) in listOf("ao original" to near, "entre si" to between, "entre estranhos" to strangers)) {
            val sorted = all.sorted()
            val middle = sorted[sorted.size / 2]
            println("distância %s: menor %.1f, mediana %.1f, maior %.1f dB".format(name, sorted.first(), middle, sorted.last()))
        }
        assertTrue(near.min() >= Inventor.LEAST_KIN, "parente igual demais: ${near.min()} dB")
        assertTrue(near.max() <= Inventor.MOST_KIN, "parente longe demais: ${near.max()} dB")
        assertTrue(between.min() >= Inventor.LEAST_KIN, "dois parentes iguais demais: ${between.min()} dB")
    }

    @Test
    fun `inventar e variar cabem no tempo de um toque`() {
        val inventor = Inventor(3)
        repeat(10) { inventor.invent() }
        fun cost(times: Int, block: (Int) -> Unit): Pair<List<Double>, Double> {
            val wall = System.nanoTime()
            val each = List(times) { i ->
                val from = clock.currentThreadCpuTime
                block(i)
                (clock.currentThreadCpuTime - from) / 1e6
            }.sorted()
            return each to (System.nanoTime() - wall) / 1e6 / times
        }
        val made = ArrayList<TimbreDesign>()
        // Vale o tempo de processador, porque esta máquina quase nunca está livre; o de relógio sai na tela.
        val (invent, inventWall) = cost(60) { made += inventor.invent().design }
        val (vary, varyWall) = cost(30) { inventor.relatives(made[it]) }
        println("inventar: mediana %.0f ms, 95%% %.0f ms, relógio %.0f ms; variar: mediana %.0f ms, 95%% %.0f ms, relógio %.0f ms"
            .format(invent[30], invent[57], inventWall, vary[15], vary[28], varyWall))
        assertTrue(invent[57] < 300, "inventar: ${invent[57]} ms")
        assertTrue(vary[28] < 800, "variar: ${vary[28]} ms")
    }

    @Test
    fun `o medidor acerta um seno conhecido`() {
        val pure = TimbreDesign.of(listOf(1f), FilterStyle.OFF, SwayStyle.SMOOTH, Knob.ATTACK to 0.01f, Knob.SUSTAIN to 1f)
        val check = measure(pure, 69f)
        assertEquals(-18f, check.loudness, 0.3f)
        assertEquals(440f, check.center, 10f)
        assertEquals(0f, check.cents, 0.2f)
        assertTrue(check.roughness < 0.01f && check.presence < -60 && check.air < -60)
        assertEquals(0f, check.distance(check))
        // O medidor do próprio motor é a segunda opinião sobre o volume.
        val instrument = Instrument.synth(pure.patch())
        val own = LoudnessMeter().use { it.add(instrument.play(69f, 0.8f, 1f, 1f)); it.read().integrated }
        val sharp = SoundCheck.of(instrument.play(69.3f, 0.8f, 1f, 1.35f), 69f, true, 1f)
        instrument.retire()
        assertEquals(own, check.loudness, 0.1f)
        assertEquals(30f, sharp.cents, 1f)
    }
}
