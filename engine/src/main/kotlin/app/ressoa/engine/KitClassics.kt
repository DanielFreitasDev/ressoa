package app.ressoa.engine

import app.ressoa.theory.Drum

/** As máquinas que deram nome aos estilos: 808, 909, a bateria dos anos 80 e a de fita gasta. */
internal object KitClassics {
    /**
     * Frequências do manual de serviço da Roland: caixa em 238 e 476 Hz, tons em 90, 135 e 185, aro em 455 e 1.667. O bumbo
     * fica em 49 Hz, onde as máquinas medidas soam.
     */
    val tr808: Map<Drum, SynthPiece> by lazy {
        KitPercussion.machine + mapOf(
            Drum.KICK to piece(gain = 13.2f, hz = 49f, patch = kick808(1.1f)),
            Drum.KICK_SOFT to piece(gain = 12.3f, hz = 49f, patch = kick808(0.5f)),
            Drum.SNARE to piece(gain = 9.3f, patch = snare808(0.34f, snappy = 1.1f)),
            Drum.SNARE_ALT to piece(gain = 7.9f, patch = snare808(0.2f, snappy = 0.8f)),
            Drum.RIM to piece(gain = 9.5f, pan = 0.1f, patch = rim808()),
            Drum.CLAP to piece(gain = 12.3f, patch = clap(0.28f)),
            Drum.TOM_LOW to piece(gain = 8.7f, hz = 90f, pan = -0.2f, patch = drum(0.6f, bend = 4f, bendTime = 0.03f)),
            Drum.TOM_MID to piece(gain = 7.8f, hz = 135f, patch = drum(0.5f, bend = 4f, bendTime = 0.03f)),
            Drum.TOM_HIGH to piece(gain = 9f, hz = 185f, pan = 0.2f, patch = drum(0.4f, bend = 4f, bendTime = 0.03f)),
            Drum.HAT_CLOSED to piece(gain = 12.8f, pan = 0.12f, choke = HATS, patch = metal(0.1f, cut = 7_100f, air = 0f)),
            Drum.HAT_PEDAL to piece(gain = 11.3f, pan = 0.12f, choke = HATS, patch = metal(0.06f, cut = 6_300f, air = 0f)),
            Drum.HAT_OPEN to piece(gain = 12.7f, pan = 0.12f, choke = HATS, patch = metal(0.55f, cut = 7_100f, air = 0f)),
            Drum.CRASH to piece(gain = 13.5f, pan = -0.15f, patch = cymbal(1.9f, cut = 3_440f, air = 0.1f, hz = 205.3f)),
            Drum.RIDE to piece(
                gain = 16.6f, pan = 0.2f,
                patch = cymbal(0.9f, cut = 5_200f, air = 0f, hz = 205.3f, dark = 9_000f, width = 0f),
            ),
        )
    }

    /** 909: soco no bumbo, caixa mais ruidosa e pratos que na máquina eram gravações, aqui metal com ar. */
    val tr909: Map<Drum, SynthPiece> by lazy {
        KitPercussion.machine.tinted { filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 60f } } + mapOf(
            Drum.KICK to piece(gain = 12.2f, hz = 51f, patch = kick909(0.5f)),
            Drum.KICK_SOFT to piece(gain = 9.8f, hz = 49f, patch = patch(kick909(0.34f)) { osc(1) { level = 0.25f }; drop(16f, 0.02f) }),
            Drum.SNARE to piece(gain = 10.2f, patch = snare909(0.34f, noise = 1f)),
            Drum.SNARE_ALT to piece(gain = 8.6f, patch = snare909(0.2f, noise = 0.8f)),
            Drum.RIM to piece(gain = 9.5f, pan = 0.1f, patch = rim(220f, 500f, 1_000f)),
            Drum.CLAP to piece(gain = 11.5f, patch = clap(0.32f, cut = 1_250f)),
            Drum.TOM_LOW to piece(
                gain = 10.9f, hz = 84f, pan = -0.2f,
                patch = drum(0.5f, bend = 11f, bendTime = 0.03f, wave = OscWave.TRIANGLE),
            ),
            Drum.TOM_MID to piece(gain = 9.9f, hz = 122f, patch = drum(0.44f, bend = 11f, bendTime = 0.028f, wave = OscWave.TRIANGLE)),
            Drum.TOM_HIGH to piece(
                gain = 10.9f, hz = 168f, pan = 0.2f,
                patch = drum(0.38f, bend = 11f, bendTime = 0.026f, wave = OscWave.TRIANGLE),
            ),
            Drum.HAT_CLOSED to piece(gain = 9.3f, pan = 0.12f, choke = HATS, patch = metal(0.1f, cut = 7_800f, air = 0.55f, hz = 341f)),
            Drum.HAT_PEDAL to piece(gain = 7.8f, pan = 0.12f, choke = HATS, patch = metal(0.06f, cut = 6_800f, air = 0.6f, hz = 341f)),
            Drum.HAT_OPEN to piece(gain = 8.3f, pan = 0.12f, choke = HATS, patch = metal(0.62f, cut = 7_400f, air = 0.55f, hz = 341f)),
            Drum.CRASH to piece(gain = 7.6f, pan = -0.15f, patch = cymbal(2.4f, cut = 3_600f, air = 0.7f, hz = 317f, dark = 8_000f)),
            Drum.RIDE to piece(
                gain = 11.5f, pan = 0.2f,
                patch = cymbal(1.2f, cut = 5_400f, air = 0.25f, hz = 433f, dark = 9_000f, width = 0f),
            ),
        )
    }

    /** Caixa com sala cortada: o ruído segura o volume e some de uma vez. Os tons descem uma oitava, como na SDS-V. */
    val synthwave: Map<Drum, SynthPiece> by lazy {
        KitPercussion.machine.tinted { reverb = 0.12f } + mapOf(
            Drum.KICK to piece(gain = 12.2f, hz = 52f, patch = kick80s(0.42f)),
            Drum.KICK_SOFT to piece(gain = 9.1f, hz = 52f, patch = patch(kick80s(0.3f)) { osc(1) { level = 0.12f } }),
            Drum.SNARE to piece(gain = 8.8f, hz = 185f, patch = gated(0.3f, body = 0.8f)),
            Drum.SNARE_ALT to piece(gain = 6.7f, hz = 210f, patch = gated(0.18f, body = 0.7f)),
            Drum.RIM to piece(gain = 8.5f, pan = 0.1f, patch = patch(rim(420f, 860f, 1_510f)) { reverb = 0.15f }),
            Drum.CLAP to piece(gain = 10.9f, patch = patch(clap(0.36f, cut = 1_350f, spread = 0.8f)) { reverb = 0.22f }),
            Drum.TOM_LOW to piece(gain = 8.9f, hz = 72f, pan = -0.35f, patch = fallingTom(0.75f)),
            Drum.TOM_MID to piece(gain = 7.3f, hz = 105f, patch = fallingTom(0.65f)),
            Drum.TOM_HIGH to piece(gain = 8.9f, hz = 150f, pan = 0.35f, patch = fallingTom(0.55f)),
            Drum.HAT_CLOSED to piece(gain = 7f, pan = 0.15f, choke = HATS, patch = metal(0.11f, cut = 7_400f, air = 0.8f, hz = 389f)),
            Drum.HAT_PEDAL to piece(gain = 5.9f, pan = 0.15f, choke = HATS, patch = metal(0.07f, cut = 6_400f, air = 0.8f, hz = 389f)),
            Drum.HAT_OPEN to piece(gain = 6.3f, pan = 0.15f, choke = HATS, patch = metal(0.6f, cut = 6_900f, air = 0.8f, hz = 389f)),
            Drum.CRASH to piece(
                gain = 7.1f, pan = -0.2f,
                patch = patch(cymbal(2.2f, cut = 3_000f, air = 0.9f, hz = 331f)) { reverb = 0.2f },
            ),
            Drum.RIDE to piece(
                gain = 11.1f, pan = 0.25f,
                patch = cymbal(1.2f, cut = 5_000f, air = 0.35f, hz = 401f, dark = 8_500f, width = 0f),
            ),
        )
    }

    /** Bateria de disco velho: tudo passa por uma fita que come o agudo e satura de leve. O chiado mora na caixa e no bumbo. */
    val lofi: Map<Drum, SynthPiece> by lazy {
        val worn: PatchBuilder.() -> Unit = {
            filter(1) { kind = VoiceFilter.LOW_PASS; cut = 5_200f }
            warm(5f)
        }
        KitPercussion.hands.tinted(worn) + mapOf(
            Drum.KICK to piece(gain = 13.3f, hz = 74f, patch = dustyKick(0.3f)),
            Drum.KICK_SOFT to piece(gain = 10.6f, hz = 70f, patch = dustyKick(0.2f)),
            Drum.SNARE to piece(gain = 12.5f, hz = 178f, patch = dustySnare(0.32f, wires = 1.1f)),
            Drum.SNARE_ALT to piece(gain = 10.1f, hz = 205f, patch = dustySnare(0.2f, wires = 0.9f)),
            Drum.RIM to piece(gain = 11.8f, hz = 690f, pan = 0.1f, patch = patch(wood(0.07f, second = 2.3f), worn)),
            Drum.CLAP to piece(gain = 15.6f, patch = patch(clap(0.24f, cut = 950f), worn)),
            Drum.TAMBOURINE to piece(gain = 15.1f, pan = -0.3f, patch = patch(jingles(0.22f, cut = 7_800f), worn)),
            Drum.SHAKER to piece(gain = 14.9f, pan = 0.3f, patch = patch(shaker(0.022f, 0.1f, cut = 6_600f), worn)),
            Drum.TRIANGLE_MUTE to piece(gain = 6.3f, pan = 0.3f, choke = TRIANGLES, patch = patch(triangle(0.17f), worn)),
            Drum.TRIANGLE_OPEN to piece(gain = 2f, pan = 0.3f, choke = TRIANGLES, patch = patch(triangle(1.2f), worn)),
            Drum.TOM_LOW to piece(
                gain = 11.4f, hz = 88f, pan = -0.2f,
                patch = patch(skin(0.45f, slap = 0.5f, slapCut = 700f, bend = 3f), worn),
            ),
            Drum.TOM_MID to piece(gain = 10.3f, hz = 124f, patch = patch(skin(0.4f, slap = 0.5f, slapCut = 800f, bend = 3f), worn)),
            Drum.TOM_HIGH to piece(
                gain = 11.4f, hz = 170f, pan = 0.2f,
                patch = patch(skin(0.34f, slap = 0.5f, slapCut = 900f, bend = 3f), worn),
            ),
            Drum.HAT_CLOSED to piece(gain = 9.2f, pan = 0.12f, choke = HATS, patch = dustyHat(0.08f)),
            Drum.HAT_PEDAL to piece(gain = 8.5f, pan = 0.12f, choke = HATS, patch = dustyHat(0.05f)),
            Drum.HAT_OPEN to piece(gain = 9.6f, pan = 0.12f, choke = HATS, patch = dustyHat(0.42f)),
            Drum.CRASH to piece(
                gain = 8.8f, pan = -0.15f,
                patch = patch(cymbal(1.5f, cut = 2_200f, air = 0.8f, hz = 303f, dark = 5_200f)) { reverb = 0.1f },
            ),
            Drum.RIDE to piece(
                gain = 11f, pan = 0.2f,
                patch = cymbal(0.9f, cut = 3_600f, air = 0.4f, hz = 377f, dark = 7_000f, width = 0f),
            ),
        )
    }

    /** O pulso que dispara o circuito empurra a altura para o dobro nos primeiros milissegundos: é o estalo pequeno. */
    private fun kick808(fall: Float) = hit(fall) {
        osc(0) { fixedPhase() }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.12f; velocity = 0.6f; fall(0.012f) }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 2_200f }
        drop(14f, 0.009f)
        velocity = 0.6f
    }

    private fun snare808(fall: Float, snappy: Float) = hit(fall, body = 0.018f) {
        warm(9f)
        osc(0) { hz = 238f; level = 0.6f; fixedPhase(); route = SourceRoute.DIRECT; fall(fall * 0.8f) }
        osc(1) { hz = 476f; level = 0.4f; fixedPhase(); route = SourceRoute.DIRECT; fall(fall * 0.45f) }
        osc(2) { wave = OscWave.WHITE_NOISE; level = snappy; spread = 0.25f; velocity = 0.3f }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 1_300f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 9_000f }
        drop(3f, 0.006f)
        reverb = 0.06f
    }

    private fun rim808() = hit(0.06f, body = 0.006f) {
        osc(0) { hz = 1_667f; level = 0.6f; fixedPhase() }
        osc(1) { hz = 455f; level = 0.8f; fixedPhase() }
        osc(2) { wave = OscWave.WHITE_NOISE; level = 0.25f; fall(0.006f) }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 300f }
        warm(6f)
    }

    /** Três ressonâncias que tocam juntas, como no aro da 909. */
    private fun rim(low: Float, middle: Float, high: Float) = hit(0.06f, body = 0.006f) {
        osc(0) { hz = middle; level = 0.8f; fixedPhase() }
        osc(1) { hz = high; level = 0.6f; fixedPhase() }
        osc(2) { hz = low; level = 0.5f; fixedPhase() }
        osc(3) { wave = OscWave.WHITE_NOISE; level = 0.35f; fall(0.005f) }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 350f }
        // Três senos distorcidos juntos ficam tortos para um lado; o segundo corte os recentra.
        drive { kind = DriveKind.TANH; db = 8f; at = DriveAt.MIDDLE }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 250f }
    }

    /** A altura desce mais devagar que na 808, e é isso que dá o soco; por cima, um clique de ruído. */
    private fun kick909(fall: Float) = hit(fall) {
        osc(0) { fixedPhase(); route = SourceRoute.DIRECT }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.6f; velocity = 0.6f; fall(0.014f) }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 4_200f }
        drop(19f, 0.024f)
        drop2(22f, 0.003f)
        warm(3f)
        amp { hold = 0.03f }
        velocity = 0.6f
    }

    private fun snare909(fall: Float, noise: Float) = hit(fall, body = 0.016f) {
        osc(0) { wave = OscWave.TRIANGLE; hz = 185f; level = 0.8f; fixedPhase(); route = SourceRoute.DIRECT; fall(0.13f) }
        osc(1) { wave = OscWave.TRIANGLE; hz = 330f; level = 0.45f; fixedPhase(); route = SourceRoute.DIRECT; fall(0.09f) }
        osc(2) { wave = OscWave.WHITE_NOISE; level = noise; spread = 0.3f; velocity = 0.3f }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 750f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 8_500f }
        drop(9f, 0.012f)
        warm(8f)
        reverb = 0.06f
    }

    private fun kick80s(fall: Float) = hit(fall) {
        osc(0) { fixedPhase(); route = SourceRoute.DIRECT }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.4f; velocity = 0.6f; fall(0.02f) }
        filter(0) { kind = VoiceFilter.BAND_PASS; cut = 2_600f }
        drop(15f, 0.02f)
        amp { hold = 0.045f }
        warm(3f)
        velocity = 0.6f
    }

    private fun gated(length: Float, body: Float) = hit(length) {
        osc(0) { level = body; fixedPhase(); route = SourceRoute.DIRECT; fall(0.17f) }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.9f; spread = 0.35f; fall(0.12f) }
        osc(2) { wave = OscWave.PINK_NOISE; level = 0.8f; spread = 0.9f }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 420f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 8_000f }
        amp { hold = length * 0.35f; decay = length * 0.65f; curve = -0.35f }
        drop(7f, 0.014f)
        warm(8f)
        reverb = 0.14f
    }

    private fun fallingTom(fall: Float) = hit(fall, body = 0.02f) {
        warm(4f)
        osc(0) { wave = OscWave.TRIANGLE; fixedPhase(); route = SourceRoute.DIRECT }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.3f; spread = 0.4f; velocity = 0.4f; fall(0.09f) }
        filter(0) { kind = VoiceFilter.BAND_PASS; cut = 1_500f }
        drop(12f, 0.06f)
        reverb = 0.14f
    }

    private fun dustyKick(fall: Float) = hit(fall, body = 0.025f) {
        osc(0) { fixedPhase() }
        osc(1) { wave = OscWave.PINK_NOISE; level = 0.45f; velocity = 0.4f; fall(0.05f) }
        osc(2) { wave = OscWave.PINK_NOISE; level = 0.03f }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 2_400f }
        drop(9f, 0.016f)
        warm(7f)
        velocity = 0.6f
    }

    private fun dustySnare(fall: Float, wires: Float) = hit(fall, body = 0.02f) {
        osc(0) { level = 0.7f; fixedPhase(); fall(fall * 0.6f) }
        osc(1) { semis = 8.4f; level = 0.3f; fixedPhase(); fall(fall * 0.4f) }
        osc(2) { wave = OscWave.PINK_NOISE; level = wires; velocity = 0.3f; spread = 0.2f }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 4_600f }
        filter(1) { kind = VoiceFilter.HIGH_PASS; cut = 120f }
        drop(4f, 0.01f)
        warm(11f)
        reverb = 0.08f
    }

    private fun dustyHat(fall: Float) = hit(fall, body = 0.007f) {
        warm(7f)
        osc(0) { wave = OscWave.WHITE_NOISE; level = 0.8f }
        osc(1) { wave = OscWave.METAL; hz = 293f; level = 0.6f }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 4_200f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 6_500f }
    }
}
