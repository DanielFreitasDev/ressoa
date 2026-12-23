package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Motion

/** Bumbo quebrado: aqui o balanço mora no espaço entre as batidas. */
object StreetScores {
    private const val CITY = "d#5:6 r:2 b4:2 c#5:2 d#5:4 | f#5:6 d#5:10 | b4:6 r:2 g#4:2 b4:2 d#5:4 | a#4:12 r:4 | " +
        "d#5:6 r:2 b4:2 c#5:2 d#5:4 | f#5:6 g#5:2 b5:8 | a#5:6 f#5:2 c#5:8 | b4:4 a#4:4 g#4:8"
    private const val TUNNEL = "e5:3 c#5:3 g#4:2 b4:4 c#5:4 | c#5:3 a#4:3 f#4:2 a#4:8 | d#5:3 b4:3 f#4:2 b4:4 d#5:4 | c#5:6 a#4:10 | " +
        "e5:3 b4:3 g#4:2 e5:4 b4:4 | a#5:3 f#5:3 c#5:2 f#5:8 | f#5:3 d#5:3 a#4:2 d#5:4 c#5:4 | b4:4 a#4:4 g#4:8"

    val DRUM_AND_BASS = Score(
        17, "ea17-cidade-acesa", "Cidade Acesa", "City Lit Up", ClubStyles.DRUM_AND_BASS, 174, 8, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i9 | i9 | bVImaj7 | bVII | i9 | i9 | bVII | i9",
            'b' to "iv7 | bVII | bIII | v7 | bVI | bVII | v7 | i",
        ),
        tunes = mapOf(
            "tema" to CITY,
            "tema2" to CITY.vary(2 to "f#5:6 d#5:4 b4:2 d#5:4", 6 to "f#5:4 b5:4 d#6:8"),
            "túnel" to TUNNEL,
            "túnel2" to TUNNEL.vary(2 to "c#5:3 a#4:3 f#4:2 c#5:8", 6 to "a#5:3 f#5:3 a#5:2 c#6:8", 7 to "a#5:3 f#5:3 d#5:2 a#4:4 c#5:4"),
            "fim" to "d#5:6 r:2 b4:2 c#5:2 d#5:4 | f#5:6 d#5:10 | c#5:6 a#4:6 r:4 | g#4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 a
            D/A 32 a: tema tema tema2 tema
            K 16 b: _ _ túnel
            U 8 b
            D/A 16 a: tema tema2
            D/B 16 b: túnel túnel2
            O 12 a: _ _ fim
        """,
        layers = with(ClubStyles.DRUM_AND_BASS) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.ARPEGGIO, "pluck", "..11 1111 11 ..11..22 2222 11 1122 2222 11.", "0-1-2-3-1-2-0-2-",
                    "0---2---3-2-1---|0---3---2-3-1---"),
                use(Role.BASS, "bass-reese", ".... ..33 .. 11112222 .... .. 2222 1122 333"),
                use(Role.SUB, "sub", "...1 1111 .. 11111111 .... .. 1111 1111 111"),
                use(Role.DRUMS, Kit.BREAKS.id, "..lm mmmm ## mmmmxxxx ...t ## xxxx xxxx mll"),
                perc(Kit.TR909, ".... .... .. ....mmmm .... .. mmmm mmmm ...", Drum.RIDE to "x...x...x...x...",
                    Drum.SHAKER to "o.xoo.xoo.xoo.xo", gain = -13f, pan = 0.3f),
                use(Role.PAD, "pad-air", "1111 11.. 11 1111.... 1111 11 1111 1111 111"),
                riff("fm-keys", ".... .... .. ........ .... .. 1111 1111 ...", "r:6 d#5+f#5+b5:4 r:6 | r:16", gain = -9f, reverb = 0.4f,
                    delay = 0.35f, pan = -0.25f),
                riff("synth-choir", ".... .... .. ........ ..11 .1 .... 1111 ...", "g#5:16 | f#5:16 | f#5:16 | f#5:12 r:4", gain = -12f,
                    reverb = 0.6f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep", gain = -10f)
        },
        bass = listOf("R---------R-----|R---------R---a-", "R-----..r-R---5-|R---------R-----", "R---------------"),
        factPt = "O drum and bass saiu do jungle em meados dos anos 90 e corre entre 165 e 185 batidas por minuto.",
        factEn = "Drum and bass grew out of jungle in the mid-1990s and runs at 165 to 185 beats per minute.",
    )

    private const val YARD = "e5:4 g5:2 a5:2 e5:4 r:2 d5:2 | c5:6 a4:6 r:4 | d5:4 f#5:2 a5:2 d5:4 r:2 c5:2 | b4:12 r:4 | " +
        "e5:4 g5:2 a5:2 e5:4 r:2 g5:2 | a5:6 b5:2 a5:8 | g5:6 d5:2 b4:8 | c5:4 b4:4 a4:8"
    private const val PORCH = "d5:2 b4:2 d5:4 g5:4 d5:4 | f#5:2 d5:2 a4:4 d5:8 | e5:2 c5:2 e5:4 g5:4 e5:4 | d5:4 b4:4 g4:8 | " +
        "d5:2 b4:2 d5:4 g5:4 b5:4 | a5:2 f#5:2 d5:4 a5:8 | g5:2 e5:2 b4:4 d5:8 | c5:4 b4:4 a4:8"

    val JUNGLE = Score(
        18, "ea18-quintal-de-bambu", "Quintal de Bambu", "Bamboo Yard", ClubStyles.JUNGLE, 165, 9, ScaleKind.DORIAN,
        chords = mapOf(
            'a' to "i7 | i7 | IV | v7 | i7 | IV | bVII | i7",
            'b' to "bVII | IV | i7 | v7 | bVII | IV | v7 | i7",
        ),
        tunes = mapOf(
            "tema" to YARD,
            "tema2" to YARD.vary(6 to "a5:4 c6:4 d6:8", 7 to "b5:6 g5:2 d5:8", 8 to "e5:4 c5:4 a4:8"),
            "varanda" to PORCH,
            "varanda2" to PORCH.vary(5 to "d5:2 b4:2 d5:4 g5:4 a5:4", 6 to "a5:2 f#5:2 a5:4 d6:8", 7 to "b5:2 g5:2 e5:4 d5:8"),
            "fim" to "e5:4 g5:2 a5:2 e5:4 r:2 d5:2 | f#5:6 d5:6 r:4 | d5:6 b4:6 r:4 | a4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/A 24 a: tema tema2 tema
            K 16 b: varanda
            U 8 a
            D/A 16 a: tema tema2
            D/B 16 b: varanda varanda2
            O 12 a: _ _ fim
        """,
        layers = with(ClubStyles.JUNGLE) {
            listOf(
                use(Role.MELODY, "synth-flute"),
                use(Role.HARMONY, "house-organ", "..11 1111 . 111122 11.. .. 2222 3333 11.", "....x.......x...", "....x..x....x...",
                    "..x.x.....x.x..x"),
                use(Role.BASS, "bass-round", ".... ..33 . 111122 .... .. 1122 2211 333"),
                use(Role.DRUMS, Kit.BREAKS.id, "llmm mmmm # mmmxxx ..tt ## xxxx xxxx mll"),
                perc(Kit.TR808, ".... ..mm . ..mmmm .... .. mmmm mmmm ...", Drum.CONGA_OPEN to "...x..x....x..x.",
                    Drum.CLAVES to "x.....x.....x...", gain = -11f, pan = -0.35f),
                use(Role.PAD, "pad-warm", "1111 ..11 1 ...... 1111 11 1111 1111 111"),
                riff("fx-siren", ".... .... . 1..... ...1 .. 1... 1... ...", "a5:4 r:4 a5:4 r:4 | r:16 | r:16 | r:16", gain = -15f,
                    delay = 0.6f, reverb = 0.4f),
                use(Role.COUNTER, "synth-strings", ".... .... . ...... .... .. ..11 1111 ..."),
                riff("bell", ".... ..11 . ..11.. ..11 .. 1111 .... ...", "r:12 c6:2 e6:2 | r:16 | r:12 a5:2 d6:2 | r:16", gain = -12f,
                    delay = 0.5f, pan = 0.35f),
            ) + fx("fx-riser", "fx-sweep", gain = -10f)
        },
        bass = listOf(
            "R-----..r-R-..5-|R-r-..5---R--r--|R-----R-..5-R---|R--R--..5-.R--5-",
                "R---..5-..R-....|R-r-....R-5-....|R-....R-..5-R-..|R--r--5-...R----",
            "R-----..r-R-....|R-r-......R-----",
        ),
        factPt = "O jungle nasceu nas raves britânicas, somando baterias picotadas ao grave dos sound systems jamaicanos.",
        factEn = "Jungle was born at British raves, joining chopped-up breaks to the bass of Jamaican sound systems.",
    )

    private const val ARCADE = "e4:1 r:1 g4:2 a4:2 r:1 b4:1 r:2 a4:2 g4:2 e4:2 | d4:2 e4:6 r:8 | " +
        "a4:1 r:1 c#5:2 e5:2 r:1 c#5:1 r:2 b4:2 a4:2 g4:2 | " +
        "f#4:6 a4:2 d5:6 r:2 | e4:1 r:1 g4:2 a4:2 r:1 b4:1 r:2 a4:2 g4:2 e4:2 | g4:1 r:1 b4:2 d5:2 r:1 e5:1 r:2 g5:4 e5:2 | " +
        "f#5:3 d5:3 a4:2 d5:4 b4:4 | g4:3 f#4:3 e4:8 r:2"

    val BREAKBEAT = Score(
        19, "ea19-ficha-dourada", "Ficha Dourada", "Golden Token", ClubStyles.BREAKBEAT, 132, 4, ScaleKind.DORIAN,
        chords = mapOf(
            'a' to "i | i | IV | bVII | i | i | bVII | i",
            'b' to "IV | IV | v7 | v7 | IV | IV | bVII | i",
        ),
        tunes = mapOf(
            "tema" to ARCADE,
            "tema2" to ARCADE.vary(2 to "d4:2 e4:4 r:4 b3:2 d4:2 e4:2", 6 to "g4:1 r:1 b4:2 d5:2 r:1 e5:1 r:2 b5:4 g5:2"),
            "bônus" to "c#5:8 a4:4 e5:4 | c#5:12 b4:4 | d5:8 b4:4 f#5:4 | a4:12 r:4 | c#5:8 e5:4 a5:4 | c#6:8 a5:8 | " +
                "a5:8 f#5:4 d5:4 | e5:12 r:4",
            "fim" to "e4:1 r:1 g4:2 a4:2 r:1 b4:1 r:2 a4:2 g4:2 e4:2 | d4:2 e4:6 r:8 | a4:4 f#4:4 d4:4 r:4 | e4:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 8 b
            D/A 16 a: tema tema2
            K 8 b: bônus
            U 8 b
            D/B 8 b: bônus
            D/A 24 a: tema tema2 tema
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.BREAKBEAT) {
            listOf(
                use(Role.MELODY, "square"),
                use(Role.HARMONY, "house-organ", ".. ..11 .1 2222 11 11 33 222233 1.", "x..x..x.....x...",
                    "..x..x....x..x..|..x..x....x.x.x.", "x-....x-....x-..|x-..x-....x-x-.."),
                use(Role.BASS, "bass-acid", ".1 1111 .. 2222 .. .. 33 222233 11"),
                use(Role.SUB, "sub", ".. 1111 .. 1111 .. .. 11 111111 11"),
                use(Role.DRUMS, Kit.BREAKS.id, "lm mmmm ## mmxx .t ## xx xxxxxx ml"),
                perc(Kit.TR808, ".. ..mm .. mmmm .. .. mm mmmmmm m.", Drum.COWBELL to "x..x..x...x..x..",
                    Drum.CONGA_LOW to "......x......x..", gain = -12f, pan = 0.4f),
                use(Role.PAD, "synth-strings", "1. .... 11 .... 11 11 11 ....11 1."),
                riff("synth-brass", ".. .... .. ..11 .. .. .. 111111 ..", "r:14 e5+g5:2 | r:6 d5+g5:1 r:9", gain = -8f, pan = -0.3f),
                riff("chip-lead", ".. .... .. .... .. .1 .. ..11.. ..", "e6:1 b5:1 g5:1 e5:1 r:12 | r:16", gain = -13f, delay = 0.4f,
                    pan = 0.3f),
            ) + fx("fx-riser", "fx-impact", "fx-sweep")
        },
        bass = listOf("R.R...8...R...5.|R..R....R.R..8a.", "R-....R...R.8.R.|R-.R......R..5a.", "R.8...R...R...8.|R..R....8.R..R5."),
        factPt = "Boa parte das batidas quebradas vem de uma pausa de 7 segundos gravada em 1969: o Amen break.",
        factEn = "Much of breakbeat goes back to one 7-second drum pause recorded in 1969: the Amen break.",
    )

    private const val TINT = "r:2 f5:1 r:1 f5:2 ab5:1 r:3 f5:2 eb5:2 db5:2 | r:2 bb4:1 r:1 db5:2 eb5:6 r:4 | " +
        "r:2 db5:1 r:1 db5:2 f5:1 r:3 db5:2 c5:2 bb4:2 | " +
        "r:2 ab4:2 c5:2 eb5:8 r:2 | r:2 f5:1 r:1 f5:2 ab5:1 r:3 f5:2 eb5:2 db5:2 | r:2 bb5:1 r:1 ab5:2 gb5:6 eb5:4 | " +
        "r:2 c5:1 r:1 eb5:2 f5:1 r:3 eb5:2 c5:2 ab4:2 | r:2 c5:2 ab4:2 bb4:8 r:2"
    private const val SMOKED = "f5:6 db5:10 | eb5:6 c5:10 | db5:6 bb4:6 gb4:4 | ab4:12 r:4 | f5:6 db5:6 f5:4 | ab5:6 c6:10 | " +
        "ab5:6 eb5:6 c5:4 | db5:4 c5:4 bb4:8"

    val UK_GARAGE = Score(
        20, "ea20-vidro-fume", "Vidro Fumê", "Tinted Glass", ClubStyles.UK_GARAGE, 132, 10, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i9 | iv9 | bVImaj7 | v7 | i9 | iv9 | v7 | i9",
            'b' to "bVImaj7 | v7 | iv9 | v7 | bVImaj7 | v7 | bVII | i9",
        ),
        tunes = mapOf(
            "tema" to TINT,
            "tema2" to TINT.vary(6 to "r:2 f5:1 r:1 ab5:2 db6:6 bb5:4", 7 to "r:2 ab5:1 r:1 f5:2 eb5:1 r:3 c5:2 eb5:2 c5:2"),
            "fumaça" to SMOKED,
            "fumaça2" to SMOKED.vary(2 to "eb5:6 ab5:6 eb5:4", 6 to "ab5:6 c6:6 eb6:4", 7 to "c6:6 ab5:6 eb5:4"),
            "fim" to "r:2 f5:1 r:1 f5:2 ab5:1 r:3 f5:2 eb5:2 db5:2 | r:2 bb4:1 r:1 db5:2 eb5:6 r:4 | r:2 ab4:2 c5:2 eb5:6 r:4 | bb4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/A 16 a: tema tema2
            B 8 b: fumaça
            K 8 b
            U 4 a
            D/A 16 a: tema tema2
            D/B 16 b: fumaça fumaça2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.UK_GARAGE) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.HARMONY, "house-organ", "..11 1111 . 1122 33 .1 . 2222 1133 11", "..x..x....x..x..|..x..x....x...x.",
                    "x..x...x..x.....|x..x...x..x..x..", "x-----x-..x-----"),
                // O baixo responde à melodia: fala quando ela respira.
                use(Role.BASS, "bass-round", "...1 1111 . 2222 11 .. . 2222 3322 11"),
                use(Role.SUB, "sub", ".... 1111 . 1111 11 .. . 1111 1111 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm # mmxx mm .t # xxxx xxxx ml"),
                perc(Kit.TR808, ".... ..mm . mmmm .. .. . mmmm mmmm m.", Drum.RIM to "...x..x..x....x.|.x....x..x..x...",
                    Drum.WOODBLOCK to "......x.......x.", gain = -11f, pan = 0.35f),
                use(Role.PAD, "pad-air", "11.. .... 1 .... 11 11 1 ..11 1111 11"),
                riff("synth-choir", ".... .... . ..11 .. .. . 1111 1111 ..",
                    "r:16 | r:12 gb5:1 r:1 bb5:1 r:1 | r:16 | r:12 eb5:1 r:1 c5:2", gain = -8f, pan = -0.3f, delay = 0.35f),
                riff("bell", "..11 .... . .... .1 2. . .... 2222 ..", "f6:2 r:14 | r:6 db6:2 r:8 | r:16 | c6:2 r:14",
                    "f6:2 r:14 | r:6 c6:2 r:8 | r:16 | eb6:2 r:14", gain = -12f,
                    delay = 0.5f, pan = 0.4f),
            ) + fx("fx-sweep", "fx-impact", gain = -10f)
        },
        bass = listOf("R..R..5...R..8..|R..8......R.5.7.", "R..8..R...R...5.|R......R..R..3a.", "R-....8...R-..5.|R......8..R-..7."),
        factPt = "O UK garage acelerou o garage americano para perto de 130 batidas e atrasou de leve os contratempos.",
        factEn = "UK garage sped American garage up to about 130 beats per minute and nudged the off-beats late.",
    )

    private const val GIANT = "c5:6 f5:2 ab5:4 g5:4 | f5:6 c5:6 r:4 | db5:6 f5:2 ab5:4 f5:4 | g5:6 e5:2 c5:8 | c5:6 f5:2 ab5:4 g5:4 | " +
        "f5:6 ab5:2 c6:8 | " +
        "g5:6 bb5:2 e5:8 | f5:12 r:4"
    private const val STEPS = "f4:2 r:7 ab4:3 g4:2 e4:2 | f4:4 r:12 | gb4:2 r:7 bb4:3 ab4:2 gb4:2 | g4:4 e4:4 c5:8 | " +
        "f4:2 r:7 ab4:3 g4:2 e4:2 | " +
        "f4:2 r:6 c5:4 f5:4 | e5:6 c5:2 g4:8 | ab4:4 g4:4 f4:8"

    val DUBSTEP = Score(
        21, "ea21-gigante-adormecido", "Gigante Adormecido", "Sleeping Giant", ClubStyles.DUBSTEP, 140, 5, ScaleKind.HARMONIC_MINOR,
        chords = mapOf(
            'a' to "i | i | bVI | V | i | i | V | i",
            'b' to "bVI | bVI | bII | V | bVI | i | V | i",
        ),
        tunes = mapOf(
            "tema" to GIANT,
            "tema2" to GIANT.vary(2 to "f5:6 ab5:2 c5:8", 6 to "f5:4 c6:4 f6:8"),
            "passos" to STEPS,
            "passos2" to STEPS.vary(2 to "f4:2 r:6 db4:2 r:2 ab4:2 r:2", 6 to "f4:2 r:6 c5:4 ab5:4", 7 to "g5:6 e5:2 c5:8"),
            "fim" to "c5:6 f5:2 ab5:4 g5:4 | f5:6 c5:6 r:4 | e5:6 c5:6 r:4 | f5:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 8 a
            D/B 16 b: passos passos2
            K 16 a: tema tema2
            U 8 a
            D/A 16 a: tema tema2
            D/B 8 b: passos
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.DUBSTEP) {
            listOf(
                use(Role.MELODY, "bell"),
                use(
                    Role.BASS, "bass-wobble", ".. .... .. 1122 .... .. 3333 1122 11",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 450f, 7500f, 4),
                        Motion(
                            AutomationTarget.MODULATION, Motion.Shape.STEPS, 0f, 1f, 4,
                            listOf(0.25f, 0.25f, 0.5f, 0.75f, 0.25f, 0.5f, 1f, 0.5f, 0.25f, 0.75f, 0.5f, 0.25f, 1f, 1f, 0.5f, 0.75f),
                        ),
                    ),
                ),
                riff("bass-growl", ".. .... .. ..11 .... .. ..11 2222 ..",
                    "r:16 | r:8 f3:1 r:1 f3:1 ab3:1 r:4 | r:16 | r:10 g3:1 e3:1 g3:2 c4:2",
                    "r:8 f3:2 r:1 f3:1 ab3:2 r:2 | r:16 | r:8 gb3:2 r:1 gb3:1 bb3:2 r:2 | r:16 | " +
                        "r:8 f3:2 r:1 f3:1 ab3:2 r:2 | r:16 | r:8 g3:2 r:1 g3:1 c4:2 r:2 | r:16", gain = -5f, drive = 0.5f, pan = 0f,
                    reverb = 0.08f, delay = 0f),
                use(Role.SUB, "sub", ".. ..11 .. 1111 .... .. 1111 1111 11"),
                use(Role.DRUMS, Kit.TRAP.id, "ll mmmm ## mmxx ...t ## xxxx xxxx ml"),
                perc(Kit.TR909, ".. .... .. ..mm .... .. mmmm mmmm ..", Drum.HAT_CLOSED to "o.ooo.oxo.ooo.xo",
                    Drum.TOM_LOW to "...........x..x.|................", gain = -10f, pan = 0.25f),
                use(Role.ARPEGGIO, "glass", "11 1111 22 .... 1111 22 .... .... 1.", "0---2---1---3---",
                    "0-..2-..3-..1-..|0-..2-..3-..2-1-"),
                use(Role.PAD, "synth-choir", "11 ..11 11 .... 1111 11 1111 .... 11"),
                use(Role.HARMONY, "synth-brass", ".. .... .. .... .... .. 1111 2222 ..", "x-..........x-..|......x-........",
                    "......x-..x-....|x-..........x-.."),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        bass = listOf("R-------R-----R-|R-----R-R---5---", "R-----------R-R-|R-----R-8---R-a-", "R---------------|R-----R---------"),
        factPt = "O dubstep nasceu no sul de Londres no começo dos anos 2000, em noites para poucos e com muito grave.",
        factEn = "Dubstep was born in South London in the early 2000s, at small nights with enormous bass.",
    )

    private const val CROWN = "f#4:3 a4:3 c#5:4 d5:2 c#5:4 | a4:3 g#4:3 f#4:6 r:4 | f#4:3 a4:3 d5:4 e5:2 d5:4 | g#4:6 b4:2 c#5:8 | " +
        "f#4:3 a4:3 c#5:4 d5:2 c#5:4 | a4:3 c#5:3 f#5:6 e5:4 | c#5:3 g#4:3 f4:4 g#4:2 b4:4 | a4:3 g#4:3 f#4:8 r:2"

    val TRAP = Score(
        22, "ea22-coroa-de-papel", "Coroa de Papel", "Paper Crown", ClubStyles.TRAP, 145, 6, ScaleKind.HARMONIC_MINOR,
        chords = mapOf(
            'a' to "i | i | bVI | V | i | i | V | i",
            'b' to "iv | iv | i | V | bVI | iv | V | i",
        ),
        tunes = mapOf(
            "tema" to CROWN,
            "tema2" to CROWN.vary(2 to "a4:3 g#4:3 f#4:4 r:2 c#4:2 f#4:2", 6 to "a4:3 c#5:3 a5:6 g#5:4",
                7 to "f5:3 c#5:3 g#4:4 b4:2 g#4:4"),
            "recorte" to "d5:2 b4:2 d5:2 f#5:2 d5:4 b4:4 | d5:2 e5:2 f#5:4 b4:8 | c#5:2 a4:2 c#5:2 f#5:2 c#5:4 a4:4 | g#4:4 b4:4 c#5:8 | " +
                "d5:2 a4:2 d5:2 f#5:2 a5:4 f#5:4 | b5:4 a5:2 f#5:2 d5:8 | c#5:2 f5:2 g#5:4 f5:4 c#5:4 | a4:4 g#4:4 f#4:8",
            "fim" to "f#4:3 a4:3 c#5:4 d5:2 c#5:4 | a4:3 g#4:3 f#4:6 r:4 | g#4:4 f4:4 g#4:4 r:4 | f#4:16",
        ),
        form = """
            I 8 a
            K 8 b: recorte
            U 8 a
            D/A 16 a: tema tema2
            K 8 b: recorte
            C 8 a: tema
            U 8 a
            D/A 16 a: tema tema2
            D/B 8 b: recorte
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.TRAP) {
            listOf(
                use(Role.MELODY, "lead-hoover"),
                use(Role.ARPEGGIO, "string-pluck", "11 11 22 .... 11 22 22 .... 2222 1.", "0-2-3-2-1-2-3-1-", "0.1.2.0.1.2.3.2."),
                use(Role.BASS, "bass-808", ".. .. .. 1122 .. .. .. 1122 3322 11"),
                riff("bass-pluck", ".. .. .. ..11 .. .. .. 1111 1111 ..", "r:14 f#3:1 r:1 | r:10 c#3:1 r:1 f#3:1 r:3", gain = -8f,
                    drive = 0.3f, pan = 0f, delay = 0f),
                use(Role.DRUMS, Kit.TRAP.id, "ll mm ## mmxx .. tt ## xxxx xxxx ml"),
                use(Role.HARMONY, "synth-brass", ".. .. .. 1111 .. .. .. 2222 2222 11", "x-....x-........",
                    "x-..x-....x-....|x-....x-..x-x-.."),
                use(Role.PAD, "synth-choir", "11 11 11 .... 11 .1 11 .... 1111 11"),
                riff("lead-sharp", ".. .. .. .... .. .. .. ..11 1111 ..",
                    "r:12 f#5:1 f#5:1 a5:1 f#5:1 | r:16 | r:16 | r:12 f5:1 g#5:1 f5:1 c#5:1", gain = -10f, pan = 0.3f),
                perc(Kit.TR808, ".. .. .. ..mm .. .. .. mmmm mmmm ..", Drum.COWBELL to "x..x..x..x..x...", Drum.CLAP to "........x.....x.",
                    gain = -12f, pan = -0.3f),
            ) + fx("fx-riser", "fx-impact", "fx-siren", gain = -9f)
        },
        bass = listOf("R-----R-------R-|--R---R---5-----", "R-----R-------8-|..R---R---R---a-", "R-----R-------RR|..R---R---R-5-a-"),
        factPt = "O baixo do trap é o próprio bumbo de uma 808, afinado e com a cauda esticada até virar nota.",
        factEn = "The trap bass is the kick of an 808 itself, tuned and stretched until it becomes a note.",
    )

    private const val COTTON = "c5:2 eb5:2 ab5:4 r:2 g5:2 eb5:4 | eb5:2 f5:2 g5:8 r:4 | c5:2 eb5:2 ab5:4 r:2 bb5:2 ab5:4 | " +
        "g5:6 eb5:2 bb4:8 | " +
        "c5:2 eb5:2 ab5:4 r:2 g5:2 eb5:4 | eb5:2 g5:2 bb5:4 c6:8 | bb5:6 g5:2 eb5:4 f5:4 | eb5:4 c5:4 ab4:8"
    private const val CLOUD = "f5:6 ab5:10 | g5:6 eb5:10 | ab5:6 f5:10 | eb5:6 bb4:8 r:2 | f5:6 ab5:10 | bb5:6 eb6:10 | bb5:6 g5:10 | " +
        "ab5:12 r:4"

    val FUTURE_BASS = Score(
        23, "ea23-algodao-doce", "Algodão-Doce", "Cotton Candy", ClubStyles.FUTURE_BASS, 150, 8, ScaleKind.MAJOR,
        chords = mapOf(
            'a' to "IVmaj7 | iii7 | vi7 | V | IVmaj7 | iii7 | V | Imaj7",
            'b' to "IVmaj7 | V | vi7 | V | IVmaj7 | V | V | I",
        ),
        tunes = mapOf(
            "tema" to COTTON,
            "tema2" to COTTON.vary(2 to "eb5:2 f5:2 g5:4 bb5:4 g5:4", 6 to "eb5:2 g5:2 c6:4 eb6:8"),
            "nuvem" to CLOUD,
            "nuvem2" to CLOUD.vary(2 to "g5:6 bb5:10", 6 to "bb5:4 eb6:4 g6:8", 7 to "eb6:6 bb5:10"),
            "fim" to "c5:2 eb5:2 ab5:4 r:2 g5:2 eb5:4 | eb5:2 f5:2 g5:8 r:4 | g5:4 eb5:4 bb4:4 r:4 | ab4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 b
            D/A 16 a: tema tema2
            K 16 b: nuvem
            U 8 b
            D/B 16 b: nuvem nuvem2
            D/A 16 a: tema tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.FUTURE_BASS) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.HARMONY, "supersaw", ".... .... .. 1122 .... .. 3333 2222 1.", "X.x.x.X.x.x.X.x.",
                    "X-..x.x.X-..x.x.|X-..x.x.X.x.X.x.", "X-....X-..X-....|X-....X-..X-X-x."),
                use(Role.ARPEGGIO, "glass", "1111 1111 22 .... 1111 22 1111 2222 1.", "0-1-2-3-2-1-2-3-",
                    "0.12.3.20.12.3.1|0.12.3.20.13.2.3"),
                use(Role.BASS, "bass-reese", ".... ..11 .. 1122 .... .. 1122 1122 11"),
                use(Role.SUB, "sub", ".... 1111 .. 1111 .... .. 1111 1111 11"),
                use(Role.DRUMS, Kit.TRAP.id, "..ll mmmm ## mmxx ..tt ## xxxx xxxx ml"),
                use(Role.PAD, "pad-warm", "1111 ..11 11 .... 1111 11 1111 1111 11"),
                riff("synth-choir", ".... .... .. ..11 .... .1 1111 1111 ..",
                    "r:4 eb5:1 r:1 ab5:1 r:1 c6:2 r:6 | r:16 | r:4 c5:1 r:1 eb5:1 r:1 ab5:2 r:6 | r:12 bb5:1 g5:1 eb5:2 | " +
                        "r:4 eb5:1 r:1 ab5:1 r:1 c6:2 r:6 | r:16 | r:4 bb4:1 r:1 eb5:1 r:1 g5:2 r:6 | r:12 bb5:1 g5:1 eb5:2", gain = -8f,
                    pan = 0.3f, delay = 0.35f),
                riff("bell", "..11 .... .. .... ..11 .. .... 1111 ..", "ab6:2 r:2 eb6:2 r:10 | r:16 | c6:2 r:2 ab6:2 r:10 | r:16",
                    gain = -12f, pan = -0.35f, delay = 0.45f),
                double("supersaw", ".... .... .. .... .... .. .... 1111 ..", semitones = 12, gain = -13f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        factPt = "No future bass o volume e o filtro dos acordes abrem e fecham sem parar: é por isso que eles pulsam.",
        factEn = "In future bass the chords keep opening and closing in volume and filter: that is why they pulse.",
    )

    val all = listOf(DRUM_AND_BASS, JUNGLE, BREAKBEAT, UK_GARAGE, DUBSTEP, TRAP, FUTURE_BASS)
}
