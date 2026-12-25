package app.ressoa.feature.speaker

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.CurvePoint
import app.ressoa.data.Speaker
import app.ressoa.engine.EventKind
import app.ressoa.engine.EventReader
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.shots.connectSpeaker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SpeakerStateTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var rig: SpeakerRig? = null

    private fun open(name: String? = "JBL Flip 7", sensor: PlannedSensor = PlannedSensor()): SpeakerRig {
        rig?.close()
        connectSpeaker(app, name)
        return SpeakerRig(app, sensor).also { rig = it }
    }

    @After
    fun fecha() {
        rig?.close()
    }

    private val SpeakerRig.stored: Speaker? get() = runBlocking { data.speakers.get(hub.route.value.key) }

    /** Primeira amostra que não é silêncio. */
    private fun FloatArray.start() = indexOfFirst { it != 0f }

    /** A maior amostra entre [from] e [to] segundos depois do começo do som. */
    private fun FloatArray.peak(from: Double, to: Double): Float {
        val zero = start()
        var top = 0f
        for (i in zero + (from * 48_000).toInt() until zero + (to * 48_000).toInt()) top = max(top, abs(this[i]))
        return top
    }

    /** A varredura inteira, como sai do motor. */
    private fun sweepSound(name: String = "JBL Flip 7"): FloatArray {
        val rig = open(name)
        rig.state.toggleMeasuring()
        rig.pass(SweepPlan().total + 2)
        return rig.heard
    }

    /** Mede uma caixinha simulada, que treme com o som que o motor tocou de verdade. */
    private fun measure(box: ShakyBox, name: String = "JBL Flip 7"): SpeakerRig {
        val sound = sweepSound(name)
        val from = sound.start()
        val few = FloatArray((sound.size - from) / 10) { sound[from + it * 10] }
        val track = box.feel(few, 4_800)
        val rig = open(name)
        rig.state.toggleMeasuring()
        rig.pass(0.4, until = { rig.heard.any { it != 0f } })
        // O som começa no mesmo ponto das duas vezes, e chega ao ouvido com o atraso da saída.
        val at = (from + LateOutput.LATE) * 1_000_000_000L / 48_000
        rig.heard.start().let { if (it >= 0) assertEquals(from, it) }
        rig.pass(SweepPlan().total + 2.5, at to track)
        rig.waitFor("a medida terminar") { !rig.state.measuring }
        return rig
    }

    @Test
    fun `o motor toca a varredura do plano, com rampa, volume e protecao certos, sem saltos`() {
        val sound = sweepSound()
        val zero = sound.start()
        val plan = SweepPlan()
        // O tempo entre duas subidas por zero diz a frequência: ela tem que ser a do plano em toda a ida e a volta.
        var last = -1.0
        var checked = 0
        for (i in zero + 48_000 until zero + ((plan.total - 1) * 48_000).toInt()) {
            if (!(sound[i] <= 0 && sound[i + 1] > 0)) continue
            val at = (i - zero + sound[i] / (sound[i] - sound[i + 1]).toDouble()) / 48_000
            if (last > 0) {
                val middle = (at + last) / 2
                assertEquals(plan.hz(middle), 1 / (at - last), plan.hz(middle) * 0.01, "aos $middle s")
                checked++
            }
            last = at
        }
        assertTrue(checked > 3_000, "$checked voltas conferidas")
        // Rampa: quase nada no começo, e o volume cheio só depois de quatro segundos.
        assertTrue(sound.peak(0.0, 0.3) < 0.01f)
        val full = sound.peak(10.0, 28.0)
        assertTrue(sound.peak(0.0, 2.0) < 0.2f * full)
        assertTrue(full in 0.1f..1f, "$full")
        // Proteção: a Flip 7 alcança 60 Hz, e abaixo de 69 Hz o volume cai com o quadrado da frequência.
        for (at in listOf(plan.total - 6, plan.total - 4)) {
            assertEquals((plan.hz(at) / 69).let { it * it }.toFloat(), sound.peak(at - 0.05, at + 0.05) / full, 0.05f, "aos $at s")
        }
        // Nenhum salto: a onda mais rápida da varredura não anda mais que isto entre duas amostras.
        val step = full * (2 * PI * plan.toHz / 48_000).toFloat() * 1.15f
        for (i in 1 until sound.size) assertTrue(abs(sound[i] - sound[i - 1]) <= step, "salto na amostra $i")
        // Acaba na segunda descida, em silêncio.
        assertTrue(sound.peak(plan.total - 0.1, plan.total) > 0f)
        assertTrue((zero + ((plan.total + 0.4) * 48_000).toInt() until sound.size).all { sound[it] == 0f })
    }

    @Test
    fun `caixinha que ninguem conhece ouve a varredura mais baixa, e com a protecao de uma comum`() {
        // A Flip 7 alcança 60 Hz, como a maioria: a desconhecida tem que perder força nos mesmos graves que ela.
        val known = sweepSound()
        val unknown = sweepSound("Caixa da Ana")
        val end = SweepPlan().total
        for ((from, to) in listOf(10.0 to 28.0, end - 6.05 to end - 5.95, end - 4.05 to end - 3.95)) {
            assertEquals(0.5f, unknown.peak(from, to) / known.peak(from, to), 0.03f, "aos $from s")
        }
    }

    @Test
    fun `sem medida, o treme-caixa comeca no grave que a caixinha deve alcancar`() {
        for ((name, hz) in listOf("JBL Go 4" to 90.0, "JBL Flip 7" to 60.0, "JBL Xtreme 4" to 60.0, "Caixa da Ana" to 60.0)) {
            assertEquals(hz, open(name).state.shakeHz(null), name)
        }
    }

    @Test
    fun `mede de ponta a ponta e guarda o ponto da caixinha`() {
        val rig = measure(ShakyBox(listOf(Resonance(74.0, 5.0)), push = 3.0, late = 0.1))
        assertEquals(Outcome.FOUND, rig.state.outcome)
        rig.waitFor("o ponto ser guardado") { rig.stored?.shakeHz != null }
        val saved = assertNotNull(rig.stored)
        assertEquals(74.0, saved.shakeHz!!.toDouble(), 2.0)
        assertEquals("JBL Flip 7", saved.name)
        assertEquals(Tremor.POINTS, saved.curve.size)
        assertNull(saved.bassLimitHz, "o grave da Flip 7 já vem do catálogo")
        assertFalse(rig.sensor.listening)
        assertFalse(rig.state.sounding.value)
    }

    @Test
    fun `caixinha desconhecida ganha tambem o grave medido`() {
        val rig = measure(ShakyBox(listOf(Resonance(80.0, 2.0)), push = 3.0), "Caixa da Ana")
        rig.waitFor("o ponto ser guardado") { rig.stored?.shakeHz != null }
        val low = assertNotNull(rig.stored?.bassLimitHz)
        assertTrue(low in 40f..64f, "$low")
        assertEquals(ReachSource.MEASURED, rig.state.reachSource(rig.stored, announced = false))
        rig.waitFor("a proteção usar o grave medido") { abs((rig.hub.route.value.lowHz ?: 0.0) - low) < 0.01 }
    }

    @Test
    fun `sem tremor a medida e recusada e nada e guardado`() {
        val rig = measure(ShakyBox(listOf(Resonance(74.0, 5.0)), push = 0.0))
        assertEquals(Outcome.WEAK, rig.state.outcome)
        assertNull(rig.stored)
    }

    @Test
    fun `e aqui guarda a frequencia ouvida um instante antes do toque`() {
        val rig = open(sensor = PlannedSensor(available = false))
        rig.state.toggleMeasuring()
        rig.pass(10.0)
        val heard = rig.state.elapsed
        rig.state.markHere()
        rig.waitFor("o ponto ser guardado") { rig.stored != null }
        assertEquals(SweepPlan().hz(heard - 0.35), rig.stored!!.shakeHz!!.toDouble(), 0.06)
        assertEquals(Outcome.BY_HAND, rig.state.outcome)
        rig.pass(0.3)
        assertEquals(0f, rig.heard.last())
    }

    @Test
    fun `sair da tela para o som e o sensor e devolve o som da pessoa`() {
        val rig = open()
        val mine = ToneSettings(listOf(ToneVoice(hz = 440.0)))
        rig.hub.engine.setTone(mine)
        rig.state.toggleMeasuring()
        rig.pass(6.0)
        assertTrue(rig.sensor.listening)
        assertTrue(rig.state.sounding.value)
        rig.state.leave()
        assertFalse(rig.sensor.listening)
        assertFalse(rig.state.measuring)
        rig.pass(0.4)
        assertEquals(0f, rig.heard.last())
        assertEquals(mine, rig.hub.engine.tone.value)
        // O botão de tocar da caixinha não acorda um som desta tela depois que ela fechou, e os controles de fora já nem o mostram.
        assertNull(rig.hub.current.value?.now?.value)
        rig.hub.current.value?.let(rig.hub::play)
        rig.pass(0.5)
        assertEquals(0f, rig.heard.last())
        assertFalse(rig.state.sounding.value)
    }

    @Test
    fun `mexer na frequencia enquanto o som se apaga ainda devolve o som da pessoa`() {
        val rig = open()
        val mine = ToneSettings(listOf(ToneVoice(hz = 440.0)))
        rig.hub.engine.setTone(mine)
        rig.state.open(SpeakerTab.SHAKE)
        rig.state.toggleShake()
        rig.pass(2.0)
        rig.state.toggleShake()
        rig.state.stepShake(1.0)
        rig.pass(1.0)
        assertEquals(mine, rig.hub.engine.tone.value)
    }

    @Test
    fun `som interrompido no meio encerra a medida`() {
        val rig = open()
        rig.state.toggleMeasuring()
        rig.pass(5.0)
        rig.hub.pause(rig.hub.current.value!!)
        // A leitura parcial em andamento é feita em outra thread, e a medida só acaba depois dela.
        rig.waitFor("a medida acabar") {
            rig.pass(0.02)
            rig.state.outcome != null
        }
        assertEquals(Outcome.INTERRUPTED, rig.state.outcome)
        assertFalse(rig.sensor.listening)
        assertNull(rig.stored)
    }

    @Test
    fun `medir duas vezes seguidas comeca sempre do silencio`() {
        val rig = open()
        rig.state.toggleMeasuring()
        rig.pass(12.0)
        rig.state.toggleMeasuring()
        rig.state.toggleMeasuring()
        rig.pass(0.4)
        val before = rig.heard.size
        rig.pass(0.1)
        val soon = rig.heard.drop(before).maxOf { abs(it) }
        assertTrue(soon < 0.02f, "$soon")
        rig.pass(5.0)
        assertTrue(rig.state.measuring)
        assertTrue(rig.state.elapsed in 4.5..5.5, "${rig.state.elapsed}")
    }

    @Test
    fun `treme-caixa toca o ponto, afina de 0,1 em 0,1 e guarda quando a pessoa quer`() {
        val rig = open()
        runBlocking { rig.data.speakers.save(Speaker(rig.hub.route.value.key, "Minha Flip", shakeHz = 74f)) }
        rig.waitFor("a guardada aparecer") { rig.state.here.value != null }
        rig.state.open(SpeakerTab.SHAKE)
        rig.state.toggleShake()
        rig.pass(2.0)
        assertEquals(74.0, rig.hub.engine.toneHz, 0.01)
        assertFalse(rig.state.isOffTheSpot(rig.state.here.value))
        rig.state.stepShake(0.1)
        rig.pass(0.5)
        assertEquals(74.1, rig.hub.engine.toneHz, 0.01)
        assertTrue(rig.state.isOffTheSpot(rig.state.here.value))
        assertEquals(74f, rig.stored?.shakeHz)
        rig.state.keepSpot()
        rig.waitFor("o ponto novo ser guardado") { rig.state.here.value?.shakeHz == 74.1f }
        assertEquals("Minha Flip", rig.state.here.value?.name)
        rig.state.open(SpeakerTab.GUARD)
        rig.pass(0.4)
        assertEquals(0f, rig.heard.last())
    }

    @Test
    fun `desligar a protecao pede confirmacao`() {
        val rig = open()
        rig.state.setProtection(false)
        assertTrue(rig.state.askingToUnprotect)
        rig.pass(0.2)
        assertTrue(rig.state.settings.value.speakerProtection)
        rig.state.answerUnprotect(false)
        rig.pass(0.2)
        assertTrue(rig.state.settings.value.speakerProtection)
        rig.state.setProtection(false)
        rig.state.answerUnprotect(true)
        rig.waitFor("a proteção desligar") { !rig.state.settings.value.speakerProtection }
        rig.state.setProtection(true)
        rig.waitFor("a proteção voltar") { rig.state.settings.value.speakerProtection }
        assertFalse(rig.state.askingToUnprotect)
    }

    @Test
    fun `o grave digitado vale mais que o do fabricante, e da para voltar`() {
        val rig = open()
        rig.state.setReach(80.0)
        rig.waitFor("o grave digitado valer") { rig.hub.route.value.lowHz == 80.0 }
        assertEquals(ReachSource.TYPED, rig.state.reachSource(rig.state.here.value, announced = true))
        rig.state.setReach(null)
        rig.waitFor("o do fabricante voltar") { rig.hub.route.value.lowHz == 60.0 }
        assertEquals(ReachSource.ANNOUNCED, rig.state.reachSource(rig.state.here.value, announced = true))
    }

    @Test
    fun `uma palma por segundo, e o relogio da tela bate com o som ouvido`() {
        val rig = open()
        rig.state.open(SpeakerTab.SYNC)
        rig.state.toggleClaps()
        rig.pass(6.0)
        rig.state.sinceClap(rig.nanos)
        val sound = rig.heard
        // Começo de cada palma no áudio: a primeira amostra alta depois de meio segundo de quase silêncio.
        val starts = ArrayList<Int>()
        for (i in sound.indices) if (abs(sound[i]) > 0.02f && (starts.isEmpty() || i - starts.last() > 36_000)) starts += i
        assertTrue(starts.size in 5..6, "$starts")
        // O chiado de uma palma não é igual ao da outra: a amostra alta varia um pouco, e a hora em que ela sai do motor, nada.
        starts.zipWithNext { a, b -> assertEquals(48_000.0, (b - a).toDouble(), 100.0) }
        val reader = EventReader()
        val claps = buildList {
            while (rig.hub.engine.events(reader) > 0) {
                for (i in 0 until reader.count) {
                    if (reader.type(i) == EventKind.NOTE_ON && reader.channel(i) == Claps.CHANNEL) add(reader.frames[i])
                }
            }
        }
        claps.zipWithNext { a, b -> assertEquals(48_000, b - a) }
        val since = rig.state.sinceClap(rig.nanos)
        val last = starts.last { it <= sound.size - LateOutput.LATE }
        assertEquals((sound.size - LateOutput.LATE - last) / 48_000f, since, 0.012f)
        rig.state.leave()
        rig.pass(1.5)
        assertFalse(rig.state.clapping)
        // A sala do kit ainda some aos poucos, muito abaixo do que se ouve: 80 dB a menos que o cheio.
        assertTrue((rig.heard.size - 4_800 until rig.heard.size).all { abs(rig.heard[it]) < 1e-4f })
    }

    /** Toca dez vezes, com cada palma ouvida [late] segundos depois do que o celular pensa, e devolve o ajuste guardado. */
    private fun blindTest(late: Double, scatter: Double, already: Int = 0): SpeakerRig {
        val rig = open()
        rig.state.open(SpeakerTab.SYNC)
        if (already != 0) rig.state.stepOffset(already)
        rig.state.startBlind()
        rig.pass(3.0)
        val random = Random(3)
        repeat(SpeakerState.BLIND_TAPS) {
            // A palma que sai do motor chega ao ouvido depois do atraso da saída e do que o celular não contou.
            val real = rig.state.sinceClap(rig.nanos) + rig.hub.output.syncOffset
            val wait = 1.0 - (real - late).mod(1.0) + scatter * (random.nextDouble() * 2 - 1)
            rig.pass(wait.mod(1.0).let { if (it < 0.3) it + 1 else it })
            rig.state.tapBlind(rig.nanos)
        }
        rig.pass(0.1)
        return rig
    }

    @Test
    fun `o teste cego acha o atraso dos toques e guarda`() {
        for ((late, already) in listOf(0.18 to 0, 0.0 to 0, 0.18 to 60)) {
            val rig = blindTest(late, 0.02, already)
            assertNull(rig.state.blindTaps)
            assertFalse(rig.state.blindFailed)
            rig.waitFor("o ajuste ser guardado") { rig.stored?.syncOffsetMs?.let { abs(it - late * 1000) < 25 } == true }
        }
    }

    @Test
    fun `toques ao acaso sao recusados`() {
        val rig = blindTest(0.1, 0.45)
        assertTrue(rig.state.blindFailed)
        assertNull(rig.stored)
    }

    @Test
    fun `atraso de toques com dois distraidos`() {
        assertEquals(0.12, delayFrom(listOf(0.10, 0.13, 0.12, 0.14, 0.11, 0.12, 0.55, 0.12, 0.12, -0.2))!!, 0.006)
        assertNull(delayFrom(listOf(0.1, 0.1)))
        assertNull(delayFrom(List(10) { it * 0.09 - 0.3 }))
    }

    @Test
    fun `renomear, esquecer e voltar atras`() {
        val rig = open()
        val points = listOf(CurvePoint(30f, 0f), CurvePoint(98f, 1f))
        val go = Speaker("bt:JBL Go 4", "JBL Go 4", shakeHz = 98f, curve = points, syncOffsetMs = 30)
        runBlocking { rig.data.speakers.save(go) }
        rig.waitFor("a guardada aparecer") { rig.state.saved.value.isNotEmpty() }
        rig.state.rename(go, "  Da cozinha ")
        rig.waitFor("o nome mudar") { rig.state.saved.value.single().name == "Da cozinha" }
        rig.state.rename(go, "   ")
        val kept = rig.state.saved.value.single()
        assertEquals("Da cozinha", kept.name)
        rig.state.forget(kept)
        rig.waitFor("ela sumir") { rig.state.saved.value.isEmpty() }
        rig.state.undoForget()
        rig.waitFor("ela voltar") { rig.state.saved.value == listOf(kept) }
        assertNull(rig.state.forgotten)
    }

    @Test
    fun `salvar de novo a esquecida tira o desfazer`() {
        val rig = open()
        val old = Speaker(rig.state.route.value.key, "JBL Flip 7", shakeHz = 73.4f)
        runBlocking { rig.data.speakers.save(old) }
        rig.waitFor("a guardada aparecer") { rig.state.saved.value.isNotEmpty() }
        rig.state.forget(old)
        rig.state.setReach(82.0)
        assertNull(rig.state.forgotten)
        rig.waitFor("a nova ficar no lugar") { rig.state.saved.value.singleOrNull()?.bassLimitHz == 82f }
        assertNull(rig.state.saved.value.single().shakeHz)
    }

    @Test
    fun `a conta da protecao na tela e a mesma do motor`() {
        val rig = open()
        rig.state.open(SpeakerTab.SHAKE)
        fun level(hz: Double): Float {
            rig.state.setShakeHz(hz)
            rig.pass(0.6)
            val before = rig.heard.size
            rig.pass(0.3)
            return (before until rig.heard.size).maxOf { abs(rig.heard[it]) }
        }
        rig.state.toggleShake()
        // Longe do teto da mesa: o limitador esconderia a diferença entre os volumes.
        rig.hub.engine.setToneLevel(0.4f)
        rig.pass(2.5)
        val full = level(120.0)
        for (hz in listOf(65.0, 50.0, 35.0)) assertEquals(guardGain(hz, rig.hub.route.value.guardHz), level(hz) / full, 0.03f, "$hz Hz")
        assertEquals(1f, guardGain(69.1, 69.0))
    }
}
