package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Motion

/** A família do house: bumbo reto, baixo que dança e acordes que puxam para a frente. */
object HouseScores {
    private const val PIANO = "a4:3 c5:3 e5:2 r:2 d5:2 c5:4 | d5:3 c5:3 a4:6 r:4 | a4:3 c5:3 e5:2 r:2 g5:2 e5:4 | d5:3 e5:3 b4:8 r:2 | " +
        "a4:3 c5:3 e5:2 r:2 d5:2 c5:4 | f5:3 e5:3 d5:2 a5:4 g5:2 f5:2 | d5:3 f5:3 d5:2 b4:4 c5:2 d5:2 | c5:3 b4:3 a4:8 r:2"

    /** O gancho do drop é o tema virado de cabeça para baixo: desce onde ele subia, e o piano responde. */
    private const val PIANO_DROP = "e5:3 c5:3 a4:2 r:2 b4:2 c5:4 | a4:2 r:1 a4:1 c5:2 e5:6 r:4 | d5:3 b4:3 g4:2 r:2 a4:2 b4:4 | " +
        "g5:2 r:1 e5:1 d5:2 b4:6 r:4 | e5:3 c5:3 a4:2 r:2 c5:2 e5:4 | a5:2 r:1 a5:1 g5:2 e5:6 r:4 | " +
        "g5:3 e5:3 b4:2 r:2 d5:2 b4:4 | b4:3 c5:3 a4:8 r:2"

    val CHICAGO = Score(
        1, "ea01-piano-na-janela", "Piano na Janela", "Piano by the Window", ClubStyles.CHICAGO_HOUSE, 122, 9, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i7 | iv7 | i7 | v7 | i7 | iv7 | bVII7 | i7",
            'b' to "bVImaj7 | bVII | i7 | v7 | bVImaj7 | bVII | v7 | i7",
            'd' to "i7 | bVImaj7 | bVII | v7 | i7 | bVImaj7 | v7 | i7",
        ),
        tunes = mapOf(
            "tema" to PIANO,
            "tema2" to PIANO.vary(3 to "a4:3 c5:3 e5:2 r:1 g5:1 g5:2 e5:4", 6 to "f5:3 a5:3 g5:2 c6:4 a5:2 f5:2"),
            "refrão" to "c5:8 e5:6 d5:2 | d5:8 b4:8 | c5:8 e5:6 g5:2 | g5:4 e5:4 b4:8 | c5:8 e5:6 d5:2 | d5:8 g5:8 | " +
                "b5:6 a5:2 g5:6 e5:2 | e5:4 c5:4 a4:8",
            "refrão2" to "c5:8 e5:6 d5:2 | d5:8 b4:8 | c5:8 e5:6 g5:2 | g5:4 e5:4 b4:8 | f5:4 a5:4 c6:6 b5:2 | g5:4 b5:4 g5:8 | " +
                "b5:6 a5:2 g5:6 e5:2 | e5:4 c5:4 a4:8",
            "gancho" to PIANO_DROP,
            "gancho2" to PIANO_DROP.vary(
                1 to "e5:3 c5:3 a4:2 r:1 a4:1 b4:2 c5:4", 2 to "a4:2 r:1 c5:1 e5:2 a5:6 r:4", 4 to "g5:2 r:1 e5:1 d5:2 b4:4 d5:2 e5:4",
                6 to "c6:2 r:1 b5:1 a5:2 e5:6 g5:4",
            ),
            "volta" to PIANO_DROP.vary(
                1 to "e5:3 c5:3 a4:2 c5:2 b4:2 c5:2 e5:2", 2 to "a5:2 r:1 a4:1 c5:2 e5:6 a4:2 c5:2",
                3 to "d5:3 b4:3 g4:2 b4:2 a4:2 b4:2 d5:2", 4 to "g5:2 r:1 e5:1 d5:2 b4:6 d5:4",
                5 to "e5:3 c5:3 a4:2 c5:2 b4:2 c5:2 e5:2", 6 to "a5:2 r:1 e5:1 g5:2 e5:6 c5:4", 7 to "g5:3 e5:3 b4:2 b4:2 d5:2 g5:4",
            ),
            "volta2" to PIANO_DROP.vary(
                1 to "e5:3 c5:3 a4:2 c5:2 b4:2 c5:2 e5:2", 3 to "d5:3 b4:3 g4:2 b4:2 a4:2 b4:2 d5:2",
                5 to "e5:3 c5:3 a4:2 c5:2 b4:2 c5:2 e5:2", 6 to "c6:2 r:1 b5:1 a5:2 e5:6 g5:4", 7 to "b5:3 g5:3 e5:2 b4:2 d5:2 g5:4",
            ),
            // O refrão da pausa volta no fim com outro passo: empurrado para a frente e com a resposta no fim da frase.
            "coro" to "c5:6 c5:2 e5:4 f5:2 d5:2 | d5:6 e5:2 d5:4 b4:4 | c5:6 c5:2 e5:4 a5:2 g5:2 | g5:3 e5:3 b4:8 r:2 | " +
                "c5:6 c5:2 e5:4 f5:2 d5:2 | d5:6 g5:2 b5:6 r:2 | b5:3 a5:3 g5:2 e5:4 g5:4 | e5:3 d5:3 c5:4 e5:6",
            "coro2" to "c5:6 c5:2 e5:4 f5:2 d5:2 | d5:6 g5:2 d5:4 b4:4 | c5:6 c5:2 e5:4 a5:2 g5:2 | g5:3 e5:3 b4:8 r:2 | " +
                "f5:3 a5:3 c6:6 b5:2 a5:2 | g5:3 b5:3 g5:6 d5:4 | b5:3 a5:3 g5:2 e5:4 d5:4 | c5:3 b4:3 a4:10",
            "fim" to "a4:3 c5:3 e5:2 r:2 d5:2 c5:4 | d5:3 c5:3 a4:6 r:4 | b4:6 d5:2 b4:4 r:4 | a4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 b
            D/C 16 d: gancho gancho2
            K 8 b: refrão
            U 8 a
            D/C 16 d: volta volta2
            D/B 16 b: coro coro2
            O 8 a: _ fim
        """,
        bass = listOf("R..8R..8..R.8..5", "R..8R.8...R.8.a.", "R.8.R..8R.8.R.75|R.8.R..8R.8.R.a."),
        // O piano sobe no drop e a base cede: a parte A recua um pouco mais, para o primeiro drop crescer o mesmo de antes.
        levels = mapOf(SectionKind.A to Level(-4.4f)),
        layers = with(ClubStyles.CHICAGO_HOUSE) {
            listOf(
                use(Role.MELODY, "house-organ"),
                use(
                    Role.HARMONY, "piano", ".... .111 1. 1111 .. 1. 22.. 3333 1.",
                    "x..x..x...x.x...|x..x..x..x..x...", "x--x--x---x-xx--|x--x--x---x--x-x", "x..x.xx..x..x.x.|..x.xx.x.x..x.x.",
                ),
                riff(
                    "synth-brass", ".... .... .. ..11 .. .. ..11 ..22 ..",
                    "r:14 e5+a5:1 r:1 | r:6 c5+f5:1 r:3 e5+a5:1 r:5 | r:14 d5+g5:1 r:1 | r:6 b4+e5:1 r:3 d5+g5:1 r:5 | " +
                        "r:14 e5+a5:1 r:1 | r:6 c5+f5:1 r:3 e5+a5:1 r:5 | r:14 d5+g5:1 r:1 | r:6 c5+e5:1 r:9",
                    "r:6 a4+c5:1 r:3 a4+c5:2 r:4 | r:6 b4+d5:1 r:3 b4+d5:2 r:4 | r:6 c5+e5:1 r:3 c5+e5:2 r:4 | " +
                        "r:6 b4+e5:1 r:3 b4+e5:2 r:4 | r:6 a4+c5:1 r:3 a4+c5:2 r:4 | r:6 b4+d5:1 r:3 b4+d5:2 r:4 | " +
                        "r:6 b4+e5:1 r:3 b4+e5:2 r:4 | r:16",
                    gain = -1f, pan = 0.3f, velocity = 80,
                ),
                use(Role.BASS, "bass-pluck", "..11 1111 .. 2222 .. .. 2222 3333 11"),
                use(Role.SUB, "sub", "...1 1111 .. 1111 .. .. 1111 1111 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm ## mmmm .. ## xxxx mmxx ml"),
                perc(Kit.TR808, "..mm ..mm .. ..mm .. .. mm.. ..mm m.", Drum.COWBELL to "...x..x....x....|...x..x...x..x..", gain = -11f,
                    pan = -0.35f),
                use(Role.PAD, "synth-strings", ".... ..11 11 .... 11 11 .... 1111 1."),
                // Só no segundo drop: o piano larga a base e canta por cima do órgão.
                double("piano", ".... .... .. .... .. .. ..11 ..11 ..", gain = -5f),
            ) + fx("fx-riser", "fx-impact", "fx-sweep")
        },
        factPt = "O house nasceu em Chicago, onde DJs reeditavam discos em fita para a pista durar mais.",
        factEn = "House began in Chicago, where DJs re-edited records on tape to keep the floor moving.",
    )

    private const val TIDE = "r:2 e5:4 g5:2 e5:4 c5:4 | b4:6 r:4 a4:2 b4:4 | r:2 f5:4 a5:2 f5:4 e5:4 | e5:4 d5:2 b4:8 r:2 | " +
        "r:2 e5:4 g5:2 e5:4 c5:4 | b4:6 r:4 c5:2 e5:4 | g5:4 b5:4 d6:2 b5:2 a5:4 | g5:2 e5:2 c5:4 a4:8"

    /** Duas notas chamam, a flauta responde: o drop do deep house é o que ele deixa de tocar. */
    private const val TIDE_DROP = "r:2 c5:4 a4:2 c5:4 e5:4 | r:2 e5:2 r:2 c5:2 a4:4 r:4 | r:2 c5:4 a4:2 c5:4 g5:4 | " +
        "e5:2 d5:2 b4:6 r:6 | r:2 c5:4 a4:2 c5:4 e5:4 | r:2 a5:4 e5:2 c5:4 e5:4 | d5:4 b4:4 g4:4 b4:4 | " +
        "r:2 b4:2 a4:8 r:4"

    val DEEP = Score(
        2, "ea02-mare-baixa", "Maré Baixa", "Low Tide", ClubStyles.DEEP_HOUSE, 120, 9, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i9 | i9 | bVImaj7 | v7 | i9 | i9 | bVII | i9",
            'b' to "bVImaj7 | bVImaj7 | bIIImaj7 | v7 | bVImaj7 | iv9 | v7 | i9",
            'd' to "i9 | bVImaj7 | i9 | v7 | i9 | bVImaj7 | bVII | i9",
        ),
        tunes = mapOf(
            "tema" to TIDE,
            "tema2" to TIDE.vary(2 to "b4:4 d5:2 e5:4 r:2 b4:4", 6 to "b4:2 e5:2 g5:4 b5:4 e6:4", 7 to "d6:4 b5:4 g5:4 a5:4"),
            "remanso" to "a5:6 g5:2 e5:8 | r:4 c5:4 e5:4 a5:4 | g5:6 e5:2 c5:8 | b4:4 d5:4 g5:8 | a5:6 g5:2 e5:8 | " +
                "r:4 f5:4 a5:4 c6:4 | b5:6 g5:2 e5:8 | c5:4 b4:4 a4:8",
            "gancho" to TIDE_DROP,
            "gancho2" to TIDE_DROP.vary(2 to "r:2 e5:2 r:2 g5:2 e5:4 r:4", 6 to "r:2 a5:4 c6:2 a5:4 e5:4", 7 to "d5:4 g5:4 d5:4 b4:4",
                8 to "r:2 c5:2 e5:8 r:4"),
            "volta" to TIDE_DROP.vary(
                1 to "r:2 c5:2 c5:2 a4:2 c5:2 d5:2 e5:4", 2 to "r:2 e5:2 g5:2 e5:2 c5:4 a4:4", 3 to "r:2 c5:2 c5:2 a4:2 c5:2 e5:2 g5:4",
                4 to "e5:2 d5:2 b4:6 r:2 d5:2 b4:2", 7 to "d5:2 b4:2 g4:4 d5:4 b4:4",
                8 to "r:2 a4:2 c5:8 r:4",
            ),
            "volta2" to TIDE_DROP.vary(
                2 to "r:2 e5:2 g5:2 e5:2 c5:4 e5:4", 3 to "r:2 c5:2 e5:2 g5:2 a5:4 e5:4", 4 to "g5:2 e5:2 b4:6 r:2 d5:2 e5:2",
                6 to "r:2 a5:4 c6:2 e6:4 c6:4", 7 to "b5:4 g5:4 d5:4 b4:4",
            ),
            "fim" to "r:2 e5:4 g5:2 e5:4 c5:4 | b4:6 r:4 c5:2 e5:4 | d5:8 b4:8 | a4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            B 8 b: remanso
            U 4 a
            D/C 16 d: gancho gancho2
            K 12 b: remanso _
            U 4 a
            D/C 16 d: volta volta2
            D/B 8 b: remanso
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.DEEP_HOUSE) {
            listOf(
                use(Role.MELODY, "fm-keys"),
                use(
                    Role.HARMONY, "house-organ", "..11 1111 22 . 1111 33. . 11.. 22 11",
                    "..x--...x--.....|..x--...x--..x-.", "x-....x-..x--...|x-....x-..x-..x-", "x-----......x-..|..x-....x---....",
                ),
                use(Role.BASS, "bass-round", ".111 1111 22 . 1111 ... . 2222 22 11", velocity = 96),
                use(Role.DRUMS, Kit.TR909.id, "ll.m mmmm mm # mmmm ... # xxxx xx ml"),
                perc(Kit.TR808, ".... ..mm mm . ..mm ... . mmmm .. m.", Drum.RIM to "...o..o....o..o.",
                    Drum.CONGA_LOW to "..........x..x..",
                    gain = -9f),
                use(Role.PAD, "pad-warm", "1111 .... 11 1 .... 111 1 1111 11 11"),
                riff(
                    "synth-flute", ".... .... .. . 1111 ... . ..11 22 ..",
                    "r:16 | r:12 c6:2 a5:2 | r:16 | r:11 e5:1 g5:2 b5:2", "r:16 | r:10 e6:2 c6:4 | r:16 | r:10 d6:2 b5:4",
                    delay = 0.4f, reverb = 0.4f, gain = -8f, pan = -0.3f,
                ),
                // No segundo drop o órgão se cala por 8 compassos, e as cordas tomam o lugar dele em contracanto.
                riff(
                    "synth-strings", ".... .... .. . .... ... . ..11 .. ..",
                    "c6:16 | a5:8 g5:8 | e5:16 | g5:8 b5:8 | c6:16 | a5:8 c6:8 | b5:8 d6:8 | c6:8 b5:4 g5:4", gain = -6f, pan = 0.25f,
                ),
            ) + fx("fx-sweep", "fx-downlifter", gain = -11f)
        },
        factPt = "O deep house trouxe para a pista acordes de jazz e soul, em geral entre 110 e 125 batidas por minuto.",
        factEn = "Deep house brought jazz and soul chords to the dance floor, usually at 110 to 125 beats per minute.",
    )

    private const val ACID_HOOK = "g4:1 g4:1 r:1 bb4:1 r:2 d5:1 c5:1 r:2 bb4:2 g4:2 f4:2 | g4:6 r:10 | " +
        "g4:1 g4:1 r:1 bb4:1 r:2 d5:1 f5:1 r:2 d5:2 c5:2 bb4:2 | a4:3 c5:3 f4:8 r:2 | " +
        "g4:1 g4:1 r:1 bb4:1 r:2 d5:1 c5:1 r:2 bb4:2 g4:2 f4:2 | g4:2 bb4:2 r:2 d5:2 g5:6 f5:2 | " +
        "d5:1 d5:1 r:1 f5:1 r:2 c5:1 a4:1 r:2 c5:2 a4:2 f4:2 | g4:8 r:8"

    private const val SIREN = "g4:6 bb4:6 eb5:4 | eb5:12 d5:4 | c5:6 a4:6 f5:4 | c5:12 r:4 | g4:6 c5:6 eb5:4 | g5:12 f5:4 | " +
        "f5:6 d5:6 c5:4 | bb4:4 a4:4 g4:8"

    /** Um compasso só, em laço, com a virada no quarto e no oitavo; no segundo drop o grave responde um sim, um não. */
    private const val ACID_LOOP = "g5:1 g5:1 r:1 d5:1 r:2 bb4:1 c5:1 r:2 d5:2 r:4"
    private const val ACID_DROP = "$ACID_LOOP | $ACID_LOOP | $ACID_LOOP | a4:1 a4:1 r:1 c5:1 r:2 f5:8 r:2 | " +
        "$ACID_LOOP | $ACID_LOOP | a5:1 a5:1 r:1 f5:1 r:2 c5:1 d5:1 r:2 f5:2 r:4 | g5:1 g5:1 r:1 d5:1 r:2 bb4:6 r:4"

    val ACID = Score(
        3, "ea03-limao-eletrico", "Limão Elétrico", "Electric Lime", ClubStyles.ACID_HOUSE, 125, 7, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | i | i | bVII | i | i | v7 | i",
            'b' to "bVI | bVI | bVII | bVII | iv | iv | v7 | i",
            'd' to "i | i | i | bVII | i | i | bVII | i",
            'e' to "i | i | bIII | bVII | i | i | bVII | i",
        ),
        tunes = mapOf(
            "tema" to ACID_HOOK,
            "tema2" to ACID_HOOK.vary(2 to "g4:2 r:2 g4:2 r:2 d4:2 r:2 f4:2 r:2", 6 to "g4:2 bb4:2 d5:2 g5:2 bb5:6 g5:2"),
            "sirene" to SIREN,
            "sirene2" to SIREN.vary(2 to "eb5:6 g5:6 d5:4", 6 to "g5:4 c6:8 bb5:4"),
            "gancho" to ACID_DROP,
            "gancho2" to ACID_DROP.vary(
                4 to "a4:1 a4:1 r:1 c5:1 r:2 a5:8 r:2", 6 to "g5:1 g5:1 r:1 d5:1 r:2 bb4:1 d5:1 r:2 g5:2 bb5:2 r:2",
                7 to "a5:1 a5:1 r:1 c6:1 r:2 a5:1 f5:1 r:2 a5:2 r:4", 8 to "g5:1 g5:1 r:1 d5:1 r:2 g4:8 r:2",
            ),
            "volta" to ACID_DROP.vary(
                2 to "g4:1 g4:1 r:1 bb4:1 r:2 d5:1 c5:1 r:2 bb4:2 c5:2 d5:2", 3 to "f5:1 f5:1 r:1 d5:1 r:2 bb4:1 c5:1 r:2 d5:2 r:4",
                4 to "a4:1 a4:1 r:1 c5:1 r:2 f5:4 a4:2 c5:4", 6 to "g4:1 g4:1 r:1 bb4:1 r:2 d5:1 f5:1 r:2 g5:2 bb5:2 g5:2",
            ),
            "volta2" to ACID_DROP.vary(
                2 to "g4:1 g4:1 r:1 bb4:1 r:2 d5:1 c5:1 r:2 bb4:2 c5:2 d5:2", 3 to "f5:1 f5:1 r:1 d5:1 r:2 bb4:1 d5:1 r:2 f5:2 bb5:4",
                4 to "a5:1 a5:1 r:1 f5:1 r:2 c5:6 a4:4", 6 to "g5:1 g5:1 r:1 bb5:1 r:2 d6:1 bb5:1 r:2 g5:2 d5:2 f5:2",
                7 to "a5:1 a5:1 r:1 f5:1 r:2 c5:1 d5:1 r:2 f5:2 a5:2 r:2", 8 to "g5:1 g5:1 r:1 d5:1 r:2 g4:8 r:2",
            ),
            "fim" to "g4:1 g4:1 r:1 bb4:1 r:2 d5:1 c5:1 r:2 bb4:2 g4:2 f4:2 | g4:6 r:10 | a4:4 f4:4 d4:4 r:4 | g4:16",
        ),
        form = """
            I 12 a
            A 8 a: tema
            U 8 a
            D/C 16 d: gancho gancho2
            K 16 b: _ _ sirene
            U 8 a
            D/C 16 e: volta volta2
            D/B 16 b: sirene sirene2
            O 8 a: _ fim
        """,
        // O ácido mora nas notas repetidas, nos saltos de oitava e na nota que chega antes da hora.
        bass = listOf("R.r8.Rr.R8.r.R7.|R.r8.Rr.R8.r5.8.", "Rr.8R.r.R.8rR.7.|Rr.8R.r.R8.rR.a.", "RrR8R.rRR8.rR7R8|RrR8R.rRR8.rR5R7"),
        layers = with(ClubStyles.ACID_HOUSE) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(
                    Role.BASS, "bass-acid", "111 11 22 2222 .... 22 3333 3333 22",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.WAVE, 240f, 5600f, 16),
                        Motion(AutomationTarget.RESONANCE, Motion.Shape.WAVE, 0.4f, 0.9f, 12),
                        Motion(AutomationTarget.DRIVE, Motion.Shape.OPEN, 0.15f, 0.55f, 8),
                    ),
                ),
                use(Role.SUB, "sub", "..1 11 .. 1111 .... .. 1111 1111 11"),
                use(Role.HARMONY, "chord-stab", "... .. .. ..11 2222 22 11.. 3333 ..", "......x.........|......x.....x...",
                    "x---............", "x..x..x.........|..x..x....x....."),
                use(Role.DRUMS, Kit.TR909.id, "lmm mm ## mmmm .... ## xxxx mmxx ml"),
                perc(Kit.TR808, ".m. mm .. ..mm .... .. mmmm ..mm m.", Drum.CLAVES to "x..x..x...x.x...",
                    Drum.COWBELL to "..............x.", gain = -12f, pan = 0.4f),
                use(Role.PAD, "pad-dark", "... .. .. .... 1111 11 .... 1111 .."),
                // A segunda linha ácida, uma oitava acima, entra quando o acorde sai, e volta para fechar com tudo.
                riff("lead-sharp", "... .. .. .... .... .. ..11 ..22 ..",
                    "r:12 d5:1 r:1 g5:1 d5:1 | r:12 bb4:1 d5:1 g5:1 r:1 | r:12 d5:1 r:1 bb5:1 f5:1 | r:12 c5:1 f5:1 a5:1 r:1 | " +
                        "r:12 d5:1 r:1 g5:1 d5:1 | r:12 bb4:1 d5:1 g5:1 r:1 | r:12 c5:1 r:1 a5:1 f5:1 | r:12 bb4:1 d5:1 g5:1 r:1",
                    "g4:1 r:2 g4:1 r:2 g5:1 r:9 | r:12 bb4:1 eb5:1 g5:1 r:1 | a4:1 r:2 a4:1 r:2 a5:1 r:9 | r:12 c5:1 f5:1 a5:1 r:1 | " +
                        "c5:1 r:2 c5:1 r:2 c6:1 r:9 | r:12 c5:1 eb5:1 g5:1 r:1 | d5:1 r:2 d5:1 r:2 a5:1 r:9 | r:12 bb4:1 d5:1 g5:1 r:1",
                    gain = -9f, pan = -0.4f, drive = 0.5f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        factPt = "O som ácido vem da TB-303, máquina de 1981 feita para imitar um baixo elétrico e que fracassou nas lojas.",
        factEn = "The acid sound comes from the TB-303, a 1981 box meant to imitate a bass guitar that flopped in shops.",
    )

    private const val LIGHT = "e5:4 d5:2 e5:4 g5:2 e5:4 | d5:4 b4:2 d5:10 | e5:4 d5:2 e5:4 g5:2 a5:4 | a5:4 f#5:2 d5:8 r:2 | " +
        "e5:4 d5:2 e5:4 g5:2 e5:4 | d5:4 g5:2 b5:8 a5:2 | a5:4 f#5:2 d5:4 e5:2 f#5:4 | g5:12 r:4"

    private const val LIGHT_DROP = "g5:4 a5:2 g5:4 e5:2 g5:4 | g5:4 e5:2 b4:6 r:4 | d5:4 e5:2 d5:4 b4:2 d5:4 | " +
        "f#5:4 e5:2 d5:6 r:4 | g5:4 a5:2 g5:4 e5:2 g5:4 | b5:4 g5:2 e5:6 g5:4 | e5:4 g5:2 a5:6 f#5:4 | " +
        "g5:12 r:4"

    val PROGRESSIVE = Score(
        10, "ea10-primeira-luz", "Primeira Luz", "First Light", ClubStyles.PROGRESSIVE_HOUSE, 126, 7, ScaleKind.MAJOR,
        chords = mapOf(
            'a' to "IV | I | vi | V | IV | I | V | I",
            'b' to "vi | IV | I | V | vi | IV | V | I",
            'd' to "IV | vi | I | V | IV | vi | IV V | I",
        ),
        tunes = mapOf(
            "tema" to LIGHT,
            "tema2" to LIGHT.vary(3 to "e5:4 d5:2 e5:4 g5:2 g5:4", 6 to "d5:4 g5:2 d6:8 b5:2"),
            "nuvem" to "b4:8 g4:8 | c5:8 e5:8 | d5:8 b4:8 | a4:12 r:4 | b4:8 e5:8 | g5:8 c6:8 | a5:8 f#5:8 | b4:4 g4:12",
            "gancho" to LIGHT_DROP,
            "gancho2" to LIGHT_DROP.vary(2 to "g5:4 b5:2 g5:6 e5:4", 6 to "b5:4 d6:2 b5:6 g5:4", 8 to "g5:4 d5:4 g5:8"),
            "volta" to LIGHT_DROP.vary(
                1 to "g5:2 g5:2 a5:2 g5:4 e5:2 g5:2 a5:2", 2 to "g5:2 e5:2 b4:2 e5:6 g5:4", 3 to "d5:2 d5:2 e5:2 d5:4 b4:2 d5:2 e5:2",
                4 to "f#5:2 a5:2 f#5:2 d5:6 r:4", 7 to "e5:2 g5:2 c6:2 a5:4 f#5:2 d5:2 f#5:2",
            ),
            "volta2" to LIGHT_DROP.vary(
                1 to "g5:2 g5:2 a5:2 g5:4 e5:2 g5:2 a5:2", 2 to "g5:2 a5:2 b5:2 g5:6 e5:4", 3 to "d5:2 g5:2 b5:2 g5:4 d5:2 b4:2 d5:2",
                4 to "f#5:2 a5:2 f#5:2 d5:6 r:4", 5 to "g5:2 g5:2 a5:2 g5:4 e5:2 g5:2 a5:2", 6 to "b5:2 d6:2 e6:2 b5:6 g5:4",
                7 to "e5:2 g5:2 c6:2 a5:4 f#5:2 d5:2 f#5:2",
            ),
            "fim" to "e5:4 d5:2 e5:4 g5:2 e5:4 | d5:4 b4:2 d5:10 | a4:4 b4:2 d5:10 | g4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 b
            D/C 16 d: gancho gancho2
            K 16 b: _ _ nuvem
            U 8 a
            D/C 16 d: volta volta2
            D/B 8 b: nuvem
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.PROGRESSIVE_HOUSE) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.ARPEGGIO, "pluck", "1111 2222 22 3333 ..22 22 44.. 44 1.", "0-......2-......", "0-2-1-3-2-1-3-2-",
                    "0.12.3.10.12.3.2|0.12.3.13.21.0.2", "0121321012132101|0121321012321213"),
                use(Role.HARMONY, "supersaw", ".... .... .1 1111 .... .1 ..22 22 ..", "x...x...x...x...",
                    "x--x--x-x--x--x-|x--x--x-x--x-xx-"),
                riff("bell", "..11 .... .. ..22 .... .. 22.. 11 11",
                    "g6:2 r:4 d6:2 r:8 | r:6 b5:2 r:8 | e6:2 r:4 b5:2 r:8 | r:6 a5:2 r:4 d6:2 r:2",
                    "e6:2 r:4 c6:2 r:8 | r:6 g6:2 r:8 | d6:2 r:4 g6:2 r:8 | r:6 a5:2 r:4 d6:2 r:2", gain = -10f, pan = -0.35f,
                    delay = 0.4f),
                use(Role.BASS, "bass-synthwave", "...1 1111 .. 2222 .... .. 2222 22 11"),
                use(Role.SUB, "sub", ".... 1111 .. 1111 .... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm ## mmmm .... ## xxxx xx ml"),
                perc(
                    Kit.BREAKS, ".... ..mm .. ..mm .... .. mmmm mm m.",
                    Drum.TRIANGLE_OPEN to "......x.........|..............x.|......x.........|......o.......X.",
                    Drum.CONGA_OPEN to "...x..X....x....|...x..x....x..o.|...x..X....x....|...x..x..o.x..X.",
                    Drum.CONGA_MUTE to ",....,..,....,..|,.,...,.,....,..", gain = -11f,
                ),
                use(Role.PAD, "synth-strings", ".... ..11 11 .... 1111 11 .... 11 11"),
                double("supersaw", ".... .... .. ..11 .... .. 1111 11 ..", semitones = 0, gain = -5f),
                // O contracanto do segundo drop sobe por grau enquanto a melodia gira no lugar.
                riff("synth-brass", ".... .... .. .... .... .. ..11 .. ..",
                    "e5:16 | g5:16 | b4:8 d5:8 | a4:8 d5:8 | e5:16 | g5:8 b5:8 | c6:8 a5:8 | b5:16", gain = -6f, pan = 0.25f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        factPt = "O progressive house surgiu no Reino Unido no começo dos anos 90, com camadas que entram sem pressa.",
        factEn = "Progressive house emerged in the United Kingdom in the early 1990s, with layers that take their time.",
    )

    private const val SPARK = "f4:2 r:1 f4:1 ab4:2 r:1 g4:1 f4:2 r:2 c5:2 r:2 | b4:2 c5:6 r:8 | " +
        "f4:2 r:1 f4:1 ab4:2 r:1 g4:1 ab4:2 r:2 eb5:2 r:2 | " +
        "e5:3 c5:3 g4:8 r:2 | f4:2 r:1 f4:1 ab4:2 r:1 g4:1 f4:2 r:2 c5:2 r:2 | b4:2 c5:4 eb5:2 f5:6 eb5:2 | e5:3 c5:3 bb4:2 g4:4 bb4:4 | " +
        "ab4:3 g4:3 c5:8 r:2"

    private const val ALARM = "db5:4 bb4:4 f5:4 db5:4 | bb4:12 r:4 | c5:4 ab4:4 f5:4 c5:4 | c5:4 e5:10 r:2 | f5:4 db5:4 ab5:4 f5:4 | " +
        "bb5:12 ab5:4 | " +
        "g5:4 e5:4 c5:8 | ab4:4 c5:4 f5:8"

    /** Gagueira e pancada: a voz imita o corte do baixo, que responde no meio do compasso. */
    private const val SPARK_DROP = "f5:2 r:1 f5:1 c5:2 r:1 db5:1 c5:2 r:2 bb4:2 r:2 | f5:1 r:1 f5:1 r:1 f5:1 r:1 g5:2 ab5:4 r:4 | " +
        "eb5:2 r:1 eb5:1 c5:2 r:1 db5:1 c5:2 r:2 ab4:2 r:2 | c5:1 r:1 c5:1 r:1 e5:1 r:1 g5:6 r:4 | " +
        "f5:2 r:1 f5:1 c5:2 r:1 db5:1 c5:2 r:2 bb4:2 r:2 | db5:1 r:1 db5:1 r:1 f5:1 r:1 bb5:6 r:4 | " +
        "g5:3 e5:3 c5:4 e5:2 g5:4 | ab5:3 g5:3 c5:6 db5:2 e5:2"

    val ELECTRO_HOUSE = Score(
        11, "ea11-curto-circuito", "Curto-Circuito", "Short Circuit", ClubStyles.ELECTRO_HOUSE, 128, 5, ScaleKind.HARMONIC_MINOR,
        chords = mapOf(
            'a' to "i | i | i | V | i | i | V | i",
            'b' to "iv | iv | i | V | bVI | iv | V | i",
            'd' to "i | i | bIII | V | i | iv | V | i",
        ),
        tunes = mapOf(
            "tema" to SPARK,
            "tema2" to SPARK.vary(2 to "b4:2 c5:4 r:2 f4:2 r:2 g4:2 ab4:2", 6 to "b4:2 c5:4 f5:2 ab5:6 g5:2", 8 to "ab4:3 g4:3 f4:8 r:2"),
            "alarme" to ALARM,
            "alarme2" to ALARM.vary(2 to "bb4:6 db5:6 r:4", 6 to "bb5:6 db6:6 ab5:4", 8 to "f5:4 ab5:4 f5:8"),
            "gancho" to SPARK_DROP,
            "gancho2" to SPARK_DROP.vary(
                2 to "f5:1 r:1 f5:1 r:1 f5:1 r:1 c5:2 ab5:4 f5:4", 6 to "f5:1 r:1 f5:1 r:1 bb5:1 r:1 db6:6 r:4",
                7 to "c6:3 g5:3 e5:4 c5:2 e5:4", 8 to "ab5:3 g5:3 f5:8 r:2",
            ),
            "volta" to SPARK_DROP.vary(
                1 to "f5:1 f5:1 r:1 f5:1 c5:2 r:1 db5:1 c5:2 ab4:2 c5:2 f5:2", 2 to "f5:1 r:1 f5:1 r:1 f5:1 f5:1 g5:2 ab5:4 f5:2 ab5:2",
                3 to "eb5:1 eb5:1 r:1 eb5:1 c5:2 r:1 db5:1 c5:2 ab4:2 c5:2 eb5:2", 4 to "c5:1 c5:1 c5:1 r:1 e5:1 r:1 g5:6 e5:2 g5:2",
                6 to "db5:1 db5:1 db5:1 r:1 f5:1 r:1 bb5:6 f5:4",
            ),
            "volta2" to SPARK_DROP.vary(
                1 to "f5:1 f5:1 r:1 f5:1 c5:2 r:1 db5:1 c5:2 ab4:2 c5:2 f5:2", 2 to "ab5:1 r:1 ab5:1 r:1 ab5:1 ab5:1 bb5:2 c6:4 ab5:4",
                3 to "eb5:1 eb5:1 r:1 eb5:1 c5:2 r:1 db5:1 c5:2 ab4:2 c5:2 eb5:2", 4 to "c5:1 c5:1 c5:1 r:1 e5:1 r:1 g5:6 e5:2 g5:2",
                6 to "f5:1 f5:1 f5:1 r:1 bb5:1 r:1 db6:6 bb5:4",
                7 to "c6:3 g5:3 e5:4 c5:2 e5:4", 8 to "f5:1 f5:1 r:1 ab5:1 r:2 c6:8 r:2",
            ),
            "fim" to "f4:2 r:1 f4:1 ab4:2 r:1 g4:1 f4:2 r:2 c5:2 r:2 | b4:2 c5:6 r:8 | e4:3 g4:3 c5:6 r:4 | f4:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 8 b
            D/C 16 d: gancho gancho2
            K 16 b: _ _ alarme
            U 8 b
            D/B 16 b: alarme alarme2
            D/C 16 d: volta volta2
            O 8 a: _ fim
        """,
        bass = listOf(
            "R.......R.......", "R.R..R.RR.R..8.5|R.R..R.RR.R.8.7.", "R..RR-8.R..R--8-|R..RR-8.RrR8R-a-",
                "RR.8R..RR.8.R.R.|RR.8R..R8.R.5.a.",
        ),
        layers = with(ClubStyles.ELECTRO_HOUSE) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(Role.BASS, "bass-growl", ".1 1122 .. 2233 .... .. 4444 3333 21"),
                use(Role.SUB, "sub", ".. 1111 .. 1111 .... .. 1111 1111 11"),
                use(Role.HARMONY, "square", ".. ..11 .. ..11 ..33 33 1111 ..22 ..", "x..x..x.........",
                    "x.x...x..x......|x.x...x..x.xx...", "x-......x-......"),
                use(Role.DRUMS, Kit.TR909.id, "lm mmmm ## mmmm .... ## mmxx mmxx ml"),
                riff("chip-arp", ".. .... .. .... .... 11 ..11 ..22 ..",
                    "f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 | " +
                        "f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 | " +
                        "f5:1 c5:1 ab4:1 c5:1 f5:1 c5:1 ab4:1 c5:1 f5:1 c5:1 ab4:1 c5:1 f5:1 c5:1 ab4:1 c5:1 | " +
                        "e5:1 c5:1 g4:1 c5:1 e5:1 c5:1 g4:1 c5:1 e5:1 c5:1 g4:1 c5:1 e5:1 c5:1 g4:1 c5:1 | " +
                        "f5:1 db5:1 ab4:1 db5:1 f5:1 db5:1 ab4:1 db5:1 f5:1 db5:1 ab4:1 db5:1 f5:1 db5:1 ab4:1 db5:1 | " +
                        "f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 f5:1 db5:1 bb4:1 db5:1 | " +
                        "e5:1 c5:1 g4:1 c5:1 e5:1 c5:1 g4:1 c5:1 e5:1 c5:1 g4:1 c5:1 e5:1 c5:1 g4:1 c5:1 | " +
                        "f5:1 c5:1 ab4:1 c5:1 f5:1 c5:1 ab4:1 c5:1 f5:1 c5:1 ab4:1 c5:1 f5:1 c5:1 ab4:1 c5:1", "r:14 f6:1 c6:1 | r:16",
                    gain = -13f, pan = 0.45f),
                use(Role.PAD, "synth-strings", ".. .... 11 .... 1111 11 11.. .... 1."),
                double("supersaw", ".. .... .. .... .... .. .... ..11 ..", semitones = 0, gain = -4f),
            ) + fx("fx-riser", "fx-impact", "fx-sweep")
        },
        factPt = "No electro house quem canta é o baixo: um dente de serra distorcido, entre 125 e 135 batidas por minuto.",
        factEn = "In electro house the bass does the singing: a distorted sawtooth at 125 to 135 beats per minute.",
    )

    private const val SUNDAY = "d5:3 f5:2 r:1 d5:2 r:2 c5:2 d5:4 | c5:3 e5:2 r:1 c5:2 r:2 a4:2 c5:4 | " +
        "bb4:3 d5:2 r:1 bb4:2 r:2 a4:2 bb4:4 | " +
        "g4:6 bb4:2 e5:6 r:2 | d5:3 f5:2 r:1 d5:2 r:2 f5:2 a5:4 | g5:3 e5:2 r:1 c5:2 r:2 d5:2 e5:4 | bb5:6 g5:2 e5:4 c5:4 | a4:4 g4:4 f4:8"

    private const val AFTERNOON = "a4:8 d5:4 f5:4 | c5:12 a4:4 | bb4:8 d5:4 g5:4 | e5:12 r:4 | f5:8 d5:4 f5:4 | bb5:8 a5:4 g5:4 | " +
        "g5:8 e5:4 g5:4 | f5:12 r:4"

    /** Uma frase curta que o laço repete até grudar; só o acorde de baixo anda. */
    private const val SUNDAY_DROP = "f5:3 d5:2 r:1 f5:2 r:2 a5:2 f5:4 | e5:3 c5:2 r:1 e5:2 r:2 g5:2 e5:4 | " +
        "f5:3 d5:2 r:1 f5:2 r:2 a5:2 f5:4 | e5:3 c5:2 r:1 g5:6 r:4 | " +
        "f5:3 d5:2 r:1 f5:2 r:2 a5:2 f5:4 | e5:3 c5:2 r:1 e5:2 r:2 g5:2 e5:4 | " +
        "g5:3 e5:2 r:1 c5:2 r:2 d5:2 e5:4 | f5:3 c5:3 f5:8 r:2"

    /** O laço do segundo drop, picotado como uma fita que pula: um compasso em cada acorde. */
    private const val SUNDAY_CHOP = "f5:1 f5:1 r:1 d5:2 f5:1 r:2 a5:2 r:1 f5:1 a5:2 bb5:2"
    private const val SUNDAY_CHOP_LOW = "e5:1 e5:1 r:1 c5:2 e5:1 r:2 g5:2 r:1 e5:1 g5:2 a5:2"

    val FRENCH = Score(
        13, "ea13-domingo-de-sol", "Domingo de Sol", "Sunny Sunday", ClubStyles.FRENCH_HOUSE, 124, 5, ScaleKind.MAJOR,
        chords = mapOf(
            'a' to "IVmaj7 | iii7 | ii7 | V7 | IVmaj7 | iii7 | V7 | I",
            'b' to "vi7 | vi7 | ii7 | V7 | IVmaj7 | ii7 | V7 | I",
            'd' to "IVmaj7 | iii7 | IVmaj7 | V7 | IVmaj7 | iii7 | V7 | I",
        ),
        tunes = mapOf(
            "tema" to SUNDAY,
            "tema2" to SUNDAY.vary(4 to "g4:3 bb4:3 e5:6 r:1 d5:1 c5:2", 6 to "g5:3 e5:2 r:1 g5:2 r:2 c6:2 a5:4"),
            "tarde" to AFTERNOON,
            "tarde2" to AFTERNOON.vary(2 to "c5:8 f5:4 a4:4", 6 to "bb5:4 d6:8 bb5:4"),
            "gancho" to SUNDAY_DROP,
            "gancho2" to SUNDAY_DROP.vary(4 to "e5:3 g5:2 r:1 g5:6 e5:4", 6 to "c6:3 a5:2 r:1 e5:2 r:2 g5:2 a5:4"),
            "volta" to SUNDAY_DROP.vary(
                1 to SUNDAY_CHOP, 2 to SUNDAY_CHOP_LOW, 3 to SUNDAY_CHOP, 4 to "g5:3 e5:2 r:1 g5:6 c5:2 e5:2",
                5 to SUNDAY_CHOP, 6 to SUNDAY_CHOP_LOW, 7 to "g5:1 g5:1 r:1 e5:2 c5:1 r:2 e5:2 r:1 d5:1 e5:2 g5:2",
                8 to "f5:3 c5:3 a4:6 c5:2 d5:2",
            ),
            "volta2" to SUNDAY_DROP.vary(
                1 to SUNDAY_CHOP, 2 to SUNDAY_CHOP_LOW, 3 to SUNDAY_CHOP, 4 to "g5:3 e5:2 r:1 bb5:6 g5:4",
                5 to SUNDAY_CHOP, 6 to "e5:1 e5:1 r:1 a5:2 c6:1 r:2 e6:2 r:1 c6:1 a5:2 g5:2",
                7 to "g5:1 g5:1 r:1 e5:2 c5:1 r:2 e5:2 r:1 d5:1 e5:2 g5:2",
            ),
            "volta3" to SUNDAY_DROP.vary(
                2 to "e5:3 c5:2 r:1 e5:2 r:2 g5:2 c6:4", 4 to "e5:3 g5:2 r:1 g5:6 e5:4", 6 to "a5:3 c6:2 r:1 e5:2 r:2 g5:2 a5:4",
                7 to "bb5:3 g5:2 r:1 e5:2 r:2 d5:2 e5:4",
            ),
            "tarde3" to "a4:6 d5:2 f5:6 e5:2 | c5:6 f5:2 a5:8 | bb4:6 d5:2 g5:6 f5:2 | e5:6 c5:2 g4:8 | f5:6 d5:2 f5:4 a5:4 | " +
                "bb5:6 a5:2 d6:4 bb5:4 | g5:4 e5:4 c5:4 e5:4 | f5:12 r:4",
            "fim" to "d5:3 f5:2 r:1 d5:2 r:2 c5:2 d5:4 | c5:3 e5:2 r:1 c5:2 r:2 a4:2 c5:4 | bb4:6 g4:2 e4:4 r:4 | f4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 b
            D/C 16 d: gancho gancho2
            K 8 b: tarde
            U 8 a
            D/C 24 d: volta volta2 volta3
            D/B 8 b: tarde3
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.FRENCH_HOUSE) {
            listOf(
                use(Role.MELODY, "synth-brass"),
                // O filtro é o arranjo: o mesmo laço de acordes fecha, abre e respira.
                use(
                    Role.HARMONY, "string-pluck", "1111 1111 11 1111 .. 11 22.. 3333 11", "..x.x..x..x.x...|..x.x..x..x.x.x.",
                        "x..x.x..x..x.x..|x..x.x..x.xx.x..", "x.xx.x..x.xx.x..|x.xx.x..x.xx.xx.",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 260f, 12000f, 8),
                        Motion(AutomationTarget.RESONANCE, Motion.Shape.WAVE, 0.1f, 0.5f, 16),
                    ),
                ),
                use(Role.BASS, "bass-pluck", "..11 1111 .. 1122 .. .. 1122 1122 11"),
                use(Role.SUB, "sub", "..11 1111 .. 1111 .. .. 1111 1111 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm ## mmmm .. ## xxxx mmxx ml"),
                // O pandeiro já está na bateria do estilo, em semicolcheias: um segundo cairia nos mesmos pontos e sumiria.
                perc(
                    Kit.BREAKS, ".... ..mm .. ..mm .. .. mm.. mmmm m.",
                    Drum.CONGA_OPEN to "...x..Xx...x..x.|...x..Xx...x..o.|...x..Xx...x..x.|...x..Xo.o.x.xX.",
                    Drum.CONGA_MUTE to ",....,....,.,...", gain = -9f, pan = 0.3f,
                ),
                use(Role.PAD, "synth-strings", ".... .... 11 ..11 11 11 ..11 ..11 11"),
                riff(
                    "fm-keys", ".... .... .. .... 11 .. ..22 ..11 ..",
                    "r:4 a5:2 c6:2 f6:4 e6:2 c6:2 | r:4 g5:2 c6:2 e6:4 c6:2 g5:2 | r:4 a5:2 c6:2 f6:4 e6:2 c6:2 | " +
                        "r:4 g5:2 bb5:2 e6:4 d6:2 c6:2 | r:4 a5:2 c6:2 f6:4 e6:2 c6:2 | r:4 g5:2 c6:2 e6:4 c6:2 g5:2 | " +
                        "r:4 g5:2 bb5:2 e6:4 d6:2 c6:2 | r:4 a5:2 c6:2 f6:4 r:4",
                    "r:8 a5:1 bb5:1 d6:2 r:4 | r:8 g5:1 a5:1 c6:2 r:4 | r:8 a5:1 bb5:1 d6:2 f6:4 | r:8 e6:2 c6:2 bb5:4 | " +
                        "r:8 a5:1 bb5:1 d6:2 r:4 | r:8 g5:1 a5:1 c6:2 r:4 | r:8 g5:1 bb5:1 c6:2 e6:4 | r:8 c6:2 a5:2 f5:4",
                    gain = -9f, pan = -0.3f,
                ),
                double("supersaw", ".... .... .. .... .. .. .... 1111 ..", semitones = 12, gain = -10f),
            ) + fx("fx-sweep", "fx-impact")
        },
        factPt = "O house francês dos anos 90 pega um laço de disco e passa um filtro por cima, abrindo aos poucos.",
        factEn = "French house of the 1990s takes a disco loop and slides a filter over it, opening little by little.",
    )

    private const val BOARDWALK = "f#5:3 f#5:1 e5:2 d5:4 b4:2 d5:4 | e5:3 e5:1 d5:2 b4:6 r:4 | d5:3 d5:1 e5:2 d5:4 b4:2 g4:4 | " +
        "a4:4 c#5:4 e5:8 | " +
        "f#5:3 f#5:1 e5:2 d5:4 b4:2 d5:4 | e5:3 g5:1 a5:2 b5:6 g5:4 | a5:3 a5:1 e5:2 c#5:6 e5:4 | d5:3 c#5:3 f#5:8 r:2"

    /** Poucas notas e muito ar: quem canta no drop é o baixo, a corda só cutuca. */
    private const val BOARDWALK_DROP = "b4:3 b4:1 d5:2 f#5:4 d5:2 b4:4 | r:4 d5:2 g5:4 d5:2 r:4 | b4:3 b4:1 d5:2 f#5:4 d5:2 b4:4 | " +
        "c#5:2 e5:2 c#5:2 a4:6 r:4 | b4:3 b4:1 d5:2 f#5:4 d5:2 b4:4 | r:4 d5:2 g5:4 b5:4 r:2 | " +
        "a5:3 a5:1 e5:2 c#5:4 e5:6 | d5:3 c#5:3 f#4:6 a4:2 r:2"

    val BRAZILIAN_BASS = Score(
        28, "ea28-calcadao", "Calçadão", "Boardwalk", ClubStyles.BRAZILIAN_BASS, 122, 11, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i | iv | bVI | v7 | i | iv | bVII | i",
            'b' to "bVI | bVII | iv | v7 | bVI | bVII | v7 | i",
            'd' to "i | bVI | i | v7 | i | bVI | bVII | i",
        ),
        tunes = mapOf(
            "tema" to BOARDWALK,
            "tema2" to BOARDWALK.vary(6 to "e5:3 g5:1 b5:2 e6:6 b5:4", 8 to "d5:3 c#5:3 b4:8 r:2"),
            "brisa" to "g4:2 b4:2 d5:4 g5:8 | e5:2 c#5:2 a4:4 e5:8 | g4:2 b4:2 e5:4 g5:8 | e5:4 c#5:4 a4:8 | g4:2 b4:2 d5:4 g5:8 | " +
                "a4:2 c#5:2 e5:4 a5:8 | " +
                "c#6:4 a5:4 f#5:8 | d5:4 e5:4 f#5:8",
            // A brisa já soou duas vezes: na despedida ela sobe onde antes descia.
            "brisa2" to "g4:2 b4:2 d5:4 g5:8 | e5:2 c#5:2 a4:4 e5:8 | g4:2 b4:2 e5:4 g5:8 | e5:4 c#5:4 a4:8 | " +
                "d5:2 g5:2 b5:4 g5:8 | c#5:2 e5:2 a5:4 c#6:8 | a5:2 c#6:2 e6:4 f#5:8 | b5:4 a5:4 f#5:8",
            "gancho" to BOARDWALK_DROP,
            "gancho2" to BOARDWALK_DROP.vary(4 to "c#5:2 e5:2 f#5:2 a5:6 r:4", 6 to "r:4 d5:2 g5:4 d6:4 r:2", 8 to "d5:3 c#5:3 b4:8 r:2"),
            "volta" to BOARDWALK_DROP.vary(
                2 to "r:2 b4:1 d5:1 r:2 g5:6 d5:2 b4:2", 4 to "c#5:2 e5:2 c#5:2 a4:6 c#5:2 e5:2",
                6 to "r:2 d5:1 g5:1 r:2 b5:6 g5:2 d5:2",
            ),
            "volta2" to BOARDWALK_DROP.vary(
                1 to "f#5:3 f#5:1 d5:2 b4:4 d5:2 f#5:4", 2 to "g5:2 d5:1 g5:1 r:2 b5:6 g5:4", 3 to "f#5:3 f#5:1 d5:2 b4:4 d5:2 f#5:4",
                4 to "e5:2 c#5:2 e5:2 a5:6 e5:4", 5 to "f#5:3 f#5:1 d5:2 b4:4 d5:2 f#5:4", 6 to "g5:2 b5:1 d6:1 r:2 e6:2 d6:4 b5:4",
                8 to "d5:3 d5:1 c#5:2 b4:8 r:2",
            ),
            "fim" to "f#5:3 f#5:1 e5:2 d5:4 b4:2 d5:4 | e5:3 e5:1 d5:2 b4:6 r:4 | c#5:6 a4:6 r:4 | b4:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 8 b
            D/C 16 d: gancho gancho2
            K 8 b: brisa
            B 8 b: brisa
            U 8 a
            D/C 16 d: volta volta2
            D/B 8 b: brisa2
            O 8 a: _ fim
        """,
        // O tempo segurado no fim do compasso é onde o baixo se arrasta até a nota seguinte.
        bass = listOf("R--R--R-R---R---|R--R--R-8-5-R---", "R-R..R8-R-R.R---|R-R..R8-R-..8-5-", "R-----R-R---R---"),
        drag = true,
        layers = with(ClubStyles.BRAZILIAN_BASS) {
            listOf(
                use(Role.MELODY, "pluck"),
                use(Role.HARMONY, "piano", "11 1111 11 .... .. 22 1. ..33 33 11", "x-----x---......", "x-------x-------",
                    "x---..x-..x-....|x---..x-..x-..x-"),
                use(
                    Role.BASS, "bass-slap-house", ".. ..33 .. 1122 .. 33 .. 2222 22 33",
                    motions = listOf(Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, 300f, 4200f, 4)),
                ),
                use(Role.SUB, "sub", ".. ..11 .. 1111 .. 11 .. 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "lm mmmm ## mmmm .. tm ## xxxx xx ml"),
                perc(
                    Kit.TAMBORZAO, ".. ..mm .. ..mm .. mm .. mmmm mm m.",
                    // As notas leves são o tamborim virado; no quarto compasso ele chama a volta.
                    Drum.TAMBORIM to "X,x,x,.X,x,x,.x,|X,x,x,.X,x,x,.xo|X,x,x,.X,x,x,.x,|x,Xo,x.X,x,Xo,Xx",
                    Drum.SHAKER to "Xo,oxo,oXo,oxo,o|Xo,oxo,oXo,oxoxo", gain = -10f, pan = 0.3f,
                ),
                double("mallet", ".. .... .. .... .. .. .. 11.. 11 ..", gain = -6f),
                use(Role.PAD, "pad-warm", ".. .... 11 .... 11 11 11 .... 11 11"),
                riff("synth-flute", ".. .... .. ..11 .. .. .. ..11 22 ..", "r:12 f#6:1 r:1 d6:2 | r:16 | r:12 b5:1 r:1 d6:2 | r:16",
                    "r:12 d6:1 r:1 b5:2 | r:12 e6:1 r:1 c#6:2 | r:12 g6:1 r:1 e6:2 | r:12 e6:1 r:1 c#6:2 | " +
                        "r:12 d6:1 r:1 b5:2 | r:12 e6:1 r:1 c#6:2 | r:12 c#6:1 r:1 a5:2 | r:12 d6:1 r:1 f#6:2",
                    gain = -9f, pan = -0.35f, delay = 0.35f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        // O sub sobe no drop para o grave não ceder com o resto da base, e o Final recua: o auge do grave fica no drop, não na despedida.
        levels = mapOf(SectionKind.OUTRO to Level(-3.5f)),
        factPt = "O brazilian bass nasceu em Brasília em meados dos anos 2010: baixo gordo, 120 a 125 batidas por minuto.",
        factEn = "Brazilian bass was born in Brasília in the mid-2010s: a fat bass at 120 to 125 beats per minute.",
    )

    val all = listOf(CHICAGO, DEEP, ACID, PROGRESSIVE, ELECTRO_HOUSE, FRENCH, BRAZILIAN_BASS)
}
