package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageTest {
    /** Conta as subidas de 10% ou mais, sem olhar como o componente faz isso. */
    private fun flashes(light: List<Float>): List<Int> {
        val out = ArrayList<Int>()
        var low = light.first()
        var high = light.first()
        var rising = false
        light.forEachIndexed { i, v ->
            if (rising) {
                high = max(high, v)
                if (v <= high - 0.1f) { rising = false; low = v }
            } else {
                low = minOf(low, v)
                if (v >= low + 0.1f) { rising = true; high = v; out += i }
            }
        }
        return out
    }

    private fun worstSecond(at: List<Int>, fps: Int) = at.indices.maxOfOrNull { i -> at.count { it - at[i] in 0 until fps } } ?: 0

    @Test
    fun `nunca passam mais de tres claroes por segundo`() {
        val fps = 120
        val random = Random(7)
        for (perSecond in listOf(2, 4, 8, 15, 30)) {
            val guard = FlashGuard()
            val light = ArrayList<Float>()
            var v = 0f
            for (i in 0 until fps * 10) {
                v = if (i % (fps / perSecond) == 0) 0.6f + 0.4f * random.nextFloat() else v * 0.90f
                light += guard.limit(v, 1f / fps, reduced = false)
            }
            val found = flashes(light)
            val worst = worstSecond(found, fps)
            assertTrue(worst <= FlashGuard.LIMIT, "$perSecond batidas por segundo deram $worst clarões")
            if (perSecond <= 3) assertEquals(1f, light.max(), 0.4f, "abaixo do limite a luz passa inteira")
        }
    }

    @Test
    fun `com efeitos reduzidos nao existe clarao`() {
        val guard = FlashGuard()
        var before = 0f
        repeat(1200) { i ->
            val v = guard.limit(if (i % 30 < 4) 1f else 0f, 1f / 120, reduced = true)
            assertTrue(v - before < 0.01f)
            before = v
        }
    }

    @Test
    fun `a troca so comeca quando o novo esta pronto e o ultimo pedido vence`() {
        val t = StageTransition(EffectId.PLATE)
        t.request(EffectId.WATER)
        assertEquals(0f, t.progress(t.at(5_000_000_000L), 5_000_000_000L), "o shader ainda compila")
        t.request(EffectId.SCOPE)
        t.request(EffectId.SPEAKER)
        t.ready(EffectId.WATER, 5_000_000_000L)
        val half = t.at(5_400_000_000L)
        assertEquals(EffectId.PLATE, half.from)
        assertEquals(EffectId.WATER, half.to)
        assertEquals(0.5f, t.progress(half, 5_400_000_000L), 0.01f)
        val next = t.at(5_900_000_000L)
        assertEquals(EffectId.WATER, next.from)
        assertEquals(EffectId.SPEAKER, next.to)
        t.ready(EffectId.SPEAKER, 6_000_000_000L)
        assertNull(t.at(7_000_000_000L).from)
    }

    @Test
    fun `superficie sangra pelos lados e objeto cabe na area livre`() {
        val settings = StageSettings().apply { floatArrayOf(0f, 190f, 1440f, 1290f).copyInto(focus) }
        val space = StageSpace()
        space.fit(settings, 1440, 3120, bleeds = true)
        assertTrue(space.x(0f) >= -1f && space.x(1440f) <= 1f, "a borda da tela fica dentro da figura")
        assertEquals(740f, space.centerY)
        space.fit(settings, 1440, 3120, bleeds = false)
        assertEquals(550f, space.unit)
    }

    @Test
    fun `areas encostadas nao prendem a areia na emenda`() {
        val settings = StageSettings().apply {
            floatArrayOf(0f, 1530f, 1010f, 1760f).copyInto(covered[0])
            floatArrayOf(0f, 1760f, 1440f, 3120f).copyInto(covered[1])
            coveredCount = 2
        }
        val space = StageSpace().apply { fit(settings, 1440, 3120, bleeds = true) }
        assertEquals(space.covered[7], space.covered[3], "o número continua por baixo do painel")
        assertEquals(space.y(1530f), space.covered[1])
        assertEquals(space.y(1760f), space.covered[5], "o painel não muda")
    }

    @Test
    fun `a onda fica parada na tela em qualquer frequencia`() {
        for (hz in listOf(20.0, 60.0, 440.0, 3000.0, 12_000.0)) {
            val trace = WaveTrace()
            val frame = SoundFrame()
            val period = AudioEngine.SAMPLE_RATE / hz
            val span = period * 3
            for (k in 1..60) {
                val end = k * 400L
                frame.seconds = end.toDouble() / AudioEngine.SAMPLE_RATE
                for (i in 0 until SoundFrame.WAVE_SIZE) {
                    val n = end - SoundFrame.WAVE_SIZE + i
                    val v = if (n < 0) 0f else (0.7 * sin(2 * PI * hz * n / AudioEngine.SAMPLE_RATE + 1.1)).toFloat()
                    frame.waveLeft[i] = v
                    frame.waveRight[i] = v
                }
                trace.push(frame)
                if (k < 40) continue
                val start = trace.cycleStart(trace.left, hz, span + 14)
                assertTrue(start + span < trace.end, "$hz Hz lê amostras que ainda não chegaram")
                for (p in 0..16) {
                    val at = p / 16.0 * span
                    val expected = 0.7 * sin(2 * PI * at / period)
                    assertEquals(expected, trace.at(trace.left, start + at, span / 1024).toDouble(), 0.03, "$hz Hz, quadro $k, ponto $p")
                }
            }
        }
    }

    @Test
    fun `um acorde fica parado mesmo repetindo so a cada quatro ciclos`() {
        val trace = WaveTrace()
        val frame = SoundFrame()
        val shown = FloatArray(96)
        val rate = AudioEngine.SAMPLE_RATE
        val span = rate / 220.0 * 3
        var before = 0.0
        for (k in 1..200) {
            val end = k * 400L
            frame.seconds = end.toDouble() / rate
            for (i in 0 until SoundFrame.WAVE_SIZE) {
                val t = (end - SoundFrame.WAVE_SIZE + i).toDouble() / rate
                val v = if (t < 0) 0.0 else sin(2 * PI * 220 * t) + sin(2 * PI * 330 * t) + sin(2 * PI * 495 * t)
                frame.waveLeft[i] = (v / 3).toFloat()
                frame.waveRight[i] = frame.waveLeft[i]
            }
            trace.push(frame)
            val start = trace.steady(trace.left, trace.cycleStart(trace.left, 220.0, span + 14), 220.0, span, shown)
            if (k > 120) {
                val turns = (start - before) / (rate / 55.0)
                assertEquals(0.0, turns - Math.rint(turns), 0.02, "quadro $k mostra outro trecho da onda")
            }
            before = start
        }
    }

    @Test
    fun `todo efeito aparece uma vez e o que falta cai na placa`() {
        assertEquals(EffectId.entries, Effects.all.map { it.id })
        for (entry in Effects.all) {
            assertFalse(entry.gl != null && entry.shader != null)
            assertTrue(entry.areas.isNotEmpty())
            assertEquals(if (entry.exists) entry.id else EffectId.PLATE, Effects.shown(entry.id))
            if (Effects.isShader(entry.id)) assertEquals(entry.id, Effects.createShader(entry.id).id) else Effects.createGl(entry.id)
        }
        assertEquals(listOf(EffectId.PLATE, EffectId.SCOPE, EffectId.WATER, EffectId.SPEAKER), Effects.forArea(StageArea.FREQUENCY))
        assertTrue(abs(StageTheme.DARK.plateColor.g - LinearColor.fromArgb(StageTheme.DARK.plate).g) < 1e-6)
    }
}
