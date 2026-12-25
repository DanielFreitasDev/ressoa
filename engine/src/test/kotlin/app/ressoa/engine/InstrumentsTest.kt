package app.ressoa.engine

import app.ressoa.theory.Drum
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Collections
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InstrumentsTest {
    private val cpp = File("../engine-android/src/main/cpp")

    /** Nomes de um `enum` do C++, sem os `k` e no estilo do Kotlin, com o número de cada um. */
    private fun cppEnum(file: String, name: String): Map<String, Int> {
        val text = File(cpp, "core/$file").readText().replace(Regex("//.*"), "")
        val body = Regex("enum (?:class )?$name\\b[^{]*\\{([^}]*)}").find(text)?.groupValues?.get(1) ?: error("não achei $name em $file")
        var next = 0
        return body.split(',').map { it.trim() }.filter { it.isNotEmpty() }.associate { item ->
            val parts = item.split('=').map { it.trim() }
            if (parts.size == 2) next = parts[1].toInt()
            parts[0].replace(Regex("^k(?=[A-Z])"), "").replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), "_").uppercase() to next++
        }
    }

    private fun constants(of: Any): Map<String, Int> = of.javaClass.declaredFields.filter { it.type == Int::class.javaPrimitiveType }
        .associate { it.isAccessible = true; it.name to it.getInt(null) }

    /** Todo número do Kotlin existe no C++ com o mesmo valor. Com [all], o C++ também não tem nenhum a mais. */
    private fun assertSame(native: Map<String, Int>, prefix: String, of: Any, all: Boolean = true) {
        val expected = native.mapKeys { it.key.removePrefix(prefix) }
        val here = constants(of)
        here.forEach { (name, id) -> assertEquals(expected[name], id, "$prefix$name") }
        if (all) assertEquals(expected.keys, here.keys, prefix)
    }

    private fun assertSame(native: Map<String, Int>, prefix: String, entries: List<Enum<*>>) =
        assertEquals(native.entries.map { it.key.removePrefix(prefix) to it.value }, entries.map { it.name to it.ordinal })

    @Test
    fun `os numeros do Kotlin sao os do C++`() {
        val stride = setOf("OSC_STRIDE", "FILTER_STRIDE", "LFO_STRIDE", "DEST_STRIDE")
        fun list(name: String) = cppEnum("patch.h", name).filterKeys { it !in stride }
        assertSame(list("OscParam"), "OSC_", OscParam)
        assertSame(list("FilterParam"), "FILTER_", FilterParam)
        assertSame(list("LfoParam"), "LFO_", LfoParam)
        val strides = listOf("OscParam", "FilterParam", "LfoParam", "ModDest").flatMap { cppEnum("patch.h", it).entries }
            .filter { it.key in stride }
        assertSame(cppEnum("patch.h", "PatchParam") + strides.associate { it.key to it.value }, "", PatchParam, all = false)
        assertSame(cppEnum("sample_voice.h", "SampleParam"), "SAMPLE_", SampleParam)

        assertSame(list("ModSource") - "SOURCES", "FROM_", ModSource.entries)
        assertSame(list("ModDest") - "DESTS", "TO_", ModDest.entries)
        assertSame(list("PhaseMode"), "", PhaseMode.entries)
        assertSame(list("SourceRoute"), "", SourceRoute.entries)
        assertSame(list("VoiceFilter"), "", VoiceFilter.entries)
        assertSame(list("DriveKind"), "", DriveKind.entries)
        assertSame(list("DriveAt"), "", DriveAt.entries)
        assertSame(list("MonoMode"), "", MonoMode.entries)
        // A onda metálica fica logo depois das do gerador de tons.
        assertEquals(cppEnum("wave.h", "Wave").getValue("COUNT"), OscWave.METAL.ordinal)
    }

    @Test
    fun `cada propriedade escreve no lugar certo e o resto fica no padrao`() {
        val p = patch {
            osc(1) { wave = OscWave.SAW; unison = 7; phaseMode = PhaseMode.FREE; pan = -0.5f }
            filter(1) { kind = VoiceFilter.LADDER; cut = 300f }
            lfo(1) { shape = LfoShape.STEPS; beats = 0.5f }
            modal { partial(2.7f, 0.5f, 1f) }
            fm(from = 2, to = 1, index = 3f)
            link(ModSource.LFO1, ModDest.CUT1, 2f)
            arp(30f, 3f, 7f)
            drop2(20f, 0.01f)
        }
        val written = p.values.withIndex().filter { !it.value.isNaN() }.associate { it.index to it.value }
        val expected = mapOf(
            32 to 3f, 38 to 7f, 41 to 0f, 50 to -0.5f, 200 to 6f, 201 to 300f, 240 to 5f, 242 to 0.5f, 156 to 2.7f, 172 to 1f, 137 to 3f,
            288 + 2 * 16 + 2 to 2f, 258 to 3f, 259 to 30f, 260 to 3f, 261 to 7f, 254 to 20f, 255 to 0.01f,
        ) + (164..171).associateWith { if (it == 164) 0.5f else 0f }
        assertEquals(expected, written)
        assertEquals(emptyList(), p.outOfRange())
        assertEquals(1, patch { filter(0) { cut = 90_000f } }.outOfRange().size)

        val variation = patch(p) { osc(1) { assertEquals(7, unison); unison = 3 } }
        assertEquals(3f, variation.values[38])
        assertEquals(7f, p.values[38], "a variação não pode mexer no original")
        assertFailsWith<IllegalArgumentException> { patch { osc(4) { level = 1f } } }
    }

    @Test
    fun `o que o Kotlin diz ser padrao e o padrao do motor`() {
        val base = NativeInstruments.patchSpecs().toList().chunked(3).map { it[2] }
        patch {
            osc(0) {
                assertEquals(base[OscParam.PHASE_MODE], phaseMode.ordinal.toFloat())
                assertEquals(base[OscParam.UNISON], unison.toFloat())
            }
            drive { assertEquals(base[PatchParam.DRIVE_AT], at.ordinal.toFloat()) }
        }
        val first = with(PatchParam) { listOf(OSC, MONO, DRIVE_KIND, STRING_ROUTE, MODAL_ROUTE, FILTER, LFO, OSC + OscParam.ROUTE) }
        assertTrue(first.all { base[it] == 0f })
    }

    @Test
    fun `um timbre montado no Kotlin toca afinado e no volume combinado`() {
        val sine = Instrument.synth(patch {})
        val sound = sine.play(pitch = 69f, held = 2f)
        assertEquals(0.1364, amplitude(sound, 440.0, 0.5, 2.0), 0.0005)
        val after = sine.play(pitch = 69f, held = 0.5f, total = 1f)
        assertTrue(amplitude(after, 440.0, 0.6, 1.0) < 1e-4, "continuou depois de solta")
        sine.retire()
        assertFailsWith<IllegalStateException> { sine.handle }

        val organ = Instrument.synth(patch { osc(0) { harmonics(1f, 0f, 0.5f) } })
        val pipe = organ.play(pitch = 57f)
        assertEquals(0.5, amplitude(pipe, 660.0, 0.2, 1.0) / amplitude(pipe, 220.0, 0.2, 1.0), 0.005)
        organ.retire()
    }

    @Test
    fun `os exemplos soam`() {
        val acid = patch {
            osc(0) { wave = OscWave.SAW }
            filter(0) { kind = VoiceFilter.LADDER; cut = 260f; res = 0.78f; drive = 6f }
            env { decay = 0.22f; sustain = 0f }
            link(ModSource.ENV, ModDest.CUT0, 3.2f)
            accent { from = 0.9f; db = 4f }
            mono = MonoMode.LEGATO
        }
        val supersaw = patch {
            osc(0) { wave = OscWave.SAW; unison = 7; detune = 28f; spread = 1f }
            filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 6_000f }
            amp { attack = 0.02f; release = 0.4f }
            gain = -4f
        }
        val wobble = patch(acid) {
            lfo(0) { beats = 0.5f }
            link(ModSource.LFO0, ModDest.CUT0, 2f)
            vowel { mix = 0.7f }
            link(ModSource.LFO0, ModDest.VOWEL, 2f)
        }
        val kick = patch {
            osc(0) { hz = 48f; fixedPhase() }
            amp { attack = 0f; decay = 0.9f; sustain = 0f }
            drop(26f, 0.012f)
            drop2(5f, 0.06f)
            gain = 9f
        }
        val bell = patch {
            osc(1) { semis = 19.02f; decay = 1.5f; sustain = 0f }
            fm(from = 1, to = 0, index = 3f)
            amp { attack = 0.001f; decay = 3f; sustain = 0f }
        }
        val clap = patch {
            osc(0) { wave = OscWave.WHITE_NOISE }
            filter(0) { kind = VoiceFilter.BAND_PASS; cut = 1_100f }
            amp { attack = 0f; decay = 0.18f; sustain = 0f }
            burst(count = 4, gap = 0.011f, decay = 0.004f)
            gain = 8f
        }
        val patches = mapOf("ácido" to acid, "supersaw" to supersaw, "wobble" to wobble, "bumbo" to kick, "sino" to bell, "palma" to clap)
        for ((name, patch) in patches) {
            assertEquals(emptyList(), patch.outOfRange(), name)
            val instrument = Instrument.synth(patch)
            val peak = instrument.play(pitch = 45f, total = 1.2f).maxOf { abs(it) }
            assertTrue(peak in 0.03f..1.5f, "$name chega a $peak")
            instrument.retire()
        }
    }

    // ---- gravações ----

    /** O mesmo FLAC dos testes do C++: 300 quadros, com um seno de 960 Hz à esquerda e uma rampa à direita. */
    private val flac: ByteArray by lazy {
        Regex("0x([0-9a-f]{2})").findAll(File(cpp, "host/flac_de_teste.h").readText())
            .map { it.groupValues[1].toInt(16).toByte() }.toList().toByteArray()
    }
    private val opened = Collections.synchronizedList(mutableListOf<String>())

    private fun zone(file: String, low: Int, high: Int, velLow: Int = 1, velHigh: Int = 127) =
        """{"file":"$file","root":${(low + high) / 2},"cents":0.0,"low":$low,"high":$high,"velLow":$velLow,"velHigh":$velHigh,
            "gainDb":0.0,"frames":300,"channels":2,"loopStart":100,"loopEnd":300}"""

    private val files = mapOf(
        "flute/map.json" to """{"id":"flute","kind":"sustain","gainDb":0.0,"releaseSeconds":0.1,"zones":[
            ${zone("a1.flac", 48, 58, 1, 64)},${zone("a2.flac", 48, 58, 65, 127)},
            ${zone("b1.flac", 59, 69, 1, 64)},${zone("b2.flac", 59, 69, 65, 127)},
            ${zone("broken.flac", 70, 80)},${zone("absent.flac", 81, 90)}]}""".encodeToByteArray(),
        "drums/map.json" to """{"id":"drums","gainDb":0.0,"pieces":[
            {"drum":36,"choke":0,"gainDb":0.0,"pan":0.0,"layers":[
              {"velLow":1,"velHigh":80,"files":[{"file":"k1.flac","frames":300,"channels":2}]},
              {"velLow":81,"velHigh":127,"files":[{"file":"k2a.flac","frames":300,"channels":2},
                {"file":"k2b.flac","frames":300,"channels":2}]}]},
            {"drum":38,"choke":0,"gainDb":0.0,"pan":0.0,"layers":[
              {"velLow":1,"velHigh":127,"files":[{"file":"s.flac","frames":300,"channels":2}]}]}]}""".encodeToByteArray(),
        "flute/broken.flac" to ByteArray(40),
    )
    private val source = SampleSource { path ->
        opened += path
        if ("absent" in path) throw IOException(path)
        (files[path] ?: flac).inputStream()
    }

    /** Uma fonte que para em [path], como um arquivo grande em um celular ocupado, até [open]. */
    private inner class Slow(path: String) : SampleSource {
        private val reached = CountDownLatch(1)
        private val gate = CountDownLatch(1)
        private val held = path

        override fun open(path: String): InputStream {
            if (path == held) {
                reached.countDown()
                check(gate.await(20, TimeUnit.SECONDS)) { "ninguém deixou $held abrir" }
            }
            return source.open(path)
        }

        /** Pede [work] em outra thread e volta com ela parada no arquivo. */
        fun stuck(work: () -> Unit): Thread =
            thread { work() }.also { assertTrue(reached.await(20, TimeUnit.SECONDS), "$held não foi pedido") }

        fun release() = gate.countDown()
    }

    /** Volta com [work] parado na fila de quem abre arquivos. */
    private fun waiting(work: () -> Unit): Thread = thread { work() }.also {
        val limit = System.nanoTime() + 20_000_000_000
        while (it.state != Thread.State.WAITING) {
            assertTrue(System.nanoTime() < limit, "não entrou na fila")
            Thread.sleep(1)
        }
    }

    @Test
    fun `so abre as gravacoes que a musica usa e toca a mais proxima enquanto faltam`() {
        val library = SampleLibrary(source)
        val flute = library.instrument("flute")
        assertTrue(flute.play(53f).all { it == 0f }, "sem gravação, a nota é muda")

        opened.clear()
        assertTrue(library.prepare(flute, listOf(SampleNeed(53, 0.8f), SampleNeed(55, 0.9f))).complete)
        assertEquals(listOf("flute/a2.flac"), opened)
        assertEquals(1800, library.bytes)
        assertTrue(amplitude(flute.play(53f), 960.0, 0.2, 1.0) > 0.2)
        assertTrue(amplitude(flute.play(65f), 1920.0, 0.2, 1.0) > 0.2, "a vizinha esticada uma oitava")

        val all = library.prepare(flute)
        assertEquals(Prepared(noRoom = emptyList(), broken = listOf("flute/broken.flac", "flute/absent.flac")), all)
        assertEquals(4 * 1800, library.bytes)
        library.unload(flute)
        assertEquals(0, library.bytes)
        flute.retire()
        assertTrue(library.prepare(flute, listOf(SampleNeed(53, 0.8f))).complete, "um instrumento aposentado não é erro")
        assertEquals(0, library.bytes)
    }

    @Test
    fun `sem memoria sai a gravacao pedida ha mais tempo`() {
        val library = SampleLibrary(source, maxBytes = 2 * 1800)
        val one = library.instrument("flute")
        val two = library.instrument("flute")
        library.prepare(one, listOf(SampleNeed(53, 0.3f)))
        library.prepare(two, listOf(SampleNeed(53, 0.3f)))
        library.prepare(one, listOf(SampleNeed(53, 0.3f)))  // agora a do segundo é a mais antiga
        assertTrue(library.prepare(one, listOf(SampleNeed(60, 0.3f))).complete)
        assertEquals(2 * 1800, library.bytes)
        assertTrue(two.play(53f).all { it == 0f } && one.play(53f).any { it != 0f })

        val tooMuch = library.prepare(one, listOf(SampleNeed(53, 0.3f), SampleNeed(53, 0.9f), SampleNeed(60, 0.3f)))
        assertEquals(listOf("flute/a2.flac"), tooMuch.noRoom, "o que já estava aberto e foi pedido de novo fica")
        assertFalse(tooMuch.complete)
    }

    /** A tela monta o som ao trocar de timbre: se esperasse, o app travaria. */
    @Test
    fun `montar um instrumento nao espera outro abrir as gravacoes`() {
        val slow = Slow("flute/a1.flac")
        val library = SampleLibrary(slow)
        val flute = library.instrument("flute")
        val opening = slow.stuck { library.prepare(flute) }
        val made = CompletableFuture.supplyAsync { listOf(library.instrument("flute"), library.kit("drums")) }
        assertEquals(2, made.get(10, TimeUnit.SECONDS).size)
        assertEquals(0, library.bytes)
        slow.release()
        opening.join()
        assertEquals(4 * 1800, library.bytes)
    }

    @Test
    fun `quem pede poucas gravacoes nao espera o fim de quem pede muitas`() {
        val slow = Slow("flute/a1.flac")
        val library = SampleLibrary(slow)
        val many = library.instrument("flute")
        val few = library.kit("drums")
        opened.clear()
        val first = slow.stuck { library.prepare(many) }
        val second = waiting { library.prepare(few, listOf(SampleNeed(Drum.SNARE.midi, 1f))) }
        slow.release()
        listOf(first, second).forEach { it.join() }
        assertEquals(listOf("flute/a1.flac", "drums/s.flac", "flute/a2.flac"), opened.take(3))
        assertEquals(5 * 1800, library.bytes)
    }

    @Test
    fun `quem desiste para no arquivo em que esta`() {
        val library = SampleLibrary(source)
        val flute = library.instrument("flute")
        opened.clear()
        library.prepare(flute) { opened.isEmpty() }
        assertEquals(listOf("flute/a1.flac"), opened)
        assertEquals(1800, library.bytes)
        library.prepare(flute)
        assertEquals(4 * 1800, library.bytes)
        assertEquals(1, opened.count { it == "flute/a1.flac" }, "o que já estava aberto não se abre de novo")
    }

    @Test
    fun `um pedido velho nao toma a memoria de um mais novo`() {
        val slow = Slow("flute/a1.flac")
        val library = SampleLibrary(slow, maxBytes = 2 * 1800)
        val old = library.instrument("flute")
        val new = library.instrument("flute")
        var left = emptyList<String>()
        val first = slow.stuck { left = library.prepare(old, listOf(SampleNeed(53, 0.3f), SampleNeed(60, 0.3f))).noRoom }
        val second = waiting { library.prepare(new, listOf(SampleNeed(53, 0.9f))) }
        slow.release()
        listOf(first, second).forEach { it.join() }
        assertEquals(listOf("flute/b1.flac"), left)
        assertTrue(old.play(53f).any { it != 0f } && new.play(53f).any { it != 0f })
    }

    @Test
    fun `um conjunto mistura pecas gravadas e de sintese`() {
        val library = SampleLibrary(source)
        val beep = SynthPiece(patch { osc(0) { hz = 700f }; amp { decay = 0.3f; sustain = 0f } })
        val kit = library.kit("drums", mapOf(Drum.SNARE to beep, Drum.COWBELL to beep), shape = 9)
        opened.clear()
        library.prepare(kit, listOf(SampleNeed(Drum.KICK.midi, 1f), SampleNeed(Drum.SNARE.midi, 1f), SampleNeed(Drum.COWBELL.midi, 1f)))
        assertEquals(listOf("drums/k2a.flac", "drums/k2b.flac"), opened, "a caixa virou síntese, e o bumbo forte tem duas gravações")
        assertTrue(amplitude(kit.play(Drum.KICK.midi.toFloat(), total = 0.1f), 960.0, 0.0, 0.006) > 0.05)
        for (drum in listOf(Drum.SNARE, Drum.COWBELL)) {
            assertTrue(amplitude(kit.play(drum.midi.toFloat(), total = 0.2f), 700.0, 0.0, 0.1) > 0.05, drum.name)
        }
        assertTrue(kit.play(Drum.CLAP.midi.toFloat()).all { it == 0f })
    }

    @Test
    fun `os ajustes chegam as gravacoes`() {
        val library = SampleLibrary(source)
        val settings = SampleSettings(gain = -6.02f, attack = 0.2f, pan = 1f, vibrato = SampleVibrato(1f, delay = 0f, rise = 0f))
        val none = Float.NaN
        val values = settings.values(fileGain = 1f, fileRelease = 0.4f)
        assertContentEquals(
            floatArrayOf(-5.02f, 0.2f, 0.4f, none, none, 5.2f, 1f, 0f, 0f, none, 0f, 1f, 0f, none, none, none, none),
            values,
        )
        val plain = library.instrument("flute").also { library.prepare(it) }.play(53f)
        val quiet = library.instrument("flute", settings.copy(vibrato = null, pan = 0f)).also { library.prepare(it) }.play(53f)
        assertEquals(0.5, amplitude(quiet, 960.0, 0.3, 1.0) / amplitude(plain, 960.0, 0.3, 1.0), 0.005)
        assertTrue(amplitude(quiet, 960.0, 0.0, 0.05) < 0.1 * amplitude(plain, 960.0, 0.0, 0.05), "o ataque não foi suavizado")
    }

    private fun amplitude(sound: FloatArray, hz: Double, from: Double, to: Double): Double {
        val first = (from * 48_000).toInt()
        val n = (to * 48_000).toInt() - first
        var re = 0.0
        var im = 0.0
        for (i in 0 until n) {
            val window = 1 - cos(2 * PI * i / n)
            re += sound[(first + i) * 2] * window * cos(2 * PI * hz * i / 48_000)
            im += sound[(first + i) * 2] * window * sin(2 * PI * hz * i / 48_000)
        }
        return 2 * hypot(re, im) / n
    }
}
