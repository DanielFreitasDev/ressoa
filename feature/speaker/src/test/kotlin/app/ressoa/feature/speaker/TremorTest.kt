package app.ressoa.feature.speaker

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TremorTest {
    private val sweep = SweepPlan()
    private val ideal = IdealSweep(sweep)

    private fun measure(box: ShakyBox, guard: Double = 0.0): TremorReport =
        Tremor.read(box.feel(ideal.sound(guard), IdealSweep.RATE), sweep) { ideal.drive(it, guard) }

    private fun found(hz: Double, report: TremorReport) {
        assertEquals(Finding.FOUND, report.finding, "em $hz Hz: ${report.curve.joinToString(" ") { "%.2f".format(it) }}")
        assertTrue(abs(report.peakHz - hz) <= 2.0, "achou ${report.peakHz} em vez de $hz")
    }

    @Test
    fun `a varredura vai e volta, e as voltas da onda sao a integral da frequencia`() {
        assertEquals(30.0, sweep.hz(0.0), 1e-9)
        assertEquals(sweep.toHz, sweep.hz(sweep.seconds), 1e-9)
        assertEquals(30.0, sweep.hz(sweep.total), 1e-9)
        for (at in listOf(3.0, 12.5, 19.9, 20.1, 33.0)) {
            assertEquals(sweep.hz(at), (sweep.cycles(at + 1e-4) - sweep.cycles(at - 1e-4)) / 2e-4, 0.01)
        }
    }

    @Test
    fun `acha o ponto em caixas de varios tamanhos`() {
        for ((i, hz) in listOf(45.0, 60.0, 72.4, 88.0).withIndex()) {
            for (q in listOf(1.5, 4.0, 9.0)) found(hz, measure(ShakyBox(listOf(Resonance(hz, q)), seed = i)))
        }
    }

    @Test
    fun `acha o ponto acima da metade da taxa do sensor, onde o tremor chega dobrado`() {
        for (hz in listOf(105.0, 120.0, 150.0)) found(hz, measure(ShakyBox(listOf(Resonance(hz, 5.0)))))
        // Com o filtro que muitos sensores têm, a curva cai com o agudo, e o pico ainda fica no lugar.
        found(120.0, measure(ShakyBox(listOf(Resonance(120.0, 6.0)), sensorCut = 100.0)))
    }

    @Test
    fun `acha o ponto ate os 200 Hz que a tela mostra`() {
        for (hz in listOf(170.0, 185.0, 190.0, 193.0)) for (q in listOf(4.0, 9.0)) found(hz, measure(ShakyBox(listOf(Resonance(hz, q)))))
        // Em volta da taxa do sensor a curva é emendada pelos vizinhos: o ponto sai menos exato, mas sai.
        for (hz in listOf(197.0, 200.0)) {
            val report = measure(ShakyBox(listOf(Resonance(hz, 5.0))))
            assertEquals(Finding.FOUND, report.finding, "em $hz Hz")
            assertEquals(hz, report.peakHz, 6.0)
        }
    }

    @Test
    fun `sensor irregular, com ruido forte e leituras perdidas`() {
        found(66.0, measure(ShakyBox(listOf(Resonance(66.0, 4.0)), jitter = 0.6, lost = 0.12, noise = 0.06, push = 0.5)))
        found(58.0, measure(ShakyBox(listOf(Resonance(58.0, 4.0)), rate = 104.0, jitter = 0.3)))
        found(58.0, measure(ShakyBox(listOf(Resonance(58.0, 4.0)), rate = 187.3)))
    }

    @Test
    fun `atraso do bluetooth que o celular nao conta`() {
        for (late in listOf(0.08, 0.21, 0.4)) found(64.0, measure(ShakyBox(listOf(Resonance(64.0, 7.0)), late = late)))
    }

    @Test
    fun `de duas ressonancias fica com a mais forte`() {
        found(62.0, measure(ShakyBox(listOf(Resonance(62.0, 6.0), Resonance(135.0, 8.0, 0.7)))))
        // A curva é de velocidade: em 140 Hz ela precisa de mais aceleração para mover a caixa o mesmo tanto.
        found(140.0, measure(ShakyBox(listOf(Resonance(62.0, 6.0, 0.25), Resonance(140.0, 8.0, 1.2)))))
    }

    @Test
    fun `a protecao baixa o volume do grave e o ponto nao sai do lugar`() =
        found(66.0, measure(ShakyBox(listOf(Resonance(66.0, 4.0))), guard = 103.5))

    @Test
    fun `um escorregao vira aviso e nao erro`() {
        assertFalse(measure(ShakyBox(listOf(Resonance(70.0, 5.0)))).bumped)
        // O segundo cai bem na hora em que a subida passa pelo pico: a descida salva a medida.
        for (at in listOf(6.0, 8.8, 27.0)) {
            val report = measure(ShakyBox(listOf(Resonance(70.0, 5.0)), slips = listOf(at)))
            found(70.0, report)
            assertTrue(report.bumped, "escorregou aos $at s")
        }
    }

    @Test
    fun `celular que nao para quieto e recusado`() =
        assertEquals(Finding.MOVED, measure(ShakyBox(listOf(Resonance(70.0, 5.0)), slips = List(24) { 1.0 + it * 1.6 })).finding)

    @Test
    fun `sem tremor que passe do ruido nao ha ponto`() {
        repeat(6) { seed -> assertEquals(Finding.WEAK, measure(ShakyBox(listOf(Resonance(70.0, 5.0)), push = 0.0, seed = seed)).finding) }
        assertEquals(Finding.WEAK, measure(ShakyBox(listOf(Resonance(70.0, 5.0)), push = 0.004)).finding)
        val nothing = TremorTrack(DoubleArray(0), FloatArray(0), FloatArray(0), FloatArray(0))
        assertEquals(Finding.WEAK, Tremor.read(nothing, sweep) { 1f }.finding)
    }

    @Test
    fun `curva sem pico dentro da faixa e recusada`() {
        assertEquals(Finding.UNCLEAR, measure(ShakyBox(listOf(Resonance(18.0, 3.0)))).finding)
        assertEquals(Finding.UNCLEAR, measure(ShakyBox(listOf(Resonance(330.0, 3.0)))).finding)
    }

    @Test
    fun `subida e descida que nao batem sao recusadas`() {
        // Alguém trocou o celular de lugar no meio, com cuidado, e a caixa passou a tremer em outro ponto.
        val a = ShakyBox(listOf(Resonance(55.0, 6.0))).feel(ideal.sound(), IdealSweep.RATE)
        val b = ShakyBox(listOf(Resonance(90.0, 6.0))).feel(ideal.sound(), IdealSweep.RATE)
        val half = a.time.indexOfFirst { it > sweep.seconds }
        val rest = b.time.indexOfFirst { it > sweep.seconds }
        fun mix(x: FloatArray, y: FloatArray) = x.copyOfRange(0, half) + y.copyOfRange(rest, y.size)
        val track = TremorTrack(a.time.copyOfRange(0, half) + b.time.copyOfRange(rest, b.size), mix(a.x, b.x), mix(a.y, b.y), mix(a.z, b.z))
        assertEquals(Finding.DISAGREE, Tremor.read(track, sweep) { ideal.drive(it) }.finding)
    }

    @Test
    fun `no meio da subida a curva ja mostra o que passou`() {
        val whole = ShakyBox(listOf(Resonance(50.0, 5.0))).feel(ideal.sound(), IdealSweep.RATE)
        val half = whole.time.indexOfFirst { it > 11 }
        val part = TremorTrack(whole.time.copyOf(half), whole.x.copyOf(half), whole.y.copyOf(half), whole.z.copyOf(half))
        val report = Tremor.read(part, sweep) { ideal.drive(it) }
        assertEquals(50.0, Tremor.hz(report.curve.indices.maxBy { report.curve[it] }), 3.0)
    }

    @Test
    fun `estima ate onde vai o grave`() {
        val reach = assertNotNull(measure(ShakyBox(listOf(Resonance(80.0, 2.0)))).reachHz)
        // Abaixo da ressonância a força cai 12 dB por oitava: os 10 dB ficam perto de 0,6 vezes ela.
        assertTrue(reach in 40.0..62.0, "$reach")
    }
}
