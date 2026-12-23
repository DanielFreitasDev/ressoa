package app.ressoa.samples

import app.ressoa.engine.Instrument
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Drum
import app.ressoa.theory.TimbreInfo
import app.ressoa.theory.Timbres
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Toca cada instrumento gravado com o motor do app. A tabela completa fica em `build/instrumentos.tsv`. */
class RecordingsTest {
    private val folder = File("src/main/assets/samples")
    private val bank = SoundBank({ File(folder, it).inputStream() })

    private fun open(id: String): Instrument {
        val prepared = bank.prepare(id)
        assertTrue(prepared.complete, "$id: não couberam ${prepared.noRoom}, não abriram ${prepared.broken}")
        return bank.sound(id)
    }

    @Test
    fun `cada instrumento gravado toca afinado, no volume combinado e sem estourar`() {
        val table = StringBuilder("id\tnotas\tLUFS a 80%\tpico a 100%\tpior nota\tcents\tpior nota\n")
        val wrong = mutableListOf<String>()
        for (timbre in Timbres.sampled) {
            val instrument = open(timbre.id)
            val pitches = (timbre.low..timbre.high step 3).toList() + timbre.high
            val loudness = pitches.associateWith { loudest(instrument.play(it.toFloat(), 0.8f, held = 1f, total = 1.4f), timbre.window) }
            val peaks = pitches.associateWith { p -> instrument.play(p.toFloat(), 1f, held = 0.6f, total = 0.8f).maxOf { abs(it) } }
            val cents = if (timbre.id in UNPITCHED) emptyMap() else pitches.associateWith { cents(instrument, timbre, it) }
            val (loudest, peak) = peaks.maxBy { it.value }
            val (offPitch, off) = cents.maxByOrNull { abs(it.value) } ?: mapOf(0 to 0.0).entries.first()
            table.append(
                "%s\t%d\t%.1f a %.1f\t%.2f\t%d\t%+.1f\t%d\n"
                    .format(timbre.id, pitches.size, loudness.values.min(), loudness.values.max(), peak, loudest, off, offPitch),
            )
            for ((pitch, lufs) in loudness) if (lufs !in -23.0..-14.0) wrong += "${timbre.id} $pitch: %.1f LUFS".format(lufs)
            if (peak > 1.4) wrong += "${timbre.id} $loudest: pico %.2f".format(peak)
            for ((pitch, c) in cents) if (abs(c) > 15) wrong += "${timbre.id} $pitch: %+.1f cents".format(c)
        }
        File("build/instrumentos.tsv").writeText(table.toString())
        println(table)
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `o som preso continua firme e o solto some`() {
        val wrong = mutableListOf<String>()
        for (timbre in Timbres.sampled.filter { it.sustains }) {
            val instrument = open(timbre.id)
            for (pitch in listOf(timbre.low, (timbre.low + timbre.high) / 2, timbre.high)) {
                // Seis segundos passam várias vezes pela emenda do laço.
                val sound = instrument.play(pitch.toFloat(), 0.8f, held = 6f, total = 7.5f)
                val levels = (4 until 60).map { decibels(sound, it / 10.0, 0.1) }
                val middle = levels.sorted()[levels.size / 2]
                if (levels.min() < middle - 9) wrong += "${timbre.id} $pitch: afunda %.1f dB".format(middle - levels.min())
                if (levels.max() > middle + 9) wrong += "${timbre.id} $pitch: salta %.1f dB".format(levels.max() - middle)
                val after = decibels(sound, 7.3, 0.2)
                if (after > middle - 50) wrong += "${timbre.id} $pitch: continua a %.0f dB depois de solto".format(after - middle)
            }
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `cada peca das baterias gravadas soa`() {
        val table = StringBuilder("bateria\tpeça\tLUFS fraco\tLUFS forte\tpico forte\n")
        val wrong = mutableListOf<String>()
        for (kit in SoundBank.RECORDED) {
            val instrument = open(kit.id)
            for (drum in Drum.entries) {
                val soft = instrument.play(drum.midi.toFloat(), 0.3f, held = 0.1f, total = 1.5f)
                val hard = instrument.play(drum.midi.toFloat(), 1f, held = 0.1f, total = 1.5f)
                val peak = hard.maxOf { abs(it) }
                if (peak == 0f) continue  // o conjunto não tem esta peça
                val quiet = loudest(soft, HIT)
                val loud = loudest(hard, HIT)
                table.append("%s\t%s\t%.1f\t%.1f\t%.2f\n".format(kit.id, drum.name, quiet, loud, peak))
                if (loud - quiet < 3) wrong += "${kit.id} ${drum.name}: bater forte não soa mais forte"
                if (peak > 2f) wrong += "${kit.id} ${drum.name}: pico %.2f".format(peak)
            }
        }
        File("build/baterias.tsv").writeText(table.toString())
        println(table)
        assertEquals(emptyList(), wrong)
    }

    /**
     * Onde há gravações de forças diferentes, são elas que dizem como o instrumento soa de leve. Onde uma só serve a todas, o motor
     * escurece o som: sem isso, tocar de leve seria só baixar o volume.
     */
    @Test
    fun `o toque leve soa mais escuro, e nao so mais baixo`() {
        val table = StringBuilder("id\tnota\tgravações\tdB a menos acima de 4 kHz\n")
        val wrong = mutableListOf<String>()
        for (timbre in Timbres.sampled) {
            val instrument = open(timbre.id)
            // A ponta aguda fica de fora: lá quase tudo é a fundamental, e a força muda só o volume.
            for (pitch in listOf(timbre.low, (timbre.low + timbre.high) / 2)) {
                fun sharpness(force: Float) = sharpness(instrument.play(pitch.toFloat(), force, held = 0.6f, total = 0.8f))
                val darker = sharpness(1f) - sharpness(0.25f)
                val recordings = forces(timbre.id, pitch)
                table.append("%s\t%d\t%d\t%.1f\n".format(timbre.id, pitch, recordings, darker))
                if (darker < if (recordings == 1) 3.0 else -3.0) {
                    wrong += "${timbre.id} $pitch, $recordings gravações: %.1f dB".format(darker)
                }
            }
        }
        File("build/toque-leve.tsv").writeText(table.toString())
        println(table)
        assertEquals(emptyList(), wrong)
    }

    /** Quantas gravações, uma para cada faixa de força, a nota [pitch] tem. */
    private fun forces(id: String, pitch: Int): Int {
        val zones = Json.parseToJsonElement(File(folder, "$id/map.json").readText()).jsonObject.getValue("zones").jsonArray
        return zones.map { it.jsonObject }.count { pitch in it.number("low")..it.number("high") }
    }

    private fun JsonObject.number(name: String) = getValue(name).jsonPrimitive.int

    @Test
    fun `todo instrumento gravado tem credito com autor, licenca e endereco`() {
        val credits = File(folder, Recordings.CREDITS).inputStream().use(Recordings::credits)
        val ids = Timbres.sampled.map(TimbreInfo::id) + SoundBank.RECORDED.map { it.id }
        assertEquals(emptyList(), ids.filter { id -> credits.none { it.id == id } })
        assertEquals(
            emptyList(), credits.filter { it.author.isBlank() || it.license.isBlank() || !it.url.startsWith("https://") }.map { it.id },
        )
        assertEquals(ids.toSet(), folder.listFiles()!!.filter { it.isDirectory }.map { it.name }.toSet())
    }

    // ---- medidas ----

    /** O volume da janela mais forte. É assim que tools/sons iguala as gravações: a janela é menor nos sons curtos. */
    private fun loudest(sound: FloatArray, window: Double): Double {
        val size = (window * RATE).toInt()
        var best = -120.0
        for (at in 0..sound.size / 2 - size step size / 4) best = maxOf(best, loudness(sound, at, size))
        return best
    }

    /** BS.1770 sem a janela de 400 ms: o medidor do motor só aceita blocos inteiros dela, então o trecho é repetido até enchê-la. */
    private fun loudness(sound: FloatArray, first: Int, frames: Int): Double = LoudnessMeter().use { meter ->
        repeat((WHOLE + frames - 1) / frames) { meter.add(sound, first, frames) }
        meter.read().momentary.toDouble()
    }

    private val TimbreInfo.window: Double get() = if (id in SHORT) HIT else WHOLE / RATE.toDouble()

    private fun decibels(sound: FloatArray, from: Double, seconds: Double): Double {
        val first = (from * RATE).toInt() * 2
        val n = (seconds * RATE).toInt() * 2
        var sum = 1e-20
        for (i in first until first + n) sum += sound[i].toDouble() * sound[i]
        return 10 * log10(sum / n)
    }

    /** Quanto do som está acima de 4 kHz, em dB em relação ao som inteiro. */
    private fun sharpness(sound: FloatArray): Double {
        val mono = DoubleArray(sound.size / 2) { (sound[it * 2] + sound[it * 2 + 1]).toDouble() }
        val whole = mono.sumOf { it * it } + 1e-20
        // Três filtros em fila: com um só, a fundamental vaza para a conta e esconde a diferença.
        repeat(3) { highPass(mono, 4_000.0) }
        return 10 * log10((mono.sumOf { it * it } + 1e-20) / whole)
    }

    private fun highPass(sound: DoubleArray, hz: Double) {
        val turn = 2 * PI * hz / RATE
        val alpha = sin(turn) / 2.0.pow(0.5)
        val pass = (1 + cos(turn)) / 2 / (1 + alpha)
        val back1 = -2 * cos(turn) / (1 + alpha)
        val back2 = (1 - alpha) / (1 + alpha)
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        for (i in sound.indices) {
            val x = sound[i]
            val y = pass * (x - 2 * x1 + x2) - back1 * y1 - back2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            sound[i] = y
        }
    }

    /**
     * Quanto a nota se afasta da afinação. Cada harmônico diz a sua altura pelo quanto a fase dele anda entre dois instantes
     * próximos, na média da nota: um naipe e um vibrato só têm altura certa na média. Vale a mediana dos harmônicos, com o peso da
     * força de cada um: o corpo de um violoncelo puxa em até 60 cents um harmônico que cai em cima da ressonância dele, e o ouvido
     * segue os outros.
     */
    private fun cents(instrument: Instrument, timbre: TimbreInfo, midi: Int): Double {
        val sound = instrument.play(midi.toFloat(), 0.8f, held = if (timbre.sustains) 3.4f else 1.6f)
        val hz = 440 * 2.0.pow((midi - 69) / 12.0)
        // Na pele de um tambor, a batida ainda não tem altura: ela é a do som que fica depois.
        val skin = timbre.id == "timpani"
        val first = if (skin) 0.25 else 0.03
        val window = if (skin) 0.6 else if (timbre.id in SHORT) 0.12 else 0.3
        // Lâminas e tambores têm parciais fora da série harmônica: neles só a fundamental diz a nota.
        val partials = (1..if (timbre.id in FUNDAMENTAL_ONLY) 1 else 12).takeWhile { it == 1 || hz * it < 8_000 }
            .map { partial(sound, hz * it, (first * RATE).toInt(), (window * RATE).toInt()) }
            .sortedBy { it.cents }
        val half = partials.sumOf { it.weight } / 2
        var sum = 0.0
        return partials.first { sum += it.weight; sum >= half }.cents
    }

    private class Partial(val cents: Double, val weight: Double)

    /** Desvio médio do parcial perto de [hz], com mais peso onde ele é mais forte. */
    private fun partial(sound: FloatArray, hz: Double, first: Int, frames: Int): Partial {
        val hop = (6 / hz * RATE).roundToInt()
        var sum = 0.0
        var energy = 0.0
        for (at in first until sound.size / 2 - hop - frames step frames / 2) {
            val (re0, im0) = component(sound, hz, at, frames)
            val (re1, im1) = component(sound, hz, at + hop, frames)
            val advance = atan2(im1 * re0 - re1 * im0, re1 * re0 + im1 * im0) - 2 * PI * hz * hop / RATE
            val wrapped = advance - 2 * PI * (advance / (2 * PI)).roundToInt()
            val power = hypot(re0, im0).pow(2)
            sum += power * 1200 * log2(1 + wrapped * RATE / (2 * PI * hop * hz))
            energy += power
        }
        return Partial(sum / energy, energy.pow(0.25))
    }

    /** Parte do som que gira na frequência [hz], a partir de [first]. */
    private fun component(sound: FloatArray, hz: Double, first: Int, frames: Int): Pair<Double, Double> {
        val turnRe = cos(2 * PI * hz / RATE)
        val turnIm = -sin(2 * PI * hz / RATE)
        var waveRe = 1.0
        var waveIm = 0.0
        val slowRe = cos(2 * PI / frames)
        val slowIm = sin(2 * PI / frames)
        var hannRe = 1.0
        var hannIm = 0.0
        var re = 0.0
        var im = 0.0
        for (i in first until first + frames) {
            val x = (sound[i * 2] + sound[i * 2 + 1]) * (1 - hannRe)
            re += x * waveRe
            im += x * waveIm
            val w = waveRe * turnRe - waveIm * turnIm
            waveIm = waveRe * turnIm + waveIm * turnRe
            waveRe = w
            val h = hannRe * slowRe - hannIm * slowIm
            hannIm = hannRe * slowIm + hannIm * slowRe
            hannRe = h
        }
        return re to im
    }

    private companion object {
        const val RATE = 48_000
        const val WHOLE = RATE * 2 / 5
        const val HIT = 0.1

        /** Sons que acabam antes de 400 ms: iguais no volume da batida, como em tools/sons/instrumentos.py. */
        val SHORT = setOf("xylophone", "pizzicato", "surdo", "pandeiro", "agogo")
        val FUNDAMENTAL_ONLY =
            setOf("celesta", "glockenspiel", "vibraphone", "marimba", "xylophone", "kalimba", "timpani", "surdo", "agogo")

        /** Percussão em que a altura não é a de uma nota. */
        val UNPITCHED = setOf("pandeiro")
    }
}
