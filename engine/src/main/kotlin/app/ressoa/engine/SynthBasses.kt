package app.ressoa.engine

/**
 * Baixos de síntese. O que passa por um oscilador aberto no estéreo entra antes em um corta-graves: abaixo de 120 Hz tudo fica no
 * centro, para o grave não sumir em uma caixa mono.
 */
internal object SynthBasses {
    /** Seno com uma pitada de harmônicos, para a nota aparecer em caixa pequena. */
    private val sub = patch {
        osc(0) { harmonics(1f, 0.2f, 0.09f, 0.04f, 0.015f); fixedPhase() }
        amp { attack = 0.008f; release = 0.07f }
        mono = MonoMode.LEGATO
        glide = 0.045f
        gain = 2.1f
    }

    /** Bumbo da 808 esticado: a altura despenca em centésimos, e a sujeira some junto com o golpe. */
    private val tr808 = patch {
        osc(0) { harmonics(1f, 0.06f); fixedPhase() }
        drop(12f, 0.016f)
        drop2(26f, 0.0035f)
        env { decay = 0.9f; curve = 0.4f }
        drive { kind = DriveKind.TANH; db = 0f }
        link(ModSource.ENV, ModDest.DRIVE, 7f)
        link(ModSource.FORCE, ModDest.DRIVE, 3f)
        amp { attack = 0.001f; hold = 0.06f; decay = 2.4f; sustain = 0f; release = 0.14f; curve = 0.55f }
        mono = MonoMode.RETRIGGER
        glide = 0.07f
        gain = 3.5f
    }

    private val round = patch {
        osc(0) { fixedPhase() }
        osc(1) { wave = OscWave.SAW; level = 0.5f; fixedPhase() }
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 800f; res = 0.12f; key = 0.6f }
        env { decay = 0.2f; curve = 0.3f }
        link(ModSource.ENV, ModDest.CUT0, 1.3f)
        link(ModSource.FORCE, ModDest.CUT0, 1.4f)
        amp { attack = 0.004f; decay = 0.9f; sustain = 0.62f; release = 0.09f }
        gain = 2.9f
    }

    /** FM de um para um, como os baixos de quatro operadores do house de Chicago: estala e fecha depressa. */
    private val bouncy = patch {
        osc(0) { fixedPhase() }
        osc(1) { fixedPhase(); decay = 0.2f; sustain = 0.12f; velocity = 0.8f }
        osc(2) { semis = 12f; fixedPhase(); decay = 0.07f; sustain = 0f; velocity = 0.8f }
        fm(from = 1, to = 0, index = 2.3f)
        fm(from = 2, to = 0, index = 1.3f)
        fm(from = 1, to = 1, index = 0.7f)
        fmKey = 0.35f
        amp { attack = 0.002f; decay = 0.6f; sustain = 0f; release = 0.06f; curve = 0.5f }
        gain = 9.3f
    }

    /**
     * A 303: uma serra, escada ressonante e envelope curto. Notas ligadas escorregam em 60 ms sem novo ataque, e o acento
     * soa mais forte, mais aberto e mais curto.
     */
    private val acid = patch {
        osc(0) { wave = OscWave.SAW; phaseMode = PhaseMode.FREE }
        filter(0) { kind = VoiceFilter.LADDER; cut = 430f; res = 0.7f; key = 0.55f; drive = 8f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 24f }
        env { attack = 0.003f; decay = 0.36f; curve = 0.25f }
        link(ModSource.ENV, ModDest.CUT0, 2.9f)
        link(ModSource.FORCE, ModDest.CUT0, 0.8f)
        drive { kind = DriveKind.TANH; db = 7f; at = DriveAt.MIDDLE }
        accent { from = 0.9f; db = 1f; decay = 0.45f; cut = 0.7f; res = 0.03f }
        amp { attack = 0.006f; decay = 2f; sustain = 0.45f; release = 0.03f }
        mono = MonoMode.LEGATO
        glide = 0.06f
        gain = 7.7f
    }

    /** Serras quase iguais, que ora se somam e ora se anulam. As do centro batem no grave; as abertas, só nos harmônicos. */
    private val reese = patch {
        osc(0) { wave = OscWave.SAW; unison = 3; detune = 14f; route = SourceRoute.FILTER1 }
        osc(1) { wave = OscWave.SAW; level = 0.9f; unison = 4; detune = 27f; spread = 0.9f }
        osc(2) { level = 0.35f; route = SourceRoute.FILTER1 }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 480f }
        filter(1) { kind = VoiceFilter.LOW_PASS24; cut = 1_300f; res = 0.16f; key = 0.35f }
        lfo(0) { shape = LfoShape.TRIANGLE; hz = 0.23f }
        lfo(1) { shape = LfoShape.DRIFT; hz = 0.7f }
        link(ModSource.LFO0, ModDest.CUT1, 0.55f)
        link(ModSource.LFO1, ModDest.CUT1, 0.35f)
        link(ModSource.FORCE, ModDest.CUT1, 1f)
        amp { attack = 0.012f; release = 0.12f }
        gain = 3.2f
    }

    /** A boca abre a cada nota e fica se mexendo, com a distorção antes dela. */
    private val growl = patch {
        osc(0) { wave = OscWave.SAW; fixedPhase() }
        osc(1) { wave = OscWave.SQUARE; level = 0.5f; fixedPhase() }
        osc(2) { level = 1.3f; fixedPhase(); route = SourceRoute.DIRECT }
        osc(3) { semis = 12f; fixedPhase(); decay = 0.5f; sustain = 0.45f; velocity = 0.6f }
        fm(from = 3, to = 0, index = 2.2f)
        filter(0) { kind = VoiceFilter.LADDER; cut = 1_500f; res = 0.4f; key = 0.3f; drive = 10f }
        drive { kind = DriveKind.TANH; db = 12f }
        vowel { mix = 0.72f; at = 0.6f; sharp = 0.7f }
        env { attack = 0.09f; decay = 0.4f; sustain = 0.35f }
        lfo(0) { hz = 3.1f; delay = 0.25f; rise = 0.3f }
        link(ModSource.ENV, ModDest.VOWEL, 2.4f)
        link(ModSource.LFO0, ModDest.VOWEL, 0.7f)
        link(ModSource.LFO0, ModDest.FM, 0.5f)
        link(ModSource.FORCE, ModDest.CUT0, 1.4f)
        amp { attack = 0.005f; decay = 0.4f; sustain = 0.85f; release = 0.07f }
        mono = MonoMode.LEGATO
        glide = 0.05f
        gain = 9.1f
    }

    /** O filtro abre na batida e fecha na meia batida. A modulação do canal dobra a velocidade. */
    private val wobble = patch {
        osc(0) { wave = OscWave.SAW; unison = 3; detune = 13f; fixedPhase() }
        osc(1) { wave = OscWave.SQUARE; level = 0.55f; cents = 7f; fixedPhase() }
        osc(2) { level = 0.9f; fixedPhase(); route = SourceRoute.DIRECT }
        filter(0) { kind = VoiceFilter.LADDER; cut = 800f; res = 0.5f; key = 0.25f; drive = 8f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 300f; key = 1f }
        lfo(0) { beats = 0.5f; phase = 0.25f }
        link(ModSource.LFO0, ModDest.CUT0, 2.3f)
        link(ModSource.WHEEL, ModDest.RATE0, 1f)
        link(ModSource.FORCE, ModDest.CUT0, 1f)
        drive { kind = DriveKind.TANH; db = 2f; at = DriveAt.MIDDLE }
        amp { attack = 0.006f; release = 0.07f }
        mono = MonoMode.LEGATO
        glide = 0.05f
        gain = 1.0f
    }

    /** Cabe três vezes entre um bumbo e outro a 145 BPM, quando uma semicolcheia dura 103 ms. */
    private val gallop = patch {
        osc(0) { harmonics(*UPPER_SAW); level = 0.8f; fixedPhase(0.5f) }
        osc(1) { level = 0.85f; fixedPhase(); route = SourceRoute.DIRECT }
        filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 330f; res = 0.3f; key = 0.8f }
        env { decay = 0.085f; curve = 0.3f }
        link(ModSource.ENV, ModDest.CUT0, 3.8f)
        link(ModSource.FORCE, ModDest.CUT0, 1.2f)
        amp { attack = 0.001f; hold = 0.045f; decay = 0.08f; sustain = 0f; release = 0.012f; curve = 0.2f }
        gain = 9.6f
    }

    private val synthwave = patch {
        osc(0) { wave = OscWave.SAW; unison = 2; detune = 7f; route = SourceRoute.FILTER1 }
        osc(1) { wave = OscWave.PULSE; level = 0.7f; width = 0.32f; route = SourceRoute.FILTER1 }
        osc(2) { wave = OscWave.SAW; level = 0.7f; semis = 12f; unison = 4; detune = 16f; spread = 1f }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 380f }
        filter(1) { kind = VoiceFilter.LOW_PASS24; cut = 900f; res = 0.3f; key = 0.4f }
        env { decay = 0.26f; sustain = 0.2f; curve = 0.3f }
        lfo(0) { shape = LfoShape.DRIFT; hz = 0.5f }
        link(ModSource.ENV, ModDest.CUT1, 2.3f)
        link(ModSource.LFO0, ModDest.WIDTH, 0.12f)
        link(ModSource.FORCE, ModDest.CUT1, 1.3f)
        amp { attack = 0.006f; decay = 0.5f; sustain = 0.66f; release = 0.06f }
        gain = 4.8f
    }

    /** Gordo e arrastado: o golpe entra de baixo, e a dobra dos harmônicos se desfaz enquanto a nota cai. */
    private val slapHouse = patch {
        osc(0) { level = 1.1f; fixedPhase(); route = SourceRoute.DIRECT }
        osc(1) { harmonics(*UPPER_SQUARE); level = 0.4f; fixedPhase(); route = SourceRoute.FILTER1 }
        osc(2) { wave = OscWave.SAW; level = 0.8f; unison = 5; fixedPhase(); detune = 22f; spread = 1f }
        osc(3) { semis = 19.02f; fixedPhase(); decay = 0.12f; sustain = 0.1f; velocity = 0.6f }
        fm(from = 3, to = 1, index = 1.6f)
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 640f }
        filter(1) { kind = VoiceFilter.LOW_PASS24; cut = 700f; res = 0.4f; key = 0.7f }
        env { decay = 0.26f; curve = 0.3f }
        drop(-4f, 0.02f)
        link(ModSource.ENV, ModDest.CUT1, 2.2f)
        link(ModSource.FORCE, ModDest.CUT1, 1.2f)
        drive { kind = DriveKind.TANH; db = 2f }
        amp { attack = 0.003f; hold = 0.08f; decay = 0.55f; sustain = 0f; release = 0.06f; curve = 0.4f }
        gain = 4.3f
    }

    /** Tronco oco do amapiano: queda rápida de altura e um batente de FM que dura menos de um décimo. */
    private val logDrum = patch {
        osc(0) { fixedPhase() }
        osc(1) { semis = 12f; fixedPhase(); decay = 0.13f; sustain = 0.05f; velocity = 0.9f }
        osc(2) { semis = 31f; fixedPhase(); decay = 0.022f; sustain = 0f; velocity = 1f }
        fm(from = 1, to = 0, index = 1.7f)
        fm(from = 2, to = 0, index = 1.8f)
        drop(9f, 0.022f)
        drive { kind = DriveKind.TANH; db = 1f }
        amp { attack = 0.001f; hold = 0.02f; decay = 0.42f; sustain = 0f; release = 0.09f; curve = 0.5f }
        mono = MonoMode.RETRIGGER
        glide = 0.05f
        gain = 6.5f
    }

    /** Oco porque o modulador está uma oitava acima e só deixa harmônicos ímpares; metálico pelo outro, fora da série. */
    private val donk = patch {
        osc(0) { fixedPhase() }
        osc(1) { semis = 12f; fixedPhase(); decay = 0.12f; sustain = 0.1f; velocity = 0.7f }
        osc(2) { semis = 29.3f; fixedPhase(); decay = 0.06f; sustain = 0f; velocity = 1f }
        fm(from = 1, to = 0, index = 2.6f)
        fm(from = 2, to = 0, index = 1.6f)
        fmKey = 0.3f
        drop(7f, 0.006f)
        amp { attack = 0.001f; hold = 0.03f; decay = 0.24f; sustain = 0f; release = 0.05f; curve = 0.45f }
        gain = 6.5f
    }

    /** O triângulo dos consoles de 8 bits: 32 passos por ciclo e 16 alturas, com o chiado dos degraus. */
    private val chip = patch {
        osc(0) { cycle(CONSOLE_TRIANGLE); fixedPhase(0.25f) }
        amp { attack = 0.002f; release = 0.012f }
        gain = 2.1f
    }

    val all = mapOf(
        "sub" to sub,
        "bass-808" to tr808,
        "bass-round" to round,
        "bass-pluck" to bouncy,
        "bass-acid" to acid,
        "bass-reese" to reese,
        "bass-growl" to growl,
        "bass-wobble" to wobble,
        "bass-gallop" to gallop,
        "bass-synthwave" to synthwave,
        "bass-slap-house" to slapHouse,
        "log-drum" to logDrum,
        "donk" to donk,
        "chip-bass" to chip,
    )
}

/**
 * Serra e quadrada sem a fundamental. Um filtro que fecha depressa gira a fase do que passa por ele, e em uma nota curta isso
 * desafina o grave; a fundamental vem então de um seno que não passa pelo filtro.
 */
internal val UPPER_SAW = FloatArray(96) { if (it == 0) 0f else 1f / (it + 1) }
private val UPPER_SQUARE = FloatArray(96) { if (it == 0 || it % 2 == 1) 0f else 1f / (it + 1) }

/** Cada passo é repetido porque o motor liga os pontos com retas, e aqui o degrau precisa ficar em pé. */
private val CONSOLE_TRIANGLE = FloatArray(2048) { i ->
    val step = i / 64
    (if (step < 16) 15 - step else step - 16) / 7.5f - 1f
}
