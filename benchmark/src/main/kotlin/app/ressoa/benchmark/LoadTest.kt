package app.ressoa.benchmark

import android.os.Process
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.ChannelControl
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.OutputParam
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Role
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * O teste de carga do pedido: as 64 vozes ocupadas, todos os efeitos ligados, e 99% dos blocos prontos antes da metade do tempo deles.
 * Rode com `tools/g.sh :benchmark:connectedBenchmarkReleaseAndroidTest`; o número sai no registro do Android, com a marca "Ressoa".
 */
@RunWith(AndroidJUnit4::class)
class LoadTest {
    /** A gravação do Baseline Profile também passa por aqui, com o app sem otimização: o número não valeria. */
    @Before
    fun skipsProfiling() {
        assumeFalse("baselineprofile".equals(InstrumentationRegistry.getArguments().getString(RULES), ignoreCase = true))
    }

    @Test
    fun sixtyFourVoicesWithEveryEffect() {
        val bank = SoundBank({ error("aqui só há síntese, e pediram $it") })
        AudioEngine().use { engine ->
            HELD.forEachIndexed { i, timbre ->
                val channel = LiveNotes.FIRST_CHANNEL + i
                bank.assign(engine, channel, Role.PAD, timbre)
                CHANNEL.forEach { (control, value) -> engine.live.setChannel(control, value, channel) }
                repeat(VOICES / HELD.size) { engine.live.start(FIRST_NOTE + i + it * 3f, 0.6f, channel) }
                engine.render(BLOCK)
            }
            OUTPUT.forEach { (param, value) -> engine.setOutput(param, value) }
            engine.render(AudioEngine.SAMPLE_RATE)

            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val room = BLOCK * 1e9 / AudioEngine.SAMPLE_RATE
            val spent = DoubleArray(SECONDS * AudioEngine.SAMPLE_RATE / BLOCK) {
                val began = System.nanoTime()
                engine.render(BLOCK)
                (System.nanoTime() - began) / room
            }
            spent.sort()
            val (half, most) = spent[spent.size / 2] to spent[spent.size * 99 / 100]
            Log.i(
                "Ressoa",
                "carga de $VOICES vozes, blocos de $BLOCK: metade em até %.0f%%, 99%% em até %.0f%% do tempo"
                    .format(100 * half, 100 * most),
            )
            assertTrue("99% dos blocos gastaram até ${100 * most}% do tempo", most < 0.5)
        }
    }

    private companion object {
        /** Quais testes o plugin do Baseline Profile pediu. */
        const val RULES = "androidx.benchmark.enabledRules"
        const val VOICES = 64
        const val BLOCK = 96
        const val SECONDS = 20
        const val FIRST_NOTE = 45f

        /** Sons que não acabam enquanto a nota está presa, entre os mais pesados do app. */
        val HELD = listOf("bass-reese", "bass-wobble", "supersaw", "synth-strings", "pad-warm", "pad-dark", "synth-brass", "synth-choir")
        val CHANNEL = mapOf(
            ChannelControl.REVERB to 0.4f, ChannelControl.DELAY to 0.3f, ChannelControl.CHORUS to 0.4f, ChannelControl.DRIVE to 0.2f,
            ChannelControl.LOW_PASS_HZ to 6_000f, ChannelControl.HIGH_PASS_HZ to 60f, ChannelControl.MONO to 1f,
        )
        val OUTPUT = mapOf(
            OutputParam.BASS_DB to 3f, OutputParam.TREBLE_DB to 2f, OutputParam.DJ_FILTER to 0.2f, OutputParam.SPEAKER_LOW_HZ to 150f,
            OutputParam.BASS_HARMONICS to 0.6f, OutputParam.SHAKE_HZ to 60f, OutputParam.SHAKE_DB to 6f,
        )
    }
}
