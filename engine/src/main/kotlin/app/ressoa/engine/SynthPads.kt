package app.ressoa.engine

/** Camadas: entram devagar e nunca ficam paradas. */
internal object SynthPads {
    private val warm = patch {
        osc(0) { wave = OscWave.SAW; unison = 5; detune = 13f; spread = 0.9f }
        osc(1) { wave = OscWave.TRIANGLE; level = 0.7f }
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 620f; res = 0.1f; key = 0.55f }
        lfo(0) { hz = 0.13f }
        lfo(1) { shape = LfoShape.DRIFT; hz = 0.4f }
        link(ModSource.LFO0, ModDest.CUT0, 0.5f)
        link(ModSource.LFO1, ModDest.CUT0, 0.35f)
        link(ModSource.FORCE, ModDest.CUT0, 1.2f)
        amp { attack = 0.45f; release = 0.9f }
        reverb = 0.18f
        chorus = 0.2f
        gain = 2.3f
    }

    /** Mais sopro que nota: ruído afinado, um seno e a oitava alta que vai e vem. */
    private val air = patch {
        osc(0) { harmonics(1f, 0.1f, 0.22f, 0.05f, 0.1f); level = 0.55f; route = SourceRoute.DIRECT }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 1.6f; spread = 1f; route = SourceRoute.FILTER0 }
        osc(2) { wave = OscWave.SAW; level = 0.35f; semis = 12f; unison = 6; detune = 17f; spread = 1f; route = SourceRoute.FILTER1 }
        parallelFilters = true
        filter(0) { kind = VoiceFilter.BAND_PASS; cut = 1_050f; res = 0.34f; key = 1f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 2_600f; key = 0.5f }
        lfo(0) { hz = 0.17f }
        lfo(1) { shape = LfoShape.DRIFT; hz = 0.6f }
        link(ModSource.LFO0, ModDest.CUT0, 0.35f)
        link(ModSource.LFO1, ModDest.CUT1, 0.6f)
        amp { attack = 0.5f; release = 1.1f }
        reverb = 0.25f
        gain = 2.3f
    }

    private val dark = patch {
        osc(0) { wave = OscWave.SAW; unison = 4; detune = 11f; spread = 0.8f }
        osc(1) { wave = OscWave.SQUARE; level = 0.3f; semis = -12f }
        filter(0) { kind = VoiceFilter.LADDER; cut = 460f; res = 0.45f; key = 0.8f; drive = 5f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 24f }
        lfo(0) { shape = LfoShape.TRIANGLE; hz = 0.09f; phase = 0.75f }
        lfo(1) { shape = LfoShape.DRIFT; hz = 0.35f }
        link(ModSource.LFO0, ModDest.CUT0, 0.8f)
        link(ModSource.LFO1, ModDest.PITCH, 0.03f)
        link(ModSource.FORCE, ModDest.CUT0, 1f)
        amp { attack = 0.5f; release = 1f }
        reverb = 0.2f
        gain = 8.8f
    }

    /** O volume e o brilho saltam em colcheias, presos à batida, e murcham até o próximo salto. */
    private val pulsing = patch {
        osc(0) { wave = OscWave.SAW; unison = 5; detune = 15f; spread = 1f }
        osc(1) { wave = OscWave.SQUARE; level = 0.4f; semis = 12f }
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 1_250f; res = 0.2f; key = 0.5f }
        lfo(0) { shape = LfoShape.RAMP_DOWN; beats = 0.5f }
        lfo(1) { hz = 0.11f }
        link(ModSource.LFO0, ModDest.GAIN, 0.85f)
        link(ModSource.LFO0, ModDest.CUT0, 0.9f)
        link(ModSource.LFO1, ModDest.CUT0, 0.5f)
        link(ModSource.FORCE, ModDest.CUT0, 1.2f)
        amp { attack = 0.06f; release = 0.4f }
        reverb = 0.15f
        gain = 4.9f
    }

    /** A máquina de cordas dos anos 70: serras sem o grave, abertas, com três vozes de coro que se perseguem. */
    private val strings = patch {
        osc(0) { wave = OscWave.SAW; unison = 5; detune = 10f; spread = 1f }
        osc(1) { wave = OscWave.SAW; level = 0.6f; semis = 12f; unison = 4; detune = 9f; spread = 1f }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 260f; key = 0.7f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 4_200f; key = 0.3f }
        lfo(0) { hz = 5.6f; delay = 0.4f; rise = 0.8f }
        lfo(1) { shape = LfoShape.DRIFT; hz = 0.8f }
        link(ModSource.LFO0, ModDest.PITCH, 0.05f)
        link(ModSource.LFO1, ModDest.CUT1, 0.3f)
        link(ModSource.FORCE, ModDest.CUT1, 1.2f)
        amp { attack = 0.22f; release = 0.45f }
        chorus = 0.45f
        reverb = 0.12f
        gain = 2.2f
    }

    /** Pregas vocais (serras) e ar passam pela boca, que anda devagar entre o "ô" e o "á". */
    private val choir = patch {
        osc(0) { wave = OscWave.SAW; unison = 6; detune = 16f; spread = 0.9f }
        osc(1) { wave = OscWave.PINK_NOISE; level = 0.3f; spread = 0.8f }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 3_600f; key = 0.3f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 170f; key = 0.7f }
        // Boca pouco ressonante: fechada demais, ela destaca em 9 dB as notas cuja fundamental cai na primeira ressonância.
        vowel { mix = 0.65f; at = 1.6f; shift = 2.5f; sharp = 0.3f }
        lfo(0) { hz = 5.1f; delay = 0.4f; rise = 0.7f }
        lfo(1) { shape = LfoShape.TRIANGLE; hz = 0.16f }
        link(ModSource.LFO0, ModDest.PITCH, 0.1f)
        link(ModSource.LFO1, ModDest.VOWEL, 0.5f)
        amp { attack = 0.2f; release = 0.4f }
        reverb = 0.2f
        gain = 3.9f
    }

    val all = mapOf(
        "pad-warm" to warm,
        "pad-air" to air,
        "pad-dark" to dark,
        "pad-pulse" to pulsing,
        "synth-strings" to strings,
        "synth-choir" to choir,
    )
}
