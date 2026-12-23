package app.ressoa.engine

import app.ressoa.theory.Drum

/** Conjuntos feitos de ondas simples: a do videogame e a que só usa senos e triângulos. */
internal object KitWaves {
    /** O canal de ruído de um console sorteia poucas vezes por segundo, e é a velocidade do sorteio que dá a "nota" do ruído. */
    val chip: Map<Drum, SynthPiece> by lazy {
        mapOf(
            Drum.KICK to piece(gain = 13.9f, hz = 50f, patch = chipDrum(0.2f, bend = 30f, bendTime = 0.02f, noise = 0.25f, rate = 4_000f)),
            Drum.KICK_SOFT to piece(
                gain = 11.6f, hz = 50f,
                patch = chipDrum(0.13f, bend = 24f, bendTime = 0.016f, noise = 0f, rate = 4_000f),
            ),
            Drum.SNARE to piece(gain = 6.9f, patch = chipSnare(0.2f, tone = 220f, rate = 11_000f)),
            Drum.SNARE_ALT to piece(gain = 4.1f, patch = chipSnare(0.12f, tone = 294f, rate = 14_000f)),
            Drum.RIM to piece(gain = 6.1f, pan = 0.1f, hz = 880f, patch = blip(0.03f, width = 0.5f)),
            Drum.CLAP to piece(
                gain = 8.1f,
                patch = patch(grain(0.14f, rate = 7_000f, cut = 500f)) { burst(3, gap = 0.016f, decay = 0.008f) },
            ),
            Drum.TOM_LOW to piece(
                gain = 8.5f, hz = 92f, pan = -0.2f,
                patch = chipDrum(0.26f, bend = 14f, bendTime = 0.05f, noise = 0.12f, rate = 3_000f),
            ),
            Drum.TOM_MID to piece(
                gain = 7.6f, hz = 131f,
                patch = chipDrum(0.23f, bend = 14f, bendTime = 0.045f, noise = 0.12f, rate = 4_000f),
            ),
            Drum.TOM_HIGH to piece(
                gain = 8.6f, hz = 185f, pan = 0.2f,
                patch = chipDrum(0.2f, bend = 14f, bendTime = 0.04f, noise = 0.12f, rate = 5_000f),
            ),
            Drum.HAT_CLOSED to piece(gain = 5.1f, pan = 0.1f, choke = HATS, patch = grain(0.045f, rate = 20_000f, cut = 4_500f)),
            Drum.HAT_PEDAL to piece(gain = 4.3f, pan = 0.1f, choke = HATS, patch = grain(0.03f, rate = 16_000f, cut = 4_000f)),
            Drum.HAT_OPEN to piece(gain = 4.9f, pan = 0.1f, choke = HATS, patch = grain(0.26f, rate = 20_000f, cut = 5_000f)),
            Drum.CRASH to piece(gain = 3.4f, pan = -0.1f, patch = grain(0.9f, rate = 15_000f, cut = 3_000f)),
            Drum.RIDE to piece(gain = 4.8f, pan = 0.15f, patch = grain(0.32f, rate = 17_000f, cut = 5_500f)),
            Drum.TAMBOURINE to piece(
                gain = 7.2f, pan = -0.2f,
                patch = patch(grain(0.09f, rate = 18_000f, cut = 5_000f)) { burst(2, 0.02f, 0.01f) },
            ),
            Drum.COWBELL to piece(gain = 7.5f, pan = 0.15f, hz = 587f, patch = chipBell(0.18f, 7f)),
            Drum.CONGA_MUTE to piece(gain = 8.7f, hz = 392f, pan = -0.2f, patch = chipDrum(0.07f, 5f, 0.008f, noise = 0.2f, rate = 6_000f)),
            Drum.CONGA_OPEN to piece(gain = 9.2f, hz = 262f, pan = -0.2f, patch = chipDrum(0.16f, 4f, 0.012f, noise = 0f, rate = 6_000f)),
            Drum.CONGA_LOW to piece(gain = 8.6f, hz = 196f, pan = -0.1f, patch = chipDrum(0.18f, 4f, 0.012f, noise = 0f, rate = 6_000f)),
            Drum.AGOGO_HIGH to piece(gain = 6.9f, pan = 0.2f, hz = 1_175f, patch = chipBell(0.16f, 5f)),
            Drum.AGOGO_LOW to piece(gain = 6.9f, pan = 0.2f, hz = 880f, patch = chipBell(0.18f, 5f)),
            Drum.SHAKER to piece(
                gain = 7f, pan = 0.2f,
                patch = patch(grain(0.05f, rate = 20_000f, cut = 6_000f)) { amp { attack = 0.012f } },
            ),
            Drum.GUIRO to piece(
                gain = 5.6f, pan = 0.2f,
                patch = patch(grain(0.05f, rate = 9_000f, cut = 1_200f)) { burst(6, 0.02f, 0.007f) },
            ),
            Drum.CLAVES to piece(gain = 3.7f, pan = -0.2f, hz = 1_760f, patch = blip(0.045f, width = 0.5f)),
            Drum.WOODBLOCK to piece(gain = 9.7f, pan = 0.2f, hz = 784f, patch = blip(0.055f, width = 0.25f)),
            Drum.CUICA_LOW to piece(gain = 8.6f, hz = 370f, pan = -0.15f, patch = chipCry(0.2f, slide = -5f)),
            Drum.CUICA_HIGH to piece(gain = 9.4f, hz = 622f, pan = -0.15f, patch = chipCry(0.16f, slide = 7f)),
            Drum.TRIANGLE_MUTE to piece(gain = 6.2f, pan = 0.25f, hz = 5_274f, choke = TRIANGLES, patch = chipBell(0.05f, 5f)),
            Drum.TRIANGLE_OPEN to piece(gain = -0.7f, pan = 0.25f, hz = 5_274f, choke = TRIANGLES, patch = chipBell(0.5f, 5f)),
            Drum.SURDO_MUTE to piece(gain = 9.1f, hz = 87f, patch = chipDrum(0.12f, 7f, 0.015f, noise = 0.1f, rate = 2_500f)),
            Drum.SURDO to piece(gain = 9.7f, hz = 65f, patch = chipDrum(0.4f, 7f, 0.02f, noise = 0.1f, rate = 2_500f)),
            Drum.TAMBORIM to piece(gain = 7.1f, hz = 698f, pan = 0.15f, patch = chipDrum(0.05f, 6f, 0.006f, noise = 0.6f, rate = 12_000f)),
        )
    }

    /** Sem uma gota de ruído: o que chia aqui são senos que balançam a altura uns dos outros (FM) em razões quebradas. */
    val waves: Map<Drum, SynthPiece> by lazy {
        mapOf(
            Drum.KICK to piece(gain = 13.6f, hz = 50f, patch = pureDrum(0.5f, bend = 20f, bendTime = 0.018f, tap = 0.1f, kick = true)),
            Drum.KICK_SOFT to piece(
                gain = 11.7f, hz = 50f,
                patch = pureDrum(0.35f, bend = 12f, bendTime = 0.02f, tap = 0.04f, kick = true),
            ),
            Drum.SNARE to piece(gain = 7.3f, hz = 196f, patch = pureSnare(0.32f, hiss = 1f)),
            Drum.SNARE_ALT to piece(gain = 5.3f, hz = 247f, patch = pureSnare(0.2f, hiss = 0.8f)),
            Drum.RIM to piece(gain = 12.7f, hz = 740f, pan = 0.1f, patch = pureTap(0.09f, 2.3f)),
            Drum.CLAP to piece(
                gain = 7.5f,
                patch = patch(hiss(0.2f, hz = 1_250f, cut = 500f)) { burst(3, gap = 0.013f, decay = 0.006f); reverb = 0.12f },
            ),
            Drum.TOM_LOW to piece(gain = 8.5f, hz = 98f, pan = -0.2f, patch = pureDrum(0.55f, bend = 6f, bendTime = 0.03f, tap = 0.1f)),
            Drum.TOM_MID to piece(gain = 7.5f, hz = 147f, patch = pureDrum(0.48f, bend = 6f, bendTime = 0.03f, tap = 0.1f)),
            Drum.TOM_HIGH to piece(gain = 8.7f, hz = 196f, pan = 0.2f, patch = pureDrum(0.4f, bend = 6f, bendTime = 0.03f, tap = 0.1f)),
            Drum.HAT_CLOSED to piece(gain = 3.6f, pan = 0.12f, choke = HATS, patch = hiss(0.07f, hz = 8_300f, cut = 6_000f)),
            Drum.HAT_PEDAL to piece(gain = 3f, pan = 0.12f, choke = HATS, patch = hiss(0.045f, hz = 7_100f, cut = 5_000f)),
            Drum.HAT_OPEN to piece(gain = 3.5f, pan = 0.12f, choke = HATS, patch = hiss(0.4f, hz = 8_300f, cut = 5_500f)),
            Drum.CRASH to piece(gain = 1.7f, pan = -0.15f, patch = hiss(1.6f, hz = 6_100f, cut = 2_800f)),
            Drum.RIDE to piece(gain = 1.6f, pan = 0.2f, patch = hiss(0.8f, hz = 7_300f, cut = 5_000f)),
            Drum.TAMBOURINE to piece(
                gain = 5.5f, pan = -0.3f,
                patch = patch(hiss(0.16f, hz = 7_700f, cut = 5_500f)) { burst(2, 0.02f, 0.012f) },
            ),
            Drum.COWBELL to piece(gain = 10.9f, hz = 560f, pan = 0.2f, patch = pureBell(0.3f, 1.48f, 2.61f)),
            Drum.CONGA_MUTE to piece(
                gain = 9.3f, hz = 392f, pan = -0.25f,
                patch = pureDrum(0.13f, bend = 3f, bendTime = 0.008f, tap = 0.4f),
            ),
            Drum.CONGA_OPEN to piece(
                gain = 9.3f, hz = 262f, pan = -0.25f,
                patch = pureDrum(0.34f, bend = 2f, bendTime = 0.012f, tap = 0.15f),
            ),
            Drum.CONGA_LOW to piece(
                gain = 8.5f, hz = 196f, pan = -0.15f,
                patch = pureDrum(0.4f, bend = 2f, bendTime = 0.012f, tap = 0.15f),
            ),
            Drum.AGOGO_HIGH to piece(gain = 10.1f, hz = 1_175f, pan = 0.3f, patch = pureBell(0.4f, 1.51f, 5.4f)),
            Drum.AGOGO_LOW to piece(gain = 10.4f, hz = 880f, pan = 0.3f, patch = pureBell(0.45f, 1.51f, 6.2f)),
            Drum.SHAKER to piece(
                gain = 4.6f, pan = 0.3f,
                patch = patch(hiss(0.08f, hz = 8_900f, cut = 6_000f)) { amp { attack = 0.015f } },
            ),
            Drum.GUIRO to piece(
                gain = 5.7f, pan = 0.3f,
                patch = patch(hiss(0.05f, hz = 2_300f, cut = 1_200f)) { burst(7, 0.018f, 0.006f) },
            ),
            Drum.CLAVES to piece(gain = 11.3f, hz = 1_760f, pan = -0.3f, patch = pureTap(0.09f, 3.1f)),
            Drum.WOODBLOCK to piece(gain = 10.4f, hz = 784f, pan = 0.25f, patch = pureTap(0.17f, 1.8f)),
            Drum.CUICA_LOW to piece(gain = 4.2f, hz = 370f, pan = -0.2f, patch = pureCry(0.28f, slide = -5f)),
            Drum.CUICA_HIGH to piece(gain = 5.1f, hz = 660f, pan = -0.2f, patch = pureCry(0.22f, slide = 7f)),
            Drum.TRIANGLE_MUTE to piece(gain = 6.7f, hz = 5_420f, pan = 0.35f, choke = TRIANGLES, patch = pureBell(0.1f, 1.33f, 1.68f)),
            Drum.TRIANGLE_OPEN to piece(gain = 1.8f, hz = 5_420f, pan = 0.35f, choke = TRIANGLES, patch = pureBell(1.2f, 1.33f, 1.68f)),
            Drum.SURDO_MUTE to piece(gain = 9.9f, hz = 82f, patch = pureDrum(0.2f, bend = 4f, bendTime = 0.015f, tap = 0.15f)),
            Drum.SURDO to piece(gain = 9.8f, hz = 62f, patch = pureDrum(0.85f, bend = 4f, bendTime = 0.02f, tap = 0.1f)),
            Drum.TAMBORIM to piece(gain = 7.9f, hz = 660f, pan = 0.2f, patch = pureDrum(0.09f, bend = 3f, bendTime = 0.006f, tap = 0.6f)),
        )
    }

    private fun chipDrum(fall: Float, bend: Float, bendTime: Float, noise: Float, rate: Float) = hit(fall, body = 0.02f) {
        warm(5f)
        osc(0) { wave = OscWave.STAIRS; fixedPhase() }
        osc(1) { wave = OscWave.SQUARE; level = 0.18f }
        if (noise > 0f) osc(2) { wave = OscWave.WHITE_NOISE; hz = rate; level = noise; fall(fall * 0.35f) }
        amp { curve = 0.4f }
        drop(bend, bendTime)
        velocity = 0.6f
    }

    private fun chipSnare(fall: Float, tone: Float, rate: Float) = hit(fall, body = 0.03f) {
        warm(6f)
        osc(0) { wave = OscWave.WHITE_NOISE; hz = rate }
        osc(1) { wave = OscWave.SQUARE; hz = tone; level = 0.45f; fall(fall * 0.5f, 0.4f) }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 150f }
        amp { curve = 0.4f }
        drop(7f, 0.012f)
    }

    /** O corta-grave tira o ronco que um sorteio lento deixa. */
    private fun grain(fall: Float, rate: Float, cut: Float) = hit(fall, body = 0.006f) {
        osc(0) { wave = OscWave.WHITE_NOISE; hz = rate }
        filter(0) { kind = VoiceFilter.HIGH_PASS; this.cut = cut }
        // A distorção cria graves que o corte tinha tirado; o segundo corte os leva embora.
        drive { kind = DriveKind.TANH; db = 7f; at = DriveAt.MIDDLE }
        filter(1) { kind = VoiceFilter.HIGH_PASS; this.cut = cut * 0.6f }
        amp { curve = 0.5f }
    }

    private fun blip(fall: Float, width: Float) = hit(fall, body = 0.008f) {
        osc(0) { wave = OscWave.PULSE; this.width = width }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 9_000f }
        amp { curve = 0.3f }
    }

    /** Duas notas que se alternam depressa, o jeito de um canal só parecer um sino. */
    private fun chipBell(fall: Float, other: Float) = hit(fall) {
        osc(0) { wave = OscWave.SQUARE }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 9_000f }
        amp { curve = 0.5f }
        arp(60f, other)
    }

    private fun chipCry(fall: Float, slide: Float) = hit(fall) {
        osc(0) { wave = OscWave.PULSE; width = 0.25f }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 5_000f }
        amp { attack = 0.004f; curve = 0f }
        drop(-slide, fall * 0.3f)
    }

    /** A batida da mão é um triângulo agudo e breve. No bumbo o corpo nasce sempre no mesmo ponto, para o soco não falhar. */
    private fun pureDrum(fall: Float, bend: Float, bendTime: Float, tap: Float, kick: Boolean = false) = hit(fall, body = 0.015f) {
        osc(0) { fixedPhase() }
        osc(1) { wave = OscWave.TRIANGLE; hz = 1_100f; level = tap; velocity = 0.6f; fall(0.014f) }
        osc(2) { wave = OscWave.TRIANGLE; semis = 8f; level = if (kick) 0.08f else 0.2f; fall(fall * 0.4f) }
        drop(bend, bendTime)
        if (kick) velocity = 0.6f
    }

    /** Portadora em [hz], sacudida por dois senos em razões sem parentesco: o resultado é tão denso que chia. */
    private fun PatchBuilder.fizz(hz: Float) {
        osc(1) { this.hz = hz; level = 1f }
        osc(2) { this.hz = hz * 0.4637f; level = 0f }
        osc(3) { this.hz = hz * 0.1131f; level = 0f }
        fm(from = 2, to = 1, index = 2.2f)
        fm(from = 3, to = 2, index = 3.5f)
        fm(from = 3, to = 1, index = 2.5f)
    }

    private fun hiss(fall: Float, hz: Float, cut: Float) = hit(fall, body = 0.007f) {
        osc(0) { level = 0f }
        fizz(hz)
        filter(0) { kind = VoiceFilter.HIGH_PASS; this.cut = cut }
    }

    private fun pureSnare(fall: Float, hiss: Float) = hit(fall, body = 0.02f) {
        warm(6f)
        fizz(3_900f)
        osc(1) { level = hiss }
        osc(0) { wave = OscWave.TRIANGLE; level = 0.8f; fixedPhase(); route = SourceRoute.DIRECT; fall(fall * 0.6f) }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 900f }
        drop(5f, 0.012f)
        reverb = 0.08f
    }

    private fun pureTap(fall: Float, second: Float) = hit(fall * 2f, body = 0.01f) {
        modal { level = 1f; key = 0f; partial(1f, 0.8f, fall); partial(second, 0.2f, fall * 0.5f) }
        osc(0) { level = 0.3f; semis = 7f; fall(fall * 0.3f) }
    }

    private fun pureBell(fall: Float, second: Float, third: Float) = hit(fall, body = 0.01f) {
        osc(0) { level = 0.6f }
        osc(1) { semis = semitones(second); level = 0.4f; fall(fall * 0.7f) }
        osc(2) { semis = semitones(third); level = 0.22f; fall(fall * 0.4f) }
    }

    private fun pureCry(fall: Float, slide: Float) = hit(fall) {
        osc(0) { wave = OscWave.TRIANGLE }
        osc(1) { semis = 12f; level = 0.3f }
        amp { attack = 0.01f; hold = fall * 0.35f; curve = 0.6f }
        drop(-slide, fall * 0.22f)
    }
}
