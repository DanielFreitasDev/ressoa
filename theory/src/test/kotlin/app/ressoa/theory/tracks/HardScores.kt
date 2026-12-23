package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Motion

/** Pista grande: temas para cantar de braço erguido e bumbos que ocupam o prédio inteiro. */
object HardScores {
    private const val STADIUM = "d5:4 bb4:2 d5:2 g5:6 f5:2 | eb5:6 d5:2 bb4:8 | d5:4 bb4:2 d5:2 f5:6 eb5:2 | c5:12 r:4 | " +
        "d5:4 bb4:2 d5:2 g5:6 a5:2 | bb5:8 g5:6 eb5:2 | f5:4 c5:2 f5:2 a5:6 f5:2 | g5:12 r:4"
    /** Pisada de dois compassos, em laço: pergunta parada na mesma nota, resposta que salta uma quinta. */
    private const val STOMP = "g4:3 g4:3 g4:2 bb4:2 g4:2 f4:2 g4:2 | g4:3 g4:3 d5:6 r:4 | g4:3 g4:3 g4:2 bb4:2 g4:2 f4:2 g4:2 | " +
        "f4:3 f4:3 a4:2 d5:6 r:2 | " +
        "g4:3 g4:3 g4:2 bb4:2 g4:2 f4:2 g4:2 | g4:3 g4:3 d5:6 r:4 | c5:3 a4:3 f4:2 a4:4 c5:4 | g4:3 g4:3 d5:8 r:2"

    val BIG_ROOM = Score(
        12, "ea12-estadio-vazio", "Estádio Vazio", "Empty Stadium", ClubStyles.BIG_ROOM, 128, 7, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | bVI | bIII | bVII | i | bVI | bVII | i",
            'p' to "i | i | i | v/3 | i | i | bVII | i",
        ),
        tunes = mapOf(
            "tema" to STADIUM,
            "tema2" to STADIUM.vary(6 to "bb5:4 g5:4 eb6:6 d6:2", 7 to "a5:4 f5:2 a5:2 c6:6 a5:2", 8 to "bb5:4 a5:4 g5:8"),
            // O estádio canta de novo no fim, com outra segunda metade.
            "tema3" to STADIUM.vary(5 to "g5:4 d5:2 g5:2 bb5:6 a5:2", 6 to "g5:4 eb5:4 g5:8", 7 to "f5:6 a5:2 c5:8",
                8 to "d5:4 bb4:4 d5:8"),
            "tema4" to STADIUM.vary(5 to "g5:4 d5:2 g5:2 bb5:6 c6:2", 6 to "bb5:4 g5:2 bb5:2 eb6:8", 7 to "c6:6 a5:2 f5:8",
                8 to "d5:4 f5:4 g5:8"),
            "pisada" to STOMP,
            "pisada2" to STOMP.vary(
                4 to "f4:3 a4:3 d5:2 a4:6 r:2", 6 to "g4:3 bb4:3 d5:2 bb5:6 r:2", 7 to "f5:3 c5:3 a4:2 a4:4 c5:4",
                8 to "g4:3 g4:3 g4:8 r:2",
            ),
            "trovoada" to STOMP.vary(
                1 to "g4:3 g4:3 g4:2 g5:1 d5:1 g4:2 f4:2 g4:2", 2 to "g4:3 g4:3 d5:4 g5:2 d5:2 bb4:2",
                3 to "g4:3 g4:3 g4:2 g5:1 d5:1 g4:2 f4:2 g4:2", 4 to "f4:3 f4:3 a4:2 d5:6 f5:2",
                5 to "g4:3 g4:3 g4:2 g5:1 d5:1 g4:2 f4:2 g4:2",
                6 to "g4:3 bb4:3 d5:2 g5:2 d5:2 g5:4", 7 to "c5:3 a4:3 f4:2 a4:2 c5:2 a4:4",
            ),
            "trovoada2" to STOMP.vary(
                1 to "g4:3 g4:3 g4:2 d5:1 d5:1 bb4:2 a4:2 g4:2", 2 to "g4:3 g4:3 g5:6 d5:4",
                3 to "g4:3 g4:3 g4:2 d5:1 d5:1 bb4:2 a4:2 g4:2", 4 to "f4:3 f4:3 d5:2 a4:6 d5:2",
                5 to "g4:3 g4:3 g4:2 d5:1 d5:1 bb4:2 a4:2 g4:2", 6 to "g4:3 bb4:3 d5:2 bb5:6 g5:2", 7 to "f5:3 c5:3 a4:2 a4:4 c5:4",
                8 to "g4:3 g4:3 g4:8 r:2",
            ),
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
            D/A 16 p: trovoada trovoada2
            D/B 16 a: tema3 tema4
            O 8 p: _ fim
        """,
        // O rufo desta subida já bate com a força do bumbo: sem este recuo o drop não cresce.
        levels = mapOf(SectionKind.BUILD to Level(-7f, -6.5f)),
        layers = with(ClubStyles.BIG_ROOM) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                double("supersaw", ".. .. .. ..11 .... ... 1111 1111 ..", semitones = 0, gain = -4f),
                use(Role.HARMONY, "supersaw", ".. .. 11 .... .... 222 ..22 ..33 ..", "x-......x-......", "x..x..x..x..x...",
                    "x--x--x-x--x--x-"),
                use(Role.BASS, "sub", "11 .. .. 1122 .... ... 1122 1122 11"),
                use(Role.DRUMS, Kit.HARD.id, "lm .. ## mmmm .... ### xxxx mmxx ml"),
                perc(Kit.TR909, ".. .. .. ..mm .... ... ..mm ..mm ..", Drum.HAT_OPEN to "..x...x...x...x.",
                    Drum.RIDE to "x...x...x...x...", gain = -9f),
                use(Role.PAD, "synth-choir", ".. 11 11 .... 1111 111 .... 1111 11"),
                riff("fx-siren", ".. .. .. .... .... ... .1.1 .... ..", "g5:16 | r:16 | r:16 | r:16", gain = -15f, reverb = 0.6f),
                double("lead-sharp", ".. .. .. .... .... ... ..11 ..11 ..", semitones = 12, gain = -9f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        factPt = "O big room lotou os festivais por volta de 2010 a 2012, com subidas longas e drops quase vazios.",
        factEn = "Big room filled festivals around 2010 to 2012, with long build-ups and almost empty drops.",
    )

    private const val NEON = "a4:2 a4:1 c5:1 b4:2 a4:2 e5:2 r:2 d5:2 c5:2 | c5:2 c5:1 d5:1 c5:2 a4:2 f5:4 e5:4 | " +
        "e5:2 e5:1 f5:1 e5:2 d5:2 c5:2 r:2 d5:2 e5:2 | d5:6 b4:2 g4:6 r:2 | a4:2 a4:1 c5:1 b4:2 a4:2 e5:2 r:2 d5:2 c5:2 | " +
        "c5:2 c5:1 d5:1 f5:2 g5:2 a5:6 g5:2 | g5:2 g5:1 f5:1 e5:2 d5:2 b4:4 c5:2 d5:2 | c5:4 b4:4 e5:8"
    private const val RAIN = "f5:6 e5:2 d5:8 | d5:6 c5:2 b4:8 | c5:6 d5:2 e5:8 | b4:12 r:4 | f5:6 e5:2 d5:8 | d5:6 g5:2 b5:8 | " +
        "g5:6 f5:2 e5:8 | c5:6 d5:2 e5:8"

    private const val NEON_DROP = "e5:2 e5:1 c5:1 d5:2 e5:2 a4:2 r:2 b4:2 c5:2 | d5:2 d5:1 b4:1 d5:2 g5:6 r:4 | " +
        "c5:2 c5:1 a4:1 c5:2 f5:2 c5:2 r:2 a4:2 c5:2 | b4:2 d5:2 g5:2 d5:6 r:4 | " +
        "e5:2 e5:1 c5:1 d5:2 e5:2 a4:2 r:2 b4:2 c5:2 | d5:2 d5:1 b4:1 d5:2 g5:2 b5:6 g5:2 | " +
        "a5:4 f5:4 d5:4 b4:4 | c5:3 b4:3 e5:6 d5:2 c5:2"

    val EURODANCE = Score(
        14, "ea14-neon-na-chuva", "Neon na Chuva", "Neon Rain", ClubStyles.EURODANCE, 140, 9, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | bVI | bIII | bVII | i | bVI | bVII | i",
            'b' to "iv | bVII | bIII | v | iv | bVII | v | i",
            'd' to "i | bVII | bVI | bVII | i | bVII | bVI bVII | i",
        ),
        tunes = mapOf(
            "tema" to NEON,
            "tema2" to NEON.vary(4 to "d5:2 d5:1 e5:1 d5:2 b4:2 g4:6 r:2", 6 to "c5:2 c5:1 d5:1 f5:2 a5:2 c6:6 a5:2",
                8 to "c5:4 b4:4 a4:8"),
            "verso" to RAIN,
            "verso2" to RAIN.vary(3 to "c5:6 e5:2 g5:8", 6 to "d5:6 g5:2 d6:8", 7 to "b5:6 g5:2 e5:8", 8 to "c5:4 e5:4 a4:8"),
            "gancho" to NEON_DROP,
            "gancho2" to NEON_DROP.vary(
                2 to "d5:2 d5:1 g5:1 d5:2 b4:6 r:4", 4 to "b4:2 d5:2 b4:2 g5:6 r:4", 6 to "d5:2 d5:1 g5:1 b5:2 g5:2 d6:6 b5:2",
                8 to "c5:3 b4:3 a4:8 r:2",
            ),
            "volta" to NEON_DROP.vary(
                1 to "e5:1 e5:1 e5:1 c5:1 d5:2 e5:2 a4:2 e5:2 d5:2 c5:2", 2 to "d5:1 d5:1 d5:1 b4:1 d5:2 g5:4 d5:2 b4:2 d5:2",
                3 to "c5:1 c5:1 c5:1 a4:1 c5:2 f5:2 a5:2 f5:2 c5:2 a4:2", 4 to "b4:2 d5:2 g5:2 d5:4 b4:2 d5:2 g5:2",
                7 to "a5:2 a5:2 f5:2 a5:2 d5:4 g5:4",
            ),
            "volta2" to NEON_DROP.vary(
                2 to "d5:1 d5:1 d5:1 b4:1 d5:2 g5:4 b5:2 g5:2 d5:2", 3 to "c5:1 c5:1 c5:1 a4:1 c5:2 f5:2 a5:2 f5:2 c5:2 a4:2",
                4 to "g5:2 d5:2 b4:2 g5:6 b4:2 d5:2", 6 to "d5:1 d5:1 g5:1 g5:1 b5:2 g5:2 d6:4 b5:2 g5:2",
                7 to "a5:2 c6:2 a5:2 f5:2 d5:4 g5:4", 8 to "e5:3 c5:3 a4:8 r:2",
            ),
            "fim" to "a4:2 a4:1 c5:1 b4:2 a4:2 e5:2 r:2 d5:2 c5:2 | c5:2 c5:1 d5:1 c5:2 a4:2 f5:4 e5:4 | d5:6 b4:6 r:4 | a4:16",
        ),
        form = """
            I 8 a
            A 8 a: tema
            B 16 b: verso verso2
            U 8 a
            D/C 16 d: gancho gancho2
            K 8 b: verso
            U 8 a
            D/C 16 d: volta volta2
            D/A 16 a: tema tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.EURODANCE) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(Role.HARMONY, "piano", ".. 11 2222 .. 1111 .. 1. 33.. 3333 11", "x..x..x.x..x..x.",
                    "x-------x-------|x-----x---x-----", "x.x..x..x.x..x..|x.x..x..x.x.xx.."),
                use(Role.BASS, "bass-pluck", ".1 11 3333 .. 1122 .. .. 1122 1122 33"),
                use(Role.SUB, "sub", ".. 11 1111 .. 1111 .. .. 1111 1111 11"),
                use(Role.DRUMS, Kit.TR909.id, "lm mm mmmm ## mmmm .. ## xxxx xxxx ml"),
                perc(Kit.TR909, ".. .. ..mm .. ..mm .. .. ..mm mmmm m.", Drum.TAMBOURINE to "x.xxx.xxx.xxx.xx", gain = -12f, pan = 0.35f),
                use(Role.PAD, "synth-strings", "11 .. 1111 11 .... 11 11 ..11 ..11 1."),
                double("supersaw", ".. .. .... .. ..11 .. .. 1111 ..11 ..", semitones = 0, gain = -6f),
                double("supersaw", ".. .. .... .. .... .. .. .... 1111 ..", semitones = 12, gain = -8f),
                riff("synth-choir", ".. .. .... .. .... .. .. ..11 ..22 ..",
                    "r:12 e5+a5:2 r:2 | r:12 d5+g5:2 r:2 | r:12 f5+a5:2 r:2 | r:12 d5+g5:2 r:2 | " +
                        "r:12 e5+a5:2 r:2 | r:12 d5+g5:2 r:2 | r:12 d5+g5:2 r:2 | r:16",
                    "r:12 e5+a5:2 r:2 | r:16 | r:12 e5+g5:2 r:2 | r:16", gain = -6f, reverb = 0.35f, pan = 0f),
            ) + fx("fx-riser", "fx-impact", "fx-sweep")
        },
        bass = listOf("..R...R...R...R8", "..R8..R8..R8..R8", "..R-..R-..R-..5-"),
        factPt = "O eurodance misturou rap, techno e disco europeia no fim dos anos 80 e tomou as rádios na década seguinte.",
        factEn = "Eurodance blended rap, techno and Euro disco in the late 1980s and took over radio in the next decade.",
    )

    private const val THUNDER = "d5:3 c#5:3 b4:2 f#4:4 f#5:4 | c#5:3 a4:3 f#4:2 c#5:8 | d5:3 c#5:3 b4:2 g4:4 e5:4 | c#5:8 a4:4 e4:4 | " +
        "d5:3 c#5:3 b4:2 f#5:4 d5:4 | g5:6 f#5:2 e5:4 b4:4 | c#5:4 e5:4 a4:3 b4:3 c#5:2 | b4:12 r:4"
    private const val STORM = "b4:8 d5:8 | c#5:8 e5:8 | d5:12 b4:4 | a4:12 r:4 | b4:8 d5:8 | e5:8 a5:8 | f#5:8 c#5:8 | d5:4 b4:12"

    val HARDSTYLE = Score(
        15, "ea15-coracao-de-trovao", "Coração de Trovão", "Thunder Heart", ClubStyles.HARDSTYLE, 150, 11, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | v | bVI | bVII | i | iv | bVII | i",
            'b' to "bVI | bVII | i | v | bVI | bVII | v | i",
        ),
        tunes = mapOf(
            "tema" to THUNDER,
            "tema2" to THUNDER.vary(4 to "c#5:4 e5:4 a4:8", 6 to "g5:4 f#5:4 b5:6 a5:2", 7 to "e5:4 c#5:4 a4:3 b4:3 c#5:2"),
            "tempestade" to STORM,
            "tempestade2" to STORM.vary(3 to "d5:8 f#5:8", 4 to "c#5:12 r:4", 6 to "e5:6 a5:4 c#6:6", 7 to "a5:8 f#5:8", 8 to "d5:4 b4:12"),
            "calmaria" to "d5:12 b4:4 | c#5:8 a4:8 | b4:12 d5:4 | c#5:8 f#4:8 | g4:8 b4:8 | a4:8 c#5:8 | " +
                "c#5:6 b4:2 a4:8 | b4:16",
            "volta" to THUNDER.vary(
                1 to "d5:3 c#5:3 b4:2 f#5:2 f#5:1 f#5:1 d5:4", 2 to "c#5:3 a4:3 f#4:2 a4:2 c#5:2 f#5:4",
                3 to "d5:3 b4:3 g4:2 b4:2 d5:2 g5:4", 4 to "c#5:6 e5:2 a4:4 c#5:4", 5 to "d5:3 c#5:3 b4:2 f#5:2 f#5:1 f#5:1 d5:4",
                6 to "g5:3 f#5:3 e5:2 b4:2 e5:2 b5:4", 7 to "a5:4 e5:4 c#5:4 a4:4",
            ),
            "volta2" to THUNDER.vary(
                1 to "d5:3 c#5:3 b4:2 f#5:2 f#5:1 f#5:1 d5:4", 2 to "c#5:3 a4:3 f#4:2 a4:2 c#5:2 f#5:4",
                3 to "d5:3 b4:3 g4:2 b4:2 d5:2 g5:4", 4 to "c#5:6 e5:2 a5:8", 5 to "f#5:3 e5:3 d5:2 b4:2 b4:1 b4:1 f#5:4",
                6 to "g5:3 b5:3 e5:2 g5:2 b5:2 d6:4", 7 to "c#6:4 a5:4 e5:4 c#5:4",
            ),
            "fim" to "d5:3 c#5:3 b4:2 f#4:4 f#5:4 | b4:4 g4:4 e4:8 | e4:4 a4:4 c#5:4 r:4 | b4:16",
        ),
        form = """
            I 16 a
            K 16 b: tempestade tempestade
            U 8 a
            D/A 16 a: tema tema2
            K 16 b: _ _ calmaria
            U 8 a
            D/A 16 a: volta volta2
            D/B 16 b: tempestade tempestade2
            O 8 a: _ fim
        """,
        // O rufo desta subida já bate com a força do bumbo: sem este recuo o drop não cresce.
        levels = mapOf(SectionKind.BUILD to Level(-7f, -6.5f)),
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
                use(Role.DRUMS, Kit.HARD.id, "llmm .... ## mmmm .... ## xxxx mmxx ml"),
                perc(Kit.TR909, "..mm .... .. ..mm .... .. ..mm ..mm m.", Drum.HAT_CLOSED to "o.xoo.xoo.xoo.xo",
                    Drum.RIDE to "..x...x...x...x.", gain = -10f),
                use(Role.ARPEGGIO, "pluck", "..11 ..11 22 .... ..11 22 .... 3333 ..", "0.1.2.3.2.1.0.1.", "0-1-2-1-3-2-1-2-",
                    "0121321012132101"),
                ClubStyles.HARDCORE.use(Role.HARMONY, "piano", ".... ...1 11 .... .... .. .... ..11 ..", "x---....x-......"),
                use(Role.PAD, "synth-choir", "11.. 1111 11 ..11 1111 11 .... 1111 11"),
                double("lead-sharp", ".... .... .. ..11 .... .. ..11 ..11 ..", semitones = 12, gain = -9f),
                riff("lead-hoover", ".... .... .. .... .... .. 11.. .... ..",
                    "r:8 b4:1 r:1 b4:1 r:1 d5:1 r:1 b4:1 r:1 | r:8 f#4:1 r:1 a4:1 r:1 c#5:1 r:1 a4:1 r:1 | " +
                        "r:8 g4:1 r:1 b4:1 r:1 d5:1 r:1 b4:1 r:1 | r:8 a4:1 r:1 c#5:1 r:1 e5:1 r:1 c#5:1 r:1 | " +
                        "r:8 b4:1 r:1 b4:1 r:1 d5:1 r:1 b4:1 r:1 | r:8 b4:1 r:1 e5:1 r:1 g5:1 r:1 e5:1 r:1 | " +
                        "r:8 a4:1 r:1 c#5:1 r:1 e5:1 r:1 c#5:1 r:1 | r:16", gain = -6f, drive = 0.3f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        factPt = "No hardstyle o bumbo distorcido é afinado nota a nota e vira a linha de baixo da música.",
        factEn = "In hardstyle the distorted kick is tuned note by note and becomes the bass line of the song.",
    )

    private const val ENGINE = "a4:4 e4:2 a4:2 c5:4 b4:4 | a4:4 g4:2 e4:10 | a4:4 f4:2 a4:2 c5:4 a4:4 | b4:8 g4:4 d4:4 | " +
        "a4:4 e4:2 a4:2 c5:4 b4:4 | a4:4 c5:2 d5:2 e5:8 | d5:8 b4:4 g4:4 | a4:12 r:4"
    private const val PLAYGROUND = "c4:2 f4:2 a4:2 f4:2 c5:4 a4:4 | d4:2 g4:2 b4:2 g4:2 d4:4 g4:4 | " +
        "c4:2 e4:2 a4:2 e4:2 c5:4 a4:4 | g4:6 e4:2 b3:8 | " +
        "c4:2 f4:2 a4:2 f4:2 c5:4 a4:4 | d4:2 g4:2 b4:2 g4:2 d5:4 b4:4 | e4:2 g#4:2 b4:2 g#4:2 e5:4 d5:4 | c5:4 b4:4 e4:8"

    private const val ENGINE_DROP = "e5:4 a5:2 e5:2 c5:4 d5:4 | d5:4 g5:2 d5:2 b4:8 | e5:4 a5:2 e5:2 c5:4 e5:4 | " +
        "g5:6 e5:2 b4:6 r:2 | e5:4 a5:2 e5:2 c5:4 d5:4 | d5:4 g5:2 b5:2 g5:4 d5:4 | e5:4 g5:4 b4:8 | " +
        "c5:4 d5:4 e5:6 d5:2"

    val HARDCORE = Score(
        16, "ea16-motor-a-mil", "Motor a Mil", "Full Throttle", ClubStyles.HARDCORE, 175, 9, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | i | bVI | bVII | i | i | bVII | i",
            'b' to "bVI | bVII | i | v7 | bVI | bVII | V | i",
            'd' to "i | bVII | i | v | i | bVII | v | i",
        ),
        tunes = mapOf(
            "tema" to ENGINE,
            "tema2" to ENGINE.vary(2 to "a4:4 g4:2 a4:2 e4:8", 6 to "a4:4 c5:2 d5:2 e5:6 f5:2"),
            "recreio" to PLAYGROUND,
            "recreio2" to PLAYGROUND.vary(6 to "d4:2 g4:2 b4:2 d5:2 g5:4 d5:4", 7 to "b4:2 g#4:2 e4:2 g#4:2 b4:4 d5:4",
                8 to "c5:4 b4:4 a4:8"),
            "gancho" to ENGINE_DROP,
            "gancho2" to ENGINE_DROP.vary(4 to "b4:6 e5:2 g5:6 r:2", 6 to "d5:4 g5:2 b5:2 d6:4 b5:4", 7 to "g5:4 e5:4 b4:8",
                8 to "c5:4 b4:4 a4:8"),
            "volta" to ENGINE_DROP.vary(
                1 to "e5:2 e5:2 a5:2 e5:2 c5:2 c5:2 d5:2 d5:2", 2 to "d5:2 d5:2 g5:2 d5:2 b4:4 d5:4",
                3 to "e5:2 e5:2 a5:2 e5:2 c5:2 c5:2 e5:2 e5:2", 4 to "g5:2 g5:2 g5:2 e5:2 b4:6 r:2",
                6 to "d5:2 d5:2 g5:2 b5:2 g5:2 g5:2 d5:2 d5:2", 7 to "e5:2 e5:2 g5:2 e5:2 b4:8",
            ),
            "volta2" to ENGINE_DROP.vary(
                1 to "e5:2 e5:2 a5:2 e5:2 c5:2 c5:2 d5:2 d5:2", 2 to "g5:2 g5:2 b5:2 g5:2 d5:4 g5:4",
                3 to "a5:2 a5:2 e5:2 a5:2 e5:2 c5:2 e5:2 e5:2", 4 to "b4:2 b4:2 e5:2 e5:2 g5:6 r:2",
                6 to "d5:2 d5:2 g5:2 b5:2 d6:4 b5:2 g5:2", 7 to "g5:2 g5:2 e5:2 g5:2 b4:8", 8 to "c5:2 c5:2 b4:2 b4:2 a4:8",
            ),
            "fim" to "a4:4 e4:2 a4:2 c5:4 b4:4 | a4:4 g4:2 e4:10 | d4:4 g4:4 b4:4 r:4 | a4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 a
            D/C 24 d: gancho gancho2 gancho
            K 16 b: recreio recreio2
            U 8 b
            D/B 16 b: recreio recreio2
            D/C 24 d: volta volta2 volta
            O 12 a: _ _ fim
        """,
        // O rufo desta subida já bate com a força do bumbo: sem este recuo o drop não cresce.
        levels = mapOf(SectionKind.BUILD to Level(-7f, -6.5f)),
        layers = with(ClubStyles.HARDCORE) {
            listOf(
                use(Role.MELODY, "lead-hoover"),
                use(Role.HARMONY, "piano", ".... .... .. ...... 1111 22 3333 ..2222 ...", "x-......x-......", "x...x...x..x..x.",
                    "x..x..x...x...x.|x..x..x..x..x.x."),
                use(
                    Role.BASS, "bass-reese", "..11 1111 .. 112211 .... .. 2222 112222 111",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 220f, 1900f, 4),
                        Motion(AutomationTarget.DRIVE, Motion.Shape.OPEN, 0.35f, 0.8f, 8),
                    ),
                ),
                use(Role.DRUMS, Kit.HARD.id, "llmm mmmm ## mmmmmm .... ## xxxx mmxxxx mll"),
                perc(Kit.BREAKS, ".... ..mm .. ....mm .... .. ..mm mm..mm m..", Drum.SNARE to "....x..o.o..x...|....x..o.o..x.xo",
                    Drum.HAT_CLOSED to "x.x.x.x.x.x.x.x.", gain = -8f, pan = 0.1f),
                use(Role.PAD, "synth-choir", "1111 ..11 11 ...... ..11 11 .... ..1111 11."),
                double("supersaw", ".... .... .. ..1111 .... .. 1111 111111 ...", semitones = 0, gain = -5f),
                double("chip-lead", ".... .... .. ...... .... .. ..11 ....11 ...", semitones = 12, gain = -11f),
                riff("fx-siren", ".... .... .. 1..... .... .. .... 1.1... ...", "e5:16 | r:16 | r:16 | r:16", gain = -16f, reverb = 0.5f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        factPt = "O hardcore cresceu na Holanda, na Bélgica e na Alemanha no começo dos anos 90, acima de 160 batidas por minuto.",
        factEn = "Hardcore grew up in the Netherlands, Belgium and Germany in the early 1990s, above 160 beats per minute.",
    )

    val all = listOf(BIG_ROOM, EURODANCE, HARDSTYLE, HARDCORE)
}
