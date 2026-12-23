package app.ressoa.engine

/** Subidas, descidas, impactos e sirenes das músicas eletrônicas. */
internal object SynthEffects {
    val all: Map<String, Patch> by lazy {
        mapOf("fx-riser" to riser, "fx-downlifter" to downlifter, "fx-impact" to impact, "fx-sweep" to sweep, "fx-siren" to siren)
    }

    /** Tudo é comandado por quanto da nota já passou: a subida cabe em um compasso ou em oito e acaba junto com ela. */
    private val riser = patch {
        osc(0) { wave = OscWave.WHITE_NOISE; level = 0.8f; spread = 0.8f }
        osc(1) { wave = OscWave.SAW; unison = 5; detune = 22f; spread = 0.8f; level = 0.3f }
        filter(0) { kind = VoiceFilter.BAND_PASS; cut = 320f; res = 0.12f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 120f }
        link(ModSource.PROGRESS, ModDest.CUT0, 4.8f)
        link(ModSource.PROGRESS, ModDest.CUT1, 3.5f)
        link(ModSource.PROGRESS, ModDest.PITCH, 24f)
        link(ModSource.PROGRESS, ModDest.GAIN, 0.8f)
        amp { attack = 0.08f; release = 0.02f }
        gain = 6.5f
        progress(4f)
    }

    private val downlifter = patch {
        osc(0) { wave = OscWave.WHITE_NOISE; level = 0.8f; spread = 0.8f }
        osc(1) { wave = OscWave.SAW; unison = 5; detune = 22f; spread = 0.8f; level = 0.3f; semis = 12f }
        filter(0) { kind = VoiceFilter.BAND_PASS; cut = 8_500f; res = 0.12f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 1_400f }
        link(ModSource.PROGRESS, ModDest.CUT0, -4.8f)
        link(ModSource.PROGRESS, ModDest.CUT1, -3.5f)
        link(ModSource.PROGRESS, ModDest.PITCH, -30f)
        link(ModSource.PROGRESS, ModDest.GAIN, -0.92f)
        amp { attack = 0.01f; release = 0.25f }
        gain = 6f
        progress(4f)
    }

    /** O corpo soa uma oitava abaixo da nota pedida, com a própria nota por cima para as caixas pequenas. */
    private val impact = hit(8f, body = 0.04f) {
        warm(5f)
        gain = 8f
        osc(0) { semis = -12f; fixedPhase(); route = SourceRoute.DIRECT; fall(3.4f) }
        osc(1) { level = 0.5f; fixedPhase(); route = SourceRoute.DIRECT; fall(2f) }
        osc(2) { wave = OscWave.WHITE_NOISE; level = 0.7f; spread = 0.9f; fall(2.6f) }
        osc(3) { wave = OscWave.PINK_NOISE; level = 0.9f; spread = 0.5f; fall(0.3f) }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 160f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 260f }
        env { decay = 2.2f; sustain = 0f }
        link(ModSource.ENV, ModDest.CUT1, 4.5f)
        drop(22f, 0.03f)
        velocity = 0.7f
        oneShot = true
        reverb = 0.25f
    }

    /**
     * Um corta-agudo que abre em série com outro que fecha: o som passa pelo menor dos dois, então o brilho sobe até o meio da
     * nota e volta. O segundo LFO, parado no topo, serve de número fixo para o volume fazer o mesmo caminho.
     */
    private val sweep = patch {
        osc(0) { wave = OscWave.WHITE_NOISE; spread = 0.9f }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 260f; res = 0.38f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 20_000f; res = 0.38f }
        lfo(0) { hz = 0f; phase = 0.25f }
        lfo(1) { hz = 0f; phase = 0.25f }
        link(ModSource.PROGRESS, ModDest.CUT0, 9f)
        link(ModSource.LFO0, ModDest.CUT1, 2.7f)
        link(ModSource.PROGRESS, ModDest.CUT1, -9f)
        link(ModSource.PROGRESS, ModDest.GAIN, 0.9f)
        link(ModSource.PROGRESS, ModDest.DEPTH1, 1f)
        link(ModSource.LFO1, ModDest.GAIN, -0.9f)
        amp { attack = 0.05f; release = 0.15f }
        gain = 3.5f
        progress(4f)
    }

    /** Sirene de pista: a altura vai e volta, cada vez mais depressa e mais aguda até o drop. */
    private val siren = patch {
        osc(0) { wave = OscWave.SQUARE; level = 0.6f }
        osc(1) { wave = OscWave.SAW; level = 0.5f; cents = 9f }
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 1_900f; res = 0.25f; key = 0.5f }
        lfo(0) { hz = 0.55f; phase = 0.75f }
        link(ModSource.LFO0, ModDest.PITCH, 6f)
        link(ModSource.LFO0, ModDest.CUT0, 0.4f)
        link(ModSource.PROGRESS, ModDest.RATE0, 2.2f)
        link(ModSource.PROGRESS, ModDest.PITCH, 5f)
        amp { attack = 0.06f; release = 0.12f }
        reverb = 0.12f
        delay = 0.2f
        progress(4f)
    }
}
