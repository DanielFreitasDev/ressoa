package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Groove
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Motion

/** Barroco e classicismo na pista. */
object ClassicVersions {
    // O gesto de abertura vem quatro vezes mais lento, para a fusa virar semicolcheia. A fuga já é um arpejo de techno: entra sem
    // esticar, começando no segundo passo do compasso, como no original ela começa depois da metade do compasso.
    val TOCCATA = Version(
        31, "eb31-tocata-e-fuga-techno", "Tocata e Fuga Techno", "Toccata and Fugue Techno", "tocata-e-fuga", ClubStyles.HARD_TECHNO, 135,
        4, ScaleKind.HARMONIC_MINOR, shift = 2,
        chords = mapOf(
            'g' to "i | i | i | i | i | i | i | V",
            'k' to "i | i | i | i | i | i | i | i | i | i | i | V",
            'a' to "i | V i | i | V i | i | iv V | i | i V",
            'u' to "i | V i | i | V i | i | iv V | i | V",
            'f' to "i | iv | V | i",
            'h' to "i | i | i | i V",
            'x' to "i | V i | i | V i",
            'y' to "i | iv V | i | i V",
            'z' to "i | V i | i | i V",
            'p' to "i bVI v iv | V bVI V iv | V bVI v iv | V bVI V iv",
        ),
        themes = mapOf(
            "gesto" to listOf(bars(1, 1, 4.0)),
            "gesto2" to listOf(Cut(1, 0.0, 2, 8.0, 4.0, 0.0, hold = 95.0)),
            "fuga" to listOf(Cut(30, 9.0, 32, 8.0, 1.0, -8.0)),
            "escada" to listOf(bars(12, 15)),
            // A fuga segue além da cabeça e sobe; as harpas quebradas dos compassos 16 e 17 vão à metade da velocidade.
            "fugaLonga" to listOf(Cut(30, 9.0, 34, 8.0, 1.0, -8.0)),
            "arpejo" to listOf(bars(16, 17, 2.0)),
            "fim" to listOf(Cut(50, 0.0, 51, 16.0, 1.0, 24.0, hold = 64.0)),
        ),
        form = """
            I 16 g: gesto2 _ _
            A 16 a: fuga fuga escada fuga fuga escada
            U 8 u
            D/A 16 hxhy: gesto fuga fuga gesto escada
            K 12 k: gesto2 gesto
            U 8 u
            D/A 16 hzpx: gesto fugaLonga arpejo fuga fuga
            D/B 8 hy: gesto escada
            O 8 af: _ fim
        """,
        layers = with(ClubStyles.HARD_TECHNO) {
            listOf(
                use(Role.MELODY, "house-organ", sound = { it.copy(drive = 0.3f, reverb = 0.35f, delay = 0.12f) },
                    motions = opening(1800f, 12000f)),
                use(Role.ARPEGGIO, "square", "..11 .... 22 1111 ..2 22 33.. 33 1.", "0.0.1.0.2.0.1.0.", "0..0..1.0..2..1.",
                    "0.01.0.20.01.3.2",
                    motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.WAVE, 250f, 4200f, 16),
                        Motion(AutomationTarget.RESONANCE, Motion.Shape.WAVE, 0.2f, 0.7f, 8),
                    )),
                use(Role.BASS, "bass-reese", ".111 1111 .. 1111 ... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TECHNO.id, ".lmm mmmm ## mmxx ... ## xxxx xx ml"),
                perc(Kit.HARD, ".... ..mm .. mmmm ... .. mm.. mm ..", Drum.TOM_LOW to "..x..x....x..x..", Drum.RIM to ".x..x..x.x..x..x",
                    gain = -10f, pan = -0.2f),
                use(Role.PAD, "pad-dark", "11.. .... 11 ..11 11. 11 ..11 11 11"),
                use(Role.PAD, "synth-choir", ".... .... .1 .... .11 .1 ..11 11 ..", asRole = Role.PAD, sound = { it.copy(gainDb = -9f,
                    reverb = 0.6f) }),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // A resposta: a mesma frase, uma oitava acima, dois compassos depois.
            quote("lead-sharp", ". | . | . | _ fuga | . | . | _ _ _ fuga | . | .", octave = 1, late = 32, gain = -9f, pan = 0.3f,
                delay = 0.3f),
            quote("lead-hoover", ". | . | . | . | . | . | gesto | gesto escada | .", gain = -6f, reverb = 0.4f),
        ),
        factPt = "Em 1940 a Tocata abriu o filme Fantasia, da Disney, em versão para orquestra de Leopold Stokowski.",
        factEn = "In 1940 the Toccata opened Disney's Fantasia, in Leopold Stokowski's version for orchestra.",
        levels = mapOf(SectionKind.BREAK to Level(-1f)),
    )

    // Cada semínima do original vira mínima: os oito acordes do baixo enchem quatro compassos.
    val CANON = Version(
        32, "eb32-canone-em-re-trance", "Cânone em Ré Trance", "Canon in D Trance", "canone-em-re", ClubStyles.TRANCE, 138, 0,
        ScaleKind.MAJOR, shift = -2,
        chords = mapOf('a' to "I V | vi iii | IV I | IV V", 'u' to "I V | vi iii | IV I | V",
            'f' to "I V | vi iii | IV V | I V | vi iii | IV I | IV V | I"),
        themes = mapOf(
            "passos" to listOf(bars(3, 6, 2.0)),
            "voltas" to listOf(bars(11, 14, 2.0)),
            "canto" to listOf(bars(15, 18, 2.0)),
            "voo" to listOf(bars(19, 22, 2.0)),
            "fim" to listOf(Cut(15, 0.0, 17, 1.0, 2.0, 48.0, hold = 128.0)),
        ),
        form = """
            I 16 u
            A 16 a: passos voltas
            U 8 u
            D/A 16 a: voo canto
            K 16 a: passos canto
            U 8 u
            D/A 16 a: voo voltas
            D/B 8 a: canto
            O 8 f: fim
        """,
        layers = with(ClubStyles.TRANCE) {
            listOf(
                use(Role.MELODY, "supersaw"),
                use(Role.ARPEGGIO, "pluck", ".111 1111 11 2222 ..11 11 3333 33 11", "0123012301230123", "0121012301210123",
                    "0213021302130213"),
                use(Role.HARMONY, "supersaw", ".... .... .. 1122 .... .. 2222 22 1.", "x-x-..x-..x-x-..", "x--x--x-x--x--x-"),
                use(Role.BASS, "bass-gallop", "..11 1111 .. 1111 .... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "lmmm mmmm ## mmxx .... ## xxxx xx ml"),
                use(Role.PAD, "synth-strings", "11.. ..11 11 ..11 1111 11 1111 11 11"),
                double("lead-sharp", ".... .... .. ..11 .... .. 1111 11 ..", gain = -9f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // Cânone de verdade: a segunda e a terceira vozes entram quatro compassos depois da anterior, como os violinos do original.
            quote("lead-soft", ". | passos voltas | . | . | . | . | voo voltas | canto | .", late = 64, gain = -6f, pan = -0.35f),
            quote("bell", ". | . | . | voo canto | . | . | voo voltas | . | .", late = 128, gain = -9f, pan = 0.35f, delay = 0.3f),
            // Na pausa, quase nu: só o tema dos passos num piano.
            quote("piano", "_ _ passos | . | . | . | passos canto | . | . | . | .", velocity = 70, gain = -5f, duck = 0f, delay = 0.25f),
        ),
        factPt = "Em 1990 o grupo The Farm usou a sequência de acordes do Cânone em All Together Now: ele já rondava a pista.",
        factEn = "In 1990 The Farm built All Together Now on the Canon's chord sequence: it was already near the dance floor.",
        mood = Mood.HAPPY,
        levels = mapOf(SectionKind.BREAK to Level(-0.5f), SectionKind.BUILD to Level(-3f, -2.5f)),
    )

    // O original é em três tempos: cada compasso ocupa três tempos do 4/4 e o quarto fica para a bateria. A velocidade das
    // semicolcheias é quase a de um violinista (o original vai a 150).
    val SUMMER = Version(
        33, "eb33-verao-drum-and-bass", "Verão Drum and Bass", "Summer Drum and Bass", "verao", ClubStyles.DRUM_AND_BASS, 174, 11,
        ScaleKind.HARMONIC_MINOR, shift = 4,
        chords = mapOf(
            't' to "i | i | i | i | V7 | V7 | V7 | V7",
            'e' to "V7 | i | i | iv | iv | bVI | V | i",
            'r' to "V | V7 | i | V | V | V7 | i | V",
            'a' to "i | i | i | I | iv | II7/3 | v | V",
            'k' to "V | V | V7 | V7 | i | i | V | V",
            'f' to "i | bVI | V | i",
            'q' to "v | i | IV7 | bVII | bIII | bVI | bII | I7",
        ),
        themes = mapOf(
            "aviso" to barByBar(1, 4),
            "trovao" to barByBar(1, 4) + barByBar(6, 9, at = 64.0),
            "chuva" to barByBar(10, 17),
            "rajada" to barByBar(21, 28),
            "raios" to barByBar(29, 36),
            // A volta das quintas dos compassos 55 a 62, em colcheias.
            "quintas" to barByBar(55, 62),
            "calma" to barByBar(21, 24, 2.0, 32.0),
            "fim" to barByBar(16, 18) + Cut(19, 0.0, 19, 1.0, 1.0, 48.0, hold = 64.0),
        ),
        form = """
            I 16 t: aviso _ trovao
            A 16 te: trovao chuva
            U 8 r: rajada
            D/A 16 er: chuva rajada
            K 16 kt: calma trovao
            U 8 r: rajada
            D/A 16 eq: chuva quintas
            D/B 16 ar: raios rajada
            O 8 tf: _ fim
        """,
        layers = with(ClubStyles.DRUM_AND_BASS) {
            listOf(
                use(Role.MELODY, "lead-sharp", sound = { it.copy(reverb = 0.2f, delay = 0.12f) }),
                use(Role.ARPEGGIO, "pluck", ".... 1111 .. 1111 11.. .. 1122 2222 ..", "0-1-2-3-1-2-0-2-", "0---2---3-2-1---"),
                use(Role.HARMONY, "chord-stab", ".... ..11 .. ..11 .... .. 1111 ..22 1.", "x-----..........", "x.....x...x....."),
                use(Role.BASS, "bass-reese", "..11 1111 .. 1122 .... .. 1122 2222 11"),
                use(Role.SUB, "sub", "..11 1111 .. 1111 .... .. 1111 1111 11"),
                use(Role.DRUMS, Kit.BREAKS.id, ".llm mmmm ## mmxx .... ## xxxx xxxx ml"),
                use(Role.PAD, "synth-strings", "11.. .... 11 ..11 1111 11 .... 1111 1."),
                double("supersaw", ".... .... .. .... .... .. ..11 1111 ..", semitones = 0, gain = -8f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // As notas repetidas do trovão viram o tremor que passa por baixo.
            motif("string-pluck", "11.. .... .. 1111 .... .. .... 1122 ..", Cell("trovao", 0, 16), Cell("rajada", 32, 16), center = 59,
                gain = -9f, pan = 0.35f),
        ),
        factPt = "O soneto que acompanha este movimento descreve o granizo cortando as espigas de trigo.",
        factEn = "The sonnet that goes with this movement describes hail cutting down the ears of wheat.",
        mood = Mood.RESTLESS,
        levels = mapOf(SectionKind.INTRO to Level(1.5f, -4.5f)),
    )

    // Dois compassos do original (2/4) por compasso. As fermatas da abertura duram quase um compasso.
    val FIFTH = Version(
        34, "eb34-quinta-sinfonia-big-room", "5ª Sinfonia Big Room", "Symphony No. 5 Big Room", "quinta-sinfonia", ClubStyles.BIG_ROOM,
        128, 0, ScaleKind.HARMONIC_MINOR, shift = 0,
        chords = mapOf(
            'c' to "i | i | V | V",
            'a' to "i | i | V7 | V7 | V7 i | V7 i | V7 i | bVI V",
            'b' to "i iiø | V i | i V7 | I7 iv | I7 iv | V7 i | i | i V7",
            't' to "bVII bIII | IV bVII | bIII bVII7 | bVII7 bIII | bIII bVII7 | bVII7 bIII | bIII bVII7 | bVII7 bIII | " +
                "i7 i7 iii°7 I | I7 iv | bII bIII | bIII7 bIII7 bIII7 bVI",
            'v' to "bVII7 | bIII bVII7 | bIII iv7 | i7 bVII | bVII7 | bIII bVII7 | bIII iv7 | i7 bVII",
            'u' to "i | i | V7 | V7 | V7 i | V7 i | V7 i | V",
            'f' to "i | i I7 | iv V7 | i",
        ),
        themes = mapOf(
            "chamado" to listOf(bars(1, 2, hold = 23.0), bars(3, 4, at = 32.0, hold = 55.0)),
            "tema" to listOf(bars(6, 21)),
            "escalada" to listOf(bars(33, 48)),
            // A trompa e o canto que ela chama, no mesmo passo do tema: mais devagar, o motivo de quatro notas perdia o impulso.
            "trompa" to listOf(bars(59, 82)),
            "vitoria" to listOf(bars(94, 109)),
            "fim" to listOf(Cut(41, 0.0, 44, 1.0, 1.0, 24.0, hold = 64.0)),
        ),
        form = """
            I 12 ca: chamado _ _
            A 16 ab: tema escalada
            U 8 u
            D/A 16 ab: tema escalada
            K 12 t: trompa
            U 8 u: tema
            D/A 16 av: tema vitoria
            D/B 8 b: escalada
            O 8 cf: chamado fim
        """,
        layers = with(ClubStyles.BIG_ROOM) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(Role.HARMONY, "supersaw", "... .... .. .... ... 11 22.. 22 1.", "..x-x-x-x-------", "x--x--x-..x-x-x-"),
                use(Role.BASS, "sub", ".11 1111 .. 1111 ... .. 2222 22 11"),
                use(Role.DRUMS, Kit.HARD.id, ".lm mmmm ## mmxx ... ## xxxx xx ml"),
                use(Role.PAD, "synth-choir", "1.. ..11 11 ..11 ..1 11 ..11 11 11"),
                use(Role.PAD, "synth-strings", "... .... .1 .... 111 .1 .... 11 .."),
                double("supersaw", "... .... .. 1111 ... .. 1111 11 ..", semitones = 0, gain = -5f),
                double("synth-brass", "1.. .... .. .... 1.. .. ..11 11 1.", semitones = -12, gain = -7f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            motif("chord-stab", "..1 1111 11 1111 ... 11 11.. 22 ..", Cell("tema", 0, 16), Cell("tema", 8, 8), center = 62, gain = -8f,
                drive = 0.2f),
        ),
        factPt = "Em 1976 a Quinta já tinha virado disco: A Fifth of Beethoven, de Walter Murphy, foi 1º lugar nos Estados Unidos.",
        factEn = "The Fifth had already gone disco in 1976: Walter Murphy's A Fifth of Beethoven reached No. 1 in the US.",
        bass = listOf("..R.R.R.R-------", "..R.R.R.R-R-R-R-"), levels = mapOf(SectionKind.BREAK to Level(-1f)),
    )

    /** Tercinas de colcheia, para a levada andar no passo do 3/8. */
    private val SHUFFLE = Groove(
        lines = listOf(Drum.KICK to "X..x..X..x..", Drum.CLAP to "...x.....x..", Drum.HAT_OPEN to "..o..o..o..x",
            Drum.HAT_CLOSED to "o.xo.xo.xo.x"),
        light = listOf(Drum.KICK to "x..x..x..x..", Drum.HAT_CLOSED to "..o..o..o..o"),
        fill = listOf(Drum.KICK to "X..x..X....x", Drum.CLAP to "...x.....x..", Drum.RIM to "..x.x..x.xxx",
            Drum.HAT_CLOSED to "o.xo.xo.x..."),
        extra = listOf(Drum.RIM to "..x..x.x...x|..x.x....x..", Drum.SHAKER to "oxxoxxoxxoxx",
            Drum.CONGA_OPEN to "...........o|.......o.x.."),
    )

    // Dois compassos de 3/8 por compasso: a semicolcheia vira tercina de colcheia e a bateria acompanha, em 12 passos.
    val ELISE = Version(
        35, "eb35-fur-elise-deep-house", "Für Elise Deep House", "Für Elise Deep House", "fur-elise", ClubStyles.DEEP_HOUSE, 122, 9,
        ScaleKind.HARMONIC_MINOR, shift = 0,
        chords = mapOf(
            'a' to "V7 i | V i | V7 i | V i",
            'b' to "bIII bVII7 | i V | V | V7 i | V i | V7 i | V i | i",
            'u' to "V7 i | V i | V7 i | V",
            'f' to "i | i V7 | i V | i",
            'j' to "bVI bII | bVI | bVI7 i | bIII",
            'w' to "I7 iv | iv i | iv7 #iv°7 | i",
        ),
        themes = mapOf(
            "tema" to listOf(bars(2, 9, 4.0 / 3, upbeat = 2.0, trim = 2.0)),
            "resposta" to listOf(bars(18, 31, 4.0 / 3, upbeat = 3.0, trim = 3.0, hold = 119.0)),
            // Os dois episódios que quase ninguém assobia: o jardim em Fá maior e a tempestade de notas repetidas.
            "jardim" to listOf(Cut(32, 0.0, 39, 0.5, 4.0 / 3, 0.0, hold = 63.0)),
            "tempestade" to listOf(bars(69, 76, 4.0 / 3)),
            "fim" to listOf(Cut(6, -2.0, 9, 1.0, 4.0 / 3, 24.0, hold = 64.0)),
        ),
        form = """
            I 16 a: _ _ _ tema
            A 16 aab: tema tema resposta
            U 8 au
            D/A 16 aab: tema tema resposta
            K 12 ab: tema resposta
            U 8 au
            D/A 16 aajw: tema tema jardim tempestade
            D/B 8 b: resposta
            O 8 af: _ fim
        """,
        layers = with(ClubStyles.DEEP_HOUSE) {
            listOf(
                use(Role.MELODY, "fm-keys", sound = { it.copy(reverb = 0.35f, delay = 0.25f) }),
                use(Role.HARMONY, "house-organ", "..11 .... 22 1111 ... 22 22.. 33 1.", "..x-..x-....", "x-...x-..x..", "x-.x-...x-.x"),
                use(Role.BASS, "bass-round", "..11 1111 .. 1111 ... .. 2222 22 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm ## mmxx ... ## xxxx xx ml"),
                use(Role.PAD, "pad-warm", "1111 ..11 11 ..11 111 11 ..11 11 11"),
                double("synth-flute", ".... .... .. ..11 ... .. ..11 11 ..", gain = -10f),
            ) + fx("fx-sweep", "fx-downlifter", gain = -10f)
        },
        voices = listOf(
            quote("piano", ". | . | . | . | tema | . | _ _ jardim tempestade | resposta | .", velocity = 72, gain = -4f, duck = 0f),
            // O balanço de meio-tom da abertura, solto como eco.
            motif("glass", "1... .... 11 1.1. ..1 11 11.. 11 1.", Cell("tema", 0, 8), center = 76, gain = -11f, pan = 0.4f, delay = 0.45f,
                reverb = 0.4f),
        ),
        factPt = "Em Taiwan, caminhões de lixo tocam Für Elise para avisar que estão passando.",
        factEn = "In Taiwan, garbage trucks play Für Elise to announce that they are coming.",
        bass = listOf("R--..RR--.R.", "R--..RR-.R.5"), groove = SHUFFLE, mood = Mood.SAD,
        levels = mapOf(SectionKind.INTRO to Level(1.5f, -4.5f), SectionKind.BREAK to Level(-1f), SectionKind.BUILD to Level(-2.5f, -2f)),
    )

    /** Tercinas no meio tempo de cada batida: a levada larga acompanha o arpejo do original. */
    private val MOONLIT = Groove(
        lines = listOf(Drum.KICK to "X.....X....x", Drum.SNARE to "...X.....X..", Drum.HAT_CLOSED to "x.oxx.x.oxx."),
        light = listOf(Drum.KICK to "X.....x.....", Drum.HAT_CLOSED to "o..o..o..o.."),
        fill = listOf(Drum.KICK to "X.....X.....", Drum.SNARE to "...X.....X..", Drum.TOM_HIGH to "....xx......",
            Drum.TOM_MID to "......xx....",
            Drum.TOM_LOW to "..........xx"),
        extra = listOf(Drum.HAT_OPEN to "..x..x..x..x", Drum.TAMBOURINE to "...x.....x.."),
    )

    // As tercinas do piano ficam em tercinas; só o andamento sobe. O canto passa uma oitava acima para vencer a bateria.
    val MOONLIGHT = Version(
        36, "eb36-sonata-ao-luar-synthwave", "Sonata ao Luar Synthwave", "Moonlight Sonata Synthwave", "sonata-ao-luar",
        ClubStyles.SYNTHWAVE, 90, 0, ScaleKind.HARMONIC_MINOR, shift = -1,
        chords = mapOf(
            'l' to "i | i7/7 | bVI bII/3 | i V7",
            'u' to "i | i7/7 | bVI bII/3 | V7",
            'c' to "V7 | i iv | bIII bVII7 | bIII",
            's' to "i | i | I7 | iv iiø | V7 | i iiø | V7 | i",
            'f' to "i | i iiø | V7 | i",
            'e' to "bV7 | VIImaj7 vi°7 | bvii biii | bvii IV",
            't' to "iv I | iv | I7 | iv iiø | V7 | i iiø | V7 | i",
        ),
        themes = mapOf(
            "luar" to listOf(bars(1, 4, trim = 4.0, octave = 1)),
            "canto" to listOf(Cut(6, -4.0, 9, 1.0, 1.0, 0.0, octave = 1, hold = 62.0)),
            // O arpejo que divide a pauta com o canto no compasso 28 fica de fora: aqui ele é de outra faixa.
            "subida" to listOf(
                Cut(24, -4.0, 28, 1.0, 1.0, 32.0, octave = 1), Cut(28, 4.0, 29, 1.0, 1.0, 96.0, octave = 1, hold = 126.0),
            ),
            // A segunda estrofe do canto e a escalada desde a nota repetida que a prepara: só o último drop chega até elas.
            "estrofe" to listOf(Cut(11, -4.0, 15, 0.0, 1.0, 0.0, octave = 1)),
            "subidaInteira" to listOf(
                Cut(22, 0.0, 28, 1.0, 1.0, 0.0, octave = 1), Cut(28, 4.0, 29, 1.0, 1.0, 96.0, octave = 1, hold = 126.0),
            ),
            "fim" to listOf(Cut(27, 0.0, 28, 1.0, 1.0, 16.0, octave = 1), Cut(28, 4.0, 29, 1.0, 1.0, 32.0, octave = 1, hold = 64.0)),
        ),
        form = """
            I 8 ul: luar _
            A 12 cs: canto subida
            U 4 u: luar
            D/A 12 cs: canto subida
            K 8 lc: luar canto
            U 4 u: luar
            D/A 16 cet: canto estrofe subidaInteira
            D/B 4 l: luar
            O 8 lf: luar fim
        """,
        layers = with(ClubStyles.SYNTHWAVE) {
            listOf(
                use(Role.MELODY, "lead-soft"),
                use(Role.ARPEGGIO, "pluck", ".. 111 . 222 .1 . ..22 2 1.", "0.12.30.12.3", "012312012312"),
                use(Role.BASS, "bass-synthwave", ".1 111 . 222 .. . 2222 2 11"),
                use(Role.SUB, "sub", ".. 111 . 111 .. . 1111 1 11"),
                use(Role.DRUMS, Kit.SYNTHWAVE.id, ".l lmm # mxx .. # xxxx x ml"),
                use(Role.PAD, "synth-strings", ".1 .11 1 ..1 11 1 ..11 1 11"),
                use(Role.HARMONY, "synth-brass", ".. ... . .11 .. . 11.. 1 1.", "x--..x---...", "x-....x--..."),
                double("synth-brass", ".. ... . ... .. . ..11 1 ..", semitones = -12, gain = -7f),
            ) + fx("fx-sweep", "fx-impact", "fx-downlifter", gain = -10f)
        },
        voices = listOf(
            // O arpejo da mão direita, copiado da faixa dele no original, por baixo do canto.
            quote(
                "fm-keys", ". | mao _ _ | . | mao _ _ | _ mao | . | mao mao2 | luar | .", role = Role.ARPEGGIO, octave = 0, gain = -7f,
                pan = -0.3f, own = mapOf("mao" to listOf(bars(6, 9)), "mao2" to listOf(bars(11, 14))), track = 2, velocity = 66,
            ),
        ),
        factPt = "Beethoven dedicou a sonata, em 1802, à aluna Giulietta Guicciardi e a chamou de “quase uma fantasia”.",
        factEn = "In 1802 Beethoven dedicated the sonata to his pupil Giulietta Guicciardi and called it “almost a fantasy”.",
        bass = listOf("R.RR.RR.RR.R", "R.RR.8R.RR.8"), groove = MOONLIT, mood = Mood.DREAMY,
        levels = mapOf(SectionKind.INTRO to Level(0f), SectionKind.BREAK to Level(-0.5f), SectionKind.BUILD to Level(-3f, -2.5f)),
    )

    // Dois compassos de 2/4 por compasso, na velocidade das semicolcheias do original. A segunda metade do último drop passa para
    // o tom maior, como o refrão das bandas de janízaros.
    val RONDO = Version(
        37, "eb37-rondo-alla-turca-hardstyle", "Rondo alla Turca Hardstyle", "Rondo alla Turca Hardstyle", "rondo-alla-turca",
        ClubStyles.HARDSTYLE, 150, 0, ScaleKind.HARMONIC_MINOR, shift = 3,
        chords = mapOf(
            't' to "i | i | v | II7 V",
            'r' to "bIII bVII | bIII bVII | i V | i V",
            'v' to "i | i i i II7 | i V i iv | i V i i",
            'm' to "I II7 I I | II7 V | I II7 I I | ii V I I",
            'n' to "I II7 | I | II7 | V | I II7 | I | ii V | I",
            'w' to "I iii V7 V7 | I iii V7 V7 | I iii V7 V7 | vi7 V7 I I",
            'u' to "i | i | v | V",
            'f' to "i | i i i V | i iv V V | i",
        ),
        themes = mapOf(
            "tema" to listOf(bars(2, 9, upbeat = 4.0, trim = 4.0)),
            "resposta" to listOf(bars(18, 25, upbeat = 4.0, trim = 4.0)),
            "volta" to listOf(bars(26, 33, upbeat = 4.0, trim = 4.0)),
            "refrao" to listOf(bars(34, 41, upbeat = 4.0, trim = 4.0)),
            "corrida" to listOf(bars(50, 57, upbeat = 4.0, trim = 4.0)),
            "largo" to listOf(bars(34, 41, 2.0, trim = 4.0)),
            "fim" to listOf(Cut(30, 0.0, 33, 1.0, 1.0, 24.0, hold = 64.0)),
        ),
        form = """
            I 16 tutt: _ _ _ tema
            A 16 ttrv: tema tema resposta volta
            U 8 u
            D/A 16 ttrv: tema tema resposta volta
            K 12 nt: largo tema
            U 8 ru: resposta _
            D/A 16 ttrv: tema tema resposta volta
            D/B 8 mw: refrao corrida
            O 8 tf: _ fim
        """,
        layers = with(ClubStyles.HARDSTYLE) {
            listOf(
                use(Role.MELODY, "supersaw"),
                use(Role.ARPEGGIO, "pluck", ".... 1111 .1 .... ..1 .1 ..22 22 1.", "0123012301230123", "3210321032103210"),
                use(Role.BASS, "bass-reese", "..11 1111 .. 1111 ... .. 2222 22 11"),
                use(Role.DRUMS, Kit.HARD.id, "llmm mmmm ## mmxx ... ## xxxx xx ml"),
                use(Role.PAD, "synth-choir", "11.. .... 11 ..11 111 11 .... 11 11"),
                double("lead-sharp", ".... .... .. 1111 ... .. 1111 11 ..", semitones = -12, gain = -6f),
                double("square", ".... .... .. .... ... .. 11.. 11 ..", semitones = 0, gain = -9f),
                perc(Kit.TR909, ".... ..mm .. ..mm ... .. ..mm mm ..", Drum.TAMBOURINE to "x.xxx.xxx.xxx.xx",
                    Drum.SNARE_ALT to "......xx......xx",
                    gain = -9f, pan = 0.2f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            motif("chord-stab", "..11 .... 11 1111 ... .1 11.. 11 ..", Cell("tema", 0, 16), center = 60, gain = -9f),
        ),
        factPt = "No hardstyle o bumbo dura o bastante para tocar notas: aqui ele faz parte da banda de janízaros.",
        factEn = "A hardstyle kick rings long enough to play notes: here it joins the Janissary band.",
        bass = listOf("..R-..R-..R-..R-", "..R-..R-..R-..RR"),
    )

    private val TOLL = Groove(
        lines = listOf(Drum.KICK to "X..........x|X...x.......", Drum.SNARE to "......X.....", Drum.CLAP to "......x.....",
            Drum.HAT_CLOSED to "o...o.x.o..o|o..o....x.oo"),
        light = listOf(Drum.KICK to "X...........", Drum.RIM to "......x.....", Drum.HAT_CLOSED to "o..o..o..o.."),
        fill = listOf(Drum.KICK to "X...x.....x.", Drum.SNARE to "......X.xxxx", Drum.HAT_CLOSED to "o...o......."),
        extra = listOf(Drum.HAT_OPEN to "...x.....x..", Drum.SHAKER to "oxxoxxoxxoxx"),
    )

    // O 12/8 cabe em dois compassos: cada tempo de três colcheias vira dois tempos, e a pulsação (70) é quase a do original (61). A
    // escada dos compassos 5 a 8 já nasceu como subida de pista.
    val LACRIMOSA = Version(
        38, "eb38-lacrimosa-dubstep", "Lacrimosa Dubstep", "Lacrimosa Dubstep", "lacrimosa", ClubStyles.DUBSTEP, 140, 4,
        ScaleKind.HARMONIC_MINOR, shift = 2,
        chords = mapOf(
            'l' to "i | iiø V7",
            'd' to "V7 | i | V7 | bIII i",
            'g' to "i V | i bVII | bIII II | v IV | bvii bVII7 | bIII bii°7 | IV bVI7 | V",
            'f' to "i | i V | i V | i",
            'h' to "bII | bVI7 | i | bVI bVI7 | vi°7 IV7 | bVII bVII7 | bvi°7 vii°7 | V7 i",
        ),
        themes = mapOf(
            "lagrimas" to listOf(bars(3, 4, 4.0 / 3)),
            "dona" to listOf(bars(9, 10, 4.0 / 3)),
            "juiz" to listOf(bars(11, 14, 4.0 / 3)),
            "degraus" to listOf(bars(5, 8, 4.0 / 3)),
            "fim" to listOf(Cut(24, 0.0, 24, 19.0, 4.0 / 3, 24.0, hold = 64.0)),
        ),
        form = """
            I 8 l: _ lagrimas
            A 12 lllld: lagrimas lagrimas dona
            U 8 g: degraus
            D/A 16 lldlld: lagrimas dona lagrimas dona
            K 12 lllld: lagrimas _ dona
            U 8 g: degraus
            D/A 16 lldg: lagrimas dona degraus
            D/B 8 h: juiz
            O 8 llf: lagrimas fim
        """,
        layers = with(ClubStyles.DUBSTEP) {
            listOf(
                use(Role.MELODY, "synth-choir", sound = { it.copy(reverb = 0.45f, delay = 0.1f) }, motions = opening(1200f, 12000f)),
                use(Role.ARPEGGIO, "glass", "11 ... 11 .... ..1 11 .... 11 1.", "0.1.230.1.32"),
                use(Role.BASS, "bass-wobble", ".. ... .. 1212 ... .. 1212 22 11"),
                use(Role.SUB, "sub", ".. 111 .. 1111 ... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TRAP.id, ".. lmm ## mmxx ... ## mmxx xx ml"),
                use(Role.PAD, "pad-dark", "11 .11 11 .... 111 11 ..11 11 11"),
                use(Role.HARMONY, "lead-hoover", ".. ... .. .11. ... .. ..11 11 ..", "x-......x-..|......x-..x."),
                double("supersaw", ".. ... .1 1111 ... .1 1111 11 ..", semitones = 0, gain = -5f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // O passo grave dos violoncelos do original: sem ele, os primeiros compassos quase não se ouvem.
            quote("synth-brass", "passo passo | . | . | . | . | . | . | . | .", own = mapOf("passo" to listOf(bars(3, 4, 4.0 / 3))),
                track = 6, gain = -4f, reverb = 0.45f, delay = 0f, lowCut = 60f, motions = opening(350f, 2500f)),
            // As cordas que soluçam, da faixa delas no original: sempre depois do tempo, nunca nele. Cada frase do coro tem as suas.
            quote(
                "synth-strings",
                "choro choro | _ choro _ | . | choro choroDona choro choroDona | choro choro choroDona | . | " +
                    "choro choroDona choroDegraus | choroJuiz | choro _",
                own = mapOf(
                    "choro" to listOf(bars(3, 4, 4.0 / 3)), "choroDona" to listOf(bars(9, 10, 4.0 / 3)),
                    "choroJuiz" to listOf(bars(11, 14, 4.0 / 3)), "choroDegraus" to listOf(bars(5, 8, 4.0 / 3)),
                ),
                track = 2, gain = -7f, pan = 0.25f,
            ),
        ),
        factPt = "Quem completou o Lacrimosa depois da morte de Mozart foi Franz Xaver Süssmayr.",
        factEn = "It was Franz Xaver Süssmayr who completed the Lacrimosa after Mozart's death.",
        bass = listOf("R-----R--.R.", "R--R--R-R-R-"), groove = TOLL, mood = Mood.SAD,
        levels = mapOf(SectionKind.INTRO to Level(2f, -3f), SectionKind.BUILD to Level(-6f)),
    )

    val all = listOf(TOCCATA, CANON, SUMMER, FIFTH, ELISE, MOONLIGHT, RONDO, LACRIMOSA)
}
