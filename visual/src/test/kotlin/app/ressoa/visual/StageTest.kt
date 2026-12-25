package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.engine.SoundShape
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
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
    fun `a cena so descansa depois de se arrumar, e o palco coberto nao conta como tempo de cena`() {
        val rest = StageRest()
        fun play(request: String, seconds: Int) = repeat(seconds * 60) { rest.takes(request, 1f / 60f) }
        assertTrue(rest.takes("gaveta aberta", 1f / 60f))
        play("gaveta aberta", 1)
        // Aqui outra tela cobre o palco, e ele para de desenhar por um minuto. Na volta, a areia segue de onde parou.
        assertFalse(rest.settled("gaveta aberta"))
        play("gaveta aberta", 2)
        assertTrue(rest.settled("gaveta aberta"))
        assertFalse(rest.settled("gaveta fechada"))
        play("gaveta fechada", 1)
        assertFalse(rest.settled("gaveta fechada"))
        play("gaveta fechada", 2)
        assertTrue(rest.settled("gaveta fechada"))
        rest.forget()
        assertFalse(rest.settled("gaveta fechada"))
    }

    private fun StageGlide.aimAt(vararg place: Float) = place.copyInto(aim)

    /** Em tela cheia a figura inteira pulava para o meio, de um quadro para o outro. */
    @Test
    fun `quando a tela troca de area, o desenho desliza ate a nova`() {
        val glide = StageGlide()
        val focus = FloatArray(4)
        glide.aimAt(0f, 285f, 1440f, 1540f)
        glide.follow(focus, "Frequência", 1f / 120f, jump = false)
        assertContentEquals(glide.aim, focus, "a primeira área vale na hora")

        glide.aimAt(0f, 0f, 1440f, 3120f)
        val path = arrayListOf(focus[3])
        repeat(120) {
            glide.follow(focus, "tela cheia", 1f / 120f, jump = false)
            path += focus[3]
        }
        val steps = path.zipWithNext { a, b -> b - a }
        assertTrue(steps.all { it >= 0f }, "o desenho volta para trás: $steps")
        assertTrue(steps.max() < 1580f / 12, "um passo de ${steps.max()} pixels ainda é um pulo")
        assertTrue(steps.first() < steps.max() / 2, "ele arranca em vez de sair devagar")
        assertTrue(path[60] > 3120f - 1580f / 100, "em meio segundo ainda faltam ${3120f - path[60]} pixels")
        assertContentEquals(glide.aim, focus, "em um segundo ele está no lugar exato")
    }

    @Test
    fun `mudar de ideia no meio do caminho nao da um tranco`() {
        val glide = StageGlide()
        val focus = FloatArray(4)
        fun go(place: String, bottom: Float, frames: Int) = (1..frames).map {
            glide.aimAt(0f, 0f, 1440f, bottom)
            glide.follow(focus, place, 1f / 120f, jump = false)
            focus[3]
        }
        val path = go("área", 1500f, 1) + go("tela cheia", 3000f, 12) + go("área", 1500f, 120)
        val steps = path.zipWithNext { a, b -> b - a }
        val jerk = steps.zipWithNext { a, b -> abs(b - a) }.max()
        assertTrue(jerk < 40f, "o passo muda de $jerk pixels entre dois quadros")
        assertEquals(1500f, focus[3])
    }

    @Test
    fun `com a gaveta o desenho anda colado, e sem animacoes ele nao atravessa a tela`() {
        val glide = StageGlide()
        val focus = FloatArray(4)
        for (bottom in 1500 downTo 900 step 60) {
            glide.aimAt(0f, 285f, 1440f, bottom.toFloat())
            glide.follow(focus, "Frequência", 1f / 120f, jump = false)
            assertContentEquals(glide.aim, focus)
        }
        glide.aimAt(0f, 0f, 1440f, 3120f)
        glide.follow(focus, "tela cheia", 1f / 120f, jump = true)
        assertContentEquals(glide.aim, focus, "com efeitos reduzidos")
        glide.forget()
        glide.aimAt(0f, 285f, 1440f, 1500f)
        glide.follow(focus, "Notas", 1f / 120f, jump = false)
        assertContentEquals(glide.aim, focus, "depois de o palco ficar coberto")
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

    /** O que sobra acima do teclado, com o celular deitado: 33 dp de altura, com a barra das áreas à esquerda. */
    private fun strip() = StageSettings().apply {
        floatArrayOf(315f, 195f, 3120f, 319f).copyInto(focus)
        floatArrayOf(0f, 0f, 315f, 1440f).copyInto(covered[0])
        floatArrayOf(315f, 319f, 3120f, 1440f).copyInto(covered[1])
        coveredCount = 2
    }

    @Test
    fun `em uma tira de palco a areia nao passa por tras dos nomes das areas`() {
        val space = StageSpace().apply { fit(strip(), 3120, 1440, bleeds = false) }
        assertEquals(62f, space.unit)
        assertTrue(space.covered[0] <= space.x(0f), "a barra das áreas vai até a borda esquerda")
        assertTrue(space.covered[6] >= space.x(3120f), "e o teclado, até a direita")
        assertTrue(space.covered[7] >= space.y(1440f))
    }

    @Test
    fun `em uma tira de palco a superficie e a luz continuam largas`() {
        val space = StageSpace().apply { fit(strip(), 3120, 1440, bleeds = false) }
        assertEquals(360f, space.light)
        space.fit(strip(), 3120, 1440, bleeds = true)
        assertEquals(360f, space.unit)
        // Nas outras telas as duas têm o tamanho do palco: deitado ao lado dos controles, e em pé com uma gaveta aberta.
        val beside = StageSettings().apply { floatArrayOf(315f, 285f, 1770f, 1350f).copyInto(focus) }
        space.fit(beside, 3120, 1440, bleeds = true)
        assertEquals(532.5f, space.unit)
        assertEquals(space.unit, space.light)
        val drawer = StageSettings().apply { floatArrayOf(0f, 285f, 1440f, 1166f).copyInto(focus) }
        space.fit(drawer, 1440, 3120, bleeds = false)
        assertEquals(440.5f, space.unit)
        assertEquals(space.unit, space.light)
    }

    @Test
    fun `a parte livre da tela conta cada pedaco coberto uma vez so`() {
        fun open(vararg areas: FloatArray): Float {
            val settings = StageSettings().apply {
                areas.forEachIndexed { i, it -> it.copyInto(covered[i]) }
                coveredCount = areas.size
            }
            return StageSpace().apply { fit(settings, 1440, 3120, bleeds = true) }.open()
        }
        val panel = floatArrayOf(0f, 1560f, 1440f, 3120f)
        assertEquals(1f, open(), 0.001f)
        assertEquals(0.5f, open(panel), 0.02f)
        assertEquals(0.5f, open(panel, floatArrayOf(200f, 1300f, 900f, 2600f)), 0.08f, "o que está por baixo do painel não conta de novo")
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
        // Com a margem em volta de cada texto, elas se sobrepõem.
        settings.covered[0][3] = 1820f
        settings.covered[1][1] = 1700f
        space.fit(settings, 1440, 3120, bleeds = true)
        assertEquals(space.covered[7], space.covered[3])
        settings.covered[0][3] = 1760f
        settings.covered[1][1] = 1760f
        space.fit(settings, 1440, 3120, bleeds = true)
        assertEquals(space.y(1530f), space.covered[1])
        assertEquals(space.y(1760f), space.covered[5], "o painel não muda")
    }

    @Test
    fun `a areia nao sobe pelo vao entre o titulo e os atalhos`() {
        val settings = StageSettings().apply {
            floatArrayOf(0f, 285f, 1440f, 1540f).copyInto(focus)
            floatArrayOf(0f, 0f, 400f, 271f).copyInto(covered[0])
            floatArrayOf(660f, 0f, 1440f, 308f).copyInto(covered[1])
            floatArrayOf(0f, 1540f, 1440f, 3120f).copyInto(covered[2])
            coveredCount = 3
        }
        val space = StageSpace().apply { fit(settings, 1440, 3120, bleeds = true) }
        assertEquals(space.covered[6], space.covered[2], "o título segue por baixo dos atalhos")
        assertEquals(space.y(308f), space.covered[3], "e desce até a mesma linha, sem degrau")
        assertEquals(space.x(660f), space.covered[4], "os atalhos não mudam")
        assertEquals(space.y(308f), space.covered[7])
        // Em Criar o palco é mais baixo, e a unidade de um objeto como as Cordas é menor. O vão é o mesmo.
        settings.focus[3] = 1100f
        space.fit(settings, 1440, 3120, bleeds = false)
        assertEquals(space.covered[6], space.covered[2])
        assertEquals(space.y(308f), space.covered[3])
        // Com o teclado aberto, o palco fica baixo: o espaço entre o título e o painel é ele, e não um vão.
        settings.focus[3] = 520f
        settings.covered[2][1] = 520f
        space.fit(settings, 1440, 3120, bleeds = true)
        assertEquals(space.y(308f), space.covered[3])
        assertEquals(space.y(520f), space.covered[9])
    }

    @Test
    fun `um vizinho bem mais fundo nao leva o titulo junto`() {
        val settings = StageSettings().apply {
            floatArrayOf(0f, 285f, 1440f, 1540f).copyInto(focus)
            floatArrayOf(0f, 0f, 400f, 271f).copyInto(covered[0])
            floatArrayOf(660f, 0f, 1440f, 700f).copyInto(covered[1])
            coveredCount = 2
        }
        val space = StageSpace().apply { fit(settings, 1440, 3120, bleeds = true) }
        assertEquals(space.y(271f), space.covered[3])
        assertEquals(space.y(700f), space.covered[7])
    }

    @Test
    fun `em tela larga, a areia usa o espaco entre o titulo e os atalhos`() {
        val settings = StageSettings().apply {
            floatArrayOf(0f, 285f, 3120f, 900f).copyInto(focus)
            floatArrayOf(0f, 0f, 400f, 271f).copyInto(covered[0])
            floatArrayOf(2340f, 0f, 3120f, 308f).copyInto(covered[1])
            coveredCount = 2
        }
        val space = StageSpace().apply { fit(settings, 3120, 1440, bleeds = true) }
        assertEquals(space.x(400f), space.covered[2])
        assertEquals(space.x(2340f), space.covered[4])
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
    fun `a sonda sabe a forma de cada timbre e separa a bateria das notas`() {
        val v = SoundVoice()
        for (id in Timbres.all.map { it.id } + Kit.entries.map { it.id }) {
            v.hz = 440.0
            VoiceForms.describe(v, SoundShape.of(id))
            assertEquals(1f, v.sine + v.triangle + v.square + v.saw + v.noise, 1e-6f, id)
            assertEquals(Kit.byId(id) != null, v.role == Role.DRUMS, id)
        }
        val bank = SoundBank({ error("não deveria abrir $it") })
        val song = Song(
            id = "sonda", title = "Sonda", lengthTicks = Song.PPQ * 4,
            tracks = listOf(
                Track(Role.MELODY, "supersaw", listOf(Note(0, 900, 69, 60))),
                Track(Role.DRUMS, Kit.TR909.id, listOf(Note(0, 60, 36, 127), Note(0, 60, 42, 127))),
            ),
        )
        bank.prepare(song)
        AudioEngine(bank).use { engine ->
            assertTrue(engine.song.load(song))
            engine.song.play()
            val probe = SoundProbe(engine)
            engine.render(2400)
            val f = probe.update(engine.frames, 0.05f)
            val voices = f.voices.take(f.voiceCount)
            assertEquals(1f, voices.single { it.role != Role.DRUMS }.saw)
            val drums = voices.filter { it.role == Role.DRUMS }.sortedBy { it.hz }
            assertEquals(listOf(0f, 1f), drums.map { it.noise }, "bumbo tem altura e chimbal não: ${drums.map { it.hz }}")
            assertEquals(69.0, f.leadMidi, 0.6, "a bateria não pode dar a cor da tela")
        }
    }

    @Test
    fun `todo efeito aparece uma vez e nasce de um jeito so`() {
        assertEquals(EffectId.entries, Effects.all.map { it.id })
        for (entry in Effects.all) {
            assertTrue((entry.gl == null) != (entry.shader == null), "${entry.id}")
            assertTrue(entry.areas.isNotEmpty())
            if (Effects.isShader(entry.id)) assertEquals(entry.id, Effects.createShader(entry.id).id) else Effects.createGl(entry.id)
        }
        assertEquals(listOf(EffectId.PLATE, EffectId.SCOPE, EffectId.WATER, EffectId.SPEAKER), Effects.forArea(StageArea.FREQUENCY))
        assertTrue(abs(StageTheme.DARK.plateColor.g - LinearColor.fromArgb(StageTheme.DARK.plate).g) < 1e-6)
    }
}
