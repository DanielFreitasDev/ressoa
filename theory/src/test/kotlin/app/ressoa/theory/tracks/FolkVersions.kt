package app.ressoa.theory.tracks

import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Groove
import app.ressoa.theory.compose.Mood

/**
 * Rua, salão e roda: ragtime, habanera, folclore da Ucrânia, da Rússia e do Brasil. Quatro levadas daqui não existem entre os estilos
 * do Compor; ficam escritas nesta página, sobre a mesa do estilo mais próximo.
 */
object FolkVersions {
    // Bumbo de house por baixo, condução de big band por cima; a colcheia balança e o baixo anda em semínimas.
    private val SWING_HOUSE = Groove(
        lines = listOf(Drum.KICK to "X...X...X...X...", Drum.CLAP to "....X.......X...", Drum.HAT_CLOSED to "o.x.o.x.o.x.o.x.",
            Drum.RIDE to "x...x.o.x...x.o."),
        light = listOf(Drum.KICK to "X...X...X...X...", Drum.HAT_CLOSED to "....x.o.....x.o."),
        fill = listOf(Drum.KICK to "X...X...X.......", Drum.CLAP to "....X.......X.X.", Drum.SNARE to "......x.x.x.x.x.",
            Drum.RIDE to "x...x.o........."),
        extra = listOf(Drum.HAT_OPEN to "..x...x...x...x.", Drum.TAMBOURINE to "....x.......x...", Drum.WOODBLOCK to "x...x.x...x.x..."),
    )

    // Cada compasso de 2/4 enche um de 4/4: as semicolcheias de Joplin viram colcheias, e são elas que balançam.
    val ENTERTAINER = Version(
        45, "eb45-the-entertainer-electro-swing", "The Entertainer Electro Swing", "The Entertainer Electro Swing", "the-entertainer",
        ClubStyles.FRENCH_HOUSE, 124, 0, ScaleKind.MAJOR, shift = 0, genre = "Electro swing",
        chords = mapOf(
            'e' to "V7 | V7 | V7 | V7",
            'a' to "I I7 | IV I | I V7 | I | I I7 | IV vi7 | II7 | V7",
            'c' to "I I7 | IV I | I V7 | I | I I7 | IV iv | I V7 | I",
            'b' to "I | I | IV iiø | I vi7 | I | I bIII | V II7 | V7",
            'd' to "I | I | IV iiø | I I7 | IV #iv°7 | I | II7 V7 | I",
            'f' to "I | IV iv | I V7 | I",
        ),
        themes = mapOf(
            "entrada" to listOf(bars(1, 4, 2.0, trim = 2.0)),
            "rag" to listOf(bars(5, 12, 2.0, upbeat = 2.0, trim = 2.0)),
            "rag2" to listOf(bars(13, 20, 2.0, upbeat = 2.0, trim = 2.0)),
            "trio" to listOf(bars(37, 44, 2.0, upbeat = 3.0, trim = 3.0)),
            "trio2" to listOf(bars(45, 52, 2.0, upbeat = 3.0, trim = 3.0)),
            "fim" to listOf(Cut(18, 0.0, 20, 1.0, 2.0, 16.0, hold = 64.0)),
        ),
        form = """
            I 8 ee: entrada _
            A 16 ac: rag rag2
            U 8 ae: _ entrada
            D/A 16 ac: rag rag2
            K 8 a: rag
            U 8 ae: _ entrada
            D/A 16 ac: rag rag2
            D/B 16 bd: trio trio2
            O 8 cf: _ fim
        """,
        layers = with(ClubStyles.FRENCH_HOUSE) {
            listOf(
                use(Role.MELODY, "piano", sound = { it.copy(reverb = 0.15f, delay = 0.05f) }, motions = opening(2500f, 16000f)),
                use(Role.HARMONY, "string-pluck", ".. 1111 .1 1122 .. .1 2222 2211 1.", "....x.......x...", "..x...x...x...x."),
                use(Role.BASS, "bass-pluck", ".1 1111 .. 1111 .. .. 2222 2222 11"),
                use(Role.SUB, "sub", ".. 1111 .. 1111 .. .. 1111 1111 11"),
                use(Role.DRUMS, Kit.TR909.id, ".l lmmm ## mmxx .. ## xxxx xxxx ml"),
                use(Role.PAD, "synth-strings", ".. .... 11 .... 11 11 ..11 1111 11"),
                double("synth-brass", ".. .... .. 1111 .. .. 1111 1111 ..", semitones = -12, gain = -5f),
            ) + fx("fx-sweep", "fx-impact", "fx-downlifter", gain = -10f)
        },
        voices = listOf(
            // Metais abafados respondem com a síncope do tema.
            motif("synth-brass", ".. ..11 .1 ..11 .. .1 1111 ..11 ..", Cell("rag", 0, 16), center = 64, gain = -9f, gate = 1.0, pan = 0.3f),
        ),
        factPt = "Joplin dedicou a peça a James Brown e seu Clube de Bandolins: não é o James Brown do funk.",
        factEn = "Joplin dedicated the piece to “James Brown and his Mandolin Club”: not the James Brown of funk.",
        bass = listOf("R...3...5...3...|R...8...5...a...", "R...8...5...3.5.|R...8.8.5...a..."),
        groove = SWING_HOUSE, mood = Mood.FUNNY, swing = 0.8f, swingGrid = 240,
        levels = mapOf(SectionKind.INTRO to Level(-1f), SectionKind.BREAK to Level(-0.5f), SectionKind.BUILD to Level(-4.5f, -4f)),
    )

    // Bumbo de house e a caixa do reggaeton: 3 + 3 + 2, o mesmo passo da habanera.
    private val DEMBOW = Groove(
        lines = listOf(Drum.KICK to "X...X...X...X...", Drum.SNARE to "...X..X....X..X.", Drum.HAT_CLOSED to "x.o.x.o.x.o.x.o."),
        light = listOf(Drum.KICK to "X...X...X...X...", Drum.RIM to "...x..x....x..x."),
        fill = listOf(Drum.KICK to "X...X...X.......", Drum.SNARE to "...X..X....X..XX", Drum.TOM_HIGH to "........x.x.x..."),
        extra = listOf(Drum.HAT_OPEN to "..x...x...x...x.", Drum.CONGA_OPEN to ".......x.x.....x"),
    )

    // O baixo do original (3 + 1 + 2 + 2 semicolcheias) é, nota por nota, a base do dembow: dois compassos de 2/4 fazem um daqui.
    val HABANERA = Version(
        46, "eb46-habanera-moombahton", "Habanera Moombahton", "Habanera Moombahton", "habanera", ClubStyles.ELECTRO_HOUSE, 108, 9,
        ScaleKind.HARMONIC_MINOR, shift = 7, genre = "Moombahton",
        chords = mapOf(
            'a' to "i | i V7 | V7 | V7 i",
            'l' to "i | i | i | V7 | V7 | V7 | V7 | i",
            'c' to "I | I | ii7 | ii7 V7",
            'u' to "I | I | ii7 | V7",
            'r' to "I | I | ii7 | ii7 V7 | I | I | ii7 | ii7 V7",
            'f' to "I | I | ii7 V7 | I",
        ),
        themes = mapOf(
            "passaro" to listOf(bars(5, 12, upbeat = 4.0, trim = 4.0)),
            "passaro2" to listOf(bars(13, 19, upbeat = 4.0), Cut(20, 0.0, 20, 1.0, 1.0, 56.0, hold = 60.0)),
            "passaro2Alto" to listOf(bars(13, 19, upbeat = 4.0, octave = 1), Cut(20, 0.0, 20, 1.0, 1.0, 56.0, octave = 1, hold = 60.0)),
            // O último refrão, com a escapada até o Dó♯ agudo antes do fim.
            "refraoFinal" to listOf(bars(72, 87)),
            "nu" to listOf(bars(5, 12, 2.0, trim = 4.0)),
            "amor" to listOf(bars(20, 27, trim = 4.0)),
            "refrao" to listOf(bars(28, 43)),
            "fim" to listOf(Cut(42, 0.0, 44, 1.0, 1.0, 32.0, hold = 64.0)),
        ),
        form = """
            I 8 a: _ passaro
            A 8 aa: passaro passaro2
            U 8 au: _ amor
            D/A 16 aar: passaro passaro2 refrao
            K 8 l: nu
            U 8 au: _ amor
            D/A 16 aar: passaro passaro2Alto refrao
            D/B 8 r: refraoFinal
            O 8 af: _ fim
        """,
        layers = with(ClubStyles.ELECTRO_HOUSE) {
            listOf(
                use(Role.MELODY, "lead-sharp", sound = { it.copy(delay = 0.2f, drive = 0.05f) }),
                use(Role.HARMONY, "chord-stab", ".. .1 .. 1122 .. .. 22.. 22 1.", "...x..x....x..x.", "x..x..x.x..x..x."),
                use(Role.BASS, "bass-growl", ".1 11 .. 1111 .. .. 2222 22 11", sound = { it.copy(drive = 0.25f) }),
                use(Role.SUB, "sub", ".1 11 .. 1111 .. .. 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "lm mm ## mmxx .. ## xxxx xx ml"),
                use(Role.PAD, "synth-strings", "11 .. 11 ..11 11 11 ..11 11 11"),
                double("synth-brass", ".. .. .. ..11 .. .. 11.. 11 ..", semitones = -12, gain = -5f),
                double("theremin", ".. .. .. .... 11 .. ..11 11 ..", semitones = 0, gain = -9f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // A descida cromática, cortada em pedaços, é o grito agudo do moombahton.
            motif("square", ".. .. .1 1111 .. .1 11.. 11 ..", Cell("passaro", 0, 8), center = 81, gain = -12f, gate = 0.8, pan = 0.35f,
                delay = 0.3f),
        ),
        factPt = "O moombahton nasceu em 2009, quando Dave Nada baixou um remix de house de 128 para 108 batidas por minuto.",
        factEn = "Moombahton was born in 2009, when Dave Nada slowed a house remix from 128 to 108 beats per minute.",
        bass = listOf("R--RR-R-R--RR-R-", "R--RR-R-R--RR-5-"), mood = Mood.MYSTERIOUS, groove = DEMBOW,
        levels = mapOf(SectionKind.BUILD to Level(-2.5f, -2f)),
    )

    // O original é em três tempos: cada compasso ocupa três do 4/4, e o quarto é o espaço onde o acorde respira.
    val SHCHEDRYK = Version(
        47, "eb47-shchedryk-future-bass", "Shchedryk Future Bass", "Carol of the Bells Future Bass", "shchedryk", ClubStyles.FUTURE_BASS,
        150, 4, ScaleKind.NATURAL_MINOR, shift = 9,
        chords = mapOf(
            'o' to "i | i | i | i | i | i7 | bVI | i",
            's' to "bVI | bIIImaj7 | iv7 | i | iv7 | i | iv7 | i",
            'c' to "i | bIII | i7 | i7 | bVI | i | iv7 | i",
            'k' to "i | bVI | i | i | iv7 | iv7 | i | i",
            'e' to "V | V7 | V | V7",
            'u' to "V | V7 | V | V7",
            'w' to "i7/7 | iv7/3 | i7/5 | iv7",
            'f' to "i | iv7 i | iv7 V | i",
        ),
        themes = mapOf(
            "sino" to barByBar(1, 8),
            "sino2" to barByBar(9, 16),
            "ceu" to barByBar(17, 24),
            "escada" to barByBar(25, 28),
            "escadaGrave" to barByBar(25, 28, octave = -1),
            "sinoAlto" to barByBar(9, 16, octave = 1),
            // O mesmo motivo sobre o baixo que desce.
            "descida" to barByBar(29, 32),
            // O fim da frase do céu na metade da velocidade: a pausa respira antes de a escada voltar.
            "ceuLento" to barByBar(21, 24, 2.0, 32.0),
            "fim" to barByBar(14, 15, at = 8.0) + Cut(16, 0.0, 16, 12.0, 1.0, 40.0, hold = 64.0),
        ),
        form = """
            I 16 oe: sino escadaGrave escada
            A 16 sc: sino2 ceu
            U 8 eu: escada escada
            D/A 16 sc: sino2 ceu
            K 16 ok: sino ceuLento
            U 8 eu: escada escada
            D/A 16 sew: sinoAlto escada descida
            D/B 8 c: ceu
            O 8 of: _ fim
        """,
        layers = with(ClubStyles.FUTURE_BASS) {
            listOf(
                use(Role.MELODY, "bell"),
                use(Role.HARMONY, "supersaw", ".... ..22 .. 1111 .... .. 11.. 22 2.", "X.x.x.X.x.x.X.x.", "X-..x.x.X-..x.x."),
                use(Role.ARPEGGIO, "pluck", ".... 1111 11 .... ..11 11 ..22 22 1.", "0-1-2-3-2-1-2-3-", "0.12.3.20.12.3.1"),
                use(Role.BASS, "bass-reese", "..11 1111 .. 1111 .... .. 1111 11 11"),
                use(Role.SUB, "sub", "..11 1111 .. 1111 .... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TRAP.id, "..ll mmmm ## mmxx .... ## xxxx xx ml"),
                use(Role.PAD, "pad-warm", "11.1 ..11 11 .... 1111 11 ..11 11 11"),
                double("lead-soft", ".... .... .1 1111 .... .1 1111 11 ..", semitones = 0, gain = -5f),
                double("glass", ".... .... .. .... 1111 .. .... 11 1.", semitones = 12, gain = -12f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // O motivo em três tempos, sem a pausa: dá a volta no 4/4 e só reencontra o compasso a cada três.
            motif("synth-choir", ".... 1111 .. 1111 .... .. ..11 11 ..", Cell("sino", 0, 12), center = 67, gain = -10f, pan = -0.3f),
        ),
        factPt = "A letra original não fala de sinos nem de Natal: uma andorinha anuncia um ano de fartura.",
        factEn = "The original lyrics have no bells or Christmas: a swallow announces a year of plenty.",
        mood = Mood.DREAMY,
    )

    // Bumbo pesado nos quatro tempos, chimbal aberto e baixo de madeira no contratempo.
    private val HARDBASS = Groove(
        lines = listOf(Drum.KICK to "X...X...X...X...", Drum.HAT_OPEN to "..X...X...X...X.", Drum.CLAP to "....X.......X...",
            Drum.HAT_CLOSED to "o..oo..oo..oo..o"),
        light = listOf(Drum.KICK to "X...X...X...X...", Drum.HAT_CLOSED to "..x...x...x...x."),
        fill = listOf(Drum.KICK to "X...X...X.X.X.X.", Drum.CLAP to "....X.......X...", Drum.SNARE to "........x..x..xx"),
        extra = listOf(Drum.COWBELL to "x..x..x...x.x...", Drum.RIDE to "x...x...x...x...", Drum.RIM to "..x..x....x..x.."),
    )

    // O tema corre no andamento da pista. No último drop ele dobra de velocidade, como o original faz no fim.
    val KOROBEINIKI = Version(
        48, "eb48-korobeiniki-hardbass", "Korobeiniki Hardbass", "Korobeiniki Hardbass", "korobeiniki", ClubStyles.HARDSTYLE, 155, 4,
        ScaleKind.HARMONIC_MINOR, shift = 2, genre = "Hardbass",
        chords = mapOf(
            'a' to "i | i | V7 | i | iv | i | V7 | i",
            'b' to "i | iv6 | i | V7 | i | iv6 | i | V7",
            'r' to "i | V7 i | iv i | V7 i",
            'u' to "i | i | V7 | V7",
            'f' to "i | i i i V7 | V7 | i",
        ),
        themes = mapOf(
            "feira" to listOf(bars(3, 10)),
            "canto" to listOf(bars(19, 26)),
            "feiraAlta" to listOf(bars(3, 10, octave = 1)),
            "cantoAlto" to listOf(bars(19, 26, octave = 1)),
            "correria" to listOf(bars(3, 10, 0.5)),
            "correriaAlta" to listOf(bars(3, 10, 0.5, octave = 1)),
            "fim" to listOf(Cut(9, 0.0, 10, 5.0, 1.0, 28.0, hold = 64.0)),
        ),
        form = """
            I 16 a: _ _ feira
            A 16 ab: feira canto
            U 8 au
            D/A 16 ab: feira canto
            K 16 ba: canto feira
            U 8 au
            D/A 16 ab: feira cantoAlto
            D/B 16 rra: correria correriaAlta feiraAlta
            O 8 af: _ fim
        """,
        layers = with(ClubStyles.HARDSTYLE) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(
                    Role.ARPEGGIO, "donk", "..11 1111 .. 1122 .... .. 22.. 2222 11", "..0...1...0...2.", "..0..01...0..12.",
                    sound = { it.copy(gainDb = 0f, reverb = 0.05f, delay = 0f, drive = 0.3f, pan = 0f) }, velocity = 100,
                ),
                use(Role.BASS, "bass-reese", "..11 1111 .. 1111 .... .. 1111 1111 11"),
                use(Role.DRUMS, Kit.HARD.id, "llmm mmmm ## mmxx .... ## xxxx xxxx ml"),
                use(Role.PAD, "synth-choir", "11.. ..11 11 ..11 1111 11 ..11 ..11 11"),
                double("supersaw", ".... .... .. 1111 .... .. 1111 1111 ..", semitones = 0, gain = -6f),
                double("lead-hoover", ".... .... .. .... .... .. 11.. 1111 ..", semitones = -12, gain = -6f),
            ) + fx("fx-siren", "fx-impact", "fx-downlifter", gain = -11f)
        },
        voices = listOf(
            // Sanfoninha de teclado: o começo do tema repetido no acorde.
            motif("square", ".... 1111 11 .... ..11 11 ..11 ..11 ..", Cell("feira", 0, 16), center = 64, gain = -11f, gate = 1.0,
                pan = 0.35f),
        ),
        factPt = "O hardbass nasceu em São Petersburgo no fim dos anos 1990, na mesma Rússia desta canção de mascates.",
        factEn = "Hardbass was born in Saint Petersburg in the late 1990s, in the same Russia as this pedlars' song.",
        bass = listOf("..R...R...R...R.", "..R..RR...R..RR."), groove = HARDBASS,
        levels = mapOf(SectionKind.BREAK to Level(-2f)),
    )

    // Bumbo de house, ganzá de semicolcheias e as peças da roda entrando por cima.
    private val SAMBA_HOUSE = Groove(
        lines = listOf(Drum.KICK to "X...X...X...X...", Drum.CLAP to "....X.......X...", Drum.HAT_OPEN to "..x...x...x...x.",
            Drum.SHAKER to "xooxxooxxooxxoox"),
        light = listOf(Drum.KICK to "X...X...X...X...", Drum.SHAKER to "xooxxooxxooxxoox"),
        fill = listOf(Drum.KICK to "X...X...X.......", Drum.CLAP to "....X.......X...", Drum.SNARE to "......x.xx.xx.xx",
            Drum.SHAKER to "xooxxooxxoox...."),
        extra = listOf(Drum.RIDE to "..x...x...x...x.", Drum.RIM to "x..x..x...x.x..."),
    )

    // Metade da duração: a síncope escrita em colcheias volta a ser semicolcheia de samba. Na pausa ela se ouve no valor original.
    val SAMBA_LELE = Version(
        49, "eb49-samba-lele-samba-house", "Samba Lelê Samba House", "Samba Lelê Samba House", "samba-lele", ClubStyles.CHICAGO_HOUSE, 126,
        10, ScaleKind.MAJOR, shift = 0, genre = "Samba house",
        chords = mapOf(
            'a' to "I V7 | V7 I | I V7 | V7 I",
            'v' to "I VI7 ii7 V7 | ii7 V7 I I | I VI7 ii7 V7 | ii7 V7 I I",
            'l' to "I | V7 | V7 | I | I | V7 | V7 | I",
            'w' to "I I7 IV V7 | ii7 V7 I I | I I7 IV V7 | ii7 V7 I I",
            'u' to "I V7 | V7 I | V7 | V7",
            'f' to "I | I | V7 | I",
        ),
        themes = mapOf(
            "verso" to listOf(bars(3, 10, 0.5)),
            "refrao" to listOf(bars(11, 18, 0.5)),
            "volta" to listOf(bars(19, 26, 0.5)),
            "refrao2" to listOf(bars(27, 34, 0.5)),
            "refraoLargo" to listOf(bars(11, 18)),
            "conversa" to listOf(bars(3, 10)),
            // Pergunta sozinha: a resposta de cada frase vem de outra voz, como numa roda.
            "chamada" to listOf(bars(19, 20, 0.5), bars(23, 24, 0.5, 32.0), bars(11, 12, 0.5, 64.0), bars(15, 16, 0.5, 96.0)),
            "fim" to listOf(Cut(7, 0.0, 10, 1.0, 0.5, 24.0, hold = 64.0)),
        ),
        form = """
            I 16 a: _ _ _ verso
            A 16 aav: verso refrao chamada
            U 8 au
            D/A 16 awvw: verso refrao2 volta refrao2
            K 16 l: conversa refraoLargo
            U 8 au
            D/A 16 wvl: refrao2 volta refraoLargo
            D/B 8 vw: volta refrao2
            O 8 af: _ fim
        """,
        layers = with(ClubStyles.CHICAGO_HOUSE) {
            listOf(
                use(Role.MELODY, "house-organ", sound = { it.copy(reverb = 0.2f) }),
                use(Role.HARMONY, "piano", ".... 1111 .. 1122 ..33 .. 22.. 22 1.", "x..x..x...x.x...", "x..x..x..x..x-..",
                    "..x..x...x..x..."),
                use(Role.BASS, "bass-pluck", "..11 1111 .. 1122 .... .. 2233 22 11"),
                use(Role.SUB, "sub", "..11 1111 .. 1111 .... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm ## mmxx .... ## xxxx xx ml"),
                perc(
                    Kit.TAMBORZAO, "mmmm ..mm mm mmmm .... mm mmmm mm mm",
                    Drum.TAMBORIM to "X,x,xX,x,X,x,xX,|X,x,xX,x,X,x,xo,|X,x,xX,x,X,x,xX,|x,Xo,X,x,xX,oxXo",
                    Drum.TAMBOURINE to "Xo,oxo,xXo,oxo,x|Xo,oxo,xXo,xxoox", gain = -10.6f, pan = 0.2f,
                ),
                perc(
                    Kit.TAMBORZAO, ".... .... .. ..mm .... .m ..mm mm ..",
                    Drum.AGOGO_HIGH to "X.x...x..x......|X.x...x..x....o.|X.x...x..x......|X.x..x..x.......",
                    Drum.AGOGO_LOW to "....X......x.x..|....X......x.x..|....X......x.x..|....X.....x.X.o.",
                    Drum.CUICA_HIGH to "......x.......x.|..............x.|......x.......x.|..o...x.........",
                    Drum.CUICA_LOW to "................|......x.........|................|..........x..X..", gain = -15.8f, pan = -0.3f,
                ),
                use(Role.PAD, "synth-strings", "11.. .... 11 ..11 11.. 11 ..11 11 11"),
            ) + fx("fx-sweep", "fx-impact", "fx-downlifter", gain = -10f)
        },
        voices = listOf(
            // Verso e refrão têm a mesma harmonia. A pausa canta um, depois o outro; no segundo drop os dois soam juntos.
            quote("string-pluck", ". | _ _ resposta | . | . | . | . | _ _ conversa | . | .", octave = 1, gain = -1.5f, pan = 0.3f,
                own = mapOf("resposta" to listOf(bars(21, 22, 0.5, 16.0), bars(25, 26, 0.5, 48.0), bars(13, 14, 0.5, 80.0),
                    bars(17, 18, 0.5, 112.0)))),
            // A segunda voz do trombone e as respostas da flauta, como no original.
            quote("synth-brass", ". | . | . | . | . | . | longa terca | terca longa | .", gain = -5f, pan = -0.15f,
                own = mapOf("terca" to listOf(bars(19, 26, 0.5)), "longa" to listOf(bars(27, 34, 0.5))), track = 1),
            quote("synth-flute", ". | . | . | _ flauta _ flauta | . | . | flauta | _ flauta | .", gain = -6f, pan = 0.25f,
                own = mapOf("flauta" to listOf(bars(27, 34, 0.5))), track = 2),
            motif("pluck", ".... .... 11 1111 .... 11 ..11 11 1.", Cell("refrao", 0, 16), center = 74, gain = -10f, gate = 1.0,
                pan = -0.35f),
        ),
        factPt = "O samba virou gênero de disco em 1917, com Pelo Telefone. O house só surgiria décadas depois, em Chicago.",
        factEn = "Samba became a recorded genre in 1917 with Pelo Telefone. House only came decades later, in Chicago.",
        mood = Mood.HAPPY, swing = 0.15f,
        levels = mapOf(SectionKind.BUILD to Level(-2.5f, -2f)),
    )

    // Dois compassos de 2/4 por compasso, no tamborzão. O buraco depois de "gato-to" é onde a percussão responde.
    val GATO = Version(
        50, "eb50-atirei-o-pau-no-gato-funk-carioca", "Atirei o Pau no Gato Funk Carioca", "Atirei o Pau no Gato Baile Funk",
        "atirei-o-pau-no-gato", ClubStyles.FUNK_CARIOCA, 130, 5, ScaleKind.MAJOR, shift = 5,
        chords = mapOf(
            'g' to "I | I VI7 | ii7 V7 | I I7 | IV #iv°7 | I VI7 | ii V7 | I",
            'h' to "I | iii7 VI7 | ii7 V7 | vi7 I7 | IV #iv°7 | I VI7 | ii7 V7 | I",
            'l' to "I | I | I | VI7 | ii7 | V7 | I | I7",
            'm' to "IV | #iv°7 | I | VI7 | ii | V7 | I | I",
            'p' to "I | I VI7 | ii7 V7 | I I7 | IV #iv°7 | I VI7 | ii V7 | I VI7",
            'n' to "II | II VII7 | iii7 VI7 | II II7 | V #v°7 | II VII7 | iii VI7 | II V",
            'u' to "I | I VI7 | ii7 V7 | I | IV | IV | V7 | V7",
            'f' to "I | I VI7 | ii V7 | I",
        ),
        themes = mapOf(
            "gato" to listOf(bars(3, 18)),
            "gato2" to listOf(bars(19, 33)),
            // A terceira volta sobe um tom, e o último acorde dela já é a dominante da volta para casa.
            "gatoSol" to listOf(bars(35, 49)),
            "miado" to listOf(bars(3, 10, 2.0)),
            "chica" to listOf(bars(11, 18, 2.0, upbeat = 4.0)),
            // Metade das frases: a outra metade fica para a voz que responde.
            "pergunta" to listOf(Cut(3, 0.0, 6, 4.0, 1.0, 0.0), Cut(8, 4.0, 10, 4.0, 1.0, 40.0), Cut(12, 4.0, 14, 4.0, 1.0, 72.0)),
            "fim" to listOf(Cut(13, 0.0, 17, 1.0, 1.0, 16.0, hold = 64.0)),
        ),
        form = """
            I 16 g: _ _ gato
            A 16 gm: gato chica
            U 8 u
            D/A 16 gh: gato pergunta
            K 8 l: miado
            U 8 u
            D/A 16 pn: gato gatoSol
            D/B 8 h: gato2
            O 8 gf: _ fim
        """,
        layers = with(ClubStyles.FUNK_CARIOCA) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(Role.HARMONY, "synth-brass", ".... ..11 .. 1122 .. .. ..22 22 1.", "x..x..x.........", "...x..x.....x..."),
                use(Role.BASS, "bass-808", "..11 1111 .. 1111 .. .. 2222 22 11", sound = { it.copy(legato = false) }),
                use(Role.DRUMS, Kit.TAMBORZAO.id, "llmm mmmm ## mmxx .. ## xxxx xx ml"),
                use(Role.ARPEGGIO, "mallet", "11.. 11.. 11 .... 11 11 11.. 11 1.", "0..1..2...1.0...", "...0..1.....2.1."),
                use(Role.PAD, "synth-choir", ".... .... 11 ..11 .1 11 ..11 11 11"),
                double("chip-lead", ".... ..11 .. ..11 .. .. 1111 11 ..", semitones = 0, gain = -7f),
                perc(
                    Kit.BREAKS, ".... .... .. ..mm .. .. mm.. mm ..",
                    Drum.AGOGO_HIGH to "X..x..x.........|X..x..x...,.....|X..x..x.........|X..x..x..x......",
                    Drum.AGOGO_LOW to "..........X.x...|............X.o.|..........X.x...|............X.x.",
                    // O gato: um miado para baixo, outro para cima.
                    Drum.CUICA_LOW to "..............x.|................|..............x.|..........X.....",
                    Drum.CUICA_HIGH to "................|.............x..|................|................", gain = -15f, pan = -0.25f,
                ),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            quote("lead-hoover", ". | . | . | _ _ resposta | . | . | . | . | .", octave = -1, gain = -0.5f, pan = -0.2f,
                own = mapOf("resposta" to listOf(Cut(6, 4.0, 8, 4.0, 1.0, 24.0), Cut(10, 4.0, 12, 4.0, 1.0, 56.0),
                    Cut(14, 4.0, 18, 0.0, 1.0, 88.0)))),
            // A segunda voz do trompete e os arpejos do xilofone, como no original.
            quote("supersaw", ". | . | . | . | . | . | _ _ segunda | . | .", gain = -6f, pan = 0.25f,
                own = mapOf("segunda" to listOf(bars(35, 49))), track = 1),
            quote("glass", ". | . | . | . | . | . | . | xilofone | .", octave = -1, gain = -5f, pan = -0.3f,
                own = mapOf("xilofone" to listOf(bars(19, 33))), track = 2),
            // Vozeirão que repete a cabeça do tema como resposta de baile.
            motif("synth-brass", ".... .... .1 1111 .. .1 11.. 11 ..", Cell("gato", 0, 16), center = 60, gain = -8f, gate = 1.2,
                pan = 0.2f),
        ),
        factPt = "Antes do tamborzão, a base mais comum dos bailes era um trecho de 808 Volt, do DJ Battery Brain.",
        factEn = "Before the tamborzão, the most common beat at the parties was a loop of 808 Volt, by DJ Battery Brain.",
        mood = Mood.FUNNY,
        // Onde estas camadas cobriam a melodia.
        rides = listOf(
            Ride(Role.ARPEGGIO, "mallet", 89..96, -6f), Ride(Role.PAD, "synth-choir", 89..96, -6f),
            Ride(Role.DRUMS, Kit.TAMBORZAO.id, 9..24, -2.5f),
        ),
        levels = mapOf(SectionKind.INTRO to Level(2f, -4.5f), SectionKind.BREAK to Level(-1.5f), SectionKind.BUILD to Level(-2.5f, -2f)),
    )

    val all = listOf(ENTERTAINER, HABANERA, SHCHEDRYK, KOROBEINIKI, SAMBA_LELE, GATO)
}
