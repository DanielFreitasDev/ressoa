package app.ressoa.engine.factory

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.Instrument
import app.ressoa.engine.Listening
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SoundBank
import app.ressoa.engine.SoundShape
import app.ressoa.engine.toys.Toy
import app.ressoa.engine.toys.Toys
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Uma brincadeira virou nota: o som dela, tocado pelo motor das notas, em qualquer tecla. */
class ToyTimbreTest {
    private fun everyToy(problem: (Toy) -> String?) {
        val problems = Toys.all.mapNotNull { toy -> problem(toy)?.let { "${toy.id}: $it" } }
        assertTrue(problems.isEmpty(), problems.joinToString("\n", prefix = "\n"))
    }

    private fun Toy.note(hz: Double = baseHz) = ToyNote(id, hz)

    private fun <T> Instrument.use(action: (Instrument) -> T): T = try { action(this) } finally { retire() }

    private fun play(toy: Toy, keys: Float = 0f, seconds: Float = 5f): FloatArray =
        ToyTimbre.instrument(toy.note()).use { it.play(ToyTimbre.key(toy.note()) + keys, held = seconds) }

    private fun lufs(sound: FloatArray): Float = LoudnessMeter().use { it.add(sound); it.read().integrated }

    private fun raw(toy: Toy, seconds: Int): FloatArray = AudioEngine().use { engine ->
        engine.setToneRamp(Toys.RAMP_SECONDS)
        engine.loadScene(toy.layers)
        engine.playTone(true)
        engine.render(seconds * RATE)
    }

    @Test
    fun `todas viram nota no volume dos outros timbres e continuam nele`() {
        val began = System.nanoTime()
        everyToy { toy ->
            val sound = play(toy, seconds = 20f)
            val level = lufs(sound)
            val peak = sound.maxOf(::abs)
            // Batidas soltas no silêncio têm pico alto e volume baixo: sobem até onde o pico deixa.
            val least = if (peak > 0.75f) -24f else -20f
            when {
                sound.any { !it.isFinite() } -> "saiu do número"
                peak > 0.85f -> "pico de %.2f".format(peak)
                level > -16f || level < least -> "volume %.1f LUFS com pico %.2f".format(level, peak)
                else -> null
            }
        }
        println("brincadeiras em notas: %.0f ms cada uma, com 20 s tocados".format((System.nanoTime() - began) / 1e6 / Toys.all.size))
    }

    @Test
    fun `na tecla dela, a nota comeca igual a brincadeira`() = everyToy { toy ->
        val note = play(toy, seconds = 0.6f)
        val toneSound = raw(toy, 1)
        val alike = likeness(note, toneSound, 0, note.size)
        if (alike < 0.98) "parecida em %.2f".format(alike) else null
    }

    @Test
    fun `a volta do laco nao tem emenda`() = everyToy { toy ->
        val sound = raw(toy, 9)
        val loop = Loop.of(sound)
        loop.join(sound)
        // Dá a volta duas vezes, como a voz do motor faz.
        val turn = sound.copyOfRange((loop.end - RATE / 5) * 2, loop.end * 2) +
            sound.copyOfRange(loop.start * 2, (loop.start + RATE / 5) * 2)
        val seam = RATE / 5
        val here = bend(turn, seam - 3, seam + 3)
        val around = max(bend(turn, seam - RATE / 10, seam - 3), bend(turn, seam + 3, seam + RATE / 10))
        when {
            loop.end - loop.start < 2 * RATE -> "laço de só ${(loop.end - loop.start) / RATE.toDouble()} s"
            here > around * 1.2f + 1e-4f -> "estala na volta: %.4f contra %.4f em redor".format(here, around)
            else -> null
        }
    }

    /** O coração não pode tropeçar na volta. */
    @Test
    fun `quem tem batida continua no compasso depois da volta`() {
        val sound = play(checkNotNull(Toys["coracao"]), seconds = 24f)
        val beats = beats(sound)
        val gaps = beats.zipWithNext { a, b -> b - a }
            .let { all -> all.filterIndexed { i, _ -> i % 2 == 0 } to all.filterIndexed { i, _ -> i % 2 == 1 } }
        assertTrue(beats.size > 30, "só ${beats.size} batidas")
        for (kind in listOf(gaps.first, gaps.second)) {
            val usual = kind.sorted()[kind.size / 2]
            assertTrue(kind.all { abs(it - usual) < usual * 0.3 }, "tropeça: ${kind.map { "%.2f".format(it) }}")
        }
    }

    @Test
    fun `a oitava de cima toca o dobro da altura`() {
        val glass = checkNotNull(Toys["taca"])
        fun cents(keys: Int): Double = Listening.centsOff(
            Listening.mono(play(glass, keys = keys.toFloat(), seconds = 2f)),
            glass.baseHz * 2.0.pow(keys / 12), RATE / 2, RATE * 2, periods = 60,
        )
        val same = cents(0)
        assertEquals(same, cents(12), 5.0, "uma oitava acima")
        assertEquals(same, cents(-12), 5.0, "uma oitava abaixo")
    }

    @Test
    fun `soa no teclado inteiro`() = everyToy { toy ->
        ToyTimbre.instrument(toy.note()).use { sound ->
            listOf(24f, 40f, 80f, 100f).firstNotNullOfOrNull { key ->
                val level = lufs(sound.play(key, held = 3f))
                if (level < -40f || level > -8f) "tecla $key em %.1f LUFS".format(level) else null
            }
        }
    }

    @Test
    fun `a tecla fica no meio do teclado, na nota da frequencia`() = everyToy { toy ->
        val key = ToyTimbre.key(toy.note())
        val pitch = 69 + 12 * kotlin.math.log2(toy.baseHz / 440)
        val apart = ((pitch - key) / 12).let { abs(it - Math.round(it)) }
        if (key !in 55f..67f || apart > 1e-3) "tecla $key para ${toy.baseHz} Hz" else null
    }

    @Test
    fun `vai para o disco e volta, e um texto estranho nao vira som`() {
        val note = ToyNote("laser", 700.0)
        assertEquals(note, ToyTimbre.fromJson(ToyTimbre.toJson(note)))
        listOf("", "{}", """{"toy":"nao-existe","hz":100}""", """{"toy":"laser","hz":"x"}""")
            .forEach { assertNull(ToyTimbre.fromJson(it), it) }
        // Uma frequência fora do alcance da roda não quebra nada.
        ToyTimbre.instrument(ToyNote("laser", 1e9)).retire()
    }

    @Test
    fun `cada uma tem um desenho proprio`() {
        // Dez vezes mais pontos do que a tela usa: a esta distância um passo da onda é pequeno, e só um degrau de verdade continua grande.
        val points = 960
        val drawings = Toys.all.associate { it.id to ToyTimbre.wave(it.note(), points) }
        everyToy { toy ->
            val drawing = checkNotNull(drawings[toy.id])
            val steepest = (1 until drawing.size).maxOf { abs(drawing[it] - drawing[it - 1]) }
            when {
                drawing.any { !it.isFinite() || abs(it) > 1f } -> "saiu do quadro"
                drawing.maxOf(::abs) < 0.5f -> "é uma linha quase reta"
                // A tela liga o último ponto ao primeiro. Se eles não se encontram, aparece um risco em pé.
                abs(drawing.first() - drawing.last()) > maxOf(steepest, 0.1f) -> "termina longe de onde começou"
                // O mesmo desenho em um timbre guardado, que é o que as listas pedem.
                SavedTimbre.wave(SavedTimbre.TOY, ToyTimbre.toJson(toy.note()), points)?.contentEquals(drawing) != true ->
                    "muda de um pedido para outro"
                else -> null
            }
        }
    }

    @Test
    fun `o banco aprende um timbre do jeito que ele esta guardado`() {
        val bank = SoundBank({ error("sem gravações") })
        assertTrue(bank.put("user:1", SavedTimbre.TOY, ToyTimbre.toJson(ToyNote("laser", 700.0))))
        assertTrue(bank.put("user:2", SavedTimbre.DESIGN, "{}"))
        assertTrue(bank.put("user:3", SavedTimbre.TONE, "{}"))
        assertFalse(bank.put("user:4", "de outra versão", "{}"))
        assertFalse(bank.put("user:5", SavedTimbre.TOY, "{}"))
        assertEquals(3, (1..3).map { bank.sound("user:$it").handle }.toSet().size)
    }

    @Test
    fun `o banco grava a brincadeira uma vez, no primeiro pedido`() {
        val bank = SoundBank({ error("sem gravações") })
        bank.put("user:1", ToyNote("laser", 700.0))
        assertFalse(bank.ready("user:1"), "gravar demora mais que um quadro da tela")
        assertTrue(bank.prepare("user:1").complete)
        assertTrue(bank.ready("user:1") && bank.ready("piano") && bank.ready("user:nenhum"))
        val first = bank.sound("user:1")
        assertEquals(SoundShape.CUSTOM, first.shape)
        bank.put("user:1", ToyNote("laser", 700.0))
        assertSame(first, bank.sound("user:1"))
        bank.put("user:1", ToyNote("laser", 900.0))
        assertNotSame(first, bank.sound("user:1"))
    }

    /** Maior segunda diferença entre amostras vizinhas do mesmo lado, nos quadros de [from] a [to]. */
    private fun bend(sound: FloatArray, from: Int, to: Int): Float {
        var most = 0f
        for (i in from * 2 until to * 2) most = max(most, abs(sound[i] - 2 * sound[i - 2] + sound[i - 4]))
        return most
    }

    private fun likeness(one: FloatArray, other: FloatArray, from: Int, to: Int): Double {
        var both = 0.0
        var a = 0.0
        var b = 0.0
        for (i in from until to) {
            both += one[i] * other[i]
            a += one[i] * one[i]
            b += other[i] * other[i]
        }
        return both / sqrt(a * b)
    }

    /** Segundos em que o volume sobe de repente. */
    private fun beats(sound: FloatArray): List<Double> {
        val step = RATE / 100
        val power = List(sound.size / 2 / step) { c ->
            (c * step until (c + 1) * step).sumOf { (sound[it * 2] * sound[it * 2]).toDouble() }
        }
        val high = power.max()
        val out = mutableListOf<Double>()
        for (c in 3 until power.size) {
            if (power[c] > high * 0.2 && power[c] > power[c - 3] * 4 && (out.isEmpty() || c / 100.0 - out.last() > 0.12)) out += c / 100.0
        }
        return out
    }

    private companion object {
        const val RATE = AudioEngine.SAMPLE_RATE
    }
}
