package app.ressoa.engine.factory

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.Instrument
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.Motion
import app.ressoa.engine.SpeakerGuard
import app.ressoa.engine.SweepMode
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Compara o timbre de Virar nota, tocado na altura original, com o som da área Frequência. */
class ToneTimbreTest {
    private val drawing = List(64) { i ->
        val x = 2 * PI * i / 64
        ((sin(x) + 0.5 * sin(3 * x + 1) + 0.3 * cos(5 * x)) / 1.6).toFloat()
    }

    private fun tone(s: ToneSettings, seconds: Double): FloatArray = AudioEngine().use { engine ->
        engine.setGuard(SpeakerGuard(enabled = false))
        engine.setToneLevel(AREA_LEVEL)  // longe do limitador da saída
        // Em dois passos: em um só, setTone calcula a varredura com a frequência anterior da onda.
        engine.setTone(s.copy(motion = Motion()))
        engine.setTone(s)
        engine.playTone(true)
        engine.render((seconds * RATE).toInt())
    }

    private fun timbre(s: ToneSettings, seconds: Double, note: Float = ToneTimbre.note(s)): FloatArray {
        val patch = ToneTimbre.patch(s)
        assertEquals(emptyList(), patch.outOfRange())
        val instrument = Instrument.synth(patch)
        return try { instrument.play(note, 0.8f, seconds.toFloat(), seconds.toFloat()) } finally { instrument.retire() }
    }

    /**
     * O que separa os dois volumes: a constante de uma nota (-18 LUFS). A área Frequência só divide pela soma das ondas quando ela
     * passa de 1; o timbre divide sempre.
     */
    private fun apart(s: ToneSettings) =
        20 * log10(NOTE_LEVEL / AREA_LEVEL / s.voices.filter { it.on }.sumOf { it.gain.toDouble() }.coerceAtMost(1.0))

    /** Potência por linha, de um lado, em um trecho de [SIZE] amostras. */
    private fun lines(sound: FloatArray, side: Int, from: Int): DoubleArray {
        val re = DoubleArray(SIZE) { sound[(from + it) * 2 + side] * (0.5 - 0.5 * cos(2 * PI * it / SIZE)) * 4 / SIZE }
        val im = DoubleArray(SIZE)
        Fourier.of(SIZE).transform(re, im)
        return DoubleArray(SIZE / 2) { re[it] * re[it] + im[it] * im[it] }
    }

    private fun db(power: Double) = 10 * log10(max(power, 1e-20))

    /** A maior diferença nos harmônicos fortes: os que chegam a 30 dB do mais forte. */
    private fun strongest(a: FloatArray, b: FloatArray, apart: Double, from: Int = RATE / 2): Double {
        var worst = 0.0
        for (side in 0..1) {
            val x = lines(a, side, from)
            val y = lines(b, side, from)
            val top = max(x.max(), 1e-12)
            for (k in 3 until x.size - 3) {
                if (x[k] < top * 1e-3 || x[k] < x[k - 1] || x[k] <= x[k + 1]) continue
                // Soma as linhas vizinhas: a janela espalha cada harmônico por três ou quatro.
                worst = max(worst, abs(db((k - 2..k + 2).sumOf { y[it] }) - db((k - 2..k + 2).sumOf { x[it] }) - apart))
            }
        }
        return worst
    }

    private fun loudness(sound: FloatArray) = LoudnessMeter().use { it.add(sound); it.read().integrated }

    private fun compare(name: String, s: ToneSettings, seconds: Double = 2.5) {
        val a = tone(s, seconds)
        val b = timbre(s, seconds)
        val apart = apart(s)
        val line = strongest(a, b, apart)
        val volume = loudness(b) - loudness(a) - apart
        println("%-28s harmônicos %.2f dB, volume %+.2f dB, timbre em %.1f LUFS".format(name, line, volume, loudness(b)))
        assertTrue(line < 1, "$name: um harmônico forte difere $line dB")
        assertTrue(abs(volume) < 1, "$name: o volume difere $volume dB")
    }

    private fun one(wave: WaveKind, hz: Double = 220.0, motion: Motion = Motion()) =
        ToneSettings(listOf(ToneVoice(wave = wave, hz = hz, width = 0.3f, drawing = drawing.takeIf { wave == WaveKind.DRAWN })), motion)

    @Test
    fun `cada onda soa como na area Frequencia`() {
        for (wave in WaveKind.entries.filter { !it.isNoise }) {
            for (hz in listOf(60.0, 220.0, 1_234.5)) compare("$wave $hz Hz", one(wave, hz))
        }
    }

    @Test
    fun `cada ruido continua o mesmo ruido`() {
        for (wave in WaveKind.entries.filter { it.isNoise }) {
            val s = one(wave, 440.0)
            // Ruído não tem harmônicos: compara as oitavas em 20 segundos, tempo que deixa o acaso abaixo de 1 dB.
            val a = tone(s, 20.0)
            val b = timbre(s, 20.0)
            fun octaves(sound: FloatArray) = DoubleArray(7).also { out ->
                for (from in RATE until sound.size / 2 - SIZE step SIZE) {
                    val x = lines(sound, 0, from)
                    for (o in out.indices) {
                        val low = (125 * (1 shl o) * SIZE.toDouble() / RATE).toInt()
                        out[o] += (low until (low * 2).coerceAtMost(x.size)).sumOf { x[it] }
                    }
                }
            }
            val x = octaves(a)
            val y = octaves(b)
            val off = x.indices.maxOf { abs(db(y[it]) - db(x[it]) - apart(s)) }
            val volume = loudness(b) - loudness(a) - apart(s)
            println("%-28s oitavas %.2f dB, volume %+.2f dB, timbre em %.1f LUFS".format("$wave", off, volume, loudness(b)))
            assertTrue(off < 1, "$wave: uma oitava difere $off dB")
            assertTrue(abs(volume) < 1, "$wave: o volume difere $volume dB")
        }
    }

    @Test
    fun `quatro ondas com lados e volumes diferentes`() = compare(
        "quatro ondas",
        ToneSettings(
            listOf(
                ToneVoice(wave = WaveKind.SAW_UP, hz = 200.0, gain = 0.7f, pan = -0.6f),
                ToneVoice(wave = WaveKind.SQUARE, hz = 301.0, gain = 0.4f, pan = 0.8f),
                ToneVoice(wave = WaveKind.SINE, hz = 1_000.0, gain = 0.2f, pan = 1f),
                ToneVoice(wave = WaveKind.TRIANGLE, hz = 50.0, gain = 0.9f),
            ),
        ),
    )

    private val motions = mapOf(
        "pulsação" to Motion(pulse = Motion.Pulse(4f, 0.8f)),
        "vibrato" to Motion(vibrato = Motion.Vibrato(5.5f, 0.6f)),
        "sobe-e-desce" to Motion(swing = Motion.Swing(3f, 5f)),
        "varredura única" to Motion(sweep = Motion.Sweep(110.0, 880.0, 2f, SweepMode.ONCE)),
        "varredura repetida" to Motion(sweep = Motion.Sweep(110.0, 880.0, 1.5f, SweepMode.LOOP)),
        "varredura que vai e volta" to Motion(sweep = Motion.Sweep(880.0, 220.0, 1f, SweepMode.PING_PONG)),
        "pulsação e vibrato" to Motion(pulse = Motion.Pulse(3f, 0.5f), vibrato = Motion.Vibrato(6f, 0.3f)),
        "varredura única, pulsação e vibrato" to Motion(
            Motion.Sweep(200.0, 400.0, 2f, SweepMode.ONCE), Motion.Pulse(5f, 0.6f), Motion.Vibrato(6f, 0.4f),
        ),
        "sobe-e-desce e vibrato" to Motion(vibrato = Motion.Vibrato(6f, 0.4f), swing = Motion.Swing(3f, 5f)),
    )

    /** Pede três LFOs, e o motor tem dois. */
    private val crowded = Motion(Motion.Sweep(200.0, 400.0, 2f, SweepMode.PING_PONG), Motion.Pulse(5f, 0.6f), Motion.Vibrato(6f, 0.4f))

    /** Frequência e volume a cada 50 ms, tirados dos cruzamentos por zero de um seno. */
    private fun track(sound: FloatArray): List<Pair<Double, Double>> = List(sound.size / 2 / BLOCK) { b ->
        var first = -1.0
        var last = -1.0
        var cycles = -1
        var energy = 0.0
        for (i in b * BLOCK + 1 until (b + 1) * BLOCK) {
            val x = sound[(i - 1) * 2]
            val y = sound[i * 2]
            energy += y * y / BLOCK
            if (x < 0f && y >= 0f) {
                last = i - 1 + (-x / (y - x)).toDouble()
                if (first < 0) first = last
                cycles++
            }
        }
        (if (cycles > 0) cycles * RATE / (last - first) else 0.0) to db(energy)
    }

    @Test
    fun `cada movimento passa pelos mesmos lugares nas mesmas horas`() {
        for ((name, motion) in motions) {
            val s = one(WaveKind.SINE, 440.0, motion)
            val a = track(tone(s, 4.0))
            val b = track(timbre(s, 4.0))
            // Trechos quase mudos da pulsação não têm frequência que se leia, e o começo é o ataque.
            val top = a.maxOf { it.second }
            val heard = (2 until a.size).filter { a[it].second > top - 20 }
            val cents = heard.map { abs(1200 * log2(b[it].first / a[it].first)) }.sorted()
            val volume = heard.map { abs(b[it].second - a[it].second - apart(s)) }.sorted()
            println("%-30s altura: 95%% %.1f cents, pior %.1f; volume: 95%% %.2f dB, pior %.2f"
                .format(name, cents[cents.size * 95 / 100], cents.last(), volume[volume.size * 95 / 100], volume.last()))
            assertTrue(cents[cents.size * 95 / 100] < 15, "$name: a altura difere ${cents[cents.size * 95 / 100]} cents")
            assertTrue(volume[volume.size * 95 / 100] < 1, "$name: o volume difere ${volume[volume.size * 95 / 100]} dB")
        }
    }

    @Test
    fun `com movimento demais o vibrato continua, em outra velocidade`() {
        val s = one(WaveKind.SINE, 440.0, crowded)
        val a = track(tone(s, 4.0))
        val b = track(timbre(s, 4.0))
        // O caminho da varredura pura, para sobrar só o vibrato de cada um.
        val path = track(tone(one(WaveKind.SINE, 440.0, Motion(sweep = crowded.sweep)), 4.0))
        fun vibrato(t: List<Pair<Double, Double>>): Double {
            val away = (10 until t.size).map { abs(1200 * log2(t[it].first / path[it].first)) }.sorted()
            return away[away.size * 95 / 100]
        }
        println("três movimentos: vibrato de %.0f cents na área Frequência e %.0f no timbre".format(vibrato(a), vibrato(b)))
        assertEquals(vibrato(a), vibrato(b), 8.0)
        val volume = (10 until a.size).map { abs(b[it].second - a[it].second - apart(s)) }.sorted()
        assertTrue(volume[volume.size * 95 / 100] < 1, "o volume difere ${volume[volume.size * 95 / 100]} dB")
    }

    @Test
    fun `cada movimento tem o mesmo espectro em uma onda rica`() {
        for ((name, motion) in motions) {
            // Linha por linha só vale parado; em movimento, comparam-se terços de oitava na média de toda a nota.
            val s = one(WaveKind.SAW_UP, 220.0, motion)
            fun thirds(sound: FloatArray) = DoubleArray(18).also { out ->
                for (from in RATE / 10 until sound.size / 2 - SIZE step SIZE / 2) {
                    val x = lines(sound, 0, from)
                    for (k in 1 until x.size) {
                        val band = Math.floor(3 * Math.log(k * RATE.toDouble() / SIZE / 100) / Math.log(2.0)).toInt()
                        if (band in out.indices) out[band] += x[k]
                    }
                }
            }
            val a = thirds(tone(s, 4.0))
            val b = thirds(timbre(s, 4.0))
            val off = a.indices.filter { a[it] > a.max() * 1e-3 }.maxOf { abs(db(b[it]) - db(a[it]) - apart(s)) }
            println("%-30s terços de oitava %.2f dB".format(name, off))
            assertTrue(off < 1, "$name: um terço de oitava difere $off dB")
        }
    }

    @Test
    fun `as notas de 24 a 96 saem afinadas`() {
        var worst = 0f
        for (wave in WaveKind.entries.filter { !it.isNoise }) {
            val patch = ToneTimbre.patch(one(wave, 333.0))
            for (note in 24..96 step 6) {
                val check = SoundCheck.of(patch, note.toFloat(), held = 1.2f)
                worst = max(worst, abs(check.cents))
                assertEquals(0f, check.cents, 2f, "$wave na nota $note")
                assertTrue(check.peakDb < 0, "$wave na nota $note: pico ${check.peakDb}")
                assertTrue(check.clickDb < 6, "$wave na nota $note: estalo ${check.clickDb}")
            }
        }
        println("Virar nota de 24 a 96: até %.2f cents".format(worst))
    }

    @Test
    fun `som guardado volta igual e valor estranho nao derruba`() {
        val s = one(WaveKind.DRAWN, 300.0, crowded)
        assertEquals(s, ToneTimbre.fromJson(ToneTimbre.toJson(s)))
        assertNull(ToneTimbre.fromJson("nada"))
        assertEquals(ToneSettings(), ToneTimbre.fromJson("""{"futuro":[1]}"""))
        val odd = listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -1f, 0f, 1e30f)
        for (x in odd) {
            val voice = ToneVoice(wave = WaveKind.DRAWN, hz = x.toDouble(), gain = x, pan = x, width = x, drawing = listOf(x, 0f, x))
            val motion = Motion(Motion.Sweep(x.toDouble(), x.toDouble(), x), Motion.Pulse(x, x), Motion.Vibrato(x, x), Motion.Swing(x, x))
            val several = listOf(voice, ToneVoice(hz = 100.0))
            for (voices in listOf(listOf(voice), several, listOf(voice.copy(on = false)), emptyList(), List(9) { voice })) {
                val patch = assertNotNull(ToneTimbre.patch(ToneSettings(voices, motion)), "$x")
                assertEquals(emptyList(), patch.outOfRange(), "com $x em ${voices.size} ondas")
            }
        }
    }

    private companion object {
        const val RATE = AudioEngine.SAMPLE_RATE
        const val SIZE = 65_536
        const val BLOCK = RATE / 20
        const val AREA_LEVEL = 0.25f

        /** `kUnitLevel` do motor: a amplitude de um seno em 0 dB com força 0,8. */
        const val NOTE_LEVEL = 0.1364
    }
}
