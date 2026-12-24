package app.ressoa.engine

import app.ressoa.engine.Listening.RATE
import app.ressoa.engine.Listening.hz
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.TimbreInfo
import app.ressoa.theory.Timbres
import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * As medidas que todo timbre de síntese cumpre. Para ver os sons: `RESSOA_SONS=1 tools/g.sh :engine:test --tests '*SynthTimbresTest*'
 * --rerun` grava WAV e tabelas em `engine/build/sons`, e `tools/sons/folhas.py` desenha.
 */
class SynthTimbresTest {
    private val timbres = Timbres.synthesized.filter { it.family != TimbreFamily.EFFECTS }
    private val sounds = timbres.associateWith { Instrument.synth(checkNotNull(SynthTimbres[it.id]) { "falta ${it.id}" }) }

    private val TimbreInfo.middle get() = (low + high) / 2
    private val TimbreInfo.notes get() = ((low..high step 4) + high).distinct()
    private fun TimbreInfo.play(note: Int = middle, velocity: Float = 0.8f, held: Float = 2f, total: Float = held) =
        sounds.getValue(this).play(note.toFloat(), velocity, held, total)

    /** O que sustenta é medido inteiro; o que só decai, nos 400 ms mais fortes. */
    private fun TimbreInfo.loudness(sound: FloatArray) = Listening.loudness(sound).let { if (sustains) it.first else it.second }

    /** Confere cada timbre e só então reclama, com todos os que falharam. */
    private fun each(check: TimbreInfo.(fail: (String) -> Unit) -> Unit) {
        val wrong = mutableListOf<String>()
        timbres.forEach { t -> t.check { wrong += "${t.id}: $it" } }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n", "\n"))
    }

    @Test
    fun `todos existem e cabem nos parametros do motor`() {
        assertEquals(46, timbres.size)
        each { fail -> SynthTimbres[id]!!.outOfRange().forEach(fail) }
    }

    @Test
    fun `trocar de timbre ou de nota nao assusta`() = each { fail ->
        val reference = loudness(play())
        if (abs(reference + 18) > 1) fail("$reference LUFS no meio da faixa")
        for (note in notes) {
            val sound = play(note)
            if (sound.any { !it.isFinite() }) return@each fail("número inválido na nota $note")
            // O medidor quase não ouve abaixo de 60 Hz. Nos baixos e nas ondas puras, que descem até lá, essa perda não é defeito.
            val deaf = if (family == TimbreFamily.BASS || family == TimbreFamily.WAVES) Listening.meterLoss(hz(note)) else 0.0
            val change = loudness(sound) - reference
            if (change !in -5 - deaf..5.0) fail("a nota $note muda o volume em $change dB")
        }
    }

    @Test
    fun `a fundamental esta afinada em toda a faixa`() = each { fail ->
        for (note in notes) cents(note).let { if (abs(it) > 3) fail("nota $note fora em $it cents") }
    }

    private fun TimbreInfo.cents(note: Int): Double {
        val from = SETTLED[id] ?: 0.05
        // Oito segundos dão várias voltas nas batidas de um uníssono e nos vibratos.
        val sound = play(note, held = if (sustains) 8f else 2f)
        val to = when {
            id == "chip-arp" -> (0.032 * RATE).toInt()  // só o primeiro quadro toca a própria nota
            sustains -> sound.size / 2
            else -> Listening.end(sound)
        }
        val start = (from * RATE).toInt()
        // O sino tem uma terça menor colada na nota, e separar as duas pede mais períodos. Nota curta cabe em menos.
        val room = (0.8 * (to - start) * hz(note) / RATE).toInt()
        return Listening.centsOff(Listening.mono(sound), hz(note), start, to, periods = min(if (id == "bell") 24 else 4, max(2, room)))
    }

    @Test
    fun `nao estouram nem deixam corrente continua`() = each { fail ->
        for (note in notes) {
            val usual = play(note, held = 1f, total = 3f)
            val peak = Listening.peak(usual)
            if (peak > -3) fail("pico de $peak dBFS na nota $note com força 0,8")
            Listening.peak(play(note, velocity = 1f)).let { if (it > 0) fail("pico de $it dBFS na nota $note com força 1") }
            Listening.offset(usual).let { if (it > -60) fail("contínua de $it dBFS na nota $note") }
        }
    }

    @Test
    fun `nao estalam ao comecar nem ao soltar`() = each { fail ->
        val held = 0.5
        for (note in listOf(low, middle, high)) {
            val sound = Listening.mono(play(note, held = held.toFloat(), total = 1f))
            val crackle = Listening.crackle(sound)
            val release = (held * RATE).toInt() / Listening.CRACKLE
            // O limite do projeto para um seno é -80 dBFS; um som que já tem agudos esconde o que não passa deles.
            val usual = max(-80.0, crackle.subList(4, release).max() + 3)
            val end = crackle.subList(release, release + 4).max()
            if (end > usual) fail("estala ao soltar a nota $note: $end contra $usual dBFS")
            val start = crackle[0]
            if (sustains && id !in KEY_CLICK && start > usual) fail("estala no ataque da nota $note: $start contra $usual dBFS")
            // Nem o golpe mais seco pode nascer com um degrau: ele cresce por dentro da própria onda.
            fun jump(range: IntRange) = range.maxOf { abs(sound[it] - (if (it == 0) 0.0 else sound[it - 1])) }
            if (jump(0..8) > jump(9..2400)) fail("a nota $note nasce com um degrau")
        }
    }

    @Test
    fun `a forca da nota muda o volume e o brilho`() = each { fail ->
        val soft = play(velocity = 0.3f, held = 0.6f)
        val loud = play(velocity = 1f, held = 0.6f)
        val louder = Listening.loudness(loud).second - Listening.loudness(soft).second
        if (louder < 6) fail("só $louder dB entre fraco e forte")
        if (id in BRIGHTENS) brighter(soft, loud).let { if (it < 3) fail("só $it dB a mais de harmônicos no forte") }
    }

    /**
     * Quanto cresce, no som todo, a parte acima do ponto em que o som fraco já juntou 95 % da energia. Um corte fixo não serviria a
     * uma serra: nela quase tudo já está acima dele, tocando fraco ou forte.
     */
    private fun TimbreInfo.brighter(soft: FloatArray, loud: FloatArray): Double {
        val corner = max(3.5 * hz(middle), Listening.rolloff(Listening.mono(soft)))
        return Listening.above(Listening.mono(loud), corner) - Listening.above(Listening.mono(soft), corner)
    }

    @Test
    fun `o grave dos baixos fica no centro`() = each { fail ->
        if (family != TimbreFamily.BASS) return@each
        for (note in notes.filter { hz(it) < 120 }) {
            Listening.lowSide(play(note)).let { if (it > -30) fail("os lados diferem em $it dB na nota $note") }
        }
    }

    @Test
    fun `nenhum timbre e quase igual a outro`() {
        val close = distances().filter { it.third < DIFFERENT }
        assertTrue(close.isEmpty(), close.joinToString("\n", "\n") { (a, b, d) -> "$a e $b: $d dB" })
    }

    /** Em cada par vale a nota em que eles mais se parecem, entre as que os dois alcançam. */
    private fun distances(): List<Triple<String, String, Double>> {
        val portraits = timbres.map { t ->
            COMMON.filter { it in t.low..t.high }.associateWith { Listening.portrait(t.play(it, held = 1.2f, total = 1.5f)) }
        }
        return timbres.indices.flatMap { i ->
            (0 until i).mapNotNull { j ->
                val shared = portraits[i].keys intersect portraits[j].keys
                shared.minOfOrNull { Listening.distance(portraits[i].getValue(it), portraits[j].getValue(it)) }
                    ?.let { Triple(timbres[j].id, timbres[i].id, it) }
            }
        }
    }

    @Test
    fun `nenhum timbre custa mais que oito notas de seno`() {
        val costs = timbres.map { it.id to it.cost() }.sortedByDescending { it.second }
        println("mais pesados, em notas de seno: " + costs.take(5).joinToString { (id, cost) -> "$id %.1f".format(cost) })
        assertTrue(costs.first().second < 8 * costSlack, "$costs")
    }

    /**
     * Quantas notas de seno custa uma nota do timbre. Em porcentagem de um núcleo o número muda com o computador e com os outros
     * programas; a régua, medida alternada com o timbre, sofre os mesmos vizinhos.
     */
    private fun TimbreInfo.cost(): Double {
        val clock = ManagementFactory.getThreadMXBean()
        fun time(work: () -> Unit): Long {
            val before = clock.currentThreadCpuTime
            work()
            return clock.currentThreadCpuTime - before
        }
        val sine = Timbres["sine"]!!
        val rounds = List(8) { time { sine.play(held = 1f) } to time { play(held = 1f) } }
        return rounds.minOf { it.second }.toDouble() / rounds.minOf { it.first }
    }

    @Test
    fun `grava os sons e a tabela para olhar`() {
        if (System.getenv("RESSOA_SONS") == null) return
        val folder = File("build/sons")
        val lines = timbres.map { t ->
            val held = if (t.sustains) 2f else 1.2f
            for ((note, force) in listOf(t.low to 80, t.middle to 30, t.middle to 80, t.middle to 100, t.high to 80)) {
                val name = "${t.family.name.lowercase()}__${t.id}__n${note}__v${force}__h${(held * 1000).toInt()}.wav"
                Listening.writeWav(t.play(note, force / 100f, held, held + 0.8f), File(folder, name))
            }
            val reference = t.loudness(t.play())
            val changes = t.notes.map { t.loudness(t.play(it)) - reference }
            val soft = t.play(velocity = 0.3f, held = 0.6f)
            val loud = t.play(velocity = 1f, held = 0.6f)
            val lows = if (t.family == TimbreFamily.BASS) t.notes.filter { hz(it) < 120 } else emptyList()
            val side = lows.maxOfOrNull { Listening.lowSide(t.play(it)) } ?: Double.NaN
            val numbers = listOf(
                reference, changes.min(), changes.max(), t.notes.maxOf { abs(t.cents(it)) },
                t.notes.maxOf { Listening.peak(t.play(it, held = 1f)) }, t.notes.maxOf { Listening.peak(t.play(it, 1f, 1f)) },
                t.notes.maxOf { Listening.offset(t.play(it, held = 1f, total = 3f)) },
                Listening.loudness(loud).second - Listening.loudness(soft).second, t.brighter(soft, loud), side, t.cost(),
            )
            "${t.id};" + numbers.joinToString(";") { "%.1f".format(Locale.ROOT, it) }
        }
        File(folder, "medidas.csv").writeText(
            "som;LUFS;menor dB;maior dB;cents;pico 0,8;pico 1;contínua;força dB;brilho dB;lados dB;custo em senos\n" +
                lines.joinToString("\n", postfix = "\n"),
        )
        File(folder, "distancias.csv").writeText(distances().joinToString("\n", postfix = "\n") { (a, b, d) -> "$a;$b;$d" })
    }

    private companion object {
        /** Segundos até a altura e o filtro assentarem. Antes disso o próprio desenho do som mexe na fundamental. */
        val SETTLED = mapOf(
            "bass-808" to 0.1, "log-drum" to 0.1, "bass-slap-house" to 0.1, "chord-stab" to 0.1, "lead-hoover" to 0.3,
            "bass-gallop" to 0.01, "chip-arp" to 0.003,
        )

        /** O estalo da tecla faz parte do órgão de tirantes. */
        val KEY_CLICK = setOf("organ")

        /** Metais, teclas, dedilhados, sinos e os baixos de filtro ou FM: neles, tocar forte também abre o som. */
        val BRIGHTENS = setOf(
            "synth-brass", "fm-keys", "house-organ", "chord-stab", "pluck", "string-pluck", "bell", "glass", "mallet", "steel-pan",
            "toy-box", "music-box", "bass-pluck", "bass-acid", "bass-gallop", "bass-synthwave", "bass-slap-house", "log-drum", "donk",
            "supersaw", "lead-soft", "lead-sharp",
        )

        /** Notas em que os pares são comparados. */
        val COMMON = listOf(36, 48, 60, 72, 84)

        /** dB. O seno e o teremim, que é quase um seno, ficam perto disso; as ondas básicas, acima de 4 umas das outras. */
        const val DIFFERENT = 3.5
    }
}
