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

/** Palco: balé, ópera e música de cena que foram parar na pista. */
object StageVersions {
    // O original já é uma única subida, do pizzicato grave à orquestra inteira. Aqui o andamento cresce de 130 a 150, um degrau a cada
    // 4 compassos, e o tema sobe de oitava pelo caminho.
    val MOUNTAIN = Version(
        39, "eb39-gruta-do-rei-psytrance", "Na Gruta do Rei da Montanha Psytrance", "Hall of the Mountain King Psytrance",
        "rei-da-montanha", ClubStyles.PSYTRANCE, 130, 4, ScaleKind.HARMONIC_MINOR, shift = 5, lastBpm = 150,
        chords = mapOf(
            't' to "i | i° vø | i | bIII",
            'q' to "V | V+ V | V | V+ V",
            'l' to "i | i | i° | vø | i | i | bIII | bIII",
            'u' to "V | V+ V | V | V",
            'f' to "i | i | i V | i",
            'c' to "i | i° vø | i bVI | i bVI",
            'd' to "i°7 | i°7 | bVI i | V i",
        ),
        themes = mapOf(
            "grave" to listOf(bars(2, 5)),
            "tema" to listOf(bars(6, 9)),
            "agudo" to listOf(bars(6, 9, octave = 1)),
            "quinta" to listOf(bars(10, 13)),
            "quinta2" to listOf(bars(14, 17)),
            "quinta3" to listOf(bars(58, 61)),
            "cheio" to listOf(bars(46, 49)),
            // Os golpes secos do fim da peça, com a corrida entre eles.
            "golpes" to listOf(bars(74, 77)),
            "lento" to listOf(bars(6, 9, 2.0)),
            "fim" to listOf(Cut(76, 0.0, 77, 9.0, 1.0, 24.0, hold = 64.0)),
        ),
        form = """
            I 16 t: _ _ grave grave
            A 16 tqtq: grave quinta tema quinta2
            U 8 qu: quinta quinta2
            D/A 16 ttqt: tema agudo quinta2 agudo
            K 16 lt: lento grave grave
            U 8 qu: quinta quinta2
            D/A 16 tqct: tema quinta2 cheio agudo
            D/B 8 qd: quinta3 golpes
            O 8 tf: grave fim
        """,
        layers = with(ClubStyles.PSYTRANCE) {
            listOf(
                use(Role.MELODY, "lead-sharp", sound = { it.copy(delay = 0.15f, drive = 0.1f) }),
                use(
                    Role.ARPEGGIO, "square", "...1 1111 22 1122 ..33 22 22.. 33 1.", "0.12.01.2.10.213", "01.2.0.1302.1.0.",
                    "0.0.3.1.0.2.1.3.", motions = listOf(
                        Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.WAVE, 350f, 6000f, 8),
                        Motion(AutomationTarget.RESONANCE, Motion.Shape.WAVE, 0.2f, 0.75f, 4),
                    ),
                ),
                use(Role.BASS, "bass-gallop", ".111 1111 .. 1111 .... .. 1122 22 11"),
                use(Role.DRUMS, Kit.TECHNO.id, "llmm mmmm ## mmxx .... ## xxxx xx ml"),
                use(Role.PAD, "pad-dark", "11.. .... 11 ..11 1111 11 ..11 11 11"),
                double("theremin", ".... .... .1 ..11 .... .1 1111 11 ..", semitones = 0, gain = -9f),
                double("lead-hoover", ".... .... .. .... .... .. 11.. 11 ..", semitones = 0, gain = -7f),
                perc(Kit.TR909, ".... ..mm .. mmmm .... .. mm.. mm m.", Drum.CONGA_MUTE to "...x..x..x....x.",
                    Drum.SHAKER to "xoo,xoo,xoo,xoo,",
                    gain = -9f, pan = -0.25f),
            ) + fx("fx-siren", "fx-impact", "fx-downlifter", gain = -10f)
        },
        voices = listOf(
            // Os acordes da orquestra que respondem a cada golpe final.
            quote("supersaw", ". | . | . | . | . | . | . | _ tutti | .", own = mapOf("tutti" to listOf(bars(74, 77))), track = 4,
                gain = -0.5f, lowCut = 250f),
            // Os pés dos trolls: só as colcheias da cabeça do tema, uma oitava abaixo.
            motif("string-pluck", "..11 .... 11 .... 1111 11 ..11 11 ..", Cell("grave", 0, 16), center = 52, gain = -7f, gate = 1.0),
        ),
        factPt = "Grieg dizia não suportar ouvir esta peça, que para ele cheirava a esterco de vaca.",
        factEn = "Grieg said he could not bear to hear this piece, which to him reeked of cowpats.",
        mood = Mood.RESTLESS,
        // Nos golpes a melodia dá só duas notas por compasso: quem segura o fim da corrida é o acompanhamento.
        rides = listOf(
            Ride(Role.MELODY, "lead-sharp", 97..100, -1.3f), Ride(Role.DRUMS, Kit.TECHNO.id, 101..104, 3.9f, 4.9f),
            Ride(Role.BASS, "bass-gallop", 101..104, 3.9f, 4.9f), Ride(Role.DRUMS, Kit.TR909.id, 101..104, 4f),
            Ride(Role.ARPEGGIO, "square", 101..104, 7f), Ride(Role.COUNTER, "string-pluck", 101..104, 7f),
            Ride(Role.COUNTER, "lead-hoover", 101..104, 3f),
        ),
    )

    // O tema entra na velocidade dele: só o andamento é que passa de 82 para 126. A escalada da segunda parte serve de subida.
    val SWAN = Version(
        40, "eb40-lago-dos-cisnes-progressive-house", "O Lago dos Cisnes Progressive House", "Swan Lake Progressive House",
        "lago-dos-cisnes", ClubStyles.PROGRESSIVE_HOUSE, 126, 11, ScaleKind.NATURAL_MINOR, shift = 0,
        chords = mapOf(
            'a' to "i iv7 | i | i iv7 | i iv7 | i bVI | i | i iv7 | i",
            'v' to "bVII bVII7 | v | iv | II7 i | v | iv bVI7 | bII bII7 | II7 V7",
            'u' to "bVII bVII7 | v | iv | II7 i | v | iv bVI7 | bII bII7 | V7",
            'l' to "i | iv7 | i | i | i | iv7 | i | i",
            'f' to "i | i | i bVII7 | i",
            'd' to "bII iv | V iv | bII iv | V iv | bII | iiø V7 | bII | iiø V7",
        ),
        themes = mapOf(
            "cisne" to listOf(bars(2, 9)),
            "voo" to listOf(bars(10, 13), bars(15, 18, at = 64.0)),
            // O clímax em tercinas da orquestra inteira.
            "drama" to listOf(bars(34, 41)),
            "lago" to listOf(bars(2, 4, 2.0), Cut(5, 0.0, 5, 1.0, 2.0, 96.0, hold = 111.0)),
            "fim" to listOf(Cut(7, 0.0, 9, 1.0, 1.0, 16.0, hold = 64.0)),
        ),
        form = """
            I 16 a: _ _ cisne
            A 16 av: cisne voo
            U 8 u: voo
            D/A 16 av: cisne voo
            K 16 la: lago cisne
            U 8 u: voo
            D/A 16 ad: cisne drama
            D/B 8 v: voo
            O 8 af: _ fim
        """,
        layers = with(ClubStyles.PROGRESSIVE_HOUSE) {
            listOf(
                use(Role.MELODY, "lead-soft", sound = { it.copy(reverb = 0.4f) }),
                use(Role.HARMONY, "supersaw", ".... .... .. ..11 .... .1 ..22 22 1.", "x--x--x-x--x--x-", "x-..x-..x-x-..x-"),
                use(Role.ARPEGGIO, "pluck", ".111 1111 11 2222 ..11 11 22.. 22 11", "0-2-1-3-2-1-3-2-", "0.12.3.10.12.3.2"),
                use(Role.BASS, "bass-synthwave", "..11 1111 .. 1111 .... .. 2222 22 11"),
                use(Role.SUB, "sub", "..11 1111 .. 1111 .... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm ## mmxx .... ## xxxx xx ml"),
                use(Role.PAD, "synth-strings", "1111 ..11 11 .... 1111 11 11.. 11 11"),
                double("supersaw", ".... .... .. ..11 .... .. 1111 11 ..", semitones = 0, gain = -5f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // O balanço si-dó-ré-mi da segunda metade do compasso vira o eco das cordas.
            motif("string-pluck", ".... 1111 .. 1111 .... .. ..11 11 ..", Cell("cisne", 0, 16), center = 59, gain = -10f, pan = 0.35f),
            quote("synth-flute", ". | . | . | . | lago cisne | . | . | . | .", octave = 0, gain = -5f, duck = 0f, reverb = 0.5f),
        ),
        factPt = "Quase toda companhia dança hoje a versão de 1895, de Petipa e Ivanov, e não a da estreia.",
        factEn = "Most companies today dance the 1895 version by Petipa and Ivanov, not the original staging.",
        mood = Mood.DREAMY,
        levels = mapOf(SectionKind.INTRO to Level(1.5f, -4.5f)),
    )

    // Cada compasso de 2/4 enche um de 4/4: no meio tempo do trap, a pulsação (70) fica perto da do original (78).
    val SUGAR = Version(
        41, "eb41-fada-acucarada-trap", "Dança da Fada Açucarada Trap", "Dance of the Sugar Plum Fairy Trap", "fada-acucarada",
        ClubStyles.TRAP, 140, 4, ScaleKind.HARMONIC_MINOR, shift = 0,
        chords = mapOf(
            'a' to "i iv7 | i°7 I7 | i°7 bvi°7 | iv7 i7 | bVI7 iv°7 | bVI II7 | iiiø II7 | V",
            'b' to "i iv7 | i°7 I7 | i°7 bvi°7 | iv7 i7 | II7 | I7 | bVII7 | V7 i",
            'u' to "i | i | iv | iv | bVI | II7 | V | V",
            'f' to "i | i bVII7 | bVII7 V7 | i",
            'k' to "i | iv7 iv6 | i°7 | I7 | i°7 | bvi°7 | iv7 | i7 | " +
                "bVI7 | iv°7 | bVI i | #iv°7 | iiiø | II7 | V | V",
            'm' to "IV7 | viø V | i viø | bVII v7 | IV7 | viø V | i viø | bVII v7",
            's' to "IV7 viø | ii7 V7 | IV7 i | iv V | II7 | I7 | bVII7 | V7 i",
        ),
        themes = mapOf(
            "fada" to listOf(bars(5, 12, 2.0)),
            "fada2" to listOf(bars(13, 20, 2.0)),
            // A pausa ouve o tema na metade desta velocidade. O último drop responde com o meio da dança e a subida dele até o Si.
            "sonho" to listOf(bars(5, 12, 4.0)),
            "ponta" to listOf(bars(21, 28, 2.0)),
            "subida" to listOf(bars(29, 32, 2.0)),
            "cauda" to listOf(bars(17, 20, 2.0)),
            "fim" to listOf(Cut(19, 2.0, 20, 5.0, 2.0, 24.0, hold = 64.0)),
        ),
        form = """
            I 8 a: fada
            A 16 ab: fada fada2
            U 8 u
            D/A 16 ab: fada fada2
            K 16 k: sonho
            U 8 u
            D/A 16 am: fada ponta
            D/B 8 s: subida cauda
            O 8 uf: _ fim
        """,
        layers = with(ClubStyles.TRAP) {
            listOf(
                use(Role.MELODY, "bell"),
                use(Role.ARPEGGIO, "string-pluck", ".. ..11 11 .... ..11 11 ..22 22 1.", "0-1-2-3-0-1-2-3-", "0.12.3.00.12.3.2"),
                use(Role.BASS, "bass-808", ".. 1111 .. 1111 .... .. 2222 22 11", sound = { it.copy(legato = false) }),
                use(Role.DRUMS, Kit.TRAP.id, ".l llmm ## mmxx .... ## xxxx xx ml"),
                use(Role.PAD, "synth-choir", ".1 .... 11 ..11 1111 11 ..11 11 11"),
                use(Role.HARMONY, "synth-brass", ".. .... .1 1122 .... .1 22.. 22 1.", "x-....x-........", "x-..x-....x-...."),
                double("lead-hoover", ".. .... .. 1111 .... .. 1111 11 ..", semitones = -12, gain = -5f),
                double("glass", "11 .... .. .... 1111 .. 11.. 11 1.", semitones = 0, gain = -9f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // O clarone que desce no original responde aqui, com um timbre rasgado, no buraco do primeiro tempo.
            motif("bass-growl", ".. .... .. 1111 .... .. 11.. 11 ..", Cell("fada", 8, 16), center = 48, gain = -9f, gate = 1.5,
                pan = -0.2f),
        ),
        factPt = "Antes da Fada, Tchaikovsky já tinha usado a celesta em outra obra: a balada sinfônica O Voivoda.",
        factEn = "Before the Sugar Plum Fairy, Tchaikovsky had already used the celesta in his symphonic ballad The Voyevoda.",
        bass = listOf("R-----R-R-------|..R---R-R-R-....", "R-----R-R-----R-|..R---R-R-R-R-.."),
        mood = Mood.MYSTERIOUS,
        levels = mapOf(SectionKind.BUILD to Level(-4f, -3.5f)),
    )

    /** Galope em tercinas: três golpes por tempo, com o do meio calado, como os cavalos do original. */
    private val GALLOP = Groove(
        lines = listOf(Drum.KICK to "X..X..X..X..", Drum.CLAP to "...X.....X..", Drum.HAT_CLOSED to "x.xx.xx.xx.x",
            Drum.HAT_OPEN to "..o..o..o..o"),
        light = listOf(Drum.KICK to "X..X..X..X..", Drum.HAT_CLOSED to "x.ox.ox.ox.o"),
        fill = listOf(Drum.KICK to "X..X..X.....", Drum.CLAP to "...X.....X.X", Drum.SNARE to "......x.xxxx"),
        extra = listOf(Drum.RIDE to "x..x..x..x..", Drum.TAMBOURINE to "o.xo.xo.xo.x", Drum.TOM_LOW to "...........x|.........x.x"),
    )

    // O original é em 9/8: três tempos de três colcheias. Cada compasso toma três tempos do 4/4, em tercinas, e no quarto tempo o
    // baixo rasgado responde.
    val VALKYRIES = Version(
        42, "eb42-valquirias-electro-house", "Cavalgada das Valquírias Electro House", "Ride of the Valkyries Electro House", "valquirias",
        ClubStyles.ELECTRO_HOUSE, 128, 4, ScaleKind.NATURAL_MINOR, shift = 5,
        chords = mapOf(
            'c' to "i | i bIII | bIII bVII | bIII V7",
            'd' to "i | i bIII | bIII bVII | V7",
            'r' to "bIII | bIII | v II | V",
            'g' to "bII bVI bVI bVI | bII bVI bVI bVI | iv bII V V | i",
            'm' to "I | I | iii | iii",
            'n' to "iii | iii | V II | V",
            'u' to "bII bVI bVI bVI | bII bVI bVI bVI | iv bII V V | i/5",
            'f' to "i | bIII | bVII V i i | i",
        ),
        themes = mapOf(
            "cavalgada" to ride(5, 8),
            "resposta" to ride(34, 37),
            "chamado" to ride(19, 22),
            "maior" to ride(52, 55),
            "maior2" to ride(56, 59, upbeat = 0.0),
            "fim" to listOf(Cut(5, -2.0, 5, 13.0, 2.0 / 3, 40.0, hold = 64.0)),
        ),
        form = """
            I 16 cdcc: _ _ _ cavalgada
            A 16 crgg: cavalgada resposta chamado chamado
            U 8 gu: chamado chamado
            D/A 16 crcr: cavalgada resposta cavalgada resposta
            K 12 gcg: chamado cavalgada chamado
            U 8 gu: chamado chamado
            D/A 16 crcr: cavalgada resposta cavalgada resposta
            D/B 8 mn: maior maior2
            O 8 cf: cavalgada fim
        """,
        layers = with(ClubStyles.ELECTRO_HOUSE) {
            listOf(
                use(Role.MELODY, "lead-sharp", sound = { it.copy(reverb = 0.3f) }, motions = opening(1800f, 13000f)),
                use(Role.HARMONY, "square", ".... ..11 .. 1111 ... .. 22.. 22 1.", "x..x..x.....", "x.xx.xx....."),
                use(Role.BASS, "bass-growl", "..11 1111 .. 1212 ... .. 2222 22 11"),
                use(Role.SUB, "sub", "..11 1111 .. 1111 ... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm ## mmxx ... ## xxxx xx ml"),
                use(Role.PAD, "synth-strings", "111. ..11 11 ..11 111 11 ..11 11 11"),
                double("synth-brass", ".... ..11 .. 1111 ... .. 11.. 11 ..", semitones = -12, gain = -3f),
                double("supersaw", ".... .... .1 .... ... .1 ..11 11 ..", semitones = 0, gain = -6f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            // A fanfarra chega primeiro nos metais, já no primeiro compasso.
            quote("synth-brass", "cavalgada | . | . | . | . | . | . | . | .", octave = -1, gain = -4f, motions = opening(1600f, 11000f)),
            // As cordas que galopam por baixo: a célula longa-curta-média do tema, sem parar.
            motif("chord-stab", "1111 1111 11 1111 ..1 11 1111 11 1.", Cell("cavalgada", 0, 4), center = 64, gain = -10f, gate = 1.0,
                pan = -0.3f),
        ),
        factPt = "No filme Apocalypse Now, de 1979, helicópteros atacam ao som da Cavalgada em alto-falantes.",
        factEn = "In the 1979 film Apocalypse Now, helicopters attack with the Ride playing on loudspeakers.",
        bass = listOf("R.RR.RR..RRR", "R.RR.8R.RRR8"), groove = GALLOP, levels = mapOf(SectionKind.BREAK to Level(-1f)),
    )

    private fun ride(from: Int, to: Int, upbeat: Double = 2.0) =
        listOf(bars(from, from, 2.0 / 3, upbeat = upbeat, trim = 2.0)) + barByBar(from + 1, to, 2.0 / 3, at = 16.0)

    // Semicolcheias a 165, contra 150 do original. O bumbo quebrado do jungle corre junto; na pausa o voo passa à metade da velocidade.
    val BUMBLEBEE = Version(
        43, "eb43-voo-do-besouro-jungle", "O Voo do Besouro Jungle", "Flight of the Bumblebee Jungle", "voo-do-besouro", ClubStyles.JUNGLE,
        165, 0, ScaleKind.HARMONIC_MINOR, shift = -2,
        chords = mapOf(
            'm' to "V | V7 | V7 | i",
            'z' to "i | i | i iv i V7 | i iv i V7",
            'w' to "i | i | iv | V7",
            'y' to "iv | iv | iv bVII iv I7 | iv bVII iv I7",
            'b' to "I bII | I bII | I | bVI",
            'c' to "IV | IV bV | IV | bII",
            'd' to "i bVI ii iv | I V7 | i bVI ii iv | I V7",
            'e' to "iv | iv | iv bVII iv I7 | iv iv i V7",
            'l' to "i | i | i | i | i iv | i V7 | i iv | i V7",
            'u' to "V | V7 | V7 | V7",
            'f' to "i | i | V7 | i",
        ),
        themes = mapOf(
            "mergulho" to listOf(bars(1, 4)),
            "zumbido" to listOf(bars(4, 7)),
            "zumbido2" to listOf(bars(8, 11)),
            "abelha" to listOf(bars(12, 15)),
            "abelha2" to listOf(bars(16, 19)),
            // O voo volta uma oitava acima, como no fim do original, e depois despenca.
            "alto" to listOf(bars(30, 33)),
            "alto2" to listOf(bars(34, 37)),
            "queda" to listOf(bars(40, 43)),
            "lento" to listOf(bars(4, 7, 2.0)),
            "fim" to listOf(Cut(48, 4.0, 50, 1.0, 1.0, 16.0, hold = 64.0)),
        ),
        form = """
            I 16 zwzm: _ _ _ mergulho
            A 16 zyzy: zumbido zumbido2 zumbido zumbido2
            U 8 zu: _ mergulho
            D/A 16 zyby: zumbido zumbido2 abelha zumbido2
            K 16 lzz: lento _ zumbido
            U 8 zu: _ mergulho
            D/A 16 zebc: alto alto2 abelha abelha2
            D/B 8 dm: queda mergulho
            O 8 zf: _ fim
        """,
        layers = with(ClubStyles.JUNGLE) {
            listOf(
                use(Role.MELODY, "lead-sharp", sound = { it.copy(reverb = 0.15f, delay = 0.08f) }),
                use(Role.HARMONY, "house-organ", ".... 1111 .. 1111 ..11 .. 22.. 22 1.", "....x.......x...", "....x..x....x..."),
                use(Role.BASS, "bass-round", "..11 1111 .. 1111 .... .. 2222 22 11"),
                use(Role.DRUMS, Kit.BREAKS.id, "llmm mmmm ## mmxx .... ## xxxx xx ml"),
                use(Role.PAD, "pad-air", "1111 ..11 11 ..11 1111 11 ..11 11 11"),
                double("square", ".... .... .. .... .... .. 1111 11 ..", semitones = 0, gain = -8f),
                // Um fio de cordas por harmonia, sempre em nota do acorde: um desenho só, fixo, raspava nos acordes da abelha.
                riff(
                    "synth-strings", ".... .... .. 1232 .... .. ..34 56 ..",
                    "g5:16 | eb5:16 | eb5:4 f5:4 eb5:4 d5:4 | g5:4 ab5:4 g5:8", "ab5:16 | c6:16 | ab5:4 bb5:4 ab5:4 g5:4 | c6:4 bb5:4 c6:8",
                    "g5:8 ab5:8 | g5:8 ab5:8 | g5:16 | ab5:8 c6:8", "a5:16 | a5:8 bb5:8 | a5:16 | ab5:16",
                    "g5:4 ab5:4 a5:4 ab5:4 | g5:8 f5:8 | g5:4 ab5:4 a5:4 ab5:4 | g5:8 f5:8", "b5:16 | d6:16 | b5:16 | g5:16",
                    gain = -13f, reverb = 0.5f, pan = -0.3f,
                ),
            ) + fx("fx-sweep", "fx-impact", "fx-downlifter", gain = -10f)
        },
        voices = listOf(
            // A flauta dobra a segunda frase uma oitava acima e responde sozinha no buraco da melodia. Atrasada, uma linha cromática
            // vira semitom contra ela mesma.
            quote("synth-flute", ". | . | . | . | _ segunda zumbido | . | . | . | .", octave = 1, gain = -8f, duck = 0f, pan = 0.4f,
                own = mapOf("segunda" to listOf(bars(6, 7, 2.0)))),
        ),
        factPt = "Em 1946 o besouro já tinha virado sucesso de pista: Bumble Boogie, no piano de Jack Fina.",
        factEn = "The bumblebee was already a dance hit in 1946: Bumble Boogie, with Jack Fina at the piano.",
        mood = Mood.RESTLESS,
        levels = mapOf(SectionKind.INTRO to Level(1.5f, -4.5f), SectionKind.BREAK to Level(-1f), SectionKind.BUILD to Level(-4f, -3.5f)),
    )

    // Dois compassos de 2/4 por compasso. A pausa toca o galope na metade da velocidade: é a piada de Saint-Saëns com as tartarugas.
    val CANCAN = Version(
        44, "eb44-can-can-eurodance", "Can-Can Eurodance", "Can-Can Eurodance", "can-can", ClubStyles.EURODANCE, 140, 9, ScaleKind.MAJOR,
        shift = -5,
        chords = mapOf(
            'g' to "I V7 | I vi7 | V7 | vi7 V7 | I V7 | I vi7 | V7 | I",
            'r' to "V7 I | IV I | V7 I | II7 V7",
            's' to "V7 I | I VI7 | V7 I | I VI7",
            'c' to "V7 I | V7 | V7 I | I",
            'l' to "I | V7 | I | vi7 | V7 | V7 | vi7 | V7 | I | V7 | I | vi7 | V7 | V7 | I | I",
            'u' to "V7 I | V7 | V7 | V7",
            'f' to "I | I V7 | V7 | I",
            'd' to "IV I7 | IV ii7 | I7 | ii7 I7 | IV I7 | IV ii7 | I7 | IV",
            'j' to "I iii7 | iii7 | I iii7 | iii7",
        ),
        themes = mapOf(
            "galope" to listOf(bars(5, 20)),
            "roda" to listOf(bars(21, 28)),
            "roda2" to listOf(bars(29, 36)),
            "pernas" to listOf(bars(37, 44)),
            // O galope em Ré, uma quarta acima: a mudança de tom é do próprio Offenbach.
            "galopeRe" to listOf(bars(46, 61, octave = 1)),
            "giro" to listOf(bars(109, 116)),
            "tartaruga" to listOf(bars(5, 20, 2.0)),
            "fim" to listOf(Cut(39, 0.0, 42, 1.0, 1.0, 24.0, hold = 64.0)),
        ),
        form = """
            I 16 g: _ _ galope
            A 16 grs: galope roda roda2
            U 8 cu: pernas _
            D/A 16 grs: galope roda roda2
            K 16 l: tartaruga
            U 8 cu: pernas _
            D/A 16 drs: galopeRe roda roda2
            D/B 8 jc: giro pernas
            O 8 gf: _ fim
        """,
        layers = with(ClubStyles.EURODANCE) {
            listOf(
                use(Role.MELODY, "lead-sharp"),
                use(Role.HARMONY, "piano", ".... 1111 .. 1122 ..11 .. 22.. 22 1.", "x..x..x.x..x..x.", "x.x..x..x.x..x.."),
                use(Role.BASS, "bass-pluck", "..11 1111 .. 1111 .... .. 2222 22 11"),
                use(Role.SUB, "sub", "..11 1111 .. 1111 .... .. 1111 11 11"),
                use(Role.DRUMS, Kit.TR909.id, "llmm mmmm ## mmxx .... ## xxxx xx ml"),
                use(Role.PAD, "synth-strings", "11.. ..11 11 ..11 1111 11 ..11 11 11"),
                double("supersaw", ".... .... .. 1111 .... .. 1111 11 ..", semitones = 0, gain = -6f),
                double("chip-lead", ".... .... .. .... .... .. ..11 11 ..", semitones = 12, gain = -11f),
            ) + fx("fx-riser", "fx-impact", "fx-downlifter")
        },
        voices = listOf(
            motif("pluck", ".111 .... 11 1111 .... 11 11.. 11 1.", Cell("roda", 0, 16), center = 69, gain = -10f, gate = 1.0, pan = 0.35f),
        ),
        factPt = "Saint-Saëns pôs este galope em câmera lenta para retratar tartarugas. A pausa desta versão faz o mesmo.",
        factEn = "Saint-Saëns slowed this galop right down to portray tortoises. The break in this version does the same.",
        mood = Mood.FUNNY,
        levels = mapOf(SectionKind.INTRO to Level(1.5f, -4.5f), SectionKind.BREAK to Level(-1.5f), SectionKind.BUILD to Level(-2.5f, -2f)),
    )

    val all = listOf(MOUNTAIN, SWAN, SUGAR, VALKYRIES, BUMBLEBEE, CANCAN)
}
