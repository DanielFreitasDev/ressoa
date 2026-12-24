package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Motion

/** Techno e trance: a repetição como viagem. */
object TechnoScores {
    private const val STARS = "r:3 c#5:3 e5:4 c#5:2 b4:4 | a4:6 r:4 g#4:2 a4:4 | r:3 b4:3 d#5:4 b4:2 a4:4 | g#4:12 r:4 | " +
        "r:3 c#5:3 e5:4 c#5:2 b4:4 | a4:6 r:4 c#5:2 e5:4 | r:3 g#5:3 b5:4 g#5:2 e5:4 | c#5:6 a4:2 f#4:8"

    private const val STARS_DROP = "r:3 e5:3 c#5:4 e5:2 f#5:4 | d#5:3 r:1 b4:2 f#5:6 r:4 | r:3 b4:3 e5:4 b4:2 g#4:4 | " +
        "g#4:4 b4:2 c#5:8 r:2 | r:3 e5:3 c#5:4 e5:2 f#5:4 | d#5:3 r:1 f#5:2 b5:6 r:4 | " +
        "r:3 g#5:3 e5:4 b4:2 e5:4 | f#5:3 e5:3 c#5:2 f#5:8"

    val DETROIT = Score(
        4, "ea04-fabrica-de-estrelas", "Fábrica de Estrelas", "Star Factory", ClubStyles.DETROIT_TECHNO, 130, 6, ScaleKind.DORIAN,
        chords = mapOf(
            'a' to "i9 | i9 | IV | v7 | i9 | i9 | bVII | i9",
            'b' to "bVII | bVII | IV | v7 | bVII | IV | v7 | i9",
            'd' to "i9 | IV | bVII | v7 | i9 | IV | bVII | i9",
        ),
        tunes = mapOf(
            "tema" to STARS,
            "tema2" to STARS.vary(6 to "a4:4 c#5:4 e5:4 c#6:4", 7 to "r:3 b5:3 g#5:4 e5:2 b4:4"),
            "órbita" to "b4:4 g#4:4 e5:8 | b4:12 r:4 | b4:4 f#4:4 d#5:8 | c#5:12 r:4 | b4:4 g#4:4 b4:8 | f#5:4 d#5:4 b5:8 | " +
                "g#5:8 e5:8 | c#5:4 a4:4 f#4:8",
            "gancho" to STARS_DROP,
            "gancho2" to STARS_DROP.vary(2 to "d#5:3 r:1 f#5:2 d#5:6 b4:4", 6 to "f#5:3 r:1 b5:2 d#6:6 r:4"),
            "volta" to STARS_DROP.vary(
                1 to "r:3 e5:3 c#5:2 e5:2 e5:2 f#5:2 a5:2", 2 to "d#5:3 b4:1 d#5:2 f#5:6 d#5:2 b4:2",
                3 to "r:3 b4:3 e5:2 g#5:2 e5:2 b4:2 g#4:2", 4 to "g#4:2 b4:2 e5:2 c#5:6 b4:2 c#5:2",
                7 to "r:3 g#5:3 e5:2 g#5:2 b4:2 e5:2 g#5:2",
            ),
            "volta2" to STARS_DROP.vary(
                1 to "r:3 e5:3 c#5:2 e5:2 e5:2 f#5:2 a5:2", 2 to "b5:3 f#5:1 d#5:2 f#5:6 d#5:2 b4:2",
                3 to "r:3 g#5:3 e5:2 g#5:2 b5:2 g#5:2 e5:2", 4 to "c#5:2 e5:2 g#5:2 c#5:6 e5:4",
                6 to "f#5:3 b5:1 b5:2 d#6:6 b5:2 f#5:2", 7 to "r:3 g#5:3 b5:2 g#5:2 e5:2 b4:2 e5:2",
            ),
            "fim" to "r:3 c#5:3 e5:4 c#5:2 b4:4 | a4:6 r:4 g#4:2 a4:4 | g#4:6 e4:6 r:4 | f#4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/C 16 d: gancho gancho2
            K 16 b: _ _ órbita
            U 8 a
            D/C 16 d: volta volta2
            D/B 8 b: órbita
            O 12 a: _ _ fim
        """,
        layers = with(ClubStyles.DETROIT_TECHNO) {
            listOf(
                use(Role.MELODY, "bell"),
                use(
                    Role.HARMONY, "chord-stab", "..11 1111 1 3333 ..11 1. 2222 22 11.", "...x..x.........",
                        "x..x..x...x.....|x..x..x......x..", "x-....x-....x-..",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 500f, 7500f, 8),
                        Motion(AutomationTarget.DELAY, Motion.Shape.WAVE, 0.1f, 0.6f, 8),
                    ),
                ),
                use(Role.BASS, "bass-pluck", ".111 1111 . 1111 .... .. 2222 22 111"),
                use(Role.SUB, "sub", "...1 1111 . 1111 .... .. 1111 11 111"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm # mmmm .... ## xxxx xx mll"),
                perc(Kit.TR909, ".... ..mm . ..mm .... .. mmmm mm m..", Drum.RIDE to "x.x.x.x.x.x.x.x.",
                    Drum.TOM_HIGH to "......x....x....|...x............", gain = -9f, pan = 0.25f),
                use(Role.PAD, "synth-strings", ".... ..11 1 .... 1111 11 ..11 11 1.."),
                riff("synth-strings", ".... .... . .... .... .. 11.. 22 ...", "c#6:16 | r:16 | b5:16 | g#5:8 r:8",
                    "b5:16 | g#5:16 | f#5:16 | e5:16 | g#5:16 | f#5:16 | e5:16 | c#5:16", gain = -11f,
                    pan = -0.25f, reverb = 0.5f),
                double("lead-soft", ".... .... . .... .... .. 1111 11 ...", semitones = 0, gain = -5f),
                // Resposta de metais no espaço que o sino deixa.
                riff("synth-brass", ".... .... . .... .... .. ..11 22 ...",
                    "r:12 c#5+f#5:1 r:3 | r:12 b4+d#5:2 r:2 | r:12 b4+e5:1 r:3 | r:14 b4+e5:1 r:1",
                    "r:12 b4+e5:1 r:3 | r:12 b4+e5:2 r:2 | r:12 b4+d#5:1 r:3 | r:14 b4+e5:1 r:1 | r:12 b4+e5:1 r:3 | " +
                        "r:12 b4+d#5:2 r:2 | r:12 b4+e5:1 r:3 | r:16", gain = -5f, pan = 0.3f),
            ) + fx("fx-sweep", "fx-impact", "fx-downlifter", gain = -9f)
        },
        // O sub sobe no drop para o grave não ceder com o resto da base, e o Final recua: o auge do grave fica no drop, não na despedida.
        levels = mapOf(SectionKind.OUTRO to Level(-3.5f)),
        factPt = "O nome techno pegou no mundo com uma coletânea britânica de 1988 dedicada aos produtores de Detroit.",
        factEn = "The name techno spread worldwide with a 1988 British compilation devoted to Detroit producers.",
    )

    private const val CELLAR = "e4:2 e4:1 r:1 f4:2 e4:2 g4:2 r:2 f4:2 e4:2 | e4:2 e4:1 r:1 f4:2 e4:2 b4:4 g4:4 | " +
        "e4:2 e4:1 r:1 f4:2 e4:2 g4:2 r:2 d4:2 e4:2 | f4:4 a4:4 c5:6 r:2 | e4:2 e4:1 r:1 f4:2 e4:2 g4:2 r:2 f4:2 e4:2 | " +
        "g4:2 g4:1 r:1 f4:2 g4:2 b4:4 d5:4 | c5:4 a4:4 f4:8 | e4:12 r:4"
    private const val SMOKE = "b4:8 g4:8 | e5:16 | c5:8 a4:8 | f5:12 r:4 | g4:8 b4:8 | e5:8 g5:8 | f5:8 c5:8 | g4:4 e4:12"

    /** Martelo de um compasso: o ritmo não muda, só sobe e desce com o acorde. A quarta barra é a única que respira. */
    private const val CELLAR_DROP = "e5:2 e5:1 r:1 d5:2 e5:2 b4:2 r:2 c5:2 d5:2 | f5:2 f5:1 r:1 e5:2 f5:2 c5:2 r:2 a4:2 c5:2 | " +
        "e5:2 e5:1 r:1 d5:2 e5:2 b4:2 r:2 c5:2 d5:2 | c5:4 a4:4 f4:6 r:2 | " +
        "e5:2 e5:1 r:1 d5:2 e5:2 b4:2 r:2 c5:2 d5:2 | g5:2 g5:1 r:1 d5:2 g5:2 b4:2 r:2 d5:2 e5:2 | " +
        "f5:2 f5:1 r:1 e5:2 f5:2 c5:2 r:2 a4:2 c5:2 | e5:2 e5:1 r:1 d5:2 e5:2 b4:6 r:2"

    val HARD_TECHNO = Score(
        5, "ea05-subsolo", "Subsolo", "Basement", ClubStyles.HARD_TECHNO, 138, 4, ScaleKind.PHRYGIAN,
        chords = mapOf(
            'a' to "i | i | i | bII | i | i | bII | i",
            'b' to "i | i | bII | bII | i | i | bII | i",
            'd' to "i | bII | i | bII | i | bIII | bII | i",
        ),
        tunes = mapOf(
            "tema" to CELLAR,
            "tema2" to CELLAR.vary(2 to "e4:2 g4:1 r:1 g4:2 a4:2 b4:4 g4:4", 6 to "g4:2 b4:1 r:1 b4:2 e5:2 g5:6 e5:2"),
            "fumaça" to SMOKE,
            "gancho" to CELLAR_DROP,
            "gancho2" to CELLAR_DROP.vary(
                2 to "f5:2 f5:1 r:1 e5:2 f5:2 c5:2 r:2 f5:2 a5:2", 4 to "c5:4 a4:4 c5:6 r:2",
                6 to "g5:2 g5:1 r:1 b5:2 g5:2 d5:2 r:2 g5:2 d5:2", 8 to "e5:2 e5:1 r:1 f5:2 d5:2 e5:6 r:2",
            ),
            "volta" to CELLAR_DROP.vary(
                1 to "e5:1 e5:1 e5:1 r:1 d5:2 e5:2 b4:2 b4:1 b4:1 d5:2 e5:2", 2 to "f5:1 f5:1 f5:1 r:1 e5:2 f5:2 c5:4 a4:2 c5:2",
                3 to "e5:1 e5:1 e5:1 r:1 d5:2 e5:2 g4:2 b4:1 b4:1 d5:2 e5:2", 4 to "c5:1 c5:1 c5:1 r:1 a4:2 c5:2 f4:6 r:2",
                5 to "e5:1 e5:1 e5:1 r:1 d5:2 e5:2 b4:2 b4:1 b4:1 d5:2 e5:2",
                6 to "g5:1 g5:1 g5:1 r:1 d5:2 g5:2 b4:4 d5:4", 7 to "f5:2 f5:1 r:1 c5:2 f5:2 a4:4 c5:4",
            ),
            "volta2" to CELLAR_DROP.vary(
                1 to "e5:1 e5:1 e5:1 r:1 d5:2 e5:2 b4:2 b4:1 b4:1 d5:2 e5:2", 2 to "f5:1 f5:1 f5:1 r:1 e5:2 f5:2 a5:4 f5:2 c5:2",
                3 to "e5:1 e5:1 e5:1 r:1 d5:2 e5:2 g5:2 g5:1 g5:1 f5:2 e5:2", 4 to "c5:1 c5:1 c5:1 r:1 a4:2 c5:2 f5:6 r:2",
                5 to "e5:1 e5:1 e5:1 r:1 d5:2 e5:2 g5:2 g5:1 g5:1 f5:2 e5:2",
                6 to "g5:1 g5:1 g5:1 r:1 b5:2 g5:2 d5:4 g5:4", 7 to "f5:2 f5:1 r:1 c5:2 f5:2 a5:4 c5:4",
                8 to "e5:1 e5:1 e5:1 r:1 f5:2 d5:2 e5:6 r:2",
            ),
            "fim" to "e4:2 e4:1 r:1 f4:2 e4:2 g4:2 r:2 f4:2 e4:2 | e4:2 e4:1 r:1 f4:2 e4:2 b4:4 g4:4 | f4:4 a4:4 f4:4 r:4 | e4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 a
            D/C 16 d: gancho gancho2
            K 8 b: fumaça
            U 8 a
            D/C 16 d: volta volta2
            D/B 8 b: fumaça
            D/C 8 d: volta2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.HARD_TECHNO) {
            listOf(
                use(Role.MELODY, "lead-hoover", sound = { it.copy(gainDb = it.gainDb + 3) }),
                use(
                    Role.ARPEGGIO, "square", "..11 1111 22 2222 .. 22 33.. .. 33 1.", "0.0.1.0.2.0.1.0.",
                        "0..0..1.0..2..1.|0..0..1.0..3..2.", "0.01.0.20.01.3.2", sound = { it.copy(gainDb = it.gainDb + 5) },
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.WAVE, 250f, 4500f, 16),
                        Motion(AutomationTarget.RESONANCE, Motion.Shape.WAVE, 0.2f, 0.7f, 8),
                    ),
                ),
                use(Role.BASS, "bass-reese", "1111 1111 .. 1111 .. .. 1111 11 11 11"),
                use(Role.DRUMS, Kit.TECHNO.id, "llmm mmmm ## mmmm .. ## xxxx xx xx ml"),
                perc(Kit.HARD, ".... ..ll .. ..mm .. .. ..mm mm mm ..", Drum.TOM_LOW to "..x..x....x..x..", Drum.RIM to ".x..x..x.x..x..x",
                    gain = -10f, pan = -0.2f),
                riff("chord-stab", ".... .... .. 1111 .. .. ..22 33 22 ..",
                    "r:6 e4+b4:1 r:9 | r:6 f4+c5:1 r:5 f4+c5:1 r:3 | r:6 e4+b4:1 r:9 | r:6 f4+c5:1 r:5 f4+c5:1 r:3 | " +
                        "r:6 e4+b4:1 r:9 | r:6 g4+d5:1 r:5 g4+d5:1 r:3 | r:6 f4+c5:1 r:9 | r:6 e4+b4:1 r:9",
                    "r:3 e5+b5:1 r:2 e5+b5:1 r:9 | r:3 f5+c5:1 r:2 f5+c5:1 r:9 | r:3 e5+b5:1 r:2 e5+b5:1 r:9 | " +
                        "r:3 f5+c5:1 r:2 f5+c5:1 r:9 | r:3 e5+b5:1 r:2 e5+b5:1 r:9 | r:3 g4+d5:1 r:2 g4+d5:1 r:9 | " +
                        "r:3 f5+c5:1 r:2 f5+c5:1 r:9 | r:3 e5+b5:1 r:2 e5+b5:1 r:9",
                    "r:3 e5+b5:1 r:12 | r:16 | r:3 f5+c6:1 r:12 | r:16 | r:3 e5+b5:1 r:12 | r:16 | r:3 f5+c6:1 r:12 | r:16",
                    gain = -2f, drive = 0.3f, pan = 0.3f),
                double("supersaw", ".... .... .. .... .. .. 1111 .. 11 ..", gain = -6f),
                use(Role.PAD, "pad-dark", "1111 .... 11 .... 11 11 .... 11 .. 11"),
                riff("fx-siren", ".... .... .1 .... .1 .1 .... .. .. ..", "r:16 | r:16 | r:16 | e5:16", gain = -15f, reverb = 0.6f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        factPt = "A bateria que moldou o techno, a TR-909, saiu em 1983, fracassou nas lojas e durou um ano nas fábricas.",
        factEn = "The drum machine that shaped techno, the TR-909, came out in 1983, flopped, and was made for only a year.",
    )

    private const val BEACON = "g4:6 c5:6 d5:4 | eb5:10 d5:2 c5:4 | g4:6 bb4:6 c5:4 | d5:12 r:4 | g4:6 c5:6 d5:4 | eb5:6 ab5:6 g5:4 | " +
        "f5:6 d5:6 bb4:4 | c5:12 r:4"

    private const val BEACON_DROP = "g5:6 eb5:6 c5:4 | f5:6 c5:4 eb5:2 f5:4 | eb5:6 ab5:6 g5:4 | f5:12 r:4 | g5:6 eb5:6 c5:4 | " +
        "f5:6 c6:6 ab5:4 | g5:6 d5:6 f5:4 | eb5:8 d5:2 eb5:2 f5:4"

    val MELODIC_TECHNO = Score(
        6, "ea06-farol", "Farol", "Lighthouse", ClubStyles.MELODIC_TECHNO, 124, 0, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | bVI | bIII | bVII | i | bVI | v7 | i",
            'b' to "iv | iv | i | bVII | bVI | bVI | bVII | i",
            'd' to "i | iv | bVI | bVII | i | iv | v7 | i",
        ),
        tunes = mapOf(
            "tema" to BEACON,
            "tema2" to BEACON.vary(2 to "eb5:6 c5:4 d5:2 eb5:4", 6 to "eb5:6 c6:6 bb5:4"),
            "neblina" to "f4:2 ab4:2 c5:2 ab4:2 f5:4 eb5:4 | c5:12 r:4 | eb4:2 g4:2 c5:2 g4:2 eb5:4 d5:4 | bb4:12 r:4 | " +
                "c5:2 eb5:2 ab5:2 eb5:2 c5:4 eb5:4 | ab5:6 bb5:2 c6:8 | bb5:6 f5:2 d5:8 | d5:4 eb5:4 g5:8",
            "gancho" to BEACON_DROP,
            "gancho2" to BEACON_DROP.vary(
                2 to "f5:6 ab5:4 g5:2 f5:4", 4 to "f5:6 d5:2 bb4:4 d5:4", 6 to "f5:4 c6:2 f6:6 c6:4", 7 to "bb5:6 g5:6 d5:4",
                8 to "eb5:4 d5:4 c5:8",
            ),
            "volta" to BEACON_DROP.vary(
                1 to "g5:2 g5:2 g5:2 eb5:2 eb5:2 eb5:2 c5:2 d5:2", 2 to "f5:2 f5:2 f5:2 c5:4 eb5:2 f5:2 g5:2",
                3 to "eb5:2 eb5:2 eb5:2 ab5:4 ab5:2 g5:2 eb5:2", 4 to "f5:6 d5:2 f5:4 bb5:4", 7 to "g5:2 g5:2 g5:2 d5:4 d5:2 f5:2 g5:2",
            ),
            "volta2" to BEACON_DROP.vary(
                1 to "g5:2 g5:2 g5:2 eb5:2 eb5:2 eb5:2 c5:2 d5:2", 2 to "f5:2 f5:2 f5:2 ab5:4 c6:2 ab5:2 f5:2",
                3 to "eb5:2 ab5:2 c6:2 ab5:4 ab5:2 g5:2 eb5:2", 4 to "f5:6 d5:2 f5:4 bb5:4", 6 to "f5:2 ab5:2 c6:2 f6:6 c6:2 ab5:2",
                7 to "bb5:2 bb5:2 bb5:2 g5:4 g5:2 f5:2 d5:2", 8 to "g5:4 d5:4 c5:8",
            ),
            "fim" to "g4:6 c5:6 d5:4 | eb5:10 d5:2 c5:4 | bb4:6 g4:6 r:4 | c5:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            B 8 b: neblina
            U 8 a
            D/C 16 d: gancho gancho2
            K 12 b: neblina
            U 8 a
            D/C 16 d: volta volta2
            O 12 a: _ _ fim
        """,
        layers = with(ClubStyles.MELODIC_TECHNO) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(
                    Role.ARPEGGIO, "pluck", "1111 1111 22 22 3333 .22 22 3333 11.", "0.2.3.1.2.0.3.2.",
                        "0..2..3..1..2.3.|0..2..3..2..1.0.", "0120312032103201|0120312032130213",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 350f, 8500f, 16),
                        Motion(AutomationTarget.PAN, Motion.Shape.WAVE, -0.35f, 0.35f, 8),
                    ),
                ),
                use(Role.BASS, "bass-reese", "..11 1111 11 .. 2222 ... .. 1122 111"),
                use(Role.SUB, "sub", "...1 1111 11 .. 1111 ... .. 1111 111"),
                use(Role.DRUMS, Kit.TECHNO.id, "llmm mmmm tt ## mmmm ... ## xxxx mll"),
                perc(Kit.TECHNO, ".... ..mm mm .. ..mm ... .. ..mm m..", Drum.RIDE to "..x...x...x...x.",
                    Drum.CONGA_LOW to "...x......x..x..", gain = -11f),
                use(Role.HARMONY, "synth-brass", ".... .... .. .. ..11 ... .. 2222 ...", "x---------......", "x-------..x-x---"),
                use(Role.PAD, "pad-dark", "..11 .... 11 11 .... 111 11 ..11 11."),
                riff("synth-choir", ".... .... .. .. .... .33 11 ..22 ...",
                    "g5:16 | ab5:16 | g5:16 | f5:12 r:4 | g5:16 | ab5:16 | f5:16 | g5:12 r:4",
                    "eb5:16 | ab4:8 c5:8 | c5:16 | d5:16 | eb5:16 | f5:16 | d5:8 g5:8 | g5:16",
                    "ab5:16 | f5:16 | g5:16 | f5:12 r:4 | ab5:16 | eb5:16 | f5:16 | g5:12 r:4", gain = -8f,
                    reverb = 0.6f, pan = 0f),
                double("lead-sharp", ".... .... .. .. .... ... .. 1111 ...", semitones = 0, gain = -6f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep", gain = -10f)
        },
        bass = listOf("..R-..R-..R-..R-|..R-..R-..R-..8-", "R-.R..R-R-.R..8-|R-.R..R-R-.R..5-"),
        factPt = "O melodic techno tomou forma na Europa entre o fim dos anos 2000 e o começo dos 2010.",
        factEn = "Melodic techno took shape in Europe between the late 2000s and the early 2010s.",
    )

    private const val GRAIN = "g#4:1 r:4 b4:1 r:4 g#4:1 r:5 | r:10 d#5:1 r:5 | g#4:1 r:4 b4:1 r:4 d#5:1 r:5 | r:2 c#5:2 r:2 a#4:6 r:4 | " +
        "g#4:1 r:4 b4:1 r:4 g#4:1 r:5 | r:10 f#5:1 r:5 | a#4:1 r:4 c#5:1 r:4 a#4:1 r:5 | r:2 b4:2 r:2 g#4:6 r:4"

    private const val GLASS = "r:4 e5:4 g#4:8 | r:4 c#5:4 b4:8 | r:4 b4:4 d#5:8 | r:4 c#5:4 a#4:8 | r:4 e5:4 b4:8 | r:4 e5:4 g#5:8 | " +
        "r:4 f#5:4 c#5:8 | r:4 d#5:4 g#4:8"

    /** O mesmo ciclo de cinco em cinco, agora de cima para baixo e com um vazio no meio: a graça é onde a nota não cai. */
    private const val GRAIN_DROP = "g#5:1 r:4 d#5:1 r:4 g#5:1 r:5 | r:3 e5:1 r:6 b4:2 r:4 | g#5:1 r:4 d#5:1 r:4 g#5:1 r:5 | " +
        "r:2 a#4:2 r:2 c#5:6 r:4 | g#5:1 r:4 d#5:1 r:4 g#5:1 r:5 | r:3 e5:1 r:6 b4:2 r:4 | " +
        "a#5:1 r:4 f#5:1 r:4 c#5:1 r:5 | r:2 b4:2 r:2 g#4:6 r:4"

    val MINIMAL = Score(
        7, "ea07-grao-de-areia", "Grão de Areia", "Grain of Sand", ClubStyles.MINIMAL, 126, 8, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | i | i | v7 | i | i | bVII | i",
            'b' to "iv7 | iv7 | i | v7 | iv7 | bVI | bVII | i",
            'd' to "i | bVI | i | bVII | i | bVI | bVII | i",
        ),
        tunes = mapOf(
            "tema" to GRAIN,
            "tema2" to GRAIN.vary(2 to "r:7 d#5:1 r:2 b4:1 r:5", 6 to "r:6 d#5:1 r:3 g#5:1 r:5"),
            "vidro" to GLASS,
            "vidro2" to GLASS.vary(6 to "r:4 e5:4 b5:8"),
            "gancho" to GRAIN_DROP,
            "gancho2" to GRAIN_DROP.vary(
                2 to "r:3 e5:1 r:4 g#5:1 r:1 b5:2 r:4", 4 to "r:2 c#5:2 r:2 f#5:6 r:4", 6 to "r:3 b5:1 r:6 e6:2 r:4",
            ),
            "volta" to GRAIN_DROP.vary(
                1 to "g#5:1 r:1 g#5:1 r:2 d#5:1 r:2 d#5:1 r:1 g#5:1 r:5", 2 to "r:3 e5:1 r:1 e5:1 r:4 b4:2 r:1 e5:1 r:2",
                3 to "g#5:1 r:1 g#5:1 r:2 d#5:1 r:2 d#5:1 r:1 g#5:1 r:5", 4 to "r:2 a#4:2 r:1 c#5:1 c#5:6 r:4",
                6 to "r:3 g#5:1 r:1 g#5:1 r:4 b5:2 r:1 g#5:1 r:2", 7 to "a#5:1 r:1 a#5:1 r:2 f#5:1 r:2 f#5:1 r:1 c#5:1 r:5",
            ),
            "volta2" to GRAIN_DROP.vary(
                1 to "g#5:1 r:1 g#5:1 r:2 d#5:1 r:2 d#5:1 r:1 f#5:1 r:5", 2 to "r:3 b5:1 r:1 g#5:1 r:2 e5:1 r:1 g#5:2 r:4",
                3 to "g#5:1 r:1 g#5:1 r:2 d#5:1 r:2 d#5:1 r:1 f#5:1 r:5", 4 to "r:2 c#5:2 r:1 c#5:1 f#5:6 r:4",
                6 to "r:3 b5:1 r:1 b5:1 r:4 e6:2 r:1 b5:1 r:2", 7 to "a#5:1 r:1 a#5:1 r:2 f#5:1 r:2 f#5:1 r:1 c#5:1 r:5",
            ),
            "fim" to "g#4:1 r:4 b4:1 r:4 g#4:1 r:5 | r:10 d#5:1 r:5 | r:2 c#5:2 r:2 a#4:4 r:6 | g#4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/C 16 d: gancho gancho2
            K 8 b: vidro
            U 4 b
            D/C 16 d: volta volta2
            D/B 16 b: vidro vidro2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.MINIMAL) {
            listOf(
                use(Role.MELODY, "mallet"),
                use(Role.ARPEGGIO, "pluck", ".... ..11 1 2222 .1 . 22.. 3333 1.", "0.....1.........", "..0..0.....2....|..0..0.......2..",
                    "0......2..1.....|0......2..1..3..", asRole = Role.COUNTER),
                use(Role.BASS, "bass-round", ".111 1111 . 1122 .. . 2222 3333 11"),
                use(Role.DRUMS, Kit.TECHNO.id, "lllm mmmm # mmmm .. # xxxx mmxx ml"),
                // O detalhe é a música: cada percussão tem um ciclo diferente e quase nunca caem juntas.
                perc(Kit.TR808, "..mm mmmm . mmmm .. . mmmm ..mm mm",
                    Drum.CLAVES to "...x.....x......|......x.........|...x.......x....|.............x..", gain = -11f, pan = -0.5f),
                perc(Kit.BREAKS, ".... ..mm . ..mm .. . ..mm ..mm m.",
                    Drum.WOODBLOCK to ".X.,....x.......|....x..,...x....|......,.......X.", gain = -13f, pan = 0.5f),
                perc(Kit.TR909, ".... .... . .... .. . mm.. mmmm ..", Drum.SHAKER to "o.,o.,o.o.,o.,o.",
                    Drum.CONGA_MUTE to ".......x........|..........x..x..", gain = -11f, pan = 0.2f),
                riff("glass", ".... .... . .... .1 . ..22 ..11 ..", "r:16 | r:5 b6:1 r:10 | r:16 | r:13 g#6:1 r:2",
                    "r:7 b6:1 g#6:1 r:7 | r:12 e6:1 r:1 g#6:1 r:1 | r:7 d#6:1 g#6:1 r:7 | r:12 c#6:1 r:1 a#6:1 r:1 | " +
                        "r:7 b6:1 g#6:1 r:7 | r:12 e6:1 r:1 g#6:1 r:1 | r:7 c#6:1 f#6:1 r:7 | r:12 d#6:1 r:1 g#6:1 r:1", gain = -9f,
                    pan = -0.3f, delay = 0.55f),
                use(Role.PAD, "pad-air", "11.. .... 1 .... 1. 1 .... 1111 1."),
            ) + fx("fx-sweep", gain = -13f)
        },
        bass = listOf("R.....r.R..r....|R.....r.R..r..5.", "R..r....R.....5.|R..r....R..r..a.", "R.....r.R..r..R.|R..r..r.R....r5."),
        factPt = "O minimal nasceu no começo dos anos 90, quando produtores de Detroit tiraram do techno tudo o que sobrava.",
        factEn = "Minimal was born in the early 1990s, when Detroit producers stripped techno down to the bone.",
    )

    private const val SKY = "f#5:3 d5:3 b4:2 f#5:4 e5:2 d5:2 | g5:3 d5:3 b4:2 d5:8 | f#5:3 d5:3 a4:2 f#5:4 e5:2 d5:2 | e5:6 c#5:2 e5:8 | " +
        "g5:3 e5:3 b4:2 g5:4 f#5:2 e5:2 | d5:3 g5:3 a5:2 b5:6 a5:2 | a5:3 e5:3 c#5:2 e5:4 g5:2 e5:2 | f#5:4 d5:4 b4:8"

    /** O tema chega com o dobro do tempo, uma oitava acima: no trance o drop é a melodia que a pausa prometeu. */
    private const val SKY_DROP = "b5:6 g5:6 d5:4 | c#6:6 a5:6 e5:4 | d6:6 b5:6 f#5:4 | e5:4 a5:4 c#6:8 | b5:6 g5:6 d5:4 | " +
        "g5:6 e6:6 b5:4 | c#6:6 a5:6 e5:4 | f#5:4 a5:4 b5:8"

    val TRANCE = Score(
        8, "ea08-ceu-aberto", "Céu Aberto", "Open Sky", ClubStyles.TRANCE, 138, 11, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | bVI | bIII | bVII | iv | bVI | bVII | i",
            'b' to "bVI | bVII | i | v | bVI | bVII | bVII | i",
            'd' to "bVI | bVII | i | bVII | bVI | iv | bVII | i",
        ),
        tunes = mapOf(
            "tema" to SKY,
            "tema2" to SKY.vary(4 to "e5:6 a4:2 c#5:4 e5:4", 6 to "d5:3 g5:3 b5:2 d6:6 c#6:2"),
            "asa" to "d5:6 b4:2 g5:8 | e5:6 c#5:2 a5:8 | f#5:6 d5:2 b5:8 | a5:6 f#5:2 c#5:8 | g5:6 d5:2 b5:8 | " +
                "c#5:4 e5:4 a5:8 | e5:4 a5:4 c#6:6 a5:2 | f#5:6 d5:2 b4:8",
            "asa2" to "d5:4 b4:4 g4:8 | e5:4 c#5:4 a4:8 | f#5:4 d5:4 b4:8 | a4:4 c#5:4 f#5:8 | g5:4 d5:4 b4:8 | " +
                "a5:4 e5:4 c#5:8 | e5:8 a5:4 c#6:4 | b5:12 r:4",
            "gancho" to SKY_DROP,
            "gancho2" to SKY_DROP.vary(
                2 to "c#6:6 a5:4 b5:2 c#6:4", 4 to "e5:4 a5:4 e6:8", 6 to "g5:4 b5:2 g6:6 e6:4", 7 to "c#6:6 a5:6 c#6:4",
            ),
            "volta" to SKY_DROP.vary(
                1 to "b5:6 g5:3 g5:3 d5:4", 2 to "a5:3 c#6:3 a5:3 a5:3 e5:2 a5:2", 3 to "d6:3 d6:3 b5:3 b5:3 f#5:2 b5:2",
                4 to "e5:2 a5:2 c#6:2 a5:2 e6:4 c#6:4", 7 to "a5:3 c#6:3 a5:3 a5:3 e5:2 a5:2", 6 to "g5:3 b5:3 e6:3 e6:3 b5:2 g5:2",
            ),
            "volta2" to SKY_DROP.vary(
                1 to "b5:6 g5:3 g5:3 d5:4", 2 to "a5:3 c#6:3 a5:3 a5:3 e5:2 a5:2", 3 to "d6:3 d6:3 b5:3 d6:3 f#6:2 d6:2",
                4 to "e6:6 c#6:2 a5:4 c#6:4", 6 to "g5:2 b5:2 e6:2 g6:6 e6:2 b5:2", 7 to "c#6:3 e6:3 c#6:3 a5:3 c#6:2 a5:2",
            ),
            "fim" to "g5:3 e5:3 b4:2 g5:4 f#5:2 e5:2 | g5:3 d5:3 b4:2 d5:8 | c#5:6 e5:6 r:4 | b4:16",
        ),
        form = """
            I 16 a
            K 8 a: tema
            U 8 a
            D/C 16 d: gancho gancho2
            K 16 b: _ _ asa2
            U 8 a
            D/C 16 d: volta volta2
            D/B 8 b: asa
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.TRANCE) {
            listOf(
                use(Role.MELODY, "supersaw"),
                use(Role.ARPEGGIO, "pluck", "1111 11 22 ..22 ..11 22 33.. 3333 1.", "0123012301230123",
                    "0121012301210123|0121012301230321", "0213021302130213|0213021303210213"),
                use(Role.HARMONY, "synth-choir", ".... .. .1 .... 1111 11 .... 2222 ..", "x---------------", "x-------x-------"),
                use(Role.BASS, "bass-gallop", "..11 .. .. 1111 .... .. 1111 1111 22"),
                use(Role.DRUMS, Kit.TR909.id, "llmm .. ## mmmm .... ## xxxx xxxx ml"),
                perc(Kit.TR909, ".... .. .. ..mm .... .. ..mm ..mm ..", Drum.RIDE to "..x...x...x...x.",
                    Drum.SNARE to "............o..o|.......o........", gain = -10f),
                use(Role.PAD, "synth-strings", ".... 11 11 ..11 1111 11 1111 ..11 11"),
                double("lead-sharp", ".... .. .. .... .... .. 1111 ..11 ..", semitones = 0, gain = -7f),
                riff(
                    "bell", "..11 .. .. .... 11.. .. .... ..11 .1",
                    "f#6:3 r:3 d6:3 r:7 | r:16 | a5:3 r:3 d6:3 r:7 | r:16 | e6:3 r:3 b5:3 r:7 | r:16 | a5:3 r:3 c#6:3 r:7 | r:16",
                    gain = -11f, pan = -0.4f, delay = 0.45f,
                ),
                // A resposta que o primeiro drop não tinha: sobe quando o tema desce.
                riff("synth-brass", ".... .. .. .... .... .. ..11 .... ..",
                    "r:8 d5:4 g5:4 | r:8 e5:4 a5:4 | r:8 f#5:4 b5:4 | a5:8 e5:8 | r:8 d5:4 g5:4 | r:8 g5:4 b5:4 | r:8 e5:4 a5:4 | f#5:16",
                    gain = -5f, pan = 0.3f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        bass = listOf(".rRr.rRr.rRr.rRr", "..R...R...R...R."),
        factPt = "O trance tomou forma em Frankfurt na virada dos anos 80 para os 90, em torno de melodias longas.",
        factEn = "Trance took shape in Frankfurt as the 1980s turned into the 1990s, built around long melodies.",
    )

    private const val FOREST = "f#4:1 r:1 f#4:1 g4:1 a4:2 f#4:2 c#5:2 r:1 a4:1 g4:2 f#4:2 | f#4:6 r:6 e4:2 g4:2 | " +
        "f#4:1 r:1 f#4:1 g4:1 a4:2 f#4:2 d5:2 r:1 c#5:1 b4:2 a4:2 | g4:4 d5:4 b4:6 r:2 | " +
        "f#4:1 r:1 f#4:1 g4:1 a4:2 f#4:2 c#5:2 r:1 a4:1 g4:2 f#4:2 | " +
        "a4:1 r:1 a4:1 b4:1 c#5:2 a4:2 f#5:6 e5:2 | g4:4 b4:2 d5:2 b4:8 | a4:4 f#4:8 r:4"

    private const val MIST = "d5:12 b4:4 | g4:8 b4:8 | c#5:12 a4:4 | b4:12 r:4 | d5:12 f#5:4 | b5:8 f#5:8 | g5:8 d5:8 | a4:4 f#4:12"

    private const val FOREST_DROP = "c#5:1 r:1 c#5:1 b4:1 a4:2 c#5:2 f#4:2 r:1 a4:1 b4:2 c#5:2 | c#5:6 r:4 f#5:2 e5:2 d5:2 | " +
        "d5:1 r:1 d5:1 c#5:1 b4:2 d5:2 f#4:2 r:1 b4:1 c#5:2 d5:2 | b4:4 g4:4 d5:6 r:2 | " +
        "c#5:1 r:1 c#5:1 b4:1 a4:2 c#5:2 f#4:2 r:1 a4:1 b4:2 c#5:2 | " +
        "f#5:1 r:1 f#5:1 e5:1 c#5:2 f#5:2 a5:6 g5:2 | g5:4 d5:4 b4:8 | a4:4 f#4:10 r:2"

    val PSYTRANCE = Score(
        9, "ea09-olho-da-mata", "Olho da Mata", "Eye of the Forest", ClubStyles.PSYTRANCE, 145, 6, ScaleKind.PHRYGIAN,
        chords = mapOf(
            'a' to "i | i | i | bII | i | i | bII | i",
            'b' to "bII | bII | i | bII | iv | iv | bII | i",
            'd' to "i | i | iv | bII | i | i | bII | i",
        ),
        tunes = mapOf(
            "tema" to FOREST,
            "tema2" to FOREST.vary(2 to "f#4:2 r:2 e4:2 r:2 f#4:4 g4:2 a4:2", 6 to "a4:1 r:1 c#5:1 d5:1 e5:2 c#5:2 a5:6 g5:2",
                7 to "d5:6 b4:2 g4:4 b4:4", 8 to "c#5:12 r:4"),
            "névoa" to MIST,
            "névoa2" to MIST.vary(5 to "d5:8 f#5:8", 6 to "b5:6 c#6:2 d6:8", 8 to "e5:4 f#5:12"),
            "gancho" to FOREST_DROP,
            "gancho2" to FOREST_DROP.vary(2 to "c#5:2 r:2 a4:2 c#5:2 f#5:4 e5:4", 6 to "f#5:1 r:1 f#5:1 g5:1 a5:2 f#5:2 c#6:6 a5:2",
                8 to "c#5:4 e5:4 a5:8"),
            "volta" to FOREST_DROP.vary(
                2 to "c#5:1 f#5:1 c#5:1 a4:1 b4:1 c#5:1 e5:1 f#5:1 c#5:2 f#5:2 e5:2 d5:2",
                4 to "b4:1 g4:1 b4:1 d5:1 g5:2 d5:2 b4:6 r:2", 6 to "f#5:1 a5:1 f#5:1 e5:1 c#5:1 e5:1 f#5:1 g5:1 a5:4 g5:2 f#5:2",
                7 to "g5:1 r:1 g5:1 d5:1 b4:2 d5:2 g4:4 b4:4", 8 to "c#5:4 g4:4 a4:8",
            ),
            "volta2" to FOREST_DROP.vary(
                1 to "f#5:1 r:1 f#5:1 e5:1 c#5:2 e5:2 a4:2 r:1 c#5:1 e5:2 f#5:2",
                2 to "c#5:1 f#5:1 a5:1 f#5:1 c#5:1 e5:1 f#5:1 e5:1 c#5:2 f#5:2 a5:2 g5:2",
                3 to "f#5:1 r:1 f#5:1 e5:1 d5:2 f#5:2 b4:2 r:1 d5:1 e5:2 f#5:2", 4 to "g5:1 d5:1 g5:1 b5:1 g5:2 d5:2 b4:6 r:2",
                5 to "f#5:1 r:1 f#5:1 e5:1 c#5:2 e5:2 a4:2 r:1 c#5:1 e5:2 f#5:2",
                6 to "f#5:1 a5:1 f#5:1 g5:1 a5:1 b5:1 a5:1 f#5:1 c#6:4 b5:2 a5:2", 7 to "g5:1 r:1 g5:1 b5:1 d5:2 g5:2 b4:4 d5:4",
                8 to "c#5:4 a4:2 e5:2 c#5:8",
            ),
            "fim" to "f#4:1 r:1 f#4:1 g4:1 a4:2 f#4:2 c#5:2 r:1 a4:1 g4:2 f#4:2 | f#4:6 r:6 e4:2 g4:2 | g4:4 b4:4 g4:4 r:4 | f#4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 a
            D/C 16 d: gancho gancho2
            K 16 b: névoa
            U 8 a
            D/C 16 d: volta volta2
            D/B 16 b: névoa névoa2
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.PSYTRANCE) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(
                    Role.ARPEGGIO, "square", "..11 ..11 11 2222 ..11 22 22.. 3333 33 1.", "0.12.01.2.10.213",
                        "01.2.0.1302.1.0.|01.2.0.1302.1.23", "0.0231.01203.213|0.0231.0120321.3",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.WAVE, 350f, 9000f, 8),
                        Motion(AutomationTarget.PAN, Motion.Shape.WAVE, -0.6f, 0.6f, 4),
                    ),
                ),
                use(Role.BASS, "bass-gallop", ".111 1111 .. 1111 .... .. 1111 2222 11 11"),
                use(Role.DRUMS, Kit.TECHNO.id, "llmm mmmm ## mmmm .... ## xxxx mmxx xx ml"),
                perc(
                    Kit.TAMBORZAO, ".... ..mm .. ..mm .... .. ..mm mmmm mm m.",
                    Drum.CONGA_MUTE to "..,x..x.,..x..x.|..,x,.x...,x..x,|..,x..x.,..x..x.|,.,x..x.,.,X..,.",
                    Drum.CONGA_OPEN to "X.....x...x.....|.......X......x.|X.....x...x.....|.......X.....x..",
                    // O toque grave só fecha a volta de quatro compassos: é ele que chama a volta seguinte.
                    Drum.CONGA_LOW to "................|................|................|..............X.", gain = -10f, pan = -0.3f,
                ),
                riff("theremin", ".... .... .. .... 1111 22 .... ..11 .. ..",
                    "r:12 d6:4 | b5:16 | r:16 | r:12 g5:4 | r:12 f#5:4 | b5:16 | r:12 d6:4 | c#6:16",
                    "r:12 c#6:4 | f#5:16 | r:16 | r:12 d6:4 | r:12 c#6:4 | a5:16 | r:12 g5:4 | f#5:16", gain = -13f,
                    reverb = 0.6f, delay = 0.5f, pan = 0.35f),
                riff("bass-acid", ".... .... .. ..11 .... .. ..11 ..33 22 ..",
                    "r:8 f#3:1 r:1 a3:1 f#3:1 r:2 c#4:1 r:1 | r:16 | r:8 b3:1 r:1 d4:1 b3:1 r:2 f#3:1 r:1 | r:16 | " +
                        "r:8 f#3:1 r:1 a3:1 f#3:1 r:2 c#4:1 r:1 | r:16 | r:8 g3:1 r:1 b3:1 g3:1 r:2 d4:1 r:1 | r:16",
                    "f#3:1 r:2 f#3:1 r:2 g3:1 r:2 a3:1 r:6 | r:10 g3:1 e3:1 g3:2 r:2",
                    "g3:1 r:2 g3:1 r:2 b3:1 r:2 d4:1 r:6 | r:16 | f#3:1 r:2 f#3:1 r:2 a3:1 r:2 c#4:1 r:6 | r:16 | " +
                        "b3:1 r:2 b3:1 r:2 d4:1 r:2 b3:1 r:6 | r:16 | g3:1 r:2 g3:1 r:2 b3:1 r:2 d4:1 r:6 | r:16",
                    gain = -9f, drive = 0.3f, pan = 0.15f),
                double("lead-hoover", ".... .... .. .... .... .. ..11 .... 11 ..", semitones = 0, gain = -7f),
                use(Role.PAD, "synth-choir", "11.. .... 11 .... 1111 11 .... 1111 .. 11"),
            ) + fx("fx-riser", "fx-siren", "fx-impact", "fx-sweep", gain = -10f)
        },
        factPt = "O psytrance descende do goa trance, criado nas festas das praias de Goa, na Índia.",
        factEn = "Psytrance descends from Goa trance, which grew out of beach parties in Goa, India.",
    )

    val all = listOf(DETROIT, HARD_TECHNO, MELODIC_TECHNO, MINIMAL, TRANCE, PSYTRANCE)
}
