package app.ressoa.feature.play

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.LoudnessMeter
import app.ressoa.theory.Pitch
import app.ressoa.visual.StageTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** O som de Brincar, medido no motor de verdade. */
@RunWith(RobolectricTestRunner::class)
class PlaySoundTest {
    /** Dez dedos batendo juntos, cada um andando na sua faixa da tela, por [seconds]. */
    private fun Rig.tenFingers(seconds: Float): FloatArray {
        val top = state.arc.bottom + 10
        val dice = Dice(9)
        for (f in 0 until FINGERS) state.down(f.toLong(), width * (f % 5 + 0.5f) / 5, top + (height - top) * (0.25f + 0.5f * (f / 5)))
        var beat = 0
        return run(seconds) { t ->
            if (t * 4 < beat) return@run
            val f = beat++ % FINGERS
            state.up(f.toLong())
            state.down(f.toLong(), width * dice.between(0.05f, 0.95f), top + (height - top) * dice.between(0.05f, 0.98f))
            for (other in 0 until FINGERS) if (other != f && other % 2 == 0) {
                state.move(other.toLong(), width * dice.between(0.05f, 0.95f), top + (height - top) * dice.between(0.05f, 0.98f))
            }
        }
    }

    @Test
    fun `dez dedos soam juntos e nenhum passa do teto de volume`() {
        val report = StringBuilder()
        var worst = 0f
        for (place in Place.entries) {
            val rig = Rig()
            rig.open(place)
            rig.run(1.5f)
            rig.tap(rig.width * 0.45f, 560f)
            val alone = rig.run(0.8f).maxOf(::abs)
            val peak = rig.tenFingers(4f).maxOf(::abs)
            report.append("$place: um toque ${"%.3f".format(alone)}, dez dedos ${"%.3f".format(peak)}\n")
            worst = maxOf(worst, peak)
            assertTrue("$place não soou", peak > 0.03f)
        }
        println(report)
        assertTrue("passou do teto de $CAP:\n$report", worst <= CAP)
    }

    /** O volume que o ouvido percebe em um toque de dois décimos, em LUFS: a janela de 0,4 s mais forte dos segundos seguintes. */
    private fun Rig.loudness(x: Float, y: Float): Float {
        val meter = LoudnessMeter()
        state.down(99, x, y)
        var loudest = -100f
        for (tenth in 0 until 16) {
            if (tenth == 2) state.up(99)
            val sound = run(0.1f)
            meter.add(sound, 0, sound.size / 2)
            loudest = maxOf(loudest, meter.read().momentary)
        }
        return loudest
    }

    @Test
    fun `trocar de cena nao muda o volume de um toque`() {
        val levels = Place.entries.associateWith { place ->
            val rig = Rig()
            rig.open(place)
            rig.run(2f)
            val top = rig.state.arc.bottom + 10
            val spots = rig.state.world.spots.map { it.x to it.y }
            val places = spots.ifEmpty {
                List(8) { rig.width * (0.12f + 0.76f * (it * 0.37f % 1f)) to top + (rig.height - top) * (0.08f + 0.12f * it) }
            }
            places.map { (x, y) -> rig.loudness(x, y).also { rig.run(1.5f) } }.sorted()
        }
        val report = levels.entries.joinToString("\n") { (place, all) ->
            "$place: mediana ${"%.1f".format(all[all.size / 2])}, de ${"%.1f".format(all.first())} a ${"%.1f".format(all.last())} LUFS"
        }
        println(report)
        val middles = levels.values.map { it[it.size / 2] }
        assertTrue(report, middles.max() - middles.min() <= 4)
        assertTrue(report, levels.values.all { it.last() - it.first() <= 8 })
    }

    @Test
    fun `brincar por muito tempo nao abaixa o som`() {
        for (place in listOf(Place.FIREWORKS, Place.SEA, Place.SPACE, Place.ANIMALS, Place.BUBBLES, Place.DRUMS)) {
            val rig = Rig()
            rig.open(place)
            rig.run(2.5f)
            val first = rig.loudness(rig.width * 0.45f, 560f)
            val dice = Dice(4)
            repeat(40) { rig.tap(rig.width * dice.between(0.1f, 0.9f), dice.between(260f, 800f)) }
            rig.run(4f)
            val last = rig.loudness(rig.width * 0.45f, 560f)
            // O mesmo lugar pode escolher outro bicho, outra forma ou outra estrela; o que não pode é ir sumindo.
            assertTrue("$place foi de $first para $last LUFS", last > first - 6)
        }
    }

    @Test
    fun `solto o dedo, o som termina`() {
        for (place in Place.entries) {
            val rig = Rig()
            rig.open(place)
            rig.tenFingers(3f)
            for (f in 0 until FINGERS) rig.state.up(f.toLong())
            var seconds = 0
            while (!rig.engine.idle && seconds++ < 30) rig.run(1f)
            println("$place sossegou em $seconds s")
            assertTrue("$place deixou som preso", rig.engine.idle)
        }
    }

    @Test
    fun `girar com dez dedos na tela nao deixa nota presa`() {
        for (place in Place.entries) {
            val rig = Rig()
            rig.open(place)
            for (f in 0 until FINGERS) rig.state.down(f.toLong(), 20f + 36 * f, rig.state.arc.bottom + 60 + 58 * f)
            rig.run(0.6f)
            rig.state.resize(832f, 384f, 1f, 0f, 0f, 0f, StageTheme.DARK, reduced = false)
            for (f in 0 until FINGERS) rig.state.up(f.toLong())
            var seconds = 0
            while (!rig.engine.idle && seconds++ < 30) rig.run(1f)
            assertTrue("$place deixou nota presa", rig.engine.idle)
        }
    }

    @Test
    fun `durante uma ligacao nada novo soa, e depois volta`() {
        val audio = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(AudioManager::class.java))
        for (place in Place.entries) {
            audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            val rig = Rig()
            rig.open(place)
            rig.run(1.2f)
            rig.tap(190f, 500f)
            val focus = checkNotNull(audio.lastAudioFocusRequest?.listener)
            focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
            audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
            var seconds = 0
            while (!rig.engine.idle && seconds++ < 20) rig.run(1f)
            rig.tap(190f, 500f)
            assertEquals("$place soou na ligação", 0f, rig.run(1f).maxOf(::abs), 1e-5f)
            audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            focus.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
            // Nos jogos, um toque durante a vez da mão é ignorado: basta que um deles soe.
            var loudest = 0f
            repeat(12) {
                rig.tap(190f, 500f)
                loudest = maxOf(loudest, rig.run(0.4f).maxOf(::abs))
            }
            assertTrue("$place não voltou a soar", loudest > 0.02f)
        }
    }

    @Test
    fun `acima de 8 kHz sobra menos de 50 dB em todas as cenas e jogos`() {
        val report = StringBuilder()
        var worst = -200.0
        for (place in Place.entries) {
            val rig = Rig()
            rig.open(place)
            val ratio = treble(rig.tenFingers(4f))
            report.append("$place ${"%.1f".format(ratio)} dB\n")
            worst = maxOf(worst, ratio)
        }
        println(report)
        assertTrue("agudo demais:\n$report", worst <= -50)
    }

    @Test
    fun `cada bicho sozinho tambem fica sem agudo`() {
        val rig = Rig()
        rig.open(Place.ANIMALS)
        rig.run(1.5f)
        val report = rig.state.world.spots.map { spot ->
            rig.state.tap(spot)
            val sound = rig.run(2f)
            Triple(rig.state.glowNote, treble(sound), sound.maxOf(::abs))
        }
        val text = report.joinToString { "nota ${it.first}: ${"%.1f".format(it.second)} dB, pico ${"%.3f".format(it.third)}" }
        println(text)
        assertTrue(text, report.maxOf { it.second } <= -50)
    }

    @Test
    fun `sair com dez dedos na tela nao deixa som preso`() {
        for (place in Place.entries) {
            val rig = Rig()
            rig.open(place)
            for (f in 0 until FINGERS) rig.state.down(f.toLong(), 20f + 36 * f, rig.state.arc.bottom + 60 + 58 * f)
            rig.run(0.7f)
            rig.state.close()
            val tail = rig.run(9f)
            val end = tail.copyOfRange(tail.size - Rig.RATE, tail.size).maxOf(::abs)
            assertTrue("$place ainda soa: $end", end < 1e-4f)
            assertTrue("$place deixou voz viva", rig.engine.idle)
            // O som some devagar: em nenhum momento volta a ser mais forte do que era.
            val first = tail.copyOfRange(0, Rig.RATE / 5).maxOf(::abs)
            val later = tail.copyOfRange(Rig.RATE * 2 * 6 / 10, tail.size).maxOf(::abs)
            assertTrue("$place voltou a subir na saída: $first e $later", later <= first)
        }
    }

    @Test
    fun `todas as notas sao da escala da cena`() {
        for (place in Place.entries) {
            val rig = Rig()
            rig.open(place)
            rig.tenFingers(4f)
            val scale = rig.state.world.voices.scale
            assertTrue("$place não tocou", rig.notes.size > 5)
            for ((pitch, _) in rig.notes) {
                assertEquals("$place tocou fora da nota: $pitch", Math.round(pitch).toFloat(), pitch, 1e-3f)
                assertTrue("$place saiu da escala: $pitch", scale.contains(Math.round(pitch)))
            }
        }
    }

    @Test
    fun `os bichos falam em notas da escala`() {
        val rig = Rig()
        rig.open(Place.ANIMALS)
        val scale = rig.state.world.voices.scale
        for (spot in rig.state.world.spots) repeat(6) {
            rig.state.tap(spot)
            rig.run(0.05f)
            val midi = rig.state.glowNote
            assertTrue("$midi fora da escala", scale.contains(midi))
            assertTrue("$midi não existe", Pitch.midiToHz(midi) > 20)
        }
    }

    @Test
    fun `parado, o motor descansa`() {
        for (place in Place.entries) {
            val rig = Rig()
            rig.open(place)
            // Os jogos lembram a criança algumas vezes antes de descansar.
            var seconds = 0
            while (rig.state.step(1f / 60) && seconds++ < 80) rig.run(1f)
            assertFalse("$place continua pedindo quadros depois de $seconds s", rig.state.step(1f / 60))
        }
    }

    /** Energia acima de 8 kHz sobre a de baixo, em dB, pela média dos espectros de janelas de Hann. */
    private fun treble(stereo: FloatArray): Double {
        val n = 4_096
        val mono = DoubleArray(stereo.size / 2) { (stereo[it * 2] + stereo[it * 2 + 1]) / 2.0 }
        var low = 0.0
        var high = 0.0
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        for (start in 0..mono.size - n step n / 2) {
            for (i in 0 until n) {
                re[i] = mono[start + i] * (0.5 - 0.5 * cos(2 * PI * i / n))
                im[i] = 0.0
            }
            fft(re, im)
            for (k in 1 until n / 2) {
                val power = re[k] * re[k] + im[k] * im[k]
                if (k * Rig.RATE / n >= 8_000) high += power else low += power
            }
        }
        return 10 * log10((high + 1e-30) / (low + 1e-30))
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var size = 2
        while (size <= n) {
            for (k in 0 until size / 2) {
                val c = cos(-2 * PI * k / size)
                val s = sin(-2 * PI * k / size)
                var i = k
                while (i < n) {
                    val o = i + size / 2
                    val r = re[o] * c - im[o] * s
                    val m = re[o] * s + im[o] * c
                    re[o] = re[i] - r
                    im[o] = im[i] - m
                    re[i] += r
                    im[i] += m
                    i += size
                }
            }
            size *= 2
        }
    }

    private companion object {
        /** O valor de fábrica de "Volume máximo de Brincar". */
        const val CAP = 0.5f
    }
}
