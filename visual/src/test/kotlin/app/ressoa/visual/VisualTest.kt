package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.theory.Pitch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VisualTest {
    @Test
    fun `a transformada mede amplitude 1 em um seno de amplitude 1`() {
        val n = 4096
        val fft = RealFft(n)
        for (bin in listOf(5, 100, 777, 2000)) {
            val input = FloatArray(n) { (sin(2 * PI * bin * it / n) * (0.5 - 0.5 * cos(2 * PI * it / n))).toFloat() }
            val out = FloatArray(n / 2)
            fft.magnitudes(input, out)
            assertEquals(1f, out[bin], 0.002f)
            assertTrue(out[(bin + 40) % (n / 2)] < 1e-4f)
        }
    }

    @Test
    fun `cada nota tem a sua cor e a oitava so muda a luz`() {
        for (theme in StageTheme.entries) {
            val octave = (60 until 72).map { theme.note(it.toDouble()) }
            assertEquals(12, octave.toSet().size)
            octave.forEach { c -> listOf(c.r, c.g, c.b).forEach { assertTrue(it in 0f..1f, "$theme $c fora da tela") } }
        }
    }

    @Test
    fun `a sonda ve a nota que o motor esta tocando`() = AudioEngine().use { engine ->
        engine.setTone(ToneSettings(listOf(ToneVoice(hz = 60.0))))
        engine.playTone(true)
        val probe = SoundProbe(engine)
        repeat(60) { engine.render(800); probe.update(engine.frames, 1f / 60) }
        val f = probe.frame
        assertTrue(f.playing)
        assertEquals(1, f.voiceCount)
        assertEquals(60.0, f.voices[0].hz, 1e-3)
        assertEquals("Si1, −49 cents", Pitch.nearest(f.voices[0].hz).label())
        val loudest = f.bands.indices.maxBy { f.bands[it] }
        assertTrue(abs(SoundProbe.bandHz(loudest) - 60.0) < 20, "faixa mais forte começa em ${SoundProbe.bandHz(loudest)} Hz")
        engine.playTone(false)
        repeat(60) { engine.render(800); probe.update(engine.frames, 1f / 60) }
        assertTrue(!f.playing, "com o som desligado nada pode continuar dançando")
    }

    @Test
    fun `quanto mais agudo mais linhas tem a placa`() {
        val lines = listOf(30.0, 60.0, 250.0, 1000.0, 4000.0, 16_000.0).map { hz ->
            val modes = PlateModes()
            val frame = sounding(hz)
            repeat(300) { modes.update(frame) }
            assertTrue(modes.count in 1..PlateModes.SELECTED, "$hz Hz ativou ${modes.count} modos")
            crossings(modes)
        }
        lines.zipWithNext().forEach { (a, b) -> assertTrue(b > a, "linhas por frequência: $lines") }
    }

    private fun sounding(hz: Double) = SoundFrame().apply {
        playing = true
        voiceCount = 1
        level = 0.8f
        voices[0].apply { this.hz = hz; level = 0.8f; sine = 1f }
        delta = 1f / 60
    }

    @Test
    fun `a placa abre com a figura da ultima vez e depois fica com a ultima que soou`() {
        val modes = PlateModes()
        val silence = SoundFrame().apply { delta = 1f / 60; idleHz = 0.0 }
        repeat(3) { modes.update(silence) }
        assertTrue(modes.blank, "a frequência ainda não foi lida: não há figura para mostrar")

        silence.idleHz = 1000.0
        modes.update(silence)
        assertTrue(modes.changedAtRest && !modes.blank)
        val opening = crossings(modes)
        modes.update(silence)
        assertFalse(modes.changedAtRest, "a figura só muda uma vez")

        val heard = sounding(1000.0)
        repeat(300) { modes.update(heard) }
        assertEquals(opening, crossings(modes), "a figura de abertura é a mesma que o som desenha")

        silence.idleHz = 60.0
        repeat(60) { modes.update(silence) }
        assertFalse(modes.changedAtRest)
        assertEquals(opening, crossings(modes), "girar a roda em silêncio não mexe na areia")
    }

    /** Conta quantas linhas paradas uma volta em diagonal pela placa atravessa. */
    private fun crossings(modes: PlateModes): Int {
        var n = 0
        var before = 0.0
        for (i in 0..4000) {
            val t = i / 4000.0
            val x = -0.83 + 1.71 * t
            val y = -0.61 + 1.37 * t
            val u = modes.displacement(x, y)
            if (i > 0 && before * u < 0) n++
            before = u
        }
        return n
    }
}
