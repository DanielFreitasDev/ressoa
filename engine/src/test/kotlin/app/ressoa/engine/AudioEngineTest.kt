package app.ressoa.engine

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.SectionKind
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioEngineTest {
    private val core = File("../engine-android/src/main/cpp/core")

    /** Nomes de um `enum` do C++ na ordem, com o número de cada um. */
    private fun cppEnum(file: String, name: String): Map<String, Int> {
        val text = File(core, file).readText().replace(Regex("//.*"), "")
        val body = Regex("enum (?:class )?$name[^{]*\\{([^}]*)}").find(text)?.groupValues?.get(1) ?: error("não achei $name em $file")
        val out = LinkedHashMap<String, Int>()
        var next = 0
        body.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { item ->
            val parts = item.split('=').map { it.trim() }
            if (parts.size == 2) next = parts[1].toInt()
            out[parts[0]] = next++
        }
        return out
    }

    private fun constants(type: Class<*>): Map<String, Int> =
        type.declaredFields
            .filter { it.type == Int::class.javaPrimitiveType }
            .associate { it.isAccessible = true; it.name to it.getInt(null) }

    private fun snake(camel: String) = camel.replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), "_").uppercase()

    @Test
    fun `os parametros do Kotlin tem os mesmos numeros do C++`() {
        val native = cppEnum("tone.h", "LayerParam").mapKeys { snake(it.key.removePrefix("k")) }
        val kotlin = constants(ToneParam::class.java)
        native.forEach { (name, id) ->
            val here = if (name == "LAYER_PARAM_COUNT") "COUNT" else name
            assertEquals(id, kotlin[here], "parâmetro $name")
        }
        assertEquals(cppEnum("wave.h", "Wave").keys.filter { it != "Count" }.size, WaveKind.entries.size)
        assertEquals(cppEnum("tone.h", "LfoShape").size, LfoShape.entries.size)
        val commands = cppEnum("engine.h", "Cmd").mapKeys { snake(it.key) }
        constants(Cmd::class.java).forEach { (name, id) -> assertEquals(commands[name], id, "comando $name") }
    }

    @Test
    fun `controles, fases e avisos da musica tem os mesmos numeros do C++`() {
        fun names(file: String, name: String) = cppEnum(file, name).keys.filter { it != "Count" }.map(::snake)
        assertEquals(names("score.h", "Control"), ChannelControl.entries.map { it.name })
        assertEquals(names("score.h", "MasterParam"), MasterParam.entries.map { it.name })
        assertEquals(names("mixer.h", "OutputParam"), OutputParam.entries.map { it.name })
        assertEquals(names("sequencer.h", "Phase"), SongPhase.entries.map { it.name })
        assertEquals(cppEnum("events.h", "EventType").mapKeys { snake(it.key) }, constants(EventKind::class.java))
        // A automação do modelo entra no motor pelo número: PITCH_SEMITONES é o BEND de lá.
        AutomationTarget.entries.forEach {
            val name = if (it == AutomationTarget.PITCH_SEMITONES) "BEND" else it.name
            assertEquals(name, ChannelControl.entries[it.ordinal].name)
        }
        val drop = Regex("kDrop = (\\d+)").find(File(core, "score.h").readText())!!.groupValues[1].toInt()
        assertEquals(SectionKind.DROP.ordinal, drop)
    }

    @Test
    fun `60 Hz pedidos no Kotlin saem a 60 Hz`() = AudioEngine().use { engine ->
        engine.setTone(ToneSettings(listOf(ToneVoice(hz = 60.0))))
        engine.playTone(true)
        engine.render(48_000)
        assertEquals(60.0, measureHz(engine.render(96_000)), 1e-4)
    }

    @Test
    fun `trocar a nota e a varredura ao mesmo tempo varre na faixa pedida`() = AudioEngine().use { engine ->
        val sweep = Motion(sweep = Motion.Sweep(fromHz = 110.0, toHz = 880.0, seconds = 1f, mode = SweepMode.ONCE))
        engine.setTone(ToneSettings(listOf(ToneVoice(hz = 440.0)), sweep))
        engine.playTone(true)
        engine.render(96_000)
        assertEquals(880.0, measureHz(engine.render(48_000)), 0.1)
        // Uma segunda onda uma quinta acima, sozinha no som, termina uma quinta acima; se a distância mudar, o fim muda junto.
        fun pair(ratio: Double) = ToneSettings(listOf(ToneVoice(hz = 200.0, on = false), ToneVoice(hz = 200.0 * ratio)), sweep)
        engine.setTone(pair(1.5))
        engine.render(96_000)
        assertEquals(1320.0, measureHz(engine.render(48_000)), 0.1)
        engine.setTone(pair(1.25))
        engine.render(96_000)
        assertEquals(1100.0, measureHz(engine.render(48_000)), 0.1)
    }

    /** Conta os cruzamentos por zero subindo e mede o tempo entre o primeiro e o último, com a posição interpolada. */
    private fun measureHz(sound: FloatArray): Double {
        var first = -1.0
        var last = -1.0
        var cycles = -1
        for (i in 1 until sound.size / 2) {
            val a = sound[(i - 1) * 2]
            val b = sound[i * 2]
            if (a < 0f && b >= 0f) {
                val at = i - 1 + (-a / (b - a)).toDouble()
                if (first < 0) first = at
                last = at
                cycles++
            }
        }
        return cycles * 48_000.0 / (last - first)
    }

    @Test
    fun `mudar uma onda nao mexe nas outras e desligar silencia`() = AudioEngine().use { engine ->
        val voices = listOf(
            ToneVoice(hz = 200.0, gain = 0.5f), ToneVoice(hz = 300.0, gain = 0.5f, pan = -1f), ToneVoice(hz = 500.0, gain = 0.5f, pan = 1f),
        )
        engine.setTone(ToneSettings(voices))
        engine.playTone(true)
        engine.render(24_000)
        assertTrue(amplitude(engine.render(48_000), 0, 300.0) > 10 * amplitude(engine.render(48_000), 1, 300.0))
        engine.setTone(ToneSettings(voices.take(1)))
        engine.render(24_000)
        val alone = engine.render(48_000)
        assertTrue(amplitude(alone, 0, 200.0) > 0.05)
        assertTrue(amplitude(alone, 0, 300.0) < 1e-4)
        engine.playTone(false)
        engine.render(48_000)
        assertTrue(peak(engine.render(4_800)) < 1e-5)
        assertFalse(engine.tonePlaying.value)
    }

    @Test
    fun `mexer por muito tempo com o som parado nao impede o tocar, e valem os ultimos ajustes`() = AudioEngine().use { engine ->
        fun drawing(i: Int) = List(64) { if (it < 32) 0.6f else -0.6f + i % 2 * 1e-3f }
        fun tone(i: Int) = ToneSettings(
            listOf(ToneVoice(hz = 100.0 + i * 0.05, wave = WaveKind.DRAWN, drawing = drawing(i))),
            Motion(pulse = Motion.Pulse(1f + i * 1e-4f, 0.2f)),
        )
        engine.setTone(tone(0))
        engine.playTone(true)
        engine.render(24_000)
        engine.playTone(false)
        engine.render(24_000)
        // Ninguém pede som enquanto a saída está fechada.
        repeat(20_000) { engine.setTone(tone(it)) }
        engine.setTone(ToneSettings(listOf(ToneVoice(hz = 440.0))))
        engine.playTone(true)
        engine.render(48_000)
        assertEquals(440.0, measureHz(engine.render(48_000)), 1e-3)
    }

    @Test
    fun `mexer no vibrato nao recomeca a varredura, e a onda nova acompanha as outras`() = AudioEngine().use { engine ->
        val sweep = Motion.Sweep(fromHz = 100.0, toHz = 800.0, seconds = 4f, mode = SweepMode.LOOP)
        val main = ToneVoice(hz = 200.0, gain = 0.5f)
        fun expected(seconds: Double) = 100 * 8.0.pow(seconds / 4)
        engine.setTone(ToneSettings(listOf(main), Motion(sweep)))
        engine.playTone(true)
        engine.render(72_000)
        engine.setTone(ToneSettings(listOf(main), Motion(sweep, vibrato = Motion.Vibrato(5f, 0.5f))))
        engine.render(4_800)
        assertEquals(1.0, engine.toneHz / expected(1.6), 1e-3, "a varredura segue de onde estava")
        engine.setTone(ToneSettings(listOf(main, main.copy(hz = 300.0)), Motion(sweep)))
        engine.render(9_600)
        val sounding = FloatArray(AudioEngine.SNAPSHOT_STRIDE * AudioEngine.SNAPSHOT_MAX)
        assertEquals(2, engine.snapshot(engine.frames, sounding))
        assertEquals(1.5, sounding[AudioEngine.SNAPSHOT_STRIDE + 3] / sounding[3].toDouble(), 1e-4, "a segunda onda fica uma quinta acima")
        // Mudar o tempo da passada muda só o passo dali em diante.
        engine.setTone(ToneSettings(listOf(main), Motion(sweep.copy(seconds = 40f))))
        engine.render(960)
        assertEquals(1.0, engine.toneHz / expected(1.8), 2e-3, "a altura não salta quando o tempo muda")
    }

    @Test
    fun `toda onda tem um ciclo que enche o desenho`() {
        WaveKind.entries.filter { !it.isNoise && it != WaveKind.DRAWN }.forEach { kind ->
            val cycle = kind.cycle(256)
            assertTrue(cycle.max() > 0.85f, "$kind sobe até ${cycle.max()}")
            assertTrue(cycle.all { it in -1.05f..1.05f }, "$kind sai do quadro")
        }
    }

    @Test
    fun `brincadeira com varias camadas toca e depois a onda do usuario volta`() = AudioEngine().use { engine ->
        engine.setTone(ToneSettings(listOf(ToneVoice(hz = 440.0))))
        engine.playTone(true)
        engine.render(24_000)
        engine.loadScene(
            listOf(
                mapOf(ToneParam.WAVE to 0f, ToneParam.FREQ to 100f),
                mapOf(ToneParam.WAVE to 1f, ToneParam.FREQ to 150f, ToneParam.GAIN to 0.5f),
            ),
        )
        engine.render(24_000)
        val toy = engine.render(48_000)
        assertTrue(amplitude(toy, 0, 100.0) > 0.05)
        assertTrue(amplitude(toy, 0, 440.0) < 1e-4)
        engine.restoreTone()
        engine.render(24_000)
        val back = engine.render(48_000)
        assertTrue(amplitude(back, 0, 440.0) > 0.05)
        assertTrue(amplitude(back, 0, 100.0) < 1e-4)
    }

    @Test
    fun `mudar a onda com uma brincadeira carregada traz a onda inteira, sem resto da brincadeira`() = AudioEngine().use { engine ->
        val tone = ToneSettings(listOf(ToneVoice(hz = 440.0)))
        engine.setTone(tone)
        engine.playTone(true)
        engine.loadScene(
            listOf(mapOf(ToneParam.FREQ to 100f, ToneParam.TREM_RATE to 5f, ToneParam.TREM_DEPTH to 1f), mapOf(ToneParam.FREQ to 150f)),
        )
        engine.transposeScene(listOf(12f, 0f))
        engine.render(48_000)
        val raised = engine.render(48_000)
        assertTrue(amplitude(raised, 0, 200.0) > 0.02, "a primeira camada subiu uma oitava")
        assertTrue(amplitude(raised, 0, 150.0) > 0.05, "a segunda ficou onde estava")
        // O mesmo ajuste de antes também conta: é assim que a Caixinha devolve a onda da pessoa.
        engine.setTone(tone)
        engine.render(24_000)
        val back = engine.render(48_000)
        assertTrue(amplitude(back, 0, 440.0) > 0.05)
        for (hz in listOf(100.0, 150.0, 200.0, 435.0, 445.0)) assertTrue(amplitude(back, 0, hz) < 1e-4, "sobrou $hz Hz")
        engine.transposeScene(listOf(12f))
        engine.render(24_000)
        assertTrue(amplitude(engine.render(48_000), 0, 440.0) > 0.05, "sem brincadeira, a altura dela não mexe na onda")
    }

    private fun peak(sound: FloatArray): Float = sound.fold(0f) { m, v -> max(m, abs(v)) }

    private fun amplitude(sound: FloatArray, side: Int, hz: Double): Double {
        val n = sound.size / 2
        var re = 0.0
        var im = 0.0
        for (i in 0 until n) {
            val window = 1 - kotlin.math.cos(2 * Math.PI * i / n)
            val at = 2 * Math.PI * hz * i / 48_000
            re += sound[i * 2 + side] * window * kotlin.math.cos(at)
            im += sound[i * 2 + side] * window * kotlin.math.sin(at)
        }
        return 2 * sqrt(re * re + im * im) / n
    }
}
