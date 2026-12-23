package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Motion

/** Techno e trance: a repetição como viagem. */
object TechnoScores {
    private const val STARS = "r:3 c#5:3 e5:4 c#5:2 b4:4 | a4:6 r:4 g#4:2 a4:4 | r:3 b4:3 d#5:4 b4:2 a4:4 | g#4:12 r:4 | " +
        "r:3 c#5:3 e5:4 c#5:2 b4:4 | a4:6 r:4 c#5:2 e5:4 | r:3 g#5:3 b5:4 g#5:2 e5:4 | c#5:6 a4:2 f#4:8"

    val DETROIT = Score(
        4, "ea04-fabrica-de-estrelas", "Fábrica de Estrelas", "Star Factory", ClubStyles.DETROIT_TECHNO, 130, 6, ScaleKind.DORIAN,
        chords = mapOf(
            'a' to "i9 | i9 | IV | v7 | i9 | i9 | bVII | i9",
            'b' to "bVII | bVII | IV | v7 | bVII | IV | v7 | i9",
        ),
        tunes = mapOf(
            "tema" to STARS,
            "tema2" to STARS.vary(6 to "a4:4 c#5:4 e5:4 c#6:4", 7 to "r:3 b5:3 g#5:4 e5:2 b4:4"),
            "órbita" to "b4:4 g#4:4 e5:8 | b4:12 r:4 | b4:4 f#4:4 d#5:8 | c#5:12 r:4 | b4:4 g#4:4 b4:8 | f#5:4 d#5:4 b5:8 | " +
                "g#5:8 e5:8 | c#5:4 a4:4 f#4:8",
            "fim" to "r:3 c#5:3 e5:4 c#5:2 b4:4 | a4:6 r:4 g#4:2 a4:4 | g#4:6 e4:6 r:4 | f#4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/A 16 a: tema tema2
            K 16 b: _ _ órbita
            U 8 a
            D/A 16 a: tema tema2
            D/B 8 b: órbita
            O 12 a: _ _ fim
        """,
        layers = with(ClubStyles.DETROIT_TECHNO) {
            listOf(
                use(Role.MELODY, "bell"),
                use(
                    Role.HARMONY, "chord-stab", "..11 1111 1 2222 ..11 1. 2222 33 11.", "...x..x.........",
                        "x..x..x...x.....|x..x..x......x..", "x-....x-....x-..",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 500f, 7500f, 8),
                        Motion(AutomationTarget.DELAY, Motion.Shape.WAVE, 0.1f, 0.6f, 8),
                    ),
                ),
                use(Role.BASS, "bass-pluck", ".111 1111 . 1111 .... .. 2222 22 111"),
                use(Role.SUB, "sub", "...1 1111 . 1111 .... .. 1111 11 111"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm # mmxx ..tt ## xxxx xx mll"),
                perc(Kit.TR909, ".... ..mm . mmmm .... .. mmmm mm m..", Drum.RIDE to "x.x.x.x.x.x.x.x.",
                    Drum.TOM_HIGH to "......x....x....|...x............", gain = -9f, pan = 0.25f),
                use(Role.PAD, "synth-strings", ".... ..11 1 .... 1111 11 ..11 11 1.."),
                riff("synth-strings", ".... .... . .... .... .. 1111 .. ...", "c#6:16 | r:16 | d#6:16 | b5:8 r:8", gain = -11f,
                    pan = -0.25f, reverb = 0.5f),
            ) + fx("fx-sweep", "fx-impact", "fx-downlifter", gain = -9f)
        },
        factPt = "O nome techno pegou no mundo com uma coletânea britânica de 1988 dedicada aos produtores de Detroit.",
        factEn = "The name techno spread worldwide with a 1988 British compilation devoted to Detroit producers.",
    )

    private const val CELLAR = "e4:2 e4:1 r:1 e4:2 g4:2 e4:2 r:2 f4:2 e4:2 | e4:2 e4:1 r:1 e4:2 g4:2 b4:4 a4:4 | " +
        "e4:2 e4:1 r:1 e4:2 g4:2 e4:2 r:2 d4:2 e4:2 | f4:4 a4:4 c5:6 r:2 | e4:2 e4:1 r:1 e4:2 g4:2 e4:2 r:2 f4:2 e4:2 | " +
        "g4:2 g4:1 r:1 g4:2 b4:2 e5:6 d5:2 | c5:4 a4:4 f4:8 | e4:12 r:4"
    private const val SMOKE = "b4:8 g4:8 | e5:16 | c5:8 a4:8 | f5:12 r:4 | g4:8 b4:8 | e5:8 g5:8 | f5:8 c5:8 | g4:4 e4:12"

    val HARD_TECHNO = Score(
        5, "ea05-subsolo", "Subsolo", "Basement", ClubStyles.HARD_TECHNO, 138, 4, ScaleKind.PHRYGIAN,
        chords = mapOf('a' to "i | i | i | bII | i | i | bII | i", 'b' to "i | i | bII | bII | i | i | bII | i"),
        tunes = mapOf(
            "tema" to CELLAR,
            "tema2" to CELLAR.vary(2 to "e4:2 g4:1 r:1 g4:2 a4:2 b4:4 g4:4", 6 to "g4:2 b4:1 r:1 b4:2 e5:2 g5:6 e5:2"),
            "fumaça" to SMOKE,
            "fim" to "e4:2 e4:1 r:1 e4:2 g4:2 e4:2 r:2 f4:2 e4:2 | e4:2 e4:1 r:1 e4:2 g4:2 b4:4 a4:4 | f4:4 a4:4 f4:4 r:4 | e4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 a
            D/A 16 a: tema tema2
            K 8 b: fumaça
            U 8 a
            D/A 16 a: tema tema2
            D/B 8 b: fumaça
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.HARD_TECHNO) {
            listOf(
                use(Role.MELODY, "lead-hoover"),
                use(
                    Role.ARPEGGIO, "square", "..11 1111 22 2222 .. 22 3333 33 33 1.", "0.0.1.0.2.0.1.0.",
                        "0..0..1.0..2..1.|0..0..1.0..3..2.", "0.01.0.20.01.3.2",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.WAVE, 250f, 4500f, 16),
                        Motion(AutomationTarget.RESONANCE, Motion.Shape.WAVE, 0.2f, 0.7f, 8),
                    ),
                ),
                use(Role.BASS, "bass-reese", "1111 1111 .. 1111 .. .. 1111 11 11 11"),
                use(Role.DRUMS, Kit.TECHNO.id, "llmm mmmm ## mmxx .. ## xxxx xx xx ml"),
                perc(Kit.HARD, ".... .... .. mmmm .. .. mmmm mm mm ..", Drum.TOM_LOW to "..x..x....x..x..", Drum.RIM to ".x..x..x.x..x..x",
                    gain = -10f, pan = -0.2f),
                riff("chord-stab", ".... .... .. ..11 .. .. 1111 22 22 ..", "r:6 e4+b4:1 r:9 | r:6 e4+b4:1 r:5 f4+c5:1 r:3",
                    "r:3 e5+b5:1 r:2 e5+b5:1 r:9", gain = -8f, drive = 0.3f, pan = 0.3f),
                use(Role.PAD, "pad-dark", "1111 .... 11 .... 11 11 .... 11 .. 11"),
                riff("fx-siren", ".... .... .1 .... .1 .1 .... .. .. ..", "r:16 | r:16 | r:16 | e5:16", gain = -15f, reverb = 0.6f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        factPt = "A bateria que moldou o techno, a TR-909, saiu em 1983, fracassou nas lojas e durou um ano nas fábricas.",
        factEn = "The drum machine that shaped techno, the TR-909, came out in 1983, flopped, and was made for only a year.",
    )

    private const val BEACON = "g4:6 c5:6 d5:4 | eb5:10 d5:2 c5:4 | g4:6 bb4:6 c5:4 | d5:12 r:4 | g4:6 c5:6 d5:4 | eb5:6 ab5:6 g5:4 | " +
        "f5:6 d5:6 bb4:4 | c5:12 r:4"

    val MELODIC_TECHNO = Score(
        6, "ea06-farol", "Farol", "Lighthouse", ClubStyles.MELODIC_TECHNO, 124, 0, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | bVI | bIII | bVII | i | bVI | v7 | i",
            'b' to "iv | iv | i | bVII | bVI | bVI | bVII | i",
        ),
        tunes = mapOf(
            "tema" to BEACON,
            "tema2" to BEACON.vary(2 to "eb5:6 c5:4 d5:2 eb5:4", 6 to "eb5:6 c6:6 bb5:4"),
            "neblina" to "f4:2 ab4:2 c5:2 ab4:2 f5:4 eb5:4 | c5:12 r:4 | eb4:2 g4:2 c5:2 g4:2 eb5:4 d5:4 | bb4:12 r:4 | " +
                "c5:2 eb5:2 ab5:2 eb5:2 c5:4 eb5:4 | ab5:6 bb5:2 c6:8 | bb5:6 f5:2 d5:8 | eb5:4 d5:4 c5:8",
            "fim" to "g4:6 c5:6 d5:4 | eb5:10 d5:2 c5:4 | bb4:6 g4:6 r:4 | c5:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            B 8 b: neblina
            U 8 a
            D/A 16 a: tema tema2
            K 12 b: neblina
            U 8 a
            D/A 16 a: tema tema2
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
                use(Role.DRUMS, Kit.TECHNO.id, "llmm mmmm tt ## mmxx ..t ## xxxx mll"),
                perc(Kit.TECHNO, ".... ..mm mm .. mmmm ... .. mmmm m..", Drum.RIDE to "..x...x...x...x.",
                    Drum.CONGA_LOW to "...x......x..x..", gain = -11f),
                use(Role.HARMONY, "synth-brass", ".... .... .. .. ..11 ... .. 2222 ...", "x---------......", "x-------..x-x---"),
                use(Role.PAD, "pad-dark", "..11 .... 11 11 .... 111 11 1111 11."),
                riff("synth-choir", ".... .... .. .. .... .11 11 ..11 ...", "g5:16 | ab5:16 | g5:16 | f5:12 r:4", gain = -11f,
                    reverb = 0.6f, pan = 0f),
                double("lead-sharp", ".... .... .. .. .... ... .. 1111 ...", semitones = 12, gain = -12f),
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

    val MINIMAL = Score(
        7, "ea07-grao-de-areia", "Grão de Areia", "Grain of Sand", ClubStyles.MINIMAL, 126, 8, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | i | i | v7 | i | i | bVII | i",
            'b' to "iv7 | iv7 | i | v7 | iv7 | bVI | bVII | i",
        ),
        tunes = mapOf(
            "tema" to GRAIN,
            "tema2" to GRAIN.vary(2 to "r:7 d#5:1 r:2 b4:1 r:5", 6 to "r:6 d#5:1 r:3 g#5:1 r:5"),
            "vidro" to GLASS,
            "vidro2" to GLASS.vary(6 to "r:4 e5:4 b5:8"),
            "fim" to "g#4:1 r:4 b4:1 r:4 g#4:1 r:5 | r:10 d#5:1 r:5 | r:2 c#5:2 r:2 a#4:4 r:6 | g#4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/A 16 a: tema tema2
            K 8 b: vidro
            U 4 b
            D/A 16 a: tema tema2
            D/B 16 b: vidro vidro2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.MINIMAL) {
            listOf(
                use(Role.MELODY, "mallet"),
                use(Role.ARPEGGIO, "pluck", ".... ..11 1 2222 .. . 2233 3333 1.", "0.....1.........", "..0..0.....2....|..0..0.......2..",
                    "0......2..1.....|0......2..1..3..", asRole = Role.COUNTER),
                use(Role.BASS, "bass-round", ".111 1111 . 1122 .. . 2222 3333 11"),
                use(Role.DRUMS, Kit.TECHNO.id, "lllm mmmm # mmxx .t # xxxx xxxx ml"),
                // O detalhe é a música: cada percussão tem um ciclo diferente e quase nunca caem juntas.
                perc(Kit.TR808, "..mm mmmm . mmmm m. . mmmm mmmm mm",
                    Drum.CLAVES to "...x.....x......|......x.........|...x.......x....|.............x..", gain = -11f, pan = -0.5f),
                perc(Kit.ACOUSTIC, ".... ..mm . .mmm .. . mmmm mmmm m.",
                    Drum.WOODBLOCK to ".x......x.......|....x......x....|..............x.", gain = -13f, pan = 0.5f),
                perc(Kit.TR909, ".... .... . ..mm .m . ..mm mmmm ..", Drum.SHAKER to "o.,o.,o.o.,o.,o.",
                    Drum.CONGA_MUTE to ".......x........|..........x..x..", gain = -11f, pan = 0.2f),
                riff("glass", ".... .... . .... .1 . ..11 1111 ..", "r:16 | r:5 b6:1 r:10 | r:16 | r:13 g#6:1 r:2", gain = -12f,
                    pan = -0.3f, delay = 0.55f),
                use(Role.PAD, "pad-air", "11.. .... 1 .... 11 1 .... ..11 1."),
            ) + fx("fx-sweep", gain = -13f)
        },
        bass = listOf("R.....r.R..r....|R.....r.R..r..5.", "R..r....R.....5.|R..r....R..r..a.", "R.....r.R..r..R.|R..r..r.R....r5."),
        factPt = "O minimal nasceu no começo dos anos 90, quando produtores de Detroit tiraram do techno tudo o que sobrava.",
        factEn = "Minimal was born in the early 1990s, when Detroit producers stripped techno down to the bone.",
    )

    private const val SKY = "f#5:3 d5:3 b4:2 f#5:4 e5:2 d5:2 | g5:3 d5:3 b4:2 d5:8 | f#5:3 d5:3 a4:2 f#5:4 e5:2 d5:2 | e5:6 c#5:2 e5:8 | " +
        "g5:3 e5:3 b4:2 g5:4 f#5:2 e5:2 | d5:3 g5:3 a5:2 b5:6 a5:2 | a5:3 e5:3 c#5:2 e5:4 g5:2 e5:2 | f#5:4 d5:4 b4:8"

    val TRANCE = Score(
        8, "ea08-ceu-aberto", "Céu Aberto", "Open Sky", ClubStyles.TRANCE, 138, 11, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | bVI | bIII | bVII | iv | bVI | bVII | i",
            'b' to "bVI | bVII | i | v | bVI | bVII | bVII | i",
        ),
        tunes = mapOf(
            "tema" to SKY,
            "tema2" to SKY.vary(4 to "e5:6 a4:2 c#5:4 e5:4", 6 to "d5:3 g5:3 b5:2 d6:6 c#6:2"),
            "asa" to "b4:8 d5:8 | c#5:8 e5:8 | d5:8 f#5:8 | c#5:12 r:4 | b4:8 d5:8 | e5:8 a5:8 | c#6:8 a5:4 e5:4 | d5:4 b4:12",
            "fim" to "g5:3 e5:3 b4:2 g5:4 f#5:2 e5:2 | g5:3 d5:3 b4:2 d5:8 | c#5:6 e5:6 r:4 | b4:16",
        ),
        form = """
            I 16 a
            K 8 b: asa
            U 8 a
            D/A 16 a: tema tema2
            K 16 b: _ _ asa
            U 8 a
            D/A 16 a: tema tema2
            D/B 8 b: asa
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.TRANCE) {
            listOf(
                use(Role.MELODY, "supersaw"),
                use(Role.ARPEGGIO, "pluck", "1111 11 22 2222 ..11 22 3333 3333 1.", "0123012301230123",
                    "0121012301210123|0121012301230321", "0213021302130213|0213021303210213"),
                use(Role.HARMONY, "synth-choir", ".... .. .1 .... 1111 11 .... 2222 ..", "x---------------", "x-------x-------"),
                use(Role.BASS, "bass-gallop", "..11 11 .. 1111 .... .. 1111 1111 22"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mm ## mmxx .... ## xxxx xxxx ml"),
                perc(Kit.TR909, ".... .. .. ..mm .... .. mmmm mmmm ..", Drum.RIDE to "..x...x...x...x.",
                    Drum.SNARE to "............o..o|.......o........", gain = -10f),
                use(Role.PAD, "synth-strings", ".... 11 11 1111 1111 11 1111 1111 11"),
                double("lead-sharp", ".... .. .. .... .... .. .... 1111 ..", semitones = 12, gain = -10f),
                riff(
                    "bell", "..11 .. .. .... 11.. .. .... 1111 .1",
                    "f#6:3 r:3 d6:3 r:7 | r:16 | a5:3 r:3 d6:3 r:7 | r:16 | e6:3 r:3 b5:3 r:7 | r:16 | a5:3 r:3 c#6:3 r:7 | r:16",
                    gain = -11f, pan = -0.4f, delay = 0.45f,
                ),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        bass = listOf(".rRr.rRr.rRr.rRr", "..R...R...R...R."),
        factPt = "O trance tomou forma em Frankfurt na virada dos anos 80 para os 90, em torno de melodias longas.",
        factEn = "Trance took shape in Frankfurt as the 1980s turned into the 1990s, built around long melodies.",
    )

    private const val FOREST = "f#4:1 r:1 f#4:1 g4:1 a4:2 f#4:2 c#5:2 r:1 a4:1 g4:2 f#4:2 | f#4:6 r:6 e4:2 g4:2 | " +
        "f#4:1 r:1 f#4:1 g4:1 a4:2 f#4:2 d5:2 r:1 c#5:1 b4:2 a4:2 | g4:4 b4:4 d5:6 r:2 | " +
        "f#4:1 r:1 f#4:1 g4:1 a4:2 f#4:2 c#5:2 r:1 a4:1 g4:2 f#4:2 | a4:1 r:1 a4:1 b4:1 c#5:2 a4:2 f#5:6 e5:2 | d5:4 b4:4 g4:8 | f#4:12 r:4"

    private const val MIST = "d5:12 b4:4 | g4:8 b4:8 | c#5:12 a4:4 | b4:12 r:4 | d5:12 f#5:4 | b5:8 f#5:8 | g5:8 d5:8 | a4:4 f#4:12"

    val PSYTRANCE = Score(
        9, "ea09-olho-da-mata", "Olho da Mata", "Eye of the Forest", ClubStyles.PSYTRANCE, 145, 6, ScaleKind.PHRYGIAN,
        chords = mapOf('a' to "i | i | i | bII | i | i | bII | i", 'b' to "bII | bII | i | bII | iv | iv | bII | i"),
        tunes = mapOf(
            "tema" to FOREST,
            "tema2" to FOREST.vary(2 to "f#4:2 r:2 e4:2 r:2 f#4:4 g4:2 a4:2", 6 to "a4:1 r:1 c#5:1 d5:1 e5:2 c#5:2 a5:6 g5:2"),
            "névoa" to MIST,
            "névoa2" to MIST.vary(5 to "d5:8 f#5:8", 6 to "b5:6 c#6:2 d6:8"),
            "fim" to "f#4:1 r:1 f#4:1 g4:1 a4:2 f#4:2 c#5:2 r:1 a4:1 g4:2 f#4:2 | f#4:6 r:6 e4:2 g4:2 | g4:4 b4:4 g4:4 r:4 | f#4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 a
            D/A 16 a: tema tema2
            K 16 b: névoa
            U 8 a
            D/A 16 a: tema tema2
            D/B 16 b: névoa névoa2
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.PSYTRANCE) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(
                    Role.ARPEGGIO, "square", "..11 ..11 11 2222 ..11 22 2222 3333 33 1.", "0.12.01.2.10.213",
                        "01.2.0.1302.1.0.|01.2.0.1302.1.23", "0.0.3.1.0.2.1.3.|0.0.3.1.2.0.3.21",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.WAVE, 350f, 9000f, 8),
                        Motion(AutomationTarget.PAN, Motion.Shape.WAVE, -0.6f, 0.6f, 4),
                    ),
                ),
                use(Role.BASS, "bass-gallop", ".111 1111 .. 1111 .... .. 1111 2222 11 11"),
                use(Role.DRUMS, Kit.TECHNO.id, "llmm mmmm ## mmxx .... ## xxxx xxxx xx ml"),
                perc(Kit.BRAZIL, ".... ..mm .. ..mm ..mm .. mmmm mmmm mm m.", Drum.CONGA_MUTE to "...x..x....x..x.",
                    Drum.CONGA_OPEN to "x.....x...x.....|.......x......x.", gain = -10f, pan = -0.3f),
                riff("theremin", ".... .... .. .... 1111 11 .... ..11 .. ..", "r:12 c#6:4 | b5:16 | r:16 | r:12 f#5:4", gain = -13f,
                    reverb = 0.6f, delay = 0.5f, pan = 0.35f),
                riff("bass-acid", ".... .... .. ..11 .... .. 1111 3333 22 ..", "r:8 f#3:1 r:1 a3:1 f#3:1 r:2 c#4:1 r:1 | r:16",
                    "f#3:1 r:2 f#3:1 r:2 g3:1 r:2 a3:1 r:6 | r:10 g3:1 e3:1 g3:2 r:2",
                    "g3:1 r:2 g3:1 r:2 b3:1 r:2 d4:1 r:6 | r:16 | f#3:1 r:2 f#3:1 r:2 a3:1 r:2 c#4:1 r:6 | r:16 | " +
                        "b3:1 r:2 b3:1 r:2 d4:1 r:2 b3:1 r:6 | r:16 | g3:1 r:2 g3:1 r:2 b3:1 r:2 d4:1 r:6 | r:16",
                    gain = -9f, drive = 0.3f, pan = 0.15f),
                use(Role.PAD, "synth-choir", "11.. .... 11 .... 1111 11 .... 1111 .. 11"),
            ) + fx("fx-riser", "fx-siren", "fx-impact", "fx-sweep", gain = -10f)
        },
        factPt = "O psytrance descende do goa trance, criado nas festas das praias de Goa, na Índia.",
        factEn = "Psytrance descends from Goa trance, which grew out of beach parties in Goa, India.",
    )

    val all = listOf(DETROIT, HARD_TECHNO, MELODIC_TECHNO, MINIMAL, TRANCE, PSYTRANCE)
}
