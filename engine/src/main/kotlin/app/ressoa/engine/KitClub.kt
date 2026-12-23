package app.ressoa.engine

import app.ressoa.theory.Drum

/** Conjuntos de pista: techno, bumbo pesado, bateria quebrada, trap e tamborzão. */
internal object KitClub {
    /** O bumbo é curto e distorcido; o grave que ronca entre um e outro é a sala, alimentada pelo envio da própria peça. */
    val techno: Map<Drum, SynthPiece> by lazy {
        val dark: PatchBuilder.() -> Unit = {
            filter(1) { kind = VoiceFilter.LOW_PASS; cut = 7_000f }
            warm(5f)
        }
        KitPercussion.machine.tinted(dark) + mapOf(
            Drum.SHAKER to piece(gain = 14.6f, pan = 0.3f, patch = patch(shaker(0.012f, 0.09f), dark)),
            Drum.KICK to piece(gain = 12.6f, hz = 48f, patch = technoKick(0.34f, dirt = 16f, rumble = 0.3f)),
            Drum.KICK_SOFT to piece(gain = 10.7f, hz = 48f, patch = technoKick(0.24f, dirt = 8f, rumble = 0.18f)),
            Drum.SNARE to piece(gain = 9.8f, patch = snare(0.27f, 205f, 342f, noise = 1f, cut = 1_100f, dirt = 12f)),
            Drum.SNARE_ALT to piece(gain = 8.5f, patch = snare(0.16f, 236f, 391f, noise = 0.8f, cut = 1_600f, dirt = 10f)),
            Drum.RIM to piece(gain = 9.6f, pan = 0.1f, patch = click(0.06f, 510f, 1_380f, dirt = 12f)),
            Drum.CLAP to piece(gain = 12.8f, patch = patch(clap(0.24f, cut = 1_200f)) { warm(8f) }),
            Drum.TOM_LOW to piece(gain = 10.1f, hz = 78f, pan = -0.2f, patch = club(drum(0.36f, bend = 9f, bendTime = 0.03f))),
            Drum.TOM_MID to piece(gain = 9f, hz = 112f, patch = club(drum(0.32f, bend = 9f, bendTime = 0.03f))),
            Drum.TOM_HIGH to piece(gain = 9.9f, hz = 156f, pan = 0.2f, patch = club(drum(0.28f, bend = 9f, bendTime = 0.03f))),
            Drum.HAT_CLOSED to piece(gain = 11.4f, pan = 0.12f, choke = HATS, patch = metal(0.075f, cut = 8_200f, air = 0.4f, hz = 367f)),
            Drum.HAT_PEDAL to piece(gain = 9.5f, pan = 0.12f, choke = HATS, patch = metal(0.05f, cut = 7_000f, air = 0.4f, hz = 367f)),
            Drum.HAT_OPEN to piece(gain = 10.5f, pan = 0.12f, choke = HATS, patch = metal(0.42f, cut = 7_600f, air = 0.45f, hz = 367f)),
            Drum.CRASH to piece(
                gain = 8.4f, pan = -0.15f,
                patch = patch(cymbal(2f, cut = 3_800f, air = 0.8f, hz = 359f)) { reverb = 0.15f },
            ),
            Drum.RIDE to piece(
                gain = 13.7f, pan = 0.2f,
                patch = cymbal(0.8f, cut = 5_800f, air = 0.2f, hz = 467f, dark = 9_000f, width = 0f),
            ),
        )
    }

    /** Bumbo de hardstyle: a distorção vem depois da queda de altura, então a cauda sustenta uma nota (sol, 49 Hz). */
    val hard: Map<Drum, SynthPiece> by lazy {
        KitPercussion.machine.tinted { warm(7f) } + mapOf(
            Drum.KICK to piece(gain = 8.6f, hz = 49f, patch = hardKick(0.31f, dirt = 26f)),
            Drum.KICK_SOFT to piece(gain = 6.7f, hz = 49f, patch = hardKick(0.2f, dirt = 14f)),
            Drum.SNARE to piece(gain = 8.9f, patch = snare(0.3f, 220f, 367f, noise = 1.1f, cut = 1_000f, dirt = 16f)),
            Drum.SNARE_ALT to piece(gain = 6.9f, patch = snare(0.18f, 262f, 437f, noise = 0.9f, cut = 1_400f, dirt = 14f)),
            Drum.RIM to piece(gain = 9.2f, pan = 0.1f, patch = click(0.06f, 560f, 1_490f, dirt = 16f)),
            Drum.CLAP to piece(gain = 9.7f, patch = patch(clap(0.3f, cut = 1_350f, spread = 0.7f)) { warm(12f) }),
            Drum.TOM_LOW to piece(gain = 10f, hz = 82f, pan = -0.2f, patch = club(drum(0.34f, bend = 14f, bendTime = 0.03f), dirt = 14f)),
            Drum.TOM_MID to piece(gain = 9f, hz = 123f, patch = club(drum(0.3f, bend = 14f, bendTime = 0.03f), dirt = 14f)),
            Drum.TOM_HIGH to piece(
                gain = 10f, hz = 165f, pan = 0.2f,
                patch = club(drum(0.26f, bend = 14f, bendTime = 0.03f), dirt = 14f),
            ),
            Drum.HAT_CLOSED to piece(gain = 9.5f, pan = 0.12f, choke = HATS, patch = metal(0.08f, cut = 8_000f, air = 0.6f, hz = 353f)),
            Drum.HAT_PEDAL to piece(gain = 8.1f, pan = 0.12f, choke = HATS, patch = metal(0.05f, cut = 7_000f, air = 0.6f, hz = 353f)),
            Drum.HAT_OPEN to piece(gain = 9.3f, pan = 0.12f, choke = HATS, patch = metal(0.36f, cut = 7_200f, air = 0.65f, hz = 353f)),
            Drum.CRASH to piece(
                gain = 5.6f, pan = -0.15f,
                patch = patch(cymbal(2.4f, cut = 3_400f, air = 1f, hz = 337f, dark = 8_000f)) { reverb = 0.15f },
            ),
            Drum.RIDE to piece(
                gain = 12.9f, pan = 0.2f,
                patch = cymbal(0.7f, cut = 5_400f, air = 0.4f, hz = 449f, dark = 9_000f, width = 0f),
            ),
        )
    }

    /** Bateria tocada em uma sala: peles com modos próprios, esteira que responde depois da pele e pratos com ar. */
    val breaks: Map<Drum, SynthPiece> by lazy {
        KitPercussion.hands + mapOf(
            Drum.KICK to piece(gain = 15.5f, hz = 68f, patch = playedKick(0.26f)),
            Drum.KICK_SOFT to piece(gain = 13f, hz = 66f, patch = patch(playedKick(0.2f)) { osc(1) { level = 0.3f } }),
            Drum.SNARE to piece(gain = 10.4f, hz = 196f, patch = playedSnare(0.36f, wires = 1.1f)),
            Drum.SNARE_ALT to piece(gain = 7.2f, hz = 212f, patch = playedSnare(0.3f, wires = 1.1f)),
            Drum.RIM to piece(
                gain = 10.4f, hz = 610f, pan = 0.1f,
                patch = patch(wood(0.08f, second = 2.4f, click = 0.6f)) { reverb = 0.1f },
            ),
            Drum.CLAP to piece(gain = 12.6f, patch = patch(clap(0.26f, cut = 1_150f, count = 3, spread = 0.8f)) { reverb = 0.18f }),
            Drum.TOM_LOW to piece(gain = 10.9f, hz = 86f, pan = -0.25f, patch = room(skin(0.5f, slap = 0.6f, slapCut = 1_100f, bend = 3f))),
            Drum.TOM_MID to piece(gain = 9.7f, hz = 122f, patch = room(skin(0.42f, slap = 0.6f, slapCut = 1_300f, bend = 3f))),
            Drum.TOM_HIGH to piece(
                gain = 11f, hz = 168f, pan = 0.25f,
                patch = room(skin(0.36f, slap = 0.6f, slapCut = 1_500f, bend = 3f)),
            ),
            Drum.HAT_CLOSED to piece(gain = 7f, pan = 0.2f, choke = HATS, patch = metal(0.1f, cut = 6_600f, air = 0.8f, hz = 311f)),
            Drum.HAT_PEDAL to piece(gain = 5f, pan = 0.2f, choke = HATS, patch = metal(0.07f, cut = 5_400f, air = 0.9f, hz = 311f)),
            Drum.HAT_OPEN to piece(gain = 7.1f, pan = 0.2f, choke = HATS, patch = metal(0.5f, cut = 5_800f, air = 0.75f, hz = 311f)),
            Drum.CRASH to piece(
                gain = 7.3f, pan = -0.25f,
                patch = patch(cymbal(2.2f, cut = 2_600f, air = 0.8f, hz = 347f)) { reverb = 0.12f },
            ),
            Drum.RIDE to piece(
                gain = 11.8f, pan = 0.3f,
                patch = cymbal(1.05f, cut = 4_600f, air = 0.3f, hz = 419f, dark = 8_000f, width = 0f),
            ),
        )
    }

    /** O 808 longo é um timbre de baixo, então o bumbo é curto. Chimbais secos: a 145 BPM uma fusa dura 52 ms. */
    val trap: Map<Drum, SynthPiece> by lazy {
        KitPercussion.machine + mapOf(
            Drum.KICK to piece(gain = 13.3f, hz = 53f, patch = trapKick(0.3f)),
            Drum.KICK_SOFT to piece(gain = 10.3f, hz = 53f, patch = patch(trapKick(0.2f)) { osc(1) { level = 0.2f } }),
            Drum.SNARE to piece(gain = 9.5f, patch = snare(0.3f, 215f, 402f, noise = 1.2f, cut = 1_500f, dirt = 10f)),
            Drum.SNARE_ALT to piece(gain = 8f, patch = snare(0.16f, 262f, 480f, noise = 1f, cut = 2_000f, dirt = 9f)),
            Drum.RIM to piece(gain = 9.8f, pan = 0.1f, patch = click(0.05f, 640f, 1_720f, dirt = 10f)),
            Drum.CLAP to piece(gain = 11.8f, patch = clap(0.22f, cut = 1_400f, spread = 0.7f)),
            Drum.TOM_LOW to piece(gain = 9.3f, hz = 92f, pan = -0.25f, patch = drum(0.5f, bend = 7f, bendTime = 0.04f)),
            Drum.TOM_MID to piece(gain = 8.2f, hz = 138f, patch = drum(0.42f, bend = 7f, bendTime = 0.04f)),
            Drum.TOM_HIGH to piece(gain = 9.5f, hz = 196f, pan = 0.25f, patch = drum(0.36f, bend = 7f, bendTime = 0.04f)),
            Drum.HAT_CLOSED to piece(gain = 13.9f, pan = 0.08f, choke = HATS, patch = metal(0.05f, cut = 8_600f, air = 0.25f, hz = 253f)),
            Drum.HAT_PEDAL to piece(gain = 11.7f, pan = 0.08f, choke = HATS, patch = metal(0.035f, cut = 7_400f, air = 0.25f, hz = 253f)),
            Drum.HAT_OPEN to piece(gain = 12.5f, pan = 0.08f, choke = HATS, patch = metal(0.4f, cut = 7_800f, air = 0.3f, hz = 253f)),
            Drum.CRASH to piece(gain = 11.2f, pan = -0.15f, patch = cymbal(1.9f, cut = 3_800f, air = 0.5f, hz = 263f)),
            Drum.RIDE to piece(
                gain = 15.5f, pan = 0.2f,
                patch = cymbal(0.8f, cut = 5_800f, air = 0.1f, hz = 331f, dark = 9_000f, width = 0f),
            ),
        )
    }

    /**
     * O tamborzão saiu de uma Roland R-8: bumbo com sala, dois tons batidos com força, conga aguda em tapa e conga grave
     * aberta (Caceres, Ferrari e Palombini, Revista do IEB 58, 2014, figura 5).
     */
    val tamborzao: Map<Drum, SynthPiece> by lazy {
        KitPercussion.hands + mapOf(
            Drum.KICK to piece(gain = 14.8f, hz = 55f, patch = roomKick(0.55f)),
            Drum.KICK_SOFT to piece(gain = 13.4f, hz = 55f, patch = roomKick(0.3f)),
            Drum.SNARE to piece(gain = 10.6f, hz = 205f, patch = playedSnare(0.3f, wires = 1.1f)),
            Drum.SNARE_ALT to piece(gain = 9.2f, hz = 230f, patch = playedSnare(0.18f, wires = 0.9f)),
            Drum.RIM to piece(gain = 10.8f, hz = 640f, pan = 0.1f, patch = wood(0.07f, second = 2.4f, click = 0.6f)),
            Drum.CLAP to piece(gain = 11.9f, patch = clap(0.26f, cut = 1_250f)),
            Drum.TOM_LOW to piece(gain = 13.1f, hz = 76f, pan = -0.1f, patch = attackTom(0.42f)),
            Drum.TOM_MID to piece(gain = 12.8f, hz = 108f, pan = 0.1f, patch = attackTom(0.36f)),
            Drum.TOM_HIGH to piece(gain = 11f, hz = 150f, pan = 0.2f, patch = attackTom(0.3f)),
            Drum.CONGA_MUTE to piece(gain = 12.3f, hz = 365f, pan = -0.15f, patch = skin(0.15f, slap = 1.6f, slapCut = 1_800f)),
            Drum.CONGA_OPEN to piece(
                gain = 10.3f, hz = 262f, pan = -0.15f,
                patch = skin(0.36f, slap = 0.8f, slapCut = 1_400f, ring = 0.7f),
            ),
            Drum.CONGA_LOW to piece(gain = 11.9f, hz = 190f, pan = 0.1f, patch = skin(0.4f, slap = 0.8f, slapCut = 1_200f, ring = 0.7f)),
            Drum.HAT_CLOSED to piece(gain = 10.4f, pan = 0.15f, choke = HATS, patch = metal(0.08f, cut = 7_000f, air = 0.5f)),
            Drum.HAT_PEDAL to piece(gain = 9f, pan = 0.15f, choke = HATS, patch = metal(0.05f, cut = 6_000f, air = 0.5f)),
            Drum.HAT_OPEN to piece(gain = 10f, pan = 0.15f, choke = HATS, patch = metal(0.45f, cut = 6_600f, air = 0.5f)),
            Drum.CRASH to piece(gain = 9.1f, pan = -0.15f, patch = cymbal(1.8f, cut = 3_200f, air = 0.7f, hz = 317f)),
            Drum.RIDE to piece(
                gain = 12.5f, pan = 0.2f,
                patch = cymbal(0.9f, cut = 5_000f, air = 0.3f, hz = 419f, dark = 8_000f, width = 0f),
            ),
        )
    }

    private fun club(base: Patch, dirt: Float = 9f) = patch(base) { warm(dirt) }

    private fun room(base: Patch) = patch(base) { reverb = 0.12f }

    private fun technoKick(fall: Float, dirt: Float, rumble: Float) = hit(fall) {
        osc(0) { fixedPhase(); fall(fall * 1.6f) }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.35f; velocity = 0.6f; fall(0.012f) }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 5_000f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 2_600f }
        drive { kind = DriveKind.TANH; db = dirt; at = DriveAt.MIDDLE }
        drop(24f, 0.016f)
        amp { hold = 0.05f }
        velocity = 0.55f
        reverb = rumble
    }

    private fun hardKick(length: Float, dirt: Float) = hit(length) {
        osc(0) { fixedPhase() }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.3f; velocity = 0.6f; fall(0.01f) }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 6_000f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 3_200f }
        drive { kind = DriveKind.TANH; db = dirt; at = DriveAt.MIDDLE }
        drop(26f, 0.026f)
        drop2(14f, 0.004f)
        // A cauda segura o volume e morre antes do bumbo seguinte, que a 175 BPM vem em 343 ms.
        amp { hold = length * 0.4f; decay = length * 0.6f; curve = 0.2f }
        velocity = 0.5f
    }

    private fun trapKick(fall: Float) = hit(fall) {
        osc(0) { fixedPhase(); route = SourceRoute.DIRECT }
        osc(1) { wave = OscWave.WHITE_NOISE; level = 0.45f; velocity = 0.6f; fall(0.01f) }
        filter(0) { kind = VoiceFilter.BAND_PASS; cut = 3_000f }
        drop(20f, 0.014f)
        drop2(20f, 0.0025f)
        amp { hold = 0.03f }
        warm(7f)
        velocity = 0.6f
    }

    private fun roomKick(fall: Float) = hit(fall) {
        osc(0) { fixedPhase(); route = SourceRoute.DIRECT }
        osc(1) { wave = OscWave.PINK_NOISE; level = 0.7f; velocity = 0.4f; fall(0.16f) }
        osc(2) { semis = 8f; level = 0.35f; fixedPhase(); route = SourceRoute.DIRECT; fall(0.12f) }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 900f }
        drop(10f, 0.02f)
        warm(6f)
        velocity = 0.6f
        reverb = 0.05f
    }

    private fun attackTom(fall: Float) = patch(skin(fall, slap = 1f, slapCut = 1_600f, bend = 6f)) {
        warm(9f)
    }

    private fun playedKick(fall: Float) = patch(skin(fall, slap = 0.8f, slapCut = 2_400f, bend = 6f, ring = 0.5f)) {
        osc(1) { wave = OscWave.PINK_NOISE; fall(0.03f) }
        amp { hold = 0.03f }
        warm(9f)
        velocity = 0.6f
    }

    private fun playedSnare(fall: Float, wires: Float) = hit(fall, body = 0.018f) {
        warm(9f)
        osc(0) { wave = OscWave.WHITE_NOISE; level = wires; spread = 0.35f; velocity = 0.3f; attack = 0.002f; fall(fall * 1.5f) }
        osc(1) { wave = OscWave.PINK_NOISE; level = 0.8f; velocity = 0.4f; fall(0.03f) }
        modal {
            level = 0.9f
            route = SourceRoute.DIRECT
            key = 0f
            partial(1f, 0.6f, fall * 0.8f)
            partial(1.59f, 0.4f, fall * 0.6f)
            partial(2.14f, 0.25f, fall * 0.45f)
            partial(2.92f, 0.14f, fall * 0.35f)
        }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 900f }
        filter(1) { kind = VoiceFilter.LOW_PASS; cut = 9_500f }
        drop(2f, 0.015f)
        reverb = 0.2f
    }

    private fun snare(fall: Float, low: Float, high: Float, noise: Float, cut: Float, dirt: Float) = hit(fall, body = 0.016f) {
        osc(0) { hz = low; level = 0.75f; fixedPhase(); route = SourceRoute.DIRECT; fall(fall * 0.6f) }
        osc(1) { hz = high; level = 0.4f; fixedPhase(); route = SourceRoute.DIRECT; fall(fall * 0.4f) }
        osc(2) { wave = OscWave.WHITE_NOISE; level = noise; spread = 0.35f; velocity = 0.3f }
        filter(0) { kind = VoiceFilter.HIGH_PASS; this.cut = cut }
        filter(1) { kind = VoiceFilter.LOW_PASS; this.cut = 9_000f }
        drop(8f, 0.01f)
        warm(dirt)
        reverb = 0.08f
    }

    private fun click(fall: Float, low: Float, high: Float, dirt: Float) = hit(fall, body = 0.006f) {
        osc(0) { hz = low; level = 0.8f; fixedPhase() }
        osc(1) { hz = high; level = 0.5f; fixedPhase() }
        osc(2) { wave = OscWave.WHITE_NOISE; level = 0.4f; fall(0.006f) }
        filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 350f }
        warm(dirt)
    }
}
