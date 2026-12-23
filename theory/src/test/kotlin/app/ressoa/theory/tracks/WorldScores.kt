package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Motion

/** Do porta-malas de Miami à varanda sul-africana: cidades que inventaram o próprio balanço. */
object WorldScores {
    private const val RATTLE = "e5:2 r:2 e5:2 d5:2 e5:2 r:2 g5:2 e5:2 | d5:2 r:2 d5:2 b4:2 g4:4 r:2 b4:2 | " +
        "e5:2 r:2 e5:2 d5:2 e5:2 r:2 g5:2 a5:2 | f#5:4 d5:4 a4:8 | " +
        "e5:2 r:2 e5:2 d5:2 e5:2 r:2 g5:2 e5:2 | d5:2 r:2 e5:2 g5:2 b5:6 a5:2 | f#5:2 r:2 f#5:2 e5:2 d5:2 r:2 a4:2 b4:2 | g4:4 f#4:4 e4:8"

    val MIAMI = Score(
        24, "ea24-porta-malas", "Porta-Malas", "Trunk Rattle", ClubStyles.MIAMI_BASS, 128, 4, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i7 | i7 | i7 | bVII | i7 | i7 | bVII | i7",
            'b' to "iv7 | iv7 | v7 | v7 | iv7 | bVI | bVII | i7",
        ),
        tunes = mapOf(
            "tema" to RATTLE,
            "tema2" to RATTLE.vary(2 to "d5:2 r:2 d5:2 b4:2 d5:2 r:2 g4:2 b4:2", 6 to "d5:2 r:2 e5:2 b5:2 d6:6 b5:2"),
            "passeio" to "c5:6 e5:6 g5:4 | e5:12 d5:4 | d5:6 f#5:6 a5:4 | f#5:12 r:4 | c5:6 e5:6 a5:4 | c6:6 g5:6 e5:4 | " +
                "a5:6 f#5:6 d5:4 | e5:12 r:4",
            "fim" to "e5:2 r:2 e5:2 d5:2 e5:2 r:2 g5:2 e5:2 | d5:2 r:2 d5:2 b4:2 g4:4 r:4 | f#4:4 a4:4 f#4:4 r:4 | e4:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 4 a
            D/A 16 a: tema tema2
            K 8 b: passeio
            U 8 b
            D/A 16 a: tema tema2
            D/B 8 b: passeio
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.MIAMI_BASS) {
            listOf(
                use(Role.MELODY, "square"),
                use(Role.HARMONY, "chord-stab", ".. ..11 . 1122 .. .. 2222 33 22 1.", "x.....x.........",
                    "..x..x..........|..x..x......x.x.", "x..x..x.....x..."),
                use(Role.BASS, "bass-808", ".. 1111 . 1122 .. .. 2211 11 33 11"),
                use(Role.DRUMS, Kit.TR808.id, "lm mmmm # mmxx tt ## xxxx xx xx ml"),
                perc(Kit.TR808, ".. ..mm . mmmm .. .. mmmm mm mm m.", Drum.COWBELL to "x...x.x...x.x...",
                    Drum.CLAVES to "...x..x....x..x.", gain = -10f, pan = 0.3f),
                use(Role.ARPEGGIO, "chip-arp", ".. .... 1 ..11 11 11 2222 11 22 ..", "0.1.2.1.0.1.3.1.",
                    "0..1..2..1..3.2.|0..1..2..3..2.1."),
                riff("synth-brass", ".. .... . ..11 .. .. 1111 .. 11 ..", "r:8 e5+g5:1 r:1 e5+g5:1 r:5 | r:16", gain = -7f, pan = -0.3f,
                    reverb = 0.12f),
                use(Role.PAD, "synth-strings", "11 .... . .... 11 11 .... 11 .. 11"),
            ) + fx("fx-riser", "fx-impact", gain = -10f)
        },
        bass = listOf("R-----R---R-----|R--R------R-----", "R-----R---5-----|R--R------R---5-", "R-----R---------|R---------R-----"),
        factPt = "O miami bass segura o bumbo da bateria eletrônica 808 até ele virar o próprio baixo.",
        factEn = "Miami bass holds the kick of the 808 drum machine until it becomes the bass itself.",
    )

    private const val ROBOT = "c5:2 c5:2 r:2 g4:2 c5:2 eb5:2 d5:2 r:2 | c5:2 bb4:2 g4:6 r:6 | " +
        "c5:2 c5:2 r:2 ab4:2 c5:2 eb5:2 f5:2 r:2 | d5:6 bb4:8 r:2 | " +
        "c5:2 c5:2 r:2 g4:2 c5:2 eb5:2 d5:2 r:2 | eb5:2 eb5:2 r:2 c5:2 eb5:2 g5:4 f5:2 | f5:2 d5:2 r:2 bb4:2 d5:2 f5:2 d5:2 r:2 | " +
        "c5:3 bb4:3 c5:8 r:2"

    val ELECTRO = Score(
        25, "ea25-robo-dancarino", "Robô Dançarino", "Dancing Robot", ClubStyles.ELECTRO, 120, 0, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | i | bVI | bVII | i | i | bVII | i",
            'b' to "iv | iv | i | bVII | bVI | bVI | bVII | i",
        ),
        tunes = mapOf(
            "tema" to ROBOT,
            "tema2" to ROBOT.vary(2 to "c5:2 bb4:2 g4:4 r:4 g4:2 bb4:2", 6 to "eb5:2 g5:2 r:2 eb5:2 g5:2 c6:4 bb5:2"),
            "alma" to "ab4:8 c5:8 | f5:12 eb5:4 | eb5:8 c5:8 | d5:12 r:4 | c5:8 eb5:8 | ab5:12 g5:4 | f5:8 d5:8 | c5:12 r:4",
            "fim" to "c5:2 c5:2 r:2 g4:2 c5:2 eb5:2 d5:2 r:2 | c5:2 bb4:2 g4:6 r:6 | bb4:4 d5:4 bb4:4 r:4 | c5:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 4 a
            D/A 16 a: tema tema2
            B 8 b: alma
            K 8 b
            U 4 a
            D/A 16 a: tema tema2
            D/A 16 a: tema tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.ELECTRO) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(Role.ARPEGGIO, "square", ".1 1111 1 2222 .. 11 1 2222 3333 1.", "0.0.1.0.2.0.1.0.",
                    "0.01.0.20.01.0.3|0.01.0.20.01.0.2", "0.010.120.012.13"),
                use(Role.BASS, "bass-synthwave", ".. 1111 . 1122 33 .. . 2222 1122 11"),
                use(Role.SUB, "sub", ".. ..11 . 1111 11 .. . 1111 1111 11"),
                use(Role.DRUMS, Kit.TR808.id, "lm mmmm # mmxx mm .t # xxxx xxxx ml"),
                perc(Kit.TR808, ".. ..mm . mmmm .. .. . mmmm mmmm m.", Drum.COWBELL to "..x..x....x.....|..x..x....x..x..",
                    Drum.CLAP to "............x.xx|................", gain = -11f, pan = 0.35f),
                use(Role.PAD, "synth-strings", "11 .... 1 .... 11 11 1 .... 1111 1."),
                riff("synth-choir", ".. .... . ..11 .. 11 . 1111 1111 ..", "c5:4 eb5:4 r:8 | r:16 | c5:4 f5:4 r:8 | d5:4 f5:4 r:8",
                    gain = -9f, reverb = 0.25f, pan = -0.25f),
                riff("chip-lead", ".. .... . .... .. .. 1 .... 1111 ..", "r:8 g5:1 c6:1 g5:1 eb5:1 r:4 | r:16", gain = -14f, delay = 0.35f,
                    pan = 0.4f),
            ) + fx("fx-sweep", "fx-impact", "fx-downlifter", gain = -10f)
        },
        bass = listOf("R.RR..8.R.R.8.7.|R.RR..8.R.R.5.a.", "R..R.R8...R.R.8.|R..R.R8...RR5.7.", "R--R......R-....|R--R......R-..5-"),
        factPt = "A batida do electro é da TR-808, que saiu de linha em 1983 com menos de 12 mil unidades vendidas.",
        factEn = "The electro beat comes from the TR-808, discontinued in 1983 with fewer than 12,000 units sold.",
    )

    private const val COAST = "c#5:4 e5:2 a5:6 g#5:4 | f#5:8 c#5:8 | d5:4 f#5:2 a5:6 f#5:4 | e5:6 g#4:2 b4:8 | " +
        "c#5:4 e5:2 a5:6 b5:4 | c#6:8 a5:4 f#5:4 | g#5:4 e5:2 b5:6 g#5:4 | a5:12 r:4"

    val SYNTHWAVE = Score(
        26, "ea26-estrada-do-litoral", "Estrada do Litoral", "Coast Road", ClubStyles.SYNTHWAVE, 100, 9, ScaleKind.MAJOR,
        chords = mapOf(
            'a' to "I | vi | IV | V | I | vi | V | I",
            'b' to "vi | IV | I | V | ii | IV | V | I",
        ),
        tunes = mapOf(
            "tema" to COAST,
            "tema2" to COAST.vary(2 to "f#5:6 e5:2 c#5:8", 6 to "c#6:6 d6:2 c#6:4 a5:4"),
            "farol" to "a4:2 c#5:2 f#5:4 c#5:4 e5:4 | d5:2 f#5:2 a5:4 f#5:8 | c#5:2 e5:2 a5:4 e5:4 c#5:4 | b4:4 e5:4 g#5:8 | " +
                "d5:2 f#5:2 b5:4 f#5:4 d5:4 | f#5:2 a5:2 d6:4 a5:8 | g#5:4 b5:4 e5:8 | a5:12 r:4",
            "fim" to "c#5:4 e5:2 a5:6 g#5:4 | f#5:8 c#5:8 | b4:4 e5:4 g#5:4 r:4 | a5:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 4 b
            D/B 8 b: farol
            K 8 b
            U 4 a
            D/A 16 a: tema tema2
            D/B 8 b: farol
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.SYNTHWAVE) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.ARPEGGIO, "pluck", ".1 1111 1 22 11 1 2222 22 1.", "0.1.2.3.2.1.2.3.", "0123210123210121|0123210123213231"),
                use(Role.BASS, "bass-synthwave", ".1 1111 . 22 .. . 2233 22 11"),
                use(Role.SUB, "sub", ".. ..11 . 11 .. . 1111 11 11"),
                use(Role.DRUMS, Kit.SYNTHWAVE.id, "ll mmmm # mx .t # xxxx xx ml"),
                perc(Kit.SYNTHWAVE, ".. ..mm . mm .. . mmmm mm ..", Drum.TOM_LOW to "................|..............x.",
                    Drum.TOM_MID to "................|............x...", Drum.TAMBOURINE to "..x...x...x...x.", gain = -9f, pan = 0.2f),
                use(Role.PAD, "synth-strings", "11 ..11 1 11 11 1 1111 11 11"),
                use(Role.HARMONY, "synth-brass", ".. .... . 11 .. . ..22 22 ..", "x-....x---......", "x---......x-x-..|x---......x-x---"),
                riff("fm-keys", ".. ..11 . .. 11 . 1111 .. 1.", "r:12 e6:2 c#6:2 | r:16 | r:12 a5:2 d6:2 | r:12 b5:4 | " +
                        "r:12 e6:2 c#6:2 | r:16 | r:12 b5:2 e6:2 | r:16", gain = -9f,
                    delay = 0.4f, pan = -0.35f),
                double("supersaw", ".. .... . .. .. . ..11 11 ..", semitones = 0, gain = -9f),
            ) + fx("fx-downlifter", "fx-impact", "fx-sweep", gain = -11f)
        },
        bass = listOf("R.R.R.R.R.R.R.R.", "R.R.8.R.R.R.8.R.", "RrR.RrR.RrR.RrR8"),
        factPt = "O synthwave olha para trás: nasceu inspirado nas trilhas de filmes e jogos dos anos 80.",
        factEn = "Synthwave looks back: it was inspired by the film and video game soundtracks of the 1980s.",
    )

    private const val HILL = "r:2 d5:1 d5:1 r:2 d5:2 bb4:3 g4:3 a4:2 | g4:6 r:10 | r:2 d5:1 d5:1 r:2 f5:2 d5:3 bb4:3 c5:2 | " +
        "a4:6 c5:2 f4:8 | " +
        "r:2 d5:1 d5:1 r:2 d5:2 bb4:3 g4:3 c5:2 | r:2 f5:1 f5:1 r:2 g5:2 d5:3 f5:3 d5:2 | r:2 c5:1 c5:1 r:2 c5:2 a4:3 f4:3 g4:2 | g4:8 r:8"

    val FUNK = Score(
        27, "ea27-ladeira-acima", "Ladeira Acima", "Up the Hill", ClubStyles.FUNK_CARIOCA, 130, 7, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | i | i | bVII | i | i | bVII | i",
            'b' to "iv | i | iv | v7 | bVI | iv | v7 | i",
        ),
        tunes = mapOf(
            "tema" to HILL,
            "tema2" to HILL.vary(2 to "g4:4 r:4 d4:2 f4:2 g4:4", 6 to "r:2 f5:1 f5:1 r:2 bb5:2 g5:3 f5:3 d5:2"),
            "mirante" to "eb5:4 d5:2 c5:2 g4:8 | bb4:4 a4:2 g4:2 d5:8 | eb5:4 d5:2 c5:2 g5:8 | f5:4 d5:4 a4:8 | g5:4 f5:2 eb5:2 bb4:8 | " +
                "c5:4 g5:4 c6:8 | a5:4 f5:4 d5:8 | bb4:4 a4:4 g4:8",
            "fim" to "r:2 d5:1 d5:1 r:2 d5:2 bb4:3 g4:3 a4:2 | g4:6 r:10 | a4:4 c5:4 a4:4 r:4 | g4:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 4 a
            D/A 16 a: tema tema2
            K 8 b: mirante
            U 4 a
            D/A 16 a: tema tema2
            D/B 8 b: mirante
            D/A 16 a: tema tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.FUNK_CARIOCA) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(Role.DRUMS, Kit.TAMBORZAO.id, "lm mmmm # mmxx tt # xxxx xx xxxx ml"),
                perc(Kit.BRAZIL, ".. ..mm . mmmm .. . mmmm mm mmmm m.", Drum.AGOGO_HIGH to "x..x............|x..x......x.....",
                    Drum.AGOGO_LOW to "......x...x..x..|......x......x..", Drum.CUICA_HIGH to "................|..............x.",
                    gain = -9f, pan = 0.35f),
                use(Role.BASS, "bass-808", ".. 1111 . 1122 .. . 2222 11 2233 11"),
                use(Role.HARMONY, "synth-brass", ".. .... . 1111 .. . 2222 33 2222 1.", "x..x..x.........|................",
                    "x..x..x.........|...x..x.....x...", "x-----x---......"),
                riff("synth-choir", ".. ..11 . .... .1 1 1111 .. 1111 ..", "r:12 g4+d5:1 r:1 g4+d5:1 r:1 | r:16", gain = -7f,
                    reverb = 0.15f, pan = -0.25f),
                use(Role.ARPEGGIO, "mallet", "11 .... 1 .... 11 1 .... 22 2222 1.", "0..1..2...1.0...",
                    "...0..1.....2.1.|0..1..2.....3.2."),
                use(Role.PAD, "pad-dark", ".. .... . .... 11 1 .... 11 .... 1."),
            ) + fx("fx-siren", "fx-impact", "fx-sweep", gain = -11f)
        },
        bass = listOf("R--...R-..R-....", "R-....R---R-..5-|R--...R-..R-....", "R-....R---R-8-..|R--...R-..R---5-"),
        factPt = "O tamborzão uniu a batida eletrônica do baile ao toque dos atabaques e virou a cara do funk carioca.",
        factEn = "The tamborzão joined the electronic baile beat to the pattern of atabaque drums and became Rio funk's face.",
    )

    private const val PORCH_LIGHTS = "r:4 d5:2 f5:2 a5:3 f5:3 d5:2 | r:4 d5:2 bb4:2 f5:6 r:2 | r:4 c5:2 eb5:2 g5:3 eb5:3 c5:2 | " +
        "a4:6 c5:2 eb5:8 | " +
        "r:4 d5:2 f5:2 a5:3 f5:3 d5:2 | r:4 f5:2 a5:2 bb5:6 a5:2 | r:4 a5:2 g5:2 eb5:3 c5:3 a4:2 | r:4 c5:2 d5:2 bb4:8"
    private const val TALK = "eb5:6 c5:2 g4:8 | f5:6 d5:2 a4:8 | g5:6 eb5:2 bb4:8 | a4:4 c5:4 f5:8 | eb5:6 c5:2 g4:8 | f5:6 d5:2 a5:8 | " +
        "c6:6 a5:2 eb5:8 | d5:4 c5:4 bb4:8"

    val AMAPIANO = Score(
        29, "ea29-varanda-acesa", "Varanda Acesa", "Porch Lights", ClubStyles.AMAPIANO, 112, 10, ScaleKind.MAJOR,
        chords = mapOf(
            'a' to "Imaj7 | vi7 | ii7 | V7 | Imaj7 | vi7 | V7 | Imaj7",
            'b' to "ii7 | iii7 | IVmaj7 | V7 | ii7 | iii7 | V7 | Imaj7",
        ),
        tunes = mapOf(
            "tema" to PORCH_LIGHTS,
            "tema2" to PORCH_LIGHTS.vary(4 to "a4:4 c5:4 eb5:8", 6 to "r:4 g5:2 bb5:2 d6:6 bb5:2"),
            "prosa" to TALK,
            "fim" to "r:4 d5:2 f5:2 a5:3 f5:3 d5:2 | r:4 d5:2 bb4:2 f5:6 r:2 | a4:4 c5:4 a4:4 r:4 | bb4:16",
        ),
        // O tambor grave demora a chegar de propósito: a pista espera por ele.
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/A 16 a: tema tema2
            K 8 b: prosa
            U 4 b
            D/A 16 a: tema tema2
            D/B 8 b: prosa
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.AMAPIANO) {
            listOf(
                use(Role.MELODY, "fm-keys"),
                use(Role.HARMONY, "piano", "..11 1111 1 2222 11 . 2222 33 11", "x--...x--.......", "..x--.....x--...|..x--.....x--.x.",
                    "x-....x-..x-...."),
                use(Role.BASS, "log-drum", ".... .... . 1122 .. . 2233 11 11"),
                use(Role.SUB, "sub", ".... .... . 1111 .. . 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm # mmxx tt # xxxx xx ml"),
                perc(Kit.TR808, "..mm mmmm . mmmm mm . mmmm mm mm", Drum.SHAKER to "xo,oxo,oxo,oxo,o",
                    Drum.CONGA_OPEN to "...x......x..x..|......x...x.....", gain = -10f, pan = 0.3f),
                use(Role.PAD, "pad-warm", "1111 .... 1 .... 11 1 1111 11 11"),
                riff("synth-flute", ".... ..11 . .... .1 1 1111 11 ..", "r:16 | r:12 f5:2 a5:2 | r:16 | r:10 c6:2 a5:2 f5:2", gain = -9f,
                    delay = 0.4f, reverb = 0.4f, pan = -0.3f),
                riff("log-drum", ".... .... . ..11 .. . ..11 .. ..", "r:12 bb3:1 r:1 d4:1 bb3:1 | r:16 | r:14 g3:1 bb3:1 | " +
                    "r:12 a3:2 f3:2 | " +
                        "r:12 bb3:1 r:1 d4:1 bb3:1 | r:16 | r:14 a3:1 c4:1 | r:12 bb3:2 f3:2",
                    gain = -6f, pan = 0f, reverb = 0.1f, delay = 0f),
            ) + fx("fx-sweep", "fx-downlifter", gain = -13f)
        },
        bass = listOf("R..R....R..R..8.|r.R...8.R.8..5..", "..R.R..8R..8..R.|R..8..R.R.5.8.7.", "R..8R.R.8..R8.R.|R.8..R.8R..R..5."),
        factPt = "O amapiano nasceu na África do Sul, e o nome quer dizer \"os pianos\" em zulu.",
        factEn = "Amapiano was born in South Africa, and its name means \"the pianos\" in Zulu.",
    )

    private const val WINDOW = "g4:4 b4:4 e5:6 d5:2 | b4:12 r:4 | a4:4 c5:4 e5:6 g5:2 | d5:12 r:4 | a4:4 c5:4 e5:6 f5:2 | " +
        "g5:6 b5:6 a5:4 | " +
        "g5:6 f5:2 d5:4 c5:4 | e5:12 r:4"
    private const val WING = "r:4 c5:2 d5:2 e5:4 c5:4 | r:4 a4:2 c5:2 f5:4 e5:4 | r:4 d5:2 e5:2 f5:4 a5:4 | g5:4 f5:4 d5:8 | " +
        "r:4 c5:2 d5:2 e5:4 g5:4 | r:4 a5:2 b5:2 c6:4 a5:4 | b5:4 g5:4 d5:8 | e5:4 d5:4 c5:8"

    val DOWNTEMPO = Score(
        30, "ea30-janela-de-aviao", "Janela de Avião", "Window Seat", ClubStyles.DOWNTEMPO, 85, 0, ScaleKind.MAJOR,
        chords = mapOf(
            'a' to "Imaj7 | iii7 | vi7 | V | IVmaj7 | iii7 | V7sus4 | Imaj7",
            'b' to "vi7 | IVmaj7 | ii7 | V7 | vi7 | IVmaj7 | V7 | Imaj7",
        ),
        tunes = mapOf(
            "tema" to WINDOW,
            "tema2" to WINDOW.vary(2 to "b4:8 d5:4 r:4", 6 to "g5:4 b5:4 d6:6 b5:2"),
            "asa" to WING,
            "fim" to "a4:4 c5:4 e5:6 f5:2 | e5:6 b4:6 r:4 | c5:4 d5:4 g4:4 r:4 | c5:16",
        ),
        form = """
            I 8 a
            A 8 a: tema
            U 4 a
            D/A 16 a: tema tema2
            K 8 b: asa
            U 4 a
            D/A 16 a: tema tema2
            D/B 8 b: asa
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.DOWNTEMPO) {
            listOf(
                use(Role.MELODY, "bell"),
                use(Role.ARPEGGIO, "glass", ".1 11 1 1122 11 1 2222 22 11", "0---2---3---1---", "..0---1-..3---2-|..0---1-..3---1-"),
                use(Role.BASS, "bass-round", ".. 11 . 1122 .. . 2222 11 11"),
                use(Role.DRUMS, Kit.LOFI.id, ".l mm # mmxx .t # xxxx xx ml"),
                perc(Kit.BRAZIL, ".. .m . mmmm .. . mmmm mm m.", Drum.SHAKER to "o.x.o.x.o.x.o.x.",
                    Drum.TRIANGLE_OPEN to "..............x.|................", gain = -13f, pan = 0.35f),
                use(Role.PAD, "pad-warm", "11 .1 1 1111 11 1 1111 11 11"),
                use(Role.COUNTER, "synth-strings", ".. .. . ..11 11 . 1111 11 .."),
                riff("synth-flute", ".. .. . .... .1 . 1111 .. 1.", "r:16 | r:8 g5:2 a5:2 b5:4 | r:16 | r:8 g5:4 d5:4", gain = -10f,
                    delay = 0.45f, reverb = 0.5f, pan = -0.3f),
            ) + fx("fx-sweep", "fx-downlifter", gain = -13f)
        },
        bass = listOf("R------R--R-....|R------R....5-a-", "R------R--5-R-..|R------R--------"),
        factPt = "O downtempo floresceu em Bristol, na Inglaterra, no fim dos anos 80: música de pista para ouvir sentado.",
        factEn = "Downtempo blossomed in Bristol, England, in the late 1980s: club music for sitting down.",
    )

    val all = listOf(MIAMI, ELECTRO, SYNTHWAVE, FUNK, AMAPIANO, DOWNTEMPO)
}
