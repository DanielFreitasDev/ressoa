package app.ressoa.engine

/** Solos e metais. */
internal object SynthLeads {
    /**
     * A supersaw da JP-8000, medida por Adam Szabo ("How to Emulate the Super Saw"): sete serras a 0, 0,18, 0,57 e 1 vez a abertura,
     * todas com a mesma força quando a mistura está em três quartos, e um corta-graves na altura da nota. 21,5 cents é a abertura do
     * botão de desafinar um pouco acima do meio.
     */
    private val supersaw = patch {
        osc(0) { wave = OscWave.SAW; unison = 7; detune = 21.5f; spread = 1f }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 235f; key = 1f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 9_000f; key = 0.25f }
        link(ModSource.FORCE, ModDest.CUT1, 2.2f)
        amp { attack = 0.006f; decay = 0.6f; sustain = 0.85f; release = 0.22f }
        reverb = 0.08f
        gain = 4.8f
    }

    private val soft = patch {
        osc(0) { harmonics(1f, 0.42f, 0.2f, 0.07f, 0.04f, 0.02f) }
        osc(1) { wave = OscWave.TRIANGLE; level = 0.4f; cents = 5f }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 1_700f; key = 0.6f }
        lfo(0) { hz = 5.2f; delay = 0.3f; rise = 0.5f }
        link(ModSource.LFO0, ModDest.PITCH, 0.14f)
        link(ModSource.FORCE, ModDest.CUT0, 1.5f)
        amp { attack = 0.025f; decay = 0.4f; sustain = 0.85f; release = 0.16f }
        delay = 0.08f
        gain = 1.7f
    }

    private val sharp = patch {
        osc(0) { wave = OscWave.SAW; unison = 2; detune = 5f; spread = 0.4f }
        osc(1) { wave = OscWave.PULSE; level = 0.55f; width = 0.2f; semis = 12f }
        filter(0) { kind = VoiceFilter.LADDER; cut = 2_400f; res = 0.42f; key = 0.5f; drive = 9f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 120f; key = 1f }
        env { decay = 0.18f; sustain = 0.35f }
        lfo(0) { hz = 5.8f; delay = 0.35f; rise = 0.3f }
        link(ModSource.ENV, ModDest.CUT0, 1.3f)
        link(ModSource.LFO0, ModDest.PITCH, 0.16f)
        link(ModSource.FORCE, ModDest.CUT0, 1.4f)
        amp { attack = 0.006f; decay = 0.3f; sustain = 0.8f; release = 0.08f }
        gain = 4.1f
    }

    /**
     * O aspirador: serra e pulso de largura móvel, um pulso de um quarto uma oitava abaixo e muito coro. A altura vem de baixo, passa
     * da nota e volta para ela.
     */
    private val hoover = patch {
        osc(0) { wave = OscWave.PULSE; width = 0.5f; unison = 3; detune = 17f; spread = 0.9f }
        osc(1) { wave = OscWave.SAW; level = 0.8f; unison = 3; detune = 23f; spread = 1f }
        osc(2) { wave = OscWave.PULSE; level = 0.75f; width = 0.25f; semis = -12f }
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 4_800f; res = 0.1f; key = 0.3f }
        env { attack = 0.075f; decay = 0.28f; curve = 0.5f }
        drop(-9f, 0.022f)
        lfo(0) { shape = LfoShape.TRIANGLE; hz = 2.7f }
        link(ModSource.ENV, ModDest.PITCH, 2.6f)
        link(ModSource.LFO0, ModDest.WIDTH, 0.38f)
        link(ModSource.FORCE, ModDest.CUT0, 1.6f)
        amp { attack = 0.006f; release = 0.2f }
        chorus = 0.5f
        gain = -1.2f
    }

    /** Seno quase puro. As notas se ligam escorregando, e a mão só começa a tremer quando a nota se firma. */
    private val theremin = patch {
        osc(0) { harmonics(1f, 0.05f, 0.015f) }
        lfo(0) { hz = 5.7f; delay = 0.3f; rise = 0.7f }
        link(ModSource.LFO0, ModDest.PITCH, 0.32f)
        link(ModSource.LFO0, ModDest.GAIN, 0.1f)
        amp { attack = 0.09f; release = 0.16f }
        mono = MonoMode.LEGATO
        glide = 0.11f
        reverb = 0.1f
        gain = 0.2f
    }

    /** O filtro sopra aberto e recua, e quanto mais forte a nota, mais ele abre: é isso que faz a serra virar metal. */
    private val brass = patch {
        osc(0) { wave = OscWave.SAW; unison = 3; detune = 9f; spread = 0.6f }
        osc(1) { wave = OscWave.SAW; level = 0.5f; cents = -4f }
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 720f; res = 0.12f; key = 0.7f }
        env { attack = 0.055f; decay = 0.35f; sustain = 0.55f }
        drop(-0.6f, 0.03f)
        lfo(0) { hz = 5f; delay = 0.45f; rise = 0.4f }
        link(ModSource.ENV, ModDest.CUT0, 2.1f)
        link(ModSource.FORCE, ModDest.CUT0, 2.4f)
        link(ModSource.LFO0, ModDest.PITCH, 0.07f)
        amp { attack = 0.028f; decay = 0.4f; sustain = 0.8f; release = 0.1f }
        chorus = 0.15f
        gain = 4.1f
    }

    /** O ar passa por um filtro na altura da nota; o tubo entra um pouco baixo e o vibrato só vem depois. */
    private val flute = patch {
        osc(0) { harmonics(1f, 0.36f, 0.17f, 0.05f, 0.025f); route = SourceRoute.DIRECT; attack = 0.03f }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 1.7f; decay = 0.14f; sustain = 0.16f; spread = 0.3f; velocity = 0.4f }
        filter(0) { kind = VoiceFilter.BAND_PASS; cut = 560f; res = 0.3f; key = 1f }
        drop(-0.45f, 0.035f)
        lfo(0) { hz = 5.1f; delay = 0.45f; rise = 0.6f }
        link(ModSource.LFO0, ModDest.PITCH, 0.13f)
        link(ModSource.LFO0, ModDest.GAIN, 0.2f)
        amp { attack = 0.045f; decay = 0.3f; sustain = 0.88f; release = 0.12f }
        reverb = 0.1f
        gain = 2.0f
    }

    val all = mapOf(
        "supersaw" to supersaw,
        "lead-soft" to soft,
        "lead-sharp" to sharp,
        "lead-hoover" to hoover,
        "theremin" to theremin,
        "synth-brass" to brass,
        "synth-flute" to flute,
    )
}
