package app.ressoa.feature.notes

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.ressoa.design.RessoaTheme
import app.ressoa.engine.MonoMode
import app.ressoa.engine.SynthTimbres
import app.ressoa.engine.patch
import app.ressoa.theory.Pitch
import app.ressoa.theory.Timbres
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** O volume e as vozes do que o app toca pela pessoa, medidos no som. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-hdpi")
class SoundTest {
    @Test
    fun `a fita soa com o volume da mao`() {
        val bench = Bench(recorded = true)
        val state = bench.state
        state.enter()
        for (timbre in listOf("piano", "organ", "violin", "bass-808")) {
            state.choose(timbre)
            bench.waitFor("o timbre") { !state.loading }
            bench.quiet()
            state.toggleRecording("Gravação")
            var live = FloatArray(0)
            val notes = listOf(60, 64, 67, 72, 71, 67, 64, 60).map { if (timbre == "bass-808") it - 24 else it }
            for (midi in notes) {
                state.hand.press(1, midi, 0.8f)
                bench.pass(440)
                live += bench.hear(0.44).raw
                state.hand.lift(1)
                bench.pass(60)
                live += bench.hear(0.06).raw
            }
            bench.stop()
            bench.waitFor("a fita no motor") { state.deck.state.value.let { it.song?.id == state.draft!!.song.id && !it.loading } }
            bench.quiet()
            bench.hub.play(state.deck)
            bench.waitFor("tocar") { state.deck.playing.value }
            val tape = lufs(bench.hear(4.0).raw)
            bench.hub.pause(state.deck)
            assertEquals(lufs(live), tape, 1f, timbre)
            state.discard()
        }
    }

    @Test
    fun `todo timbre toca o acorde inteiro`() {
        val bench = Bench()
        val state = bench.state
        state.enter()
        bench.waitFor("os acordes") { state.coach.chords.size == 4 }
        val chord = state.coach.chords.first()
        // O arpejo de 8 bits e os efeitos não param em uma altura que se possa medir. Eles têm várias vozes, como a conta abaixo confere.
        val moving = setOf("chip-arp", "fx-riser", "fx-downlifter")
        val missing = Timbres.all.filter { !Timbres[chordTimbre(it.id)]!!.sampled && it.id !in moving }.mapNotNull { timbre ->
            state.choose(timbre.id)
            bench.waitFor("o timbre") { !state.loading }
            bench.quiet()
            state.pressChord(chord)
            val sound = bench.hear(0.5)
            state.releaseChord()
            bench.pass(1500)
            // Uma nota que falta aparece dezenas de decibéis abaixo da mais forte, em qualquer trecho.
            val levels = chord.voicing.map { sound.tone(Pitch.midiToHz(it)) }
            "${timbre.id}: ${levels.map { it.toInt() }}".takeIf { levels.max() - levels.min() > 32 }
        }
        assertTrue(missing.isEmpty(), "$missing")
        for (timbre in Timbres.synthesized) patch(SynthTimbres[chordTimbre(timbre.id)]) { assertEquals(MonoMode.POLY, mono, timbre.id) }
    }
}
