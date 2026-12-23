package app.ressoa.engine

/** Teclas e dedilhados. */
internal object SynthKeys {
    /**
     * Órgão de tirantes: a onda começa uma oitava abaixo da nota, no registro de 16 pés, e os harmônicos 1, 2, 3, 4, 6, 8, 10, 12
     * e 16 dela são os nove tirantes. O alto-falante giratório mexe na altura, no volume e no lado.
     */
    private val organ = patch {
        osc(0) {
            route = SourceRoute.FILTER0
            semis = -12f
            harmonics(0.7f, 1f, 0.7f, 0.5f, 0f, 0.25f, 0f, 0.35f, 0f, 0.12f, 0f, 0.12f, 0f, 0f, 0f, 0.18f)
            phaseMode = PhaseMode.FREE
        }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.5f; decay = 0.012f; sustain = 0f; route = SourceRoute.FILTER1 }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 3_000f; key = 0.15f }
        filter(1) { kind = VoiceFilter.BAND_PASS; cut = 2_600f; res = 0.2f }
        parallelFilters = true
        lfo(0) { hz = 6.4f }
        link(ModSource.LFO0, ModDest.PITCH, 0.09f)
        link(ModSource.LFO0, ModDest.GAIN, 0.16f)
        link(ModSource.LFO0, ModDest.PAN, 0.22f)
        link(ModSource.WHEEL, ModDest.RATE0, -2.8f)
        amp { attack = 0.003f; release = 0.03f }
        gain = 3.8f
    }

    /**
     * O piano elétrico de FM: um par de osciladores faz o corpo, e o outro, a lâmina, 14 vezes acima da nota. Todos na mesma
     * afinação: com cents de diferença, um par cancela o outro no meio da nota presa. O movimento vem do chorus e do balanço.
     */
    private val fmKeys = patch {
        osc(0) { fixedPhase(); level = 0.62f }
        osc(1) { semis = 45.69f; fixedPhase(); decay = 0.35f; sustain = 0f; velocity = 0.9f }
        osc(2) { fixedPhase(); level = 0.8f }
        osc(3) { fixedPhase(); decay = 1.8f; sustain = 0.2f; velocity = 0.8f }
        fm(from = 1, to = 0, index = 0.85f)
        fm(from = 3, to = 2, index = 1.15f)
        fmKey = 0.55f
        lfo(0) { hz = 4.6f }
        link(ModSource.LFO0, ModDest.PAN, 0.16f)
        amp { attack = 0.002f; decay = 4.5f; sustain = 0f; release = 0.22f; curve = 0.75f }
        chorus = 0.2f
        gain = 0f
    }

    /** O órgão do house: oitava e quinta fortes, um estalo de percussão e nenhum giro. */
    private val houseOrgan = patch {
        osc(0) { harmonics(1f, 0.32f, 0.62f, 0.08f, 0.16f, 0.05f); fixedPhase() }
        osc(1) { semis = 24f; level = 0.6f; fixedPhase(); decay = 0.09f; sustain = 0f; velocity = 0.5f }
        osc(2) { semis = 19.02f; fixedPhase(); decay = 0.06f; sustain = 0.12f; velocity = 0.6f }
        fm(from = 2, to = 0, index = 1f)
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 3_200f; key = 0.4f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 24f }
        link(ModSource.FORCE, ModDest.CUT0, 1f)
        amp { attack = 0.008f; decay = 0.32f; sustain = 0.52f; release = 0.07f }
        gain = 7.4f
    }

    /**
     * O golpe metálico do Detroit. A quinta e a ressonância fazem uma nota só já soar como acorde, sem escolher entre maior e
     * menor: isso é da música.
     */
    private val chordStab = patch {
        osc(0) { wave = OscWave.SAW; fixedPhase() }
        osc(1) { wave = OscWave.SQUARE; level = 0.5f; semis = 7.02f }
        osc(2) { semis = 26.9f; decay = 0.16f; sustain = 0.1f; velocity = 0.7f }
        osc(3) { wave = OscWave.SAW; level = 0.5f; unison = 2; detune = 11f; spread = 0.9f; fixedPhase() }
        fm(from = 2, to = 1, index = 1.8f)
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 760f; res = 0.36f; key = 0.8f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 230f; key = 0.8f }
        drive { kind = DriveKind.TANH; db = 2f; at = DriveAt.MIDDLE }
        env { decay = 0.3f; curve = 0.6f }
        link(ModSource.ENV, ModDest.CUT0, 2.2f)
        link(ModSource.FORCE, ModDest.CUT0, 1.4f)
        amp { attack = 0.002f; hold = 0.04f; decay = 0.42f; sustain = 0f; release = 0.12f; curve = 0.5f }
        reverb = 0.12f
        delay = 0.1f
        gain = 6.4f
    }

    /** O filtro fecha depressa e giraria a fase da fundamental, que por isso vem quase toda do seno de fora dele. */
    private val pluck = patch {
        osc(0) { harmonics(*UPPER_SAW); level = 1.2f; fixedPhase(0.5f) }
        osc(1) { wave = OscWave.PULSE; level = 0.3f; fixedPhase(); width = 0.3f }
        osc(2) { wave = OscWave.SAW; level = 0.35f; unison = 2; detune = 9f; spread = 1f; fixedPhase() }
        osc(3) { level = 1.05f; fixedPhase(); route = SourceRoute.DIRECT }
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 620f; res = 0.24f; key = 1f }
        env { decay = 0.3f; curve = 0.5f }
        link(ModSource.ENV, ModDest.CUT0, 3.7f)
        link(ModSource.FORCE, ModDest.CUT0, 1.6f)
        amp { attack = 0.001f; decay = 0.6f; sustain = 0f; release = 0.16f }
        delay = 0.08f
        gain = 4.4f
    }

    private val stringPluck = patch {
        osc(0) { level = 0f }
        string { level = 1f; decay = 4f; bright = 0.62f; pick = 0.13f; noise = 0.12f; velocity = 0.7f }
        amp { attack = 0.0005f; decay = 6f; sustain = 0f; release = 0.12f; curve = 0.4f }
        gain = 3.1f
    }

    val all = mapOf(
        "organ" to organ,
        "fm-keys" to fmKeys,
        "house-organ" to houseOrgan,
        "chord-stab" to chordStab,
        "pluck" to pluck,
        "string-pluck" to stringPluck,
    )
}
