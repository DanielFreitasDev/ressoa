package app.ressoa.engine.factory

import app.ressoa.engine.Instrument
import app.ressoa.theory.compose.Rng
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.system.measureNanoTime

/**
 * Bancada da Fábrica: grava em `build/sons/fabrica` o que `tools/sons/folha_fabrica.py` desenha. Não é um teste.
 *
 * `invent N [semente]` grava N invenções; `kin N [semente]`, N famílias de parentes; `level N`, o acerto do volume em desenhos sorteados
 * de qualquer jeito; `check arquivo` e `play arquivo`, o mesmo e a folha dos desenhos em JSON de um arquivo, um por linha.
 */
object FactoryLab {
    private val folder = File(System.getProperty("ressoa.sons", "build/sons/fabrica"))

    @JvmStatic
    fun main(args: Array<String>) {
        val count = args.getOrNull(1)?.toIntOrNull() ?: 40
        val seed = args.getOrNull(2)?.toLongOrNull() ?: 1L
        when (args.firstOrNull()) {
            "invent" -> invent(count, seed)
            "stats" -> stats(count, seed)
            "kin" -> kin(count, seed)
            "level" -> level(Rng(5).let { rng -> List(count) { random(rng) } })
            "check" -> level(read(args[1]))
            "time" -> time(count)
            "play" -> sheet("play", read(args[1]).map { Show(it, "prova", 60f) })
            else -> error("diga o que fazer: invent, stats, kin, level, time, check ou play")
        }
    }

    private fun read(file: String) = File(file).readLines().filter { it.isNotBlank() }.map { TimbreDesign.fromJson(it)!! }

    class Show(val design: TimbreDesign, val name: String, val note: Float)

    private const val HEADER = "arquivo\tnome\tnota\tlufs\tpico\tcontinua\tcentro\tgrave\tmedio\tpresenca\tar\tataque\t" +
        "cauda\tcents\taspereza\testalo"

    private fun row(c: SoundCheck) = listOf(
        c.loudness, c.peakDb, c.offsetDb, c.center, c.low, c.mid, c.presence, c.air, c.attack, c.tail, c.cents, c.roughness, c.clickDb,
    ).joinToString("\t") { "%.3f".format(java.util.Locale.ROOT, it) }

    private fun check(d: TimbreDesign, note: Float) = SoundCheck.of(d.patch(), note, DesignSound.steady(d), DesignSound.holdSeconds(d))

    fun sheet(name: String, shows: List<Show>) {
        val out = File(folder, name).apply { deleteRecursively(); mkdirs() }
        val lines = shows.mapIndexed { i, show ->
            val file = "%03d.wav".format(i)
            val held = DesignSound.holdSeconds(show.design)
            val instrument = Instrument.synth(show.design.patch())
            wav(File(out, file), instrument.play(show.note, 0.8f, held, held + 1f))
            instrument.retire()
            File(out, file.replace("wav", "json")).writeText(show.design.toJson())
            listOf(file, show.name, show.note, row(check(show.design, show.note))).joinToString("\t")
        }
        File(out, "medidas.tsv").writeText((listOf(HEADER) + lines).joinToString("\n"))
        println("$out: ${shows.size} sons")
    }

    private fun invent(count: Int, seed: Long) {
        val inventor = Inventor(seed)
        val made = List(count) { inventor.invent() }
        sheet("invent", made.map { Show(it.design, "${it.pt} / ${it.en} [${Recipe.closest(it.design)}]", it.note.toFloat()) })
        println("sorteios ${inventor.tried}, recusas ${inventor.refused}")
    }

    /** Cada receita sorteada sem peneira: mostra o que ela erra. */
    private fun stats(count: Int, seed: Long) {
        println("receita\tnota\t" + HEADER.substringAfter("nota\t") + "\tmotivo\tparece")
        for (recipe in Recipe.entries) {
            val rng = Rng(seed + recipe.ordinal)
            repeat(count) {
                val d = recipe.build(rng)
                recipe.notes.forEachIndexed { i, note ->
                    val c = check(d, note)
                    val why = Inventor.fault(c) ?: if (i == 1) Inventor.taste(c, recipe) else null
                    println("$recipe\t$i\t${row(c)}\t$why\t${Recipe.closest(d)}")
                }
            }
        }
    }

    private fun kin(count: Int, seed: Long) {
        val inventor = Inventor(seed)
        val shows = List(count) {
            val first = inventor.invent()
            val origin = check(first.design, first.note.toFloat())
            listOf(Show(first.design, "${first.pt} / ${first.en}", first.note.toFloat())) + inventor.relatives(first.design).map {
                val far = check(it.design, first.note.toFloat()).distance(origin)
                Show(it.design, "%s / %s (%.1f dB)".format(it.pt, it.en, far), first.note.toFloat())
            }
        }.flatten()
        sheet("kin", shows)
    }

    /** O volume e o pico previstos contra os medidos, em desenhos sem nenhum gosto. O erro é o medido menos o previsto. */
    private fun level(designs: List<TimbreDesign>) {
        println("receita\tlufs\tpico\terroVolume\terroPico\tlimitado\tms\tdesenho")
        for (d in designs) {
            val ms = measureNanoTime { d.patch() } / 1e6
            val (loudness, peak) = DesignSound(d).forecast()
            val gain = minOf(DesignSound.TARGET_LUFS - loudness, -5.5 - peak)
            val recipe = Recipe.closest(d)
            val checks = recipe.notes.map { check(d, it) }
            val lufs = checks.map { it.loudness }.average()
            val top = checks[1].peakDb.toDouble()
            val limited = if (gain < DesignSound.TARGET_LUFS - loudness - 0.01) 1.0 else 0.0
            val numbers = listOf(lufs, top, lufs - loudness - gain, top - peak - gain, limited, ms)
            println("$recipe\t" + numbers.joinToString("\t") { "%.2f".format(java.util.Locale.ROOT, it) } + "\t" + d.toJson())
        }
    }

    /** Quanto custa cada parte, já com o código aquecido, em milissegundos de processador (a máquina pode estar cheia). */
    private fun time(count: Int) {
        val clock = java.lang.management.ManagementFactory.getThreadMXBean()
        fun cost(name: String, block: () -> Unit) {
            val each = List(count) {
                val from = clock.currentThreadCpuTime
                block()
                (clock.currentThreadCpuTime - from) / 1e6
            }.drop(count / 3).sorted()
            println("$name: mediana %.2f ms, 95%% %.2f ms".format(each[each.size / 2], each[each.size * 95 / 100]))
        }
        val rng = Rng(9)
        val designs = List(count) { rng.pick(Recipe.entries).build(rng) }
        val patches = designs.map { it.patch() }
        var i = 0
        cost("patch") { designs[i++ % count].withBar(31, 0.001f).patch() }
        cost("wave") { designs[i++ % count].wave() }
        cost("instrumento") { Instrument.synth(patches[i++ % count]).retire() }
        val instruments = patches.map { Instrument.synth(it) }
        cost("tocar 1,35 s") { instruments[i++ % count].play(60f, 0.8f, 1f, 1.35f) }
        val sounds = instruments.take(20).map { it.play(60f, 0.8f, 1f, 1.35f) }
        cost("medir 1,35 s") { SoundCheck.of(sounds[i++ % sounds.size], 60f, true, 1f) }
        val inventor = Inventor(3)
        cost("inventar") { inventor.invent() }
        val some = List(10) { inventor.invent().design }
        cost("variar") { inventor.relatives(some[i++ % some.size]) }
    }

    fun random(rng: Rng): TimbreDesign = TimbreDesign.of(
        List(TimbreDesign.BARS) { if (rng.chance(0.4)) rng.nextDouble().toFloat() else 0f },
        rng.pick(FilterStyle.entries), rng.pick(SwayStyle.entries),
        *Knob.entries.map { it to if (it.low == 0f && rng.chance(0.5)) 0f else it.at(rng.nextDouble().toFloat()) }.toTypedArray(),
    )

    private fun wav(file: File, sound: FloatArray) {
        val data = ByteBuffer.allocate(44 + sound.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + sound.size * 4).put("WAVEfmt ".toByteArray()).putInt(16)
        data.putShort(3).putShort(2).putInt(48_000).putInt(48_000 * 8).putShort(8).putShort(32)
        data.put("data".toByteArray()).putInt(sound.size * 4)
        sound.forEach(data::putFloat)
        DataOutputStream(file.outputStream()).use { it.write(data.array()) }
    }
}
