package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Motion

/** Pista grande: temas para cantar de braço erguido e bumbos que ocupam o prédio inteiro. */
object HardScores {
    private const val STADIUM = "d5:4 bb4:2 d5:2 g5:6 f5:2 | eb5:6 d5:2 bb4:8 | d5:4 bb4:2 d5:2 f5:6 eb5:2 | c5:12 r:4 | " +
        "d5:4 bb4:2 d5:2 g5:6 a5:2 | bb5:8 g5:6 eb5:2 | f5:4 c5:2 f5:2 a5:6 f5:2 | g5:12 r:4"
    private const val STOMP = "g4:3 g4:3 g4:2 bb4:2 g4:2 f4:2 g4:2 | g4:3 g4:3 d5:6 r:4 | bb4:3 bb4:3 bb4:2 d5:2 bb4:2 a4:2 bb4:2 | " +
        "f4:3 f4:3 a4:2 c5:6 r:2 | " +
        "g4:3 g4:3 g4:2 bb4:2 g4:2 f4:2 g4:2 | g4:3 bb4:3 f5:2 g5:6 r:2 | c5:3 a4:3 f4:2 a4:4 c5:4 | g4:3 g4:3 g4:8 r:2"

    val BIG_ROOM = Score(
        12, "ea12-estadio-vazio", "Estádio Vazio", "Empty Stadium", ClubStyles.BIG_ROOM, 128, 7, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | bVI | bIII | bVII | i | bVI | bVII | i",
            'p' to "i | i | i | bVII | i | i | bVII | i",
        ),
        tunes = mapOf(
            "tema" to STADIUM,
            "tema2" to STADIUM.vary(6 to "bb5:4 g5:4 eb6:6 d6:2", 7 to "a5:4 f5:2 a5:2 c6:6 a5:2", 8 to "bb5:4 a5:4 g5:8"),
            "pisada" to STOMP,
            "pisada2" to STOMP.vary(4 to "f4:3 f4:3 c5:2 a4:6 r:2", 6 to "g4:3 bb4:3 d5:2 bb5:6 r:2", 7 to "f5:3 c5:3 a4:2 a4:4 c5:4"),
            "fim" to "g4:3 g4:3 g4:2 bb4:2 g4:2 f4:2 g4:2 | g4:3 g4:3 d5:6 r:4 | c5:4 a4:4 f4:4 r:4 | g4:16",
        ),
        // O tema grande só aparece sem bumbo; o drop responde com três notas e um buraco.
        form = """
            I 8 p
            K 8 a: tema
            U 8 a
            D/A 16 p: pisada pisada2
            K 16 a: tema tema2
            U 12 a
            D/A 16 p: pisada pisada2
            D/B 16 a: tema tema2
            O 8 p: _ fim
        """,
        layers = with(ClubStyles.BIG_ROOM) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                double("supersaw", ".. 11 .. ..11 ..11 ... .... 1111 ..", semitones = 0, gain = -4f),
                use(Role.HARMONY, "supersaw", ".. .. 11 .... ..11 222 .... 3333 ..", "x-......x-......", "x..x..x..x..x...",
                    "x--x--x-x--x--x-"),
                use(Role.BASS, "sub", "11 .. .. 1122 .... ... 1122 1122 11"),
                use(Role.DRUMS, Kit.HARD.id, "lm .. ## mmmx .... ### xxxx xxxx ml"),
                perc(Kit.TR909, ".. .. .. mmmm .... ... mmmm mmmm ..", Drum.HAT_OPEN to "..x...x...x...x.",
                    Drum.RIDE to "x...x...x...x...", gain = -9f),
                use(Role.PAD, "synth-choir", ".. 11 11 .... 1111 111 .... 1111 11"),
                riff("fx-siren", ".. .. .. .... .... ... .1.1 .... ..", "g5:16 | r:16 | r:16 | r:16", gain = -15f, reverb = 0.6f),
                double("lead-sharp", ".. .. .. .... .... ... ..11 .... ..", semitones = 12, gain = -9f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        factPt = "O big room lotou os festivais por volta de 2010 a 2012, com subidas longas e drops quase vazios.",
        factEn = "Big room filled festivals around 2010 to 2012, with long build-ups and almost empty drops.",
    )

    private const val NEON = "a4:2 a4:1 c5:1 b4:2 a4:2 e5:2 r:2 d5:2 c5:2 | c5:2 c5:1 d5:1 c5:2 a4:2 f5:4 e5:4 | " +
        "e5:2 e5:1 f5:1 e5:2 d5:2 c5:2 r:2 d5:2 e5:2 | d5:6 b4:2 g4:6 r:2 | a4:2 a4:1 c5:1 b4:2 a4:2 e5:2 r:2 d5:2 c5:2 | " +
        "c5:2 c5:1 d5:1 f5:2 g5:2 a5:6 g5:2 | g5:2 g5:1 f5:1 e5:2 d5:2 b4:4 c5:2 d5:2 | c5:4 b4:4 a4:8"
    private const val RAIN = "f5:6 e5:2 d5:8 | d5:6 c5:2 b4:8 | c5:6 d5:2 e5:8 | b4:12 r:4 | f5:6 e5:2 d5:8 | d5:6 g5:2 b5:8 | " +
        "g5:6 f5:2 e5:8 | c5:4 b4:4 a4:8"

    val EURODANCE = Score(
        14, "ea14-neon-na-chuva", "Neon na Chuva", "Neon Rain", ClubStyles.EURODANCE, 140, 9, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | bVI | bIII | bVII | i | bVI | bVII | i",
            'b' to "iv | bVII | bIII | v | iv | bVII | v | i",
        ),
        tunes = mapOf(
            "tema" to NEON,
            "tema2" to NEON.vary(4 to "d5:2 d5:1 e5:1 d5:2 b4:2 g4:6 r:2", 6 to "c5:2 c5:1 d5:1 f5:2 a5:2 c6:6 a5:2"),
            "verso" to RAIN,
            "verso2" to RAIN.vary(3 to "c5:6 e5:2 g5:8", 6 to "d5:6 g5:2 d6:8", 7 to "b5:6 g5:2 e5:8"),
            "fim" to "a4:2 a4:1 c5:1 b4:2 a4:2 e5:2 r:2 d5:2 c5:2 | c5:2 c5:1 d5:1 c5:2 a4:2 f5:4 e5:4 | d5:6 b4:6 r:4 | a4:16",
        ),
        form = """
            I 8 a
            A 8 a: tema
            B 16 b: verso verso2
            U 8 a
            D/A 16 a: tema tema2
            K 8 b: verso
            U 8 a
            D/A 16 a: tema tema2
            D/A 16 a: tema tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.EURODANCE) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(Role.HARMONY, "piano", ".. 11 2222 .. 1111 22 1. 3333 3333 11", "x..x..x.x..x..x.",
                    "x-------x-------|x-----x---x-----", "x.x..x..x.x..x..|x.x..x..x.x.xx.."),
                use(Role.BASS, "bass-pluck", ".1 11 3333 .. 1122 .. .. 1122 1122 33"),
                use(Role.SUB, "sub", ".. 11 1111 .. 1111 .. .. 1111 1111 11"),
                use(Role.DRUMS, Kit.TR909.id, "lm mm mmmm ## mmxx t. ## xxxx xxxx ml"),
                perc(Kit.TR909, ".. .. ..mm .. mmmm .. .. mmmm mmmm m.", Drum.TAMBOURINE to "x.xxx.xxx.xxx.xx", gain = -12f, pan = 0.35f),
                use(Role.PAD, "synth-strings", "11 .. 1111 11 .... 11 11 .... 1111 1."),
                double("supersaw", ".. .. .... .. ..11 .. .. 1111 1111 ..", semitones = 0, gain = -6f),
                double("supersaw", ".. .. .... .. .... .. .. .... 1111 ..", semitones = 12, gain = -10f),
                riff("synth-choir", ".. .. .... .. .... .. .. 1111 1111 ..", "r:12 e5+a5:2 r:2 | r:16 | r:12 e5+g5:2 r:2 | r:16",
                    gain = -9f, reverb = 0.35f, pan = 0f),
            ) + fx("fx-riser", "fx-impact", "fx-sweep")
        },
        bass = listOf("..R...R...R...R8", "..R8..R8..R8..R8", "..R-..R-..R-..5-"),
        factPt = "O eurodance misturou rap, techno e disco europeia no fim dos anos 80 e tomou as rádios na década seguinte.",
        factEn = "Eurodance blended rap, techno and Euro disco in the late 1980s and took over radio in the next decade.",
    )

    private const val THUNDER = "g5:3 f#5:3 e5:2 b4:4 b5:4 | f#5:3 d5:3 b4:2 f#5:8 | g5:3 f#5:3 e5:2 c5:4 a5:4 | f#5:8 d5:4 a4:4 | " +
        "g5:3 f#5:3 e5:2 b5:4 g5:4 | c6:6 b5:2 a5:4 e5:4 | f#5:4 a5:4 d5:3 e5:3 f#5:2 | e5:12 r:4"
    private const val STORM = "e5:8 g5:8 | f#5:8 a5:8 | g5:12 e5:4 | d5:12 r:4 | e5:8 g5:8 | a5:8 d6:8 | b5:8 f#5:8 | g5:4 e5:12"

    val HARDSTYLE = Score(
        15, "ea15-coracao-de-trovao", "Coração de Trovão", "Thunder Heart", ClubStyles.HARDSTYLE, 150, 4, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | v | bVI | bVII | i | iv | bVII | i",
            'b' to "bVI | bVII | i | v | bVI | bVII | v | i",
        ),
        tunes = mapOf(
            "tema" to THUNDER,
            "tema2" to THUNDER.vary(4 to "f#5:4 a5:4 d5:8", 6 to "c6:4 b5:4 e6:6 d6:2", 7 to "a5:4 f#5:4 d5:3 e5:3 f#5:2"),
            "tempestade" to STORM,
            "tempestade2" to STORM.vary(3 to "g5:8 b5:8", 4 to "f#5:12 r:4", 6 to "a5:6 d6:4 f#6:6", 7 to "d6:8 b5:8", 8 to "g5:4 e5:12"),
            "fim" to "g5:3 f#5:3 e5:2 b4:4 b5:4 | e5:4 c5:4 a4:8 | a4:4 d5:4 f#5:4 r:4 | e5:16",
        ),
        form = """
            I 16 a
            K 16 b: tempestade tempestade
            U 8 a
            D/A 16 a: tema tema2
            K 16 b: _ _ tempestade
            U 8 a
            D/A 16 a: tema tema2
            D/B 16 b: tempestade tempestade2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.HARDSTYLE) {
            listOf(
                use(Role.MELODY, "supersaw"),
                // O bumbo canta: a cauda dele segue os acordes, no contratempo.
                use(
                    Role.BASS, "bass-reese", ".111 .... .. 1122 .... .. 1122 1122 11",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 240f, 2200f, 4),
                        Motion(AutomationTarget.DRIVE, Motion.Shape.OPEN, 0.3f, 0.75f, 8),
                    ),
                ),
                use(Role.DRUMS, Kit.HARD.id, "llmm .... ## mmxx .... ## xxxx xxxx ml"),
                perc(Kit.TR909, "..mm .... .. ..mm .... .. mmmm mmmm m.", Drum.HAT_CLOSED to "o.xoo.xoo.xoo.xo",
                    Drum.RIDE to "..x...x...x...x.", gain = -10f),
                use(Role.ARPEGGIO, "pluck", "..11 ..11 22 .... ..11 22 .... 3333 ..", "0.1.2.3.2.1.0.1.", "0-1-2-1-3-2-1-2-",
                    "0121321012132101"),
                ClubStyles.HARDCORE.use(Role.HARMONY, "piano", ".... 1111 11 .... ..11 .. .... .... ..", "x---....x-......"),
                use(Role.PAD, "synth-choir", "11.. ..11 11 ..11 .11. 11 .... 1111 11"),
                double("lead-sharp", ".... .... .. ..11 .... .. 1111 1111 ..", semitones = 12, gain = -10f),
                riff("lead-hoover", ".... .... .. .... .... .. 1111 .... ..", "r:12 e5:1 r:1 e5:1 r:1 | r:16", gain = -9f, drive = 0.3f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        factPt = "No hardstyle o bumbo distorcido é afinado nota a nota e vira a linha de baixo da música.",
        factEn = "In hardstyle the distorted kick is tuned note by note and becomes the bass line of the song.",
    )

    private const val ENGINE = "f5:4 c5:2 f5:2 ab5:4 g5:4 | f5:4 eb5:2 c5:10 | f5:4 db5:2 f5:2 ab5:4 f5:4 | g5:8 eb5:4 bb4:4 | " +
        "f5:4 c5:2 f5:2 ab5:4 g5:4 | f5:4 ab5:2 bb5:2 c6:8 | bb5:8 g5:4 eb5:4 | f5:12 r:4"
    private const val PLAYGROUND = "ab4:2 db5:2 f5:2 db5:2 ab5:4 f5:4 | bb4:2 eb5:2 g5:2 eb5:2 bb4:4 eb5:4 | " +
        "ab4:2 c5:2 f5:2 c5:2 ab5:4 f5:4 | eb5:6 c5:2 g4:8 | " +
        "ab4:2 db5:2 f5:2 db5:2 ab5:4 f5:4 | bb4:2 eb5:2 g5:2 eb5:2 bb5:4 g5:4 | c5:2 e5:2 g5:2 e5:2 c6:4 bb5:4 | ab5:4 g5:4 f5:8"

    val HARDCORE = Score(
        16, "ea16-motor-a-mil", "Motor a Mil", "Full Throttle", ClubStyles.HARDCORE, 175, 5, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | i | bVI | bVII | i | i | bVII | i",
            'b' to "bVI | bVII | i | v7 | bVI | bVII | V | i",
        ),
        tunes = mapOf(
            "tema" to ENGINE,
            "tema2" to ENGINE.vary(2 to "f5:4 eb5:2 f5:2 c5:8", 6 to "f5:4 ab5:2 bb5:2 c6:6 db6:2"),
            "recreio" to PLAYGROUND,
            "recreio2" to PLAYGROUND.vary(6 to "bb4:2 eb5:2 g5:2 bb5:2 eb6:4 bb5:4", 7 to "g5:2 e5:2 c5:2 e5:2 g5:4 bb5:4"),
            "fim" to "f5:4 c5:2 f5:2 ab5:4 g5:4 | f5:4 eb5:2 c5:10 | bb4:4 eb5:4 g5:4 r:4 | f5:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 a
            D/A 24 a: tema tema2 tema
            K 16 b: recreio recreio2
            U 8 b
            D/B 16 b: recreio recreio2
            D/A 24 a: tema tema2 tema
            O 12 a: _ _ fim
        """,
        layers = with(ClubStyles.HARDCORE) {
            listOf(
                use(Role.MELODY, "lead-hoover"),
                use(Role.HARMONY, "piano", ".... .... .. ...... 1111 22 3333 ....22 ...", "x-......x-......", "x...x...x..x..x.",
                    "x..x..x...x...x.|x..x..x..x..x.x."),
                use(
                    Role.BASS, "bass-reese", "..11 1111 .. 112211 .... .. 2222 112222 111",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 220f, 1900f, 4),
                        Motion(AutomationTarget.DRIVE, Motion.Shape.OPEN, 0.35f, 0.8f, 8),
                    ),
                ),
                use(Role.DRUMS, Kit.HARD.id, "llmm mmmm ## mmxxmx .... ## xxxx xxxxxx mll"),
                perc(Kit.BREAKS, ".... ..mm .. ..mmmm ..mm .. mmmm mmmmmm m..", Drum.SNARE to "....x..o.o..x...|....x..o.o..x.xo",
                    Drum.HAT_CLOSED to "x.x.x.x.x.x.x.x.", gain = -8f, pan = 0.1f),
                use(Role.PAD, "synth-choir", "1111 ..11 11 ...... ..11 11 .... ..1111 11."),
                double("supersaw", ".... .... .. ..1111 .... .. 1111 111111 ...", semitones = 0, gain = -7f),
                riff("fx-siren", ".... .... .. 1..... .... .. .... 1.1... ...", "c6:16 | r:16 | r:16 | r:16", gain = -16f, reverb = 0.5f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        factPt = "O hardcore cresceu na Holanda, na Bélgica e na Alemanha no começo dos anos 90, acima de 160 batidas.",
        factEn = "Hardcore grew up in the Netherlands, Belgium and Germany in the early 1990s, above 160 beats per minute.",
    )

    val all = listOf(BIG_ROOM, EURODANCE, HARDSTYLE, HARDCORE)
}
