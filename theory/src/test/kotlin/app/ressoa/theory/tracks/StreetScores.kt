package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Motion

/** Bumbo quebrado: aqui o balanço mora no espaço entre as batidas. */
object StreetScores {
    private const val CITY = "d#5:6 r:2 b4:2 c#5:2 d#5:4 | f#5:6 d#5:10 | b4:6 r:2 g#4:2 b4:2 d#5:4 | a#4:12 r:4 | " +
        "d#5:6 r:2 b4:2 c#5:2 d#5:4 | f#5:6 g#5:2 b5:8 | a#5:6 f#5:2 c#5:8 | b4:4 c#5:4 d#5:8"
    private const val TUNNEL = "e5:3 c#5:3 g#4:2 b4:4 c#5:4 | c#5:3 a#4:3 f#4:2 a#4:8 | d#5:3 b4:3 f#4:2 b4:4 d#5:4 | c#5:6 a#4:10 | " +
        "e5:3 b4:3 g#4:2 e5:4 b4:4 | a#5:3 f#5:3 c#5:2 f#5:8 | f#5:3 d#5:3 a#4:2 d#5:4 c#5:4 | b4:4 g#4:4 d#5:8"

    private const val CITY_DROP = "b4:6 r:2 e5:2 d#5:2 b4:4 | d#5:6 g#5:10 | f#5:6 r:2 b5:2 a#5:2 f#5:4 | a#5:4 f#5:4 c#5:8 | " +
        "b4:6 r:2 e5:2 d#5:2 b4:4 | d#5:6 g#5:4 b5:6 | a#5:6 f#5:2 c#5:4 f#5:4 | d#5:4 a#4:4 b4:8"

    val DRUM_AND_BASS = Score(
        17, "ea17-cidade-acesa", "Cidade Acesa", "City Lit Up", ClubStyles.DRUM_AND_BASS, 174, 8, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i9 | i9 | bVImaj7 | bVII | i9 | i9 | bVII | i9",
            'b' to "iv7 | bVII | bIII | v7 | bVI | bVII | v7 | i",
            'd' to "bVImaj7 | i9 | bIII | bVII | bVImaj7 | i9 | bVII | i9",
        ),
        tunes = mapOf(
            "tema" to CITY,
            "tema2" to CITY.vary(2 to "f#5:6 d#5:4 b4:2 d#5:4", 6 to "f#5:4 b5:4 d#6:8", 8 to "b4:4 a#4:4 g#4:8"),
            "túnel" to TUNNEL,
            "túnel2" to TUNNEL.vary(2 to "c#5:3 a#4:3 f#4:2 c#5:8", 6 to "a#5:3 f#5:3 a#5:2 c#6:8", 7 to "a#5:3 f#5:3 d#5:2 a#4:4 c#5:4",
                8 to "b4:4 a#4:4 g#4:8"),
            "gancho" to CITY_DROP,
            "gancho2" to CITY_DROP.vary(2 to "d#5:6 g#5:4 d#5:6", 6 to "d#5:4 g#5:4 d#6:8", 7 to "c#6:6 a#5:2 f#5:4 c#5:4",
                8 to "d#5:4 a#4:4 g#4:8"),
            "gancho3" to CITY_DROP.vary(8 to "d#5:4 f#5:4 d#5:8"),
            "volta" to CITY_DROP.vary(
                1 to "b4:2 b4:2 b4:2 e5:2 e5:2 d#5:2 b4:2 d#5:2", 2 to "d#5:2 g#5:2 d#5:2 g#5:6 f#5:2 d#5:2",
                3 to "f#5:2 f#5:2 f#5:2 b5:2 b5:2 a#5:2 f#5:2 d#5:2", 4 to "a#5:2 f#5:2 c#5:2 f#5:2 a#5:2 c#6:2 a#5:4",
                6 to "d#5:2 g#5:2 d#5:2 g#5:4 b5:4 g#5:2", 7 to "a#5:2 a#5:2 a#5:2 f#5:2 c#5:4 f#5:4",
                8 to "d#5:4 g#5:4 b5:8",
            ),
            "volta2" to CITY_DROP.vary(
                1 to "b4:2 b4:2 b4:2 e5:2 e5:2 d#5:2 b4:2 d#5:2", 2 to "g#5:2 b5:2 g#5:2 d#5:6 g#5:2 b5:2",
                3 to "f#5:2 f#5:2 f#5:2 b5:2 b5:2 a#5:2 f#5:2 d#5:2", 4 to "a#5:2 c#6:2 a#5:2 f#5:6 a#5:4",
                6 to "d#5:2 g#5:2 b5:2 d#6:6 b5:4", 7 to "c#6:2 c#6:2 a#5:2 f#5:2 c#5:4 f#5:4",
                8 to "d#5:4 a#4:4 g#4:8",
            ),
            "fim" to "d#5:6 r:2 b4:2 c#5:2 d#5:4 | f#5:6 d#5:10 | c#5:6 a#4:6 r:4 | g#4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 a
            D/C 32 d: gancho gancho3 gancho2 gancho
            K 16 b: _ _ túnel
            U 8 b
            D/C 16 d: volta volta2
            D/B 16 b: túnel túnel2
            O 12 a: _ _ fim
        """,
        // A introdução já é rala: sem subir um pouco, os primeiros segundos ficam longe demais do drop.
        levels = mapOf(SectionKind.INTRO to Level(1f)),
        layers = with(ClubStyles.DRUM_AND_BASS) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.ARPEGGIO, "pluck", "..11 1111 11 ..11..22 2222 11 11.. 2222 11.", "0-1-2-3-1-2-0-2-",
                    "0---2---3-2-1---|0---3---2-3-1---"),
                use(Role.BASS, "bass-reese", ".... ..33 .. 11112222 .... .. 2222 1122 333"),
                use(Role.SUB, "sub", "...1 1111 .. 11111111 .... .. 1111 1111 111", sound = { it.copy(gainDb = it.gainDb + 2) }),
                use(Role.DRUMS, Kit.BREAKS.id, "lllm mmmm ## mmmmmmmm .... ## xxxx xxxx mll"),
                perc(Kit.TR909, ".... .... .. ....mmmm .... .. mmmm mmmm ...", Drum.RIDE to "x...x...x...x...",
                    Drum.SHAKER to "o.xoo.xoo.xoo.xo", gain = -13f, pan = 0.3f),
                use(Role.PAD, "pad-air", "1111 11.. 11 1111.... 1111 11 ..11 1111 111"),
                riff("fm-keys", ".... .... .. ........ .... .. ..11 ..22 ...",
                    "r:6 d#5+f#5+b5:4 r:6 | r:16 | r:6 d#5+f#5+b5:4 r:6 | r:16 | r:6 d#5+f#5+b5:4 r:6 | r:16 | " +
                        "r:6 a#4+c#5+f#5:4 r:6 | r:16",
                    "r:6 g#4+b4+e5:4 r:6 | r:16 | r:6 b4+d#5+f#5:4 r:6 | r:16 | r:6 g#4+b4+e5:4 r:6 | r:16 | " +
                        "r:6 a#4+d#5+f#5:4 r:6 | r:16", gain = -9f, reverb = 0.4f,
                    delay = 0.35f, pan = -0.25f),
                double("supersaw", ".... .... .. ........ .... .. 1111 ..11 ...", semitones = 0, gain = -6f),
                riff("synth-choir", ".... .... .. ........ ..11 .1 .... 1111 ...", "g#5:16 | f#5:16 | f#5:16 | f#5:12 r:4", gain = -12f,
                    reverb = 0.6f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep", gain = -10f)
        },
        bass = listOf("R---------R-----|R---------R---a-", "R-----..r-R---5-|R---------R-----", "R---------------"),
        factPt = "O drum and bass saiu do jungle em meados dos anos 90 e corre entre 165 e 185 batidas por minuto.",
        factEn = "Drum and bass grew out of jungle in the mid-1990s and runs at 165 to 185 beats per minute.",
    )

    private const val YARD = "f5:4 ab5:2 bb5:2 f5:4 r:2 eb5:2 | db5:6 bb4:6 r:4 | eb5:4 g5:2 bb5:2 eb5:4 r:2 db5:2 | c5:12 r:4 | " +
        "f5:4 ab5:2 bb5:2 f5:4 r:2 ab5:2 | bb5:6 c6:2 bb5:8 | ab5:6 eb5:2 c5:8 | f5:4 ab5:4 f5:8"
    private const val PORCH = "eb5:2 c5:2 eb5:4 ab5:4 eb5:4 | g5:2 eb5:2 bb4:4 eb5:8 | f5:2 db5:2 f5:4 ab5:4 f5:4 | eb5:4 c5:4 ab4:8 | " +
        "eb5:2 c5:2 eb5:4 ab5:4 c6:4 | bb5:2 g5:2 eb5:4 bb5:8 | ab5:2 f5:2 c5:4 eb5:8 | c5:2 bb4:2 db5:12"

    private const val YARD_DROP = "f5:4 db5:2 bb4:2 f5:4 r:2 ab5:2 | c5:2 eb5:2 ab5:2 eb5:6 r:4 | g5:4 eb5:2 bb4:2 g5:4 r:2 eb5:2 | " +
        "ab5:6 f5:2 c5:8 | f5:4 db5:2 bb4:2 f5:4 r:2 ab5:2 | c5:2 eb5:2 ab5:2 c6:6 r:4 | " +
        "ab5:4 f5:2 eb5:2 c5:4 eb5:4 | f5:4 db5:2 f5:10"

    val JUNGLE = Score(
        18, "ea18-quintal-de-bambu", "Quintal de Bambu", "Bamboo Yard", ClubStyles.JUNGLE, 165, 10, ScaleKind.DORIAN,
        chords = mapOf(
            'a' to "i7 | i7 | IV | v7 | i7 | IV | bVII | i7",
            'b' to "bVII | IV | i7 | v7 | bVII | IV | v7 | i7",
            'd' to "i7 | bVII | IV | v7 | i7 | bVII | v7 | i7",
        ),
        tunes = mapOf(
            "tema" to YARD,
            "tema2" to YARD.vary(6 to "bb5:4 db6:4 eb6:8", 7 to "c6:6 ab5:2 eb5:8", 8 to "f5:4 db5:4 bb4:8"),
            "varanda" to PORCH,
            "varanda2" to PORCH.vary(5 to "eb5:2 c5:2 eb5:4 ab5:4 bb5:4", 6 to "bb5:2 g5:2 bb5:4 eb6:8", 7 to "c6:2 ab5:2 f5:4 eb5:8",
                8 to "f5:4 ab5:4 bb5:8"),
            // A varanda do último drop responde com outra frase; a da pausa já foi ouvida.
            "varanda3" to PORCH.vary(5 to "ab5:4 eb5:4 ab5:4 c6:4", 6 to "bb5:4 g5:2 bb5:2 eb5:8", 7 to "ab5:2 c6:2 ab5:4 f5:8",
                8 to "db5:4 eb5:4 f5:8"),
            "varanda4" to PORCH.vary(5 to "ab5:2 c6:2 eb5:4 ab5:4 bb5:4", 6 to "g5:2 bb5:2 g5:4 eb6:8", 7 to "c6:6 ab5:2 f5:4 c5:4",
                8 to "db5:4 ab4:4 bb4:8"),
            "gancho" to YARD_DROP,
            "gancho2" to YARD_DROP.vary(2 to "c5:2 eb5:2 ab5:2 c5:6 eb5:4", 6 to "c5:2 eb5:2 ab5:2 eb6:6 c6:4", 8 to "db5:4 c5:4 bb4:8"),
            "volta" to YARD_DROP.vary(
                1 to "f5:2 f5:1 f5:1 db5:2 bb4:2 f5:2 db5:2 bb4:2 ab5:2", 2 to "c5:1 eb5:1 ab5:1 eb5:1 c5:2 eb5:4 ab5:2 eb5:2 c5:2",
                3 to "g5:2 g5:1 g5:1 eb5:2 bb4:2 g5:2 eb5:2 bb4:2 bb5:2", 4 to "ab5:4 f5:2 ab5:2 c5:6 eb5:2",
                6 to "c5:1 eb5:1 ab5:1 eb5:1 ab5:2 c6:4 ab5:2 eb5:2 c5:2", 7 to "ab5:2 f5:2 eb5:2 c5:2 ab4:2 c5:2 eb5:4",
                8 to "db5:4 bb4:4 f5:8",
            ),
            "volta2" to YARD_DROP.vary(
                1 to "f5:2 f5:1 f5:1 db5:2 bb4:2 f5:2 db5:2 bb4:2 ab5:2", 2 to "c5:1 eb5:1 ab5:1 c6:1 ab5:2 eb5:4 ab5:2 c6:2 ab5:2",
                3 to "bb5:2 bb5:1 bb5:1 g5:2 eb5:2 bb5:2 g5:2 eb5:2 g5:2", 4 to "ab5:4 c6:2 ab5:2 f5:6 eb5:2",
                6 to "c5:1 eb5:1 ab5:1 c6:1 ab5:2 eb6:4 c6:2 ab5:2 eb5:2", 7 to "ab5:2 f5:2 eb5:2 c5:2 ab4:2 c5:2 eb5:4",
                8 to "db5:2 eb5:2 f5:4 bb5:8",
            ),
            "fim" to "f5:4 ab5:2 bb5:2 f5:4 r:2 eb5:2 | g5:6 eb5:6 r:4 | eb5:6 c5:6 r:4 | bb4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/C 24 d: gancho gancho2 gancho
            K 16 b: varanda
            U 8 a
            D/C 16 d: volta volta2
            D/B 16 b: varanda3 varanda4
            O 12 a: _ _ fim
        """,
        layers = with(ClubStyles.JUNGLE) {
            listOf(
                use(Role.MELODY, "synth-flute"),
                use(Role.HARMONY, "house-organ", "..11 1111 . 111122 11.. .. 2222 3333 11.", "....x.......x...", "....x..x....x...",
                    "..x.x.....x.x..x"),
                use(Role.BASS, "bass-round", ".... ..33 . 111122 .... .. 1122 2211 333"),
                use(Role.DRUMS, Kit.BREAKS.id, "llmm mmmm # mmmmmm .... ## xxxx xxxx mll"),
                perc(Kit.TR808, ".... ..mm . ....mm .... .. mmmm mmmm ...", Drum.CONGA_OPEN to "...x..x....x..x.",
                    Drum.CLAVES to "x.....x.....x...", gain = -11f, pan = -0.35f),
                use(Role.PAD, "pad-warm", "1111 ..11 1 ...... 1111 11 11.. 1111 111"),
                riff("fx-siren", ".... .... . 1..... ...1 .. 1... 1... ...", "bb5:4 r:4 bb5:4 r:4 | r:16 | r:16 | r:16", gain = -15f,
                    delay = 0.6f, reverb = 0.4f),
                double("steel-pan", ".... .... . ...... .... .. 1111 ..11 ...", semitones = 0, gain = -5f),
                use(Role.COUNTER, "synth-strings", ".... .... . ...... .... .. ..11 ..11 ..."),
                riff("bell", ".... ..11 . ..11.. ..11 .. 11.. .... ...", "r:12 db6:2 f6:2 | r:16 | r:12 bb5:2 eb6:2 | r:16", gain = -12f,
                    delay = 0.5f, pan = 0.35f),
            ) + fx("fx-riser", "fx-sweep", gain = -10f)
        },
        bass = listOf(
            "R-----..r-R-..5-|R-r-..5---R--r--|R-----R-..8-R---|R--R--..8-.R--5-",
                "R---..8-..R-....|R-r-....R-5-....|R-....R-..8-R-..|R--r--5-...R----",
            "R-----..r-R-....|R-r-......R-----",
        ),
        factPt = "O jungle nasceu nas raves britânicas, somando baterias picotadas ao grave dos sound systems jamaicanos.",
        factEn = "Jungle was born at British raves, joining chopped-up breaks to the bass of Jamaican sound systems.",
    )

    private const val ARCADE = "c4:1 r:1 eb4:2 f4:2 r:1 g4:1 r:2 f4:2 eb4:2 c4:2 | bb3:2 c4:6 r:8 | " +
        "f4:1 r:1 a4:2 c5:2 r:1 a4:1 r:2 g4:2 f4:2 eb4:2 | " +
        "d4:6 f4:2 bb4:6 r:2 | c4:1 r:1 eb4:2 f4:2 r:1 g4:1 r:2 f4:2 eb4:2 c4:2 | eb4:1 r:1 g4:2 bb4:2 r:1 c5:1 r:2 eb5:4 c5:2 | " +
        "d5:3 bb4:3 f4:2 bb4:4 g4:4 | eb4:3 d4:3 g4:8 r:2"

    private const val ARCADE_DROP = "c5:1 r:1 bb4:2 g4:2 r:1 eb4:1 r:2 f4:2 g4:2 bb4:2 | c5:2 a4:2 f4:4 c5:4 r:4 | " +
        "c5:1 r:1 bb4:2 g4:2 r:1 eb4:1 r:2 g4:2 c5:2 eb5:2 | d5:4 bb4:2 f5:6 r:4 | " +
        "c5:1 r:1 bb4:2 g4:2 r:1 eb4:1 r:2 f4:2 g4:2 bb4:2 | c5:2 f5:2 a5:6 g5:2 f5:4 | " +
        "g5:3 d5:3 bb4:2 f5:4 d5:4 | eb5:3 d5:3 g4:6 bb4:2 r:2"

    val BREAKBEAT = Score(
        19, "ea19-ficha-dourada", "Ficha Dourada", "Golden Token", ClubStyles.BREAKBEAT, 132, 0, ScaleKind.DORIAN,
        chords = mapOf(
            'a' to "i | i | IV | bVII | i | i | bVII | i",
            'b' to "IV | IV | v7 | v7 | IV | IV | bVII | i",
            'd' to "i | IV | i | bVII | i | IV | v7 | i",
        ),
        tunes = mapOf(
            "tema" to ARCADE,
            "tema2" to ARCADE.vary(2 to "bb3:2 c4:4 r:4 g3:2 bb3:2 c4:2", 6 to "eb4:1 r:1 g4:2 bb4:2 r:1 c5:1 r:2 g5:4 eb5:2",
                8 to "eb4:3 d4:3 c4:8 r:2"),
            "bônus" to "a4:8 f4:4 c5:4 | a4:12 g4:4 | bb4:8 g4:4 d5:4 | f4:12 r:4 | a4:8 c5:4 f5:4 | a5:8 f5:8 | " +
                "f5:8 d5:4 bb4:4 | c5:12 r:4",
            "gancho" to ARCADE_DROP,
            "gancho2" to ARCADE_DROP.vary(2 to "c5:2 a4:2 c5:4 f5:4 r:4", 4 to "d5:4 f5:2 d5:6 bb4:4", 6 to "c5:2 f5:2 c6:6 a5:2 f5:4",
                8 to "eb5:3 d5:3 c5:8 r:2"),
            "volta" to ARCADE_DROP.vary(
                1 to "c5:1 c5:1 bb4:2 g4:1 g4:1 r:1 eb4:1 eb4:1 g4:1 f4:2 g4:2 bb4:2",
                2 to "c5:1 a4:1 f4:1 a4:1 c5:2 f5:4 c5:2 a4:2 c5:2",
                3 to "c5:1 c5:1 bb4:2 g4:1 g4:1 r:1 eb4:1 eb4:1 g4:1 g4:2 c5:2 eb5:2", 4 to "d5:2 bb4:2 d5:2 f5:6 d5:2 bb4:2",
                7 to "g5:1 g5:1 d5:2 bb4:2 d5:2 f5:4 d5:4",
            ),
            "volta2" to ARCADE_DROP.vary(
                1 to "c5:1 c5:1 bb4:2 g4:1 g4:1 r:1 eb4:1 eb4:1 g4:1 f4:2 g4:2 bb4:2",
                2 to "f5:1 c5:1 a4:1 c5:1 f5:2 a5:4 f5:2 c5:2 a4:2",
                3 to "eb5:1 eb5:1 c5:2 g4:1 g4:1 r:1 eb4:1 eb4:1 g4:1 g4:2 c5:2 eb5:2", 4 to "f5:2 d5:2 f5:2 bb5:6 f5:4",
                6 to "c5:2 f5:1 a5:1 c6:6 a5:2 f5:4", 7 to "g5:1 g5:1 d5:2 bb4:2 d5:2 f5:4 d5:4",
                8 to "eb5:1 eb5:1 d5:2 g4:2 c5:8 r:2",
            ),
            "fim" to "c4:1 r:1 eb4:2 f4:2 r:1 g4:1 r:2 f4:2 eb4:2 c4:2 | bb3:2 c4:6 r:8 | f4:4 d4:4 bb3:4 r:4 | c4:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 8 b
            D/C 16 d: gancho gancho2
            K 8 b: bônus
            U 8 b
            D/B 8 b: bônus
            D/C 24 d: volta volta2 volta
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.BREAKBEAT) {
            listOf(
                use(Role.MELODY, "square"),
                use(Role.HARMONY, "house-organ", ".. ..11 .1 1111 .. 11 33 ..2233 1.", "x..x..x.....x...",
                    "..x..x....x..x..|..x..x....x.x.x.", "x-.x..x-..x.x-..|x-.x..x-..x-x-x."),
                use(Role.BASS, "bass-acid", ".1 1111 .. 2222 .. .. 33 222233 11"),
                use(Role.SUB, "sub", ".. 1111 .. 1111 .. .. 11 111111 11"),
                use(Role.DRUMS, Kit.BREAKS.id, "lm mmmm ## mmmm .. ## xx xxxxxx ml"),
                perc(Kit.TR808, ".. ..mm .. ..mm .. .. mm ..mmmm m.", Drum.COWBELL to "x..x..x...x..x..",
                    Drum.CONGA_LOW to "......x......x..", gain = -12f, pan = 0.4f),
                use(Role.PAD, "synth-strings", "1. .... 11 .... 11 11 11 ....11 1."),
                riff("synth-brass", ".. .... .. ..11 .. .. .. 11..11 ..",
                    "r:14 c5+eb5:2 | r:6 a4+f5:1 r:9 | r:14 c5+eb5:2 | r:6 bb4+f5:1 r:9 | r:14 c5+eb5:2 | " +
                        "r:6 a4+f5:1 r:9 | r:14 bb4+d5:2 | r:6 c5+eb5:1 r:9", gain = -8f, pan = -0.3f),
                riff("chip-lead", ".. .... .. .... .. .1 .. ..1111 ..",
                    "c6:1 g5:1 eb5:1 c5:1 r:12 | r:16 | r:12 c6:1 g5:1 eb5:1 c5:1 | r:12 bb5:1 f5:1 d5:1 bb4:1 | " +
                        "c6:1 g5:1 eb5:1 c5:1 r:12 | r:16 | r:12 d6:1 bb5:1 g5:1 d5:1 | r:16", gain = -8f, delay = 0.4f,
                    pan = 0.3f),
            ) + fx("fx-riser", "fx-impact", "fx-sweep")
        },
        bass = listOf("R.R...8...R...5.|R..R....R.R..8a.", "R-....R...R.8.R.|R-.R......R..5a.", "R.8...R...R...8.|R..R....8.R..R5."),
        factPt = "Boa parte das batidas quebradas vem de um solo de bateria de 7 segundos gravado em 1969: o Amen break.",
        factEn = "Much of breakbeat goes back to one 7-second drum break recorded in 1969: the Amen break.",
    )

    private const val TINT = "r:2 f#5:1 r:1 f#5:2 a5:1 r:3 f#5:2 e5:2 d5:2 | r:2 b4:1 r:1 d5:2 e5:6 r:4 | " +
        "r:2 d5:1 r:1 d5:2 f#5:1 r:3 d5:2 c#5:2 b4:2 | " +
        "r:2 a4:2 c#5:2 e5:8 r:2 | r:2 f#5:1 r:1 f#5:2 a5:1 r:3 f#5:2 e5:2 d5:2 | r:2 b5:1 r:1 a5:2 g5:6 e5:4 | " +
        "r:2 c#5:1 r:1 e5:2 f#5:1 r:3 e5:2 c#5:2 a4:2 | r:2 b4:2 d5:2 f#5:8 r:2"
    private const val SMOKED = "f#5:6 d5:10 | e5:6 c#5:10 | d5:6 b4:6 g4:4 | a4:12 r:4 | f#5:6 d5:6 f#5:4 | a5:6 c#6:10 | " +
        "a5:6 e5:6 c#5:4 | d5:4 e5:4 f#5:8"

    private const val TINT_DROP = "r:2 f#5:1 r:1 f#5:2 d5:1 r:3 e5:2 f#5:2 a5:2 | r:2 b5:1 r:1 a5:2 g5:1 r:3 d5:6 | " +
        "r:2 g5:1 r:1 g5:2 e5:1 r:3 f#5:2 g5:2 b5:2 | r:2 a5:2 f#5:2 c#5:8 r:2 | " +
        "r:2 f#5:1 r:1 f#5:2 d5:1 r:3 e5:2 f#5:2 a5:2 | r:2 b5:1 r:1 b5:2 d6:6 b5:4 | " +
        "r:2 c#6:1 r:1 a5:2 f#5:1 r:3 e5:2 c#5:2 a4:2 | r:2 d5:2 e5:2 f#5:8 r:2"

    val UK_GARAGE = Score(
        20, "ea20-vidro-fume", "Vidro Fumê", "Tinted Glass", ClubStyles.UK_GARAGE, 132, 11, ScaleKind.NATURAL_MINOR,
        chords = mapOf(
            'a' to "i9 | iv9 | bVImaj7 | v7 | i9 | iv9 | v7 | i9",
            'b' to "bVImaj7 | v7 | iv9 | v7 | bVImaj7 | v7 | bVII | i9",
            'd' to "i9 | bVImaj7 | iv9 | v7 | i9 | bVImaj7 | v7 | i9",
            // O último acorde fica sem a nona: parada por um compasso inteiro, ela bate na terça.
            'f' to "i9 | iv9 | bVImaj7 | v7 | i9 | iv9 | v7 | i",
        ),
        tunes = mapOf(
            "tema" to TINT,
            "tema2" to TINT.vary(6 to "r:2 f#5:1 r:1 a5:2 d6:6 b5:4", 7 to "r:2 a5:1 r:1 f#5:2 e5:1 r:3 c#5:2 e5:2 c#5:2",
                8 to "r:2 c#5:2 a4:2 b4:8 r:2"),
            "fumaça" to SMOKED,
            "fumaça2" to SMOKED.vary(2 to "e5:6 a5:6 e5:4", 6 to "a5:6 c#6:6 e6:4", 7 to "c#6:6 a5:6 e5:4",
                8 to "f#5:6 c#5:2 d5:8"),
            // Depois do último refrão a fumaça volta com outra segunda metade, para o fim não copiar a pausa.
            "fumaça3" to SMOKED.vary(5 to "g5:6 b5:6 g5:4", 6 to "c#5:4 e5:4 a5:8", 7 to "a5:6 c#6:6 e5:4", 8 to "f#5:12 r:4"),
            "fumaça4" to SMOKED.vary(2 to "e5:6 a5:6 e5:4", 5 to "g5:6 d6:6 b5:4", 6 to "a5:6 c#6:2 e6:8", 7 to "c#6:4 a5:4 e5:8",
                8 to "f#5:4 e5:4 b4:8"),
            "gancho" to TINT_DROP,
            "gancho2" to TINT_DROP.vary(
                2 to "r:2 b5:1 r:1 d5:2 g5:1 r:3 b5:6", 4 to "r:2 a5:2 f#5:2 e5:8 r:2", 6 to "r:2 b5:1 r:1 d6:2 f#6:6 d6:4",
                8 to "r:2 d5:2 c#5:2 b4:8 r:2",
            ),
            "volta" to TINT_DROP.vary(
                1 to "f#5:1 r:1 f#5:1 r:1 f#5:2 d5:1 r:1 d5:1 r:1 e5:2 f#5:2 a5:2",
                2 to "g5:1 r:1 b5:1 r:1 a5:2 g5:1 r:1 b4:1 r:1 d5:4 g5:2",
                3 to "g5:1 r:1 g5:1 r:1 g5:2 e5:1 r:1 e5:1 r:1 f#5:2 g5:2 b5:2", 4 to "a5:1 r:1 a5:2 f#5:2 c#5:6 e5:2 c#5:2",
                7 to "c#6:1 r:1 c#6:1 r:1 a5:2 f#5:1 r:1 f#5:1 r:1 e5:2 c#5:2 e5:2",
                8 to "r:2 a5:2 f#5:2 d5:8 r:2",
            ),
            "volta2" to TINT_DROP.vary(
                1 to "f#5:1 r:1 f#5:1 r:1 f#5:2 d5:1 r:1 d5:1 r:1 e5:2 f#5:2 a5:2",
                2 to "b5:1 r:1 d6:1 r:1 b5:2 g5:1 r:1 d5:1 r:1 g5:4 b5:2",
                3 to "b5:1 r:1 b5:1 r:1 b5:2 g5:1 r:1 e5:1 r:1 f#5:2 g5:2 b5:2", 4 to "c#6:1 r:1 c#6:2 a5:2 f#5:6 a5:2 e5:2",
                6 to "b5:1 r:1 b5:1 r:1 d6:2 f#6:6 e6:2 b5:2", 7 to "c#6:1 r:1 c#6:1 r:1 a5:2 f#5:1 r:1 f#5:1 r:1 e5:2 c#5:2 e5:2",
                8 to "r:2 f#5:2 a5:2 b5:8 r:2",
            ),
            "fim" to "r:2 f#5:1 r:1 f#5:2 a5:1 r:3 f#5:2 e5:2 d5:2 | r:2 b4:1 r:1 d5:2 e5:6 r:4 | r:2 a4:2 c#5:2 e5:6 r:4 | b4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 4 a
            D/C 16 d: gancho gancho2
            B 8 b: fumaça
            K 8 b: fumaça2
            U 4 a
            D/C 16 d: volta volta2
            D/B 16 b: fumaça3 fumaça4
            O 8 f: _ fim
        """,
        layers = with(ClubStyles.UK_GARAGE) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.HARMONY, "house-organ", "..11 1111 . 1122 33 .1 . 44.. 4433 11", "..x..x....x..x..|..x..x....x...x.",
                    "x..x...x..x.....|x..x...x..x..x..", "x-----x-..x-----",
                    "x..x.x.x..x..x..|x..x.x.x..x.x..x"),
                // O baixo responde à melodia: fala quando ela respira.
                use(Role.BASS, "bass-round", "...1 1111 . 2222 11 .. . 2222 3322 11"),
                use(Role.SUB, "sub", ".... 1111 . 1111 11 .. . 1111 1111 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm # mmmm mm .. # xxxx xxxx ml"),
                perc(Kit.TR808, ".... ..mm . ..mm .. .. . mmmm ..mm m.", Drum.RIM to "...x..x..x....x.|.x....x..x..x...",
                    Drum.WOODBLOCK to "......x.......x.", gain = -11f, pan = 0.35f),
                use(Role.PAD, "pad-air", "11.. .... 1 .... 11 11 1 ..11 1111 11"),
                riff("synth-choir", ".... .... . ..11 .. .. . ..11 ..22 ..",
                    "r:16 | r:12 g5:1 r:1 b5:1 r:1 | r:16 | r:12 e5:1 r:1 c#5:2",
                    "r:16 | r:12 e5:1 r:1 c#5:2 | r:16 | r:12 e5:1 r:1 c#5:2 | r:16 | r:12 a5:1 r:1 e5:2 | r:16 | " +
                        "r:12 d5:1 r:1 f#5:2", gain = -8f, pan = -0.3f, delay = 0.35f),
                double("fm-keys", ".... .... . .... .. .. . 1111 ..11 ..", semitones = 0, gain = -4f),
                riff("bell", "..11 .... . .... .1 2. . ..33 22.. ..", "f#6:2 r:14 | r:6 d6:2 r:8 | r:16 | c#6:2 r:14",
                    "f#6:2 r:14 | r:6 c#6:2 r:8 | r:16 | e6:2 r:14",
                    "r:14 d6:1 f#6:1 | r:16 | r:14 g6:1 b5:1 | r:16", gain = -10f,
                    delay = 0.5f, pan = 0.4f),
            ) + fx("fx-sweep", "fx-impact", gain = -10f)
        },
        bass = listOf("R..R..8...R..8..|R..8......R.R.7.", "R..8..R...R...5.|R......R..R..3a.", "R-....8...R-..5.|R......8..R-..7."),
        factPt = "O UK garage acelerou o garage americano para perto de 130 batidas por minuto e atrasou de leve os contratempos.",
        factEn = "UK garage sped American garage up to about 130 beats per minute and nudged the off-beats late.",
    )

    private const val GIANT = "c5:6 f5:2 ab5:4 g5:4 | f5:6 c5:6 r:4 | db5:6 f5:2 ab5:4 f5:4 | g5:6 e5:2 c5:8 | c5:6 f5:2 ab5:4 g5:4 | " +
        "f5:6 ab5:2 c6:8 | " +
        "g5:6 bb5:2 e5:8 | f5:12 r:4"
    private const val STEPS = "f4:2 r:7 ab4:3 g4:2 e4:2 | f4:4 r:12 | gb4:2 r:7 bb4:3 ab4:2 gb4:2 | g4:2 r:5 e4:2 c5:7 | " +
        "f4:2 r:7 ab4:3 g4:2 e4:2 | " +
        "f4:2 r:6 c5:4 f5:4 | e5:6 c5:2 g4:8 | ab4:4 g4:2 r:2 c5:6 r:2"

    val DUBSTEP = Score(
        21, "ea21-gigante-adormecido", "Gigante Adormecido", "Sleeping Giant", ClubStyles.DUBSTEP, 140, 5, ScaleKind.HARMONIC_MINOR,
        chords = mapOf(
            'a' to "i | i | bVI | V | i | i | V | i",
            'b' to "i | i | bII | V | i | i | V | i",
        ),
        tunes = mapOf(
            "tema" to GIANT,
            "tema2" to GIANT.vary(2 to "f5:6 ab5:2 c5:8", 6 to "f5:4 c6:4 f6:8", 8 to "f5:4 g5:4 ab5:8"),
            "passos" to STEPS,
            "passos2" to STEPS.vary(2 to "f4:2 r:6 c4:2 r:2 ab4:2 r:2", 6 to "f4:2 r:6 c5:4 ab5:4", 7 to "g5:6 e5:2 c5:8",
                8 to "ab4:4 g4:4 f4:8"),
            "volta" to STEPS.vary(
                1 to "f4:2 r:2 f5:1 c5:1 r:3 ab4:3 g4:2 e4:2", 2 to "f4:2 r:4 c5:2 ab4:4 f4:4",
                3 to "gb4:2 r:2 gb5:1 db5:1 r:3 bb4:3 ab4:2 gb4:2", 4 to "g4:2 g4:2 e4:4 c5:6 g4:2",
                5 to "f4:2 r:2 f5:1 c5:1 r:3 ab4:3 g4:2 e4:2", 6 to "f4:2 r:4 c5:2 f5:4 ab5:4", 7 to "g5:6 e5:2 c5:4 g4:4",
            ),
            "volta2" to STEPS.vary(
                1 to "f4:2 r:2 f5:1 c5:1 r:1 c5:1 ab4:1 ab4:3 g4:2 e4:2", 2 to "f4:2 r:2 f4:2 c5:2 f5:4 c5:4",
                3 to "gb4:2 r:2 gb5:1 db5:1 r:1 db5:1 bb4:1 bb4:3 ab4:2 gb4:2", 4 to "g4:2 g4:2 e4:4 c5:6 g4:2",
                5 to "f4:2 r:2 f5:1 c5:1 r:3 ab4:3 g4:2 e4:2", 6 to "f4:2 r:2 c5:2 f5:2 ab5:4 c6:4", 7 to "g5:6 e5:2 c5:4 g4:4",
                8 to "ab4:2 r:2 g4:2 e4:2 f4:8",
            ),
            "fim" to "c5:6 f5:2 ab5:4 g5:4 | f5:6 c5:6 r:4 | e5:6 c5:6 r:4 | f5:16",
        ),
        form = """
            I 8 a
            A 16 a: tema tema2
            U 8 a
            D/B 16 b: passos passos2
            K 16 a: tema tema2
            U 8 a
            D/B 16 b: volta volta2
            D/A 8 a: tema2
            D/B 8 b: volta2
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
                riff("bass-growl", ".. .... .. ..11 .... .. ..22 ..11 ..",
                    "r:16 | r:8 f3:1 r:1 f3:1 ab3:1 r:4 | r:16 | r:10 g3:1 e3:1 g3:2 c4:2",
                    "r:8 f3:2 r:1 f3:1 ab3:2 r:2 | r:16 | r:8 gb3:2 r:1 gb3:1 bb3:2 r:2 | r:16 | " +
                        "r:8 f3:2 r:1 f3:1 ab3:2 r:2 | r:16 | r:8 g3:2 r:1 g3:1 c4:2 r:2 | r:16", gain = -5f, drive = 0.5f, pan = 0f,
                    reverb = 0.08f, delay = 0f),
                double("lead-hoover", ".. .... .. .... .... .. 1111 ..11 ..", semitones = 0, gain = -5f),
                use(Role.SUB, "sub", ".. ..11 .. 1111 .... .. 1111 1111 11", sound = { it.copy(gainDb = it.gainDb + 2) }),
                use(Role.DRUMS, Kit.TRAP.id, "ll mmmm ## mmmm .... ## xxxx xxxx ml"),
                perc(Kit.TR909, ".. .... .. ..mm .... .. ..mm mmmm ..", Drum.HAT_CLOSED to "o.ooo.oxo.ooo.xo",
                    Drum.TOM_LOW to "...........x..x.|................", gain = -10f, pan = 0.25f),
                use(Role.ARPEGGIO, "glass", "11 1111 22 .... 1111 22 .... 2222 1.", "0---2---1---3---",
                    "0-..2-..3-..1-..|0-..2-..3-..2-1-"),
                use(Role.PAD, "synth-choir", "11 ..11 11 .... 1111 11 ..11 .... 11"),
                use(Role.HARMONY, "synth-brass", ".. .... .. .... .... .. ..22 22.. ..", "x-..........x-..|......x-........",
                    "......x-..x-....|x-..........x-.."),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        bass = listOf("R-------R-----R-|R-----R-R---5---", "R-----------R-R-|R-----R-8---R-a-", "R---------------|R-----R---------"),
        factPt = "O dubstep nasceu no sul de Londres no começo dos anos 2000, em noites para poucos e com muito grave.",
        factEn = "Dubstep was born in South London in the early 2000s, at small nights with enormous bass.",
    )

    private const val CROWN = "e4:3 g4:3 b4:4 c5:2 b4:4 | g4:3 f#4:3 e4:6 r:4 | e4:3 g4:3 c5:4 d5:2 c5:4 | f#4:6 a4:2 b4:8 | " +
        "e4:3 g4:3 b4:4 c5:2 b4:4 | g4:3 b4:3 e5:6 d5:4 | b4:3 f#4:3 d#4:4 f#4:2 a4:4 | g4:3 f#4:3 b4:8 r:2"

    private const val CROWN_DROP = "b5:3 g5:3 e5:4 d#5:2 e5:4 | e5:2 r:1 e5:1 r:2 g5:2 c5:4 r:4 | b5:3 g5:3 e5:4 f#5:2 g5:4 | " +
        "f#5:3 d#5:3 b4:8 r:2 | b5:3 g5:3 e5:4 d#5:2 e5:4 | a5:2 r:1 a5:1 r:2 c6:6 a5:4 | " +
        "b5:3 f#5:3 d#5:4 f#5:2 a5:4 | g5:3 f#5:3 b4:6 d#5:2 f#5:2"

    val TRAP = Score(
        22, "ea22-coroa-de-papel", "Coroa de Papel", "Paper Crown", ClubStyles.TRAP, 145, 4, ScaleKind.HARMONIC_MINOR,
        chords = mapOf(
            'a' to "i | i | bVI | V | i | i | V | i",
            'b' to "iv | iv | i | V | bVI | iv | V | i",
            'd' to "i | bVI | i | V | i | iv | V | i",
        ),
        tunes = mapOf(
            "tema" to CROWN,
            "tema2" to CROWN.vary(2 to "g4:3 f#4:3 e4:4 r:2 b3:2 e4:2", 6 to "g4:3 b4:3 g5:6 f#5:4",
                7 to "d#5:3 b4:3 f#4:4 a4:2 f#4:4", 8 to "g4:3 f#4:3 e4:8 r:2"),
            "recorte" to "c5:2 a4:2 c5:2 e5:2 c5:4 a4:4 | c5:2 d5:2 e5:4 a4:8 | b4:2 g4:2 b4:2 e5:2 b4:4 g4:4 | f#4:4 a4:4 b4:8 | " +
                "c5:2 g4:2 c5:2 e5:2 g5:4 e5:4 | a5:4 g5:2 e5:2 c5:8 | b4:2 d#5:2 f#5:4 d#5:4 b4:4 | g4:4 b4:4 e5:8",
            "gancho" to CROWN_DROP,
            "gancho2" to CROWN_DROP.vary(
                2 to "e5:2 r:1 g5:1 r:2 e5:2 c5:4 r:4", 4 to "f#5:3 d#5:3 f#5:8 r:2", 6 to "a5:2 r:1 c6:1 r:2 e6:6 c6:4",
                8 to "g5:3 f#5:3 e5:8 r:2",
            ),
            "volta" to CROWN_DROP.vary(
                1 to "b5:1 b5:1 b5:1 g5:3 e5:2 e5:2 d#5:2 e5:4", 2 to "e5:1 e5:1 r:1 e5:1 r:2 g5:2 c5:4 e5:2 g5:2",
                3 to "b5:1 b5:1 b5:1 g5:3 e5:2 e5:2 f#5:2 g5:4", 4 to "f#5:3 d#5:3 b4:6 d#5:2 f#5:2",
                6 to "a5:1 a5:1 r:1 a5:1 r:2 c6:4 a5:2 e5:2 a5:2", 7 to "b5:1 b5:1 b5:1 f#5:3 d#5:4 f#5:2 a5:4",
            ),
            "volta2" to CROWN_DROP.vary(
                1 to "b5:1 b5:1 b5:1 g5:3 e5:2 e5:2 d#5:2 e5:4", 2 to "g5:1 g5:1 r:1 g5:1 r:2 c6:2 g5:4 e5:2 g5:2",
                3 to "b5:1 b5:1 b5:1 g5:3 e5:2 e5:2 f#5:2 g5:4", 4 to "f#5:3 d#5:3 b4:6 d#5:2 f#5:2",
                6 to "a5:1 a5:1 r:1 c6:1 r:2 e6:6 c6:2 a5:2", 7 to "b5:1 b5:1 b5:1 f#5:3 d#5:4 f#5:2 a5:4",
                8 to "g5:1 g5:1 g5:1 f#5:3 e5:8 r:2",
            ),
            "fim" to "e4:3 g4:3 b4:4 c5:2 b4:4 | g4:3 f#4:3 e4:6 r:4 | f#4:4 d#4:4 f#4:4 r:4 | e4:16",
        ),
        form = """
            I 8 a
            K 8 b: recorte
            U 8 a
            D/C 16 d: gancho gancho2
            K 8 b: recorte
            C/A 8 a: tema
            U 8 a
            D/C 16 d: volta volta2
            D/B 8 b: recorte
            D/A 8 a: tema2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.TRAP) {
            listOf(
                use(Role.MELODY, "lead-hoover"),
                use(Role.ARPEGGIO, "string-pluck", "11 11 22 .... 11 22 22 .... 2222 1.", "0-2-3-2-1-2-3-1-", "0.1.2.0.1.2.3.2."),
                use(Role.BASS, "bass-808", ".. .. .. 1122 .. .. .. 1122 3322 11"),
                riff("bass-pluck", ".. .. .. ..11 .. .. .. ..11 ..22 ..",
                    "r:14 e3:1 r:1 | r:10 g3:1 r:1 e3:1 r:3 | r:14 e3:1 r:1 | r:10 b2:1 r:1 d#3:1 r:3 | r:14 e3:1 r:1 | " +
                        "r:10 c3:1 r:1 e3:1 r:3 | r:14 f#3:1 r:1 | r:10 b2:1 r:1 e3:1 r:3",
                    "r:14 e3:1 r:1 | r:10 g3:1 r:1 e3:1 r:3 | r:14 g3:1 r:1 | r:10 b2:1 r:1 d#3:1 r:3 | r:14 e3:1 r:1 | " +
                        "r:10 g3:1 r:1 e3:1 r:3 | r:14 f#3:1 r:1 | r:10 b2:1 r:1 e3:1 r:3", gain = -8f,
                    drive = 0.3f, pan = 0f, delay = 0f),
                use(Role.DRUMS, Kit.TRAP.id, "ll .. ## mmmm .. tt ## xxxx mmxx ml"),
                double("supersaw", ".. .. .. .... .. .. .. ..11 ..11 ..", semitones = 0, gain = -6f),
                use(Role.HARMONY, "synth-brass", ".. .. .. 1111 .. .. .. 22.. 2222 11", "x-....x-........",
                    "x-..x-....x-....|x-....x-..x-x-.."),
                use(Role.PAD, "synth-choir", "11 11 11 .... 11 .1 11 .... 1111 11"),
                riff("lead-sharp", ".. .. .. .... .. .. .. ..11 ..22 ..",
                    "r:12 g5:1 g5:1 b5:1 g5:1 | r:12 g5:1 e5:1 c5:1 e5:1 | r:16 | r:12 d#5:1 f#5:1 d#5:1 b4:1 | " +
                        "r:12 g5:1 g5:1 b5:1 g5:1 | r:12 e5:1 c5:1 a4:1 c5:1 | r:16 | r:16",
                    "r:12 g5:1 g5:1 b5:1 g5:1 | r:16 | r:12 g5:1 e5:1 c5:1 e5:1 | r:12 d#5:1 f#5:1 d#5:1 b4:1 | " +
                        "r:12 g5:1 g5:1 b5:1 g5:1 | r:16 | r:12 f#5:1 d#5:1 b4:1 d#5:1 | r:16", gain = -6f, pan = 0.3f),
                perc(Kit.TR808, ".. .. .. ..mm .. .. .. mmmm ..mm ..", Drum.COWBELL to "x..x..x..x..x...", Drum.CLAP to "........x.....x.",
                    gain = -12f, pan = -0.3f),
            ) + fx("fx-riser", "fx-impact", "fx-siren", gain = -9f)
        },
        bass = listOf("R-----R-------R-|..R---R---R---5-", "R-----R-------8-|..R---R---R---a-", "R-----R-------RR|..R---R---R-5-a-"),
        factPt = "O baixo do trap é o próprio bumbo de uma 808, afinado e com a cauda esticada até virar nota.",
        factEn = "The trap bass is the kick of an 808 itself, tuned and stretched until it becomes a note.",
    )

    private const val COTTON = "e4:2 g4:2 c5:4 r:2 b4:2 g4:4 | g4:2 a4:2 b4:8 r:4 | e4:2 g4:2 c5:4 r:2 d5:2 c5:4 | " +
        "b4:6 g4:2 d4:8 | " +
        "e4:2 g4:2 c5:4 r:2 b4:2 g4:4 | g4:2 b4:2 d5:4 e5:8 | d5:6 b4:2 g4:4 a4:4 | g4:4 e4:4 c4:8"
    private const val CLOUD = "a4:6 c5:10 | b4:6 g4:10 | c5:6 a4:10 | g4:6 d4:8 r:2 | a4:6 c5:10 | d5:6 g5:10 | d5:6 b4:10 | " +
        "c5:12 r:4"

    private const val COTTON_DROP = "e5:2 c5:2 a4:4 r:2 b4:2 c5:4 | c5:2 a4:2 c5:4 e5:2 a5:6 | g5:2 e5:2 c5:4 r:2 d5:2 e5:4 | " +
        "d5:6 b4:2 g5:8 | e5:2 c5:2 a4:4 r:2 b4:2 c5:4 | c5:4 f5:4 a5:4 c6:4 | " +
        "b5:6 g5:2 d5:4 g5:4 | e5:4 d5:4 c5:8"

    val FUTURE_BASS = Score(
        23, "ea23-algodao-doce", "Algodão-Doce", "Cotton Candy", ClubStyles.FUTURE_BASS, 150, 0, ScaleKind.MAJOR,
        chords = mapOf(
            'a' to "IVmaj7 | iii7 | vi7 | V | IVmaj7 | iii7 | V | I",
            'b' to "IVmaj7 | V | vi7 | V | IVmaj7 | V | V | I",
            'd' to "vi7 | IVmaj7 | Imaj7 | V | vi7 | IVmaj7 | V | I",
        ),
        tunes = mapOf(
            "tema" to COTTON,
            "tema2" to COTTON.vary(2 to "g4:2 a4:2 b4:4 d5:4 b4:4", 6 to "g4:2 b4:2 e5:4 g5:8"),
            "nuvem" to CLOUD,
            "nuvem2" to CLOUD.vary(2 to "b4:6 d5:10", 6 to "d5:4 g5:4 b5:8", 7 to "g5:6 d5:10"),
            "gancho" to COTTON_DROP,
            "gancho2" to COTTON_DROP.vary(2 to "c5:2 a4:2 c5:4 f5:2 e5:6", 4 to "b4:4 d5:4 g5:8", 6 to "c5:2 f5:2 a5:4 e6:4 c6:4"),
            "volta" to COTTON_DROP.vary(
                1 to "e5:1 e5:1 c5:2 a4:2 a4:2 c5:1 c5:1 b4:2 c5:2 e5:2", 2 to "c5:1 c5:1 a4:2 c5:2 f5:2 e5:2 e5:2 a5:4",
                3 to "g5:1 g5:1 e5:2 c5:2 c5:2 e5:1 e5:1 d5:2 e5:4", 4 to "d5:2 d5:2 b4:2 d5:2 g5:6 d5:2",
                6 to "c5:1 c5:1 a4:2 c5:2 f5:2 a5:4 c6:4", 7 to "b5:2 b5:2 g5:2 b5:2 d5:4 g5:4",
            ),
            "volta2" to COTTON_DROP.vary(
                1 to "e5:1 e5:1 c5:2 a4:2 a4:2 c5:1 c5:1 b4:2 c5:2 e5:2", 2 to "a5:1 a5:1 f5:2 c5:2 f5:2 a5:2 a5:2 c6:4",
                3 to "g5:1 g5:1 e5:2 c5:2 e5:2 g5:1 g5:1 e5:2 g5:4", 4 to "d5:2 d5:2 b4:2 d5:2 g5:6 b5:2",
                6 to "c5:1 c5:1 f5:2 a5:2 c6:2 e6:4 c6:4", 7 to "b5:2 b5:2 g5:2 b5:2 d5:4 g5:4",
            ),
            "fim" to "e4:2 g4:2 c5:4 r:2 b4:2 g4:4 | g4:2 a4:2 b4:8 r:4 | b4:4 g4:4 d4:4 r:4 | c4:16",
        ),
        form = """
            I 16 a
            A 16 a: tema tema2
            U 8 b
            D/C 16 d: gancho gancho2
            K 16 b: nuvem
            U 8 b
            D/B 16 b: nuvem nuvem2
            D/C 16 d: volta volta2
            O 8 a: _ fim
        """,
        layers = with(ClubStyles.FUTURE_BASS) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.HARMONY, "supersaw", ".... .... .. 1122 .... .. 3333 2222 1.", "X.x.x.X.x.x.X.x.",
                    "X-..x.x.X-..x.x.|X-..x.x.X.x.X.x.", "X-..x.X-..X-x...|X-..x.X-..X-X-x."),
                use(Role.ARPEGGIO, "glass", "1111 1111 22 .... 1111 22 ..11 ..22 1.", "0-1-2-3-2-1-2-3-",
                    "0.12.3.20.12.3.1|0.12.3.20.13.2.3"),
                use(Role.BASS, "bass-reese", ".... ..11 .. 1122 .... .. 1122 1122 11"),
                use(Role.SUB, "sub", ".... 1111 .. 1111 .... .. 1111 1111 11"),
                use(Role.DRUMS, Kit.TRAP.id, "..ll mmmm ## mmmm .... ## mmxx xxxx ml"),
                use(Role.PAD, "pad-warm", "1111 ..11 11 .... 1111 11 1111 ..11 11"),
                riff("synth-choir", ".... .... .. ..11 .... .1 ..11 ..11 ..",
                    "r:4 a4:1 r:1 c5:1 r:1 e5:2 r:6 | r:16 | r:4 e4:1 r:1 g4:1 r:1 c5:2 r:6 | r:12 d5:1 b4:1 g4:2 | " +
                        "r:4 a4:1 r:1 c5:1 r:1 e5:2 r:6 | r:16 | r:4 d4:1 r:1 g4:1 r:1 b4:2 r:6 | r:16", gain = -8f,
                    pan = 0.3f, delay = 0.35f),
                riff("bell", "..11 .... .. .... ..11 .. .... ..11 ..", "c6:2 r:2 g5:2 r:10 | r:16 | e5:2 r:2 c6:2 r:10 | r:16 | " +
                    "c6:2 r:2 g5:2 r:10 | r:16 | d5:2 r:2 b5:2 r:10 | r:16",
                    gain = -12f, pan = -0.35f, delay = 0.45f),
                double("supersaw", ".... .... .. .... .... .. .... 1111 ..", semitones = 0, gain = -6f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter", "fx-sweep")
        },
        // O sub sobe no drop para o grave não ceder com o resto da base, e o Final recua: o auge do grave fica no drop, não na despedida.
        levels = mapOf(SectionKind.OUTRO to Level(-2.5f)),
        factPt = "No future bass o volume e o filtro dos acordes abrem e fecham sem parar: é por isso que eles pulsam.",
        factEn = "In future bass the chords keep opening and closing in volume and filter: that is why they pulse.",
    )

    val all = listOf(DRUM_AND_BASS, JUNGLE, BREAKBEAT, UK_GARAGE, DUBSTEP, TRAP, FUTURE_BASS)
}
