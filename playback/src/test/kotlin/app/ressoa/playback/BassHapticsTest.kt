package app.ressoa.playback

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.SoundBank
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.shots.MuteOutput
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class BassHapticsTest {
    private class Hand : Shaker {
        val thumps = ArrayList<Pair<Double, Float>>()
        val hums = ArrayList<Pair<Double, Float>>()
        var stops = 0
        var now = 0.0
        val hz = ArrayList<Float>()

        override fun thump(level: Float, hz: Float) {
            thumps += now to level
        }

        override fun hum(level: Float, hz: Float) {
            hums += now to level
            this.hz += hz
        }

        override fun stop() {
            stops++
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    private val hub = SoundHub(
        ApplicationProvider.getApplicationContext<Application>(), scope, SoundBank({ error("sem gravações") }), ::MuteOutput,
    )
    private val hand = Hand()
    private val haptics = BassHaptics(hub, scope, hand)

    @After
    fun fecha() {
        scope.cancel()
        hub.engine.close()
    }

    /** Deixa passar [seconds] de som e devolve a mão, que anota a hora de cada vibração. */
    private fun feel(seconds: Double) = hand.also {
        repeat((seconds / 0.008).toInt()) {
            hub.engine.render(384)
            hand.now += 0.008
            haptics.step(0, 0.008f)
        }
    }

    private fun tone(hz: Double) {
        hub.engine.setTone(ToneSettings(listOf(ToneVoice(hz = hz, gain = 0.8f))))
        hub.engine.playTone(true)
    }

    @Test
    fun `cada bumbo da uma batida na mao`() {
        val beat = Song.PPQ
        hub.engine.song.load(
            Song(
                "bumbo", "Bumbo", tempos = listOf(TempoMark(0, 120.0)), lengthTicks = 16 * beat,
                tracks = listOf(
                    Track(Role.DRUMS, "kit-909", List(16) { Note(it * beat, 60, 36, 110) } + List(32) { Note(it * beat / 2, 60, 42, 90) }),
                    Track(Role.MELODY, "lead-soft", List(16) { Note(it * beat, 300, 72, 90) }),
                ),
            ),
        )
        hub.engine.song.play()
        feel(7.9)
        assertEquals(16, hand.thumps.size, "batidas em ${hand.thumps}")
        hand.thumps.forEachIndexed { i, (at, level) ->
            assertEquals(i * 0.5, at, 0.04, "bumbo $i")
            assertTrue(level > 0.4f, "bumbo $i com força $level")
        }
    }

    @Test
    fun `uma onda de 60 hertz treme sem parar, na frequencia dela`() {
        tone(60.0)
        feel(5.0)
        assertEquals(1, hand.thumps.size)
        assertTrue(hand.hums.size in 3..6, "${hand.hums.size} vibrações em 5 s: cada troca deixa um vão que a mão sente")
        hand.hums.zipWithNext { a, b -> assertTrue(b.first - a.first < Shaker.HUM_MILLIS / 1000.0 + 0.1, "o tremor se apagou no meio") }
        assertEquals(60f, hand.hz.last(), 1.5f)
        hub.engine.playTone(false)
        feel(0.5)
        assertEquals(1, hand.stops)
        assertTrue(hand.hums.last().first < 5.1)
    }

    @Test
    fun `som sem grave nao faz o celular vibrar`() {
        tone(440.0)
        feel(3.0)
        assertEquals(0, hand.thumps.size + hand.hums.size)
    }
}
