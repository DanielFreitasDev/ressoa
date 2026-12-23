package app.ressoa.songs.tones

import app.ressoa.songs.ToneKind.CALL
import app.ressoa.theory.Drum
import app.ressoa.theory.Key
import app.ressoa.theory.Kit
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Role.BASS
import app.ressoa.theory.Role.COUNTER
import app.ressoa.theory.Role.HARMONY
import app.ressoa.theory.Role.MELODY
import app.ressoa.theory.Role.PAD
import app.ressoa.theory.Role.ARPEGGIO

/** Doze chamadas: a melodia inteira cabe na primeira volta, e a ideia dela, no primeiro compasso. */
object CallTones {
    private val coconut = loop(
        "casca-de-coco", "Casca de Coco", "Coconut Shell", CALL, "Um baião batido em madeira oca: alguém chegou, vem ver.",
        bpm = 108.0, bars = 8, key = Key(2, false),
    ) {
        voice(
            MELODY, "marimba",
            """d6:3! d6:1 c6:2 a5:2 b5:3 g#5:1 a5:4 | r:2 a5:2 c6:2 a5:2 g#5:3 f#5:1 e5:4 | f#5:3 a5:1 g#5:2 b5:2 a5:3 c6:1 b5:4 |
               d6:2 r:2 d6:1 c6:1 a5:2 d5:4 r:4 | d6:3! d6:1 c6:2 a5:2 b5:3 g#5:1 a5:4 | r:2 a5:2 c6:2 d6:2 e6:3 c6:1 a5:4 |
               f#6:3! e6:1 d6:2 c6:2 b5:3 c6:1 a5:4 | g#5:2 a5:2 c6:2 a5:2 d6:4! r:4""",
            force = 96..100,
        )
        voice(HARMONY, "marimba", "d4:3 a4:3 d4:2 r:2 a4:2 f#4:2 a4:2", force = 66..66, gain = -6f, pan = -0.25f)
        beat(
            Kit.BRAZIL, Drum.TRIANGLE_MUTE to "xo.x xo.x xo.x xo.x", Drum.TRIANGLE_OPEN to "..x. ..x. ..x. ..x.",
            force = 62..62, gain = -11f, pan = 0.3f,
        )
        beat(Kit.BRAZIL, Drum.SURDO to "X..x .... x..x ....", Drum.SURDO_MUTE to ".... ..x. .... ..x.", force = 76..76, gain = -6f)
    }

    private val clockspring = loop(
        "corda-de-relogio", "Corda de Relógio", "Clockspring", CALL, "Uma caixinha que alguém deu corda: valsa curta, com um dente torto.",
        bpm = 144.0, bars = 16, key = Key(4, false), meter = 3 to 4,
    ) {
        voice(
            MELODY, "music-box",
            """e6:4! b5:4 g#6:4 | f#6:2 g#6:2 f#6:4 c#6:4 | d#6:4 a5:4 f#6:4 | e6:2 f#6:2 e6:4 b5:4 |
               c#6:4 g#5:4 e6:4 | d#6:2 e6:2 d#6:4 f#6:4 | b6:4! a6:2 g#6:2 f#6:2 d#6:2 | e6:8 r:4 |
               a6:4! e6:4 c#6:4 | g#6:4 e6:4 b5:4 | f#6:2 g#6:2 a6:4 f#6:4 | b6:8 r:4 |
               e6:4! b5:4 g#6:4 | f#6:2 g#6:2 f#6:4 c#6:4 | f#6:2 e6:2 d#6:4 b5:4 | e6:8 r:4""",
            force = 98..98, reverb = 0.16f,
        )
        voice(
            HARMONY, "music-box",
            """e4:4 g#4+b4:4 g#4+b4 | f#4:4 a4+c#5:4 a4+c#5 | d#4:4 a4+b4:4 a4+b4 | e4:4 g#4+b4:4 g#4+b4 |
               c#4:4 g#4+e4:4 g#4+e4 | d#4:4 f#4+b4:4 f#4+b4 | d#4:4 a4+b4:4 a4+b4 | e4:4 g#4+b4:4 r |
               e4:4 a4+c#5:4 a4+c#5 | e4:4 g#4+b4:4 g#4+b4 | f#4:4 a4+c#5:4 a4+c#5 | d#4:4 f#4+a4:4 f#4+a4 |
               e4:4 g#4+b4:4 g#4+b4 | f#4:4 a4+c#5:4 a4+c#5 | d#4:4 a4+b4:4 a4+b4 | e4:4 g#4+b4:4 r""",
            force = 66..66, gain = -6f, pan = -0.15f, reverb = 0.16f,
        )
        beat(Kit.TR808, Drum.CLAVES to "x... o... o...", force = 58..58, gain = -17f, pan = 0.35f, reverb = 0.02f)
    }

    private val gust = loop(
        "pe-de-vento", "Pé de Vento", "Little Whirlwind", CALL, "Alguém assobia no portão, sem pressa, com o violão no colo.",
        bpm = 104.0, bars = 8, key = Key(5, false), swing = 0.5f,
    ) {
        val tune = """a5:1 b5:1 c6:4! a6:2 g#6:2 a6:2 f6:4 | e6:2 f6:2 g6:3 d6:1 e6:4 r:4 | a5:1 b5:1 c6:4! bb6:2 a6:2 g6:2 e6:4 |
            f6:3 d6:1 c6:2 a5:2 f5:4 r:4 | a5:1 b5:1 c6:4! a6:2 g#6:2 a6:2 f6:4 | e6:2 f6:2 g6:3 a6:1 bb6:4 r:4 |
            a5:1 b5:1 c6:4! d6:2 f6:2 a6:2 c7:4 | a6:2 g6:2 e6:2 g6:2 f6:4 r:4"""
        // Um assobio é um seno que chega à nota por baixo; a flauta quase muda põe o ar em volta dele.
        val lips = Bend(from = -0.8f, ticks = 50, vibrato = 0.22f)
        voice(MELODY, "sine", tune, force = 100..100, reverb = 0.2f, bend = lips, hold = 0.92f)
        voice(COUNTER, "synth-flute", tune, force = 70..70, gain = -13f, reverb = 0.2f, bend = lips, hold = 0.92f)
        voice(
            HARMONY, "ukulele",
            """r:4 a4+c5+f5:2 r:2 r:4 a4+c5+f5:2 a4+c5:2 | r:4 bb4+c5+e5:2 r:2 r:4 bb4+c5+e5:2 bb4+c5:2 |
               r:4 bb4+d5+g5:2 r:2 r:4 bb4+c5+e5:2 bb4+c5:2 | r:4 a4+c5+f5:2 r:2 r:4 a4+c5+f5:2 a4+c5:2 |
               r:4 a4+c5+f5:2 r:2 r:4 a4+c5+f5:2 a4+c5:2 | r:4 bb4+c5+e5:2 r:2 r:4 bb4+c5+e5:2 bb4+c5:2 |
               r:4 bb4+d5+f5:2 r:2 r:4 a4+c5+f5:2 a4+c5:2 | r:4 bb4+c5+e5:2 r:2 a4+c5+f5:4 r:4""",
            force = 70..70, gain = -5f, pan = 0.25f,
        )
        voice(
            BASS, "guitar",
            "f3:4 r:4 c3:4 r:4 | c3:4 r:4 g3:4 r:4 | g3:4 r:4 c3:4 r:4 | f3:4 r:4 c3:4 r:4 | f3:4 r:4 c3:4 r:4 | c3:4 r:4 g3:4 r:4 | " +
                "bb3:4 r:4 f3:4 r:4 | c3:4 r:4 f3:4 r:4",
            force = 78..78, gain = -4f, pan = -0.2f,
        )
    }

    private val firefly = loop(
        "vaga-lume", "Vaga-Lume", "Firefly", CALL, "Um ponto de luz que pisca, corre e pisca de novo, em 8 bits.",
        bpm = 150.0, bars = 8, key = Key(4, true),
    ) {
        voice(
            MELODY, "chip-lead",
            """e6:1! b6:1 g6:2 e6:1 b6:1 a6:2 g6:2 f#6:2 d6:4 | e6:1! b6:1 g6:2 e6:1 d7:1 b6:2 a6:2 g6:2 f#6:4 |
               c6:1! g6:1 e6:2 c6:1 g6:1 f#6:2 e6:2 d6:2 b5:4 | c6:2 e6:2 d6:1 r:1 g6:3 f#6:1 a6:2 b6:2 r:2 |
               e6:1! b6:1 g6:2 e6:1 b6:1 a6:2 g6:2 f#6:2 d6:4 | e6:1! b6:1 g6:2 e6:1 d7:1 b6:2 a6:2 g6:2 f#6:4 |
               c7:1! b6:1 g6:2 e6:1 g6:1 c7:2 d7:2 b6:2 a6:4 | b6:2 a6:2 g6:2 f#6:2 e6:4 r:4""",
            force = 92..92, hold = 0.8f, delay = 0.12f,
        )
        voice(
            BASS, "chip-bass",
            """e3:2 e4 e3 e4 e3 e4 e3 e4 | d3:2 d4 d3 d4 d3 d4 d3 d4 | c3:2 c4 c3 c4 c3 c4 c3 c4 | d3:2 d4 d3 d4 b2 b3 d3 d4 |
               e3:2 e4 e3 e4 e3 e4 e3 e4 | d3:2 d4 d3 d4 d3 d4 d3 d4 | c3:2 c4 c3 c4 c3 c4 c3 c4 | b2:2 b3 b2 b3 e3:4 r""",
            force = 80..80, hold = 0.7f, gain = -5f,
        )
        voice(
            ARPEGGIO, "chip-arp", "e5:14 r:2 | d5:14 r:2 | c5:14 r:2 | b4:6 r:2 e5:4 r:4", on = 5..8, force = 64..64, gain = -15f,
            pan = 0.35f,
        )
        beat(
            Kit.CHIP, Drum.KICK to "X... ..x. X... ....", Drum.SNARE to ".... X... .... X..o", Drum.HAT_CLOSED to "x.x. x.x. x.x. x.x.",
            force = 74..74, gain = -9f,
        )
    }

    private val rubberFloor = loop(
        "chao-de-borracha", "Chão de Borracha", "Rubber Floor", CALL, "O baixo quica, a pista responde: atende dançando.",
        bpm = 124.0, bars = 8, key = Key(9, true), master = MasterSound(reverbSize = 0.35f, delayBeats = 0.75f, delayFeedback = 0.25f),
    ) {
        voice(
            MELODY, "pluck",
            """a5:3! a5:3 c6:2 r:2 e6:3 d6:3 | c6:3 a5:3 g5:2 r:2 a5:3 r:3 | a5:3! a5:3 c6:2 r:2 g6:3 e6:3 | d6:3 c6:3 d6:2 r:2 e6:3 r:3 |
               a5:3! a5:3 c6:2 r:2 e6:3 d6:3 | c6:3 a5:3 g5:2 r:2 a5:3 r:3 | f6:3! e6:3 c6:2 r:2 d6:3 b5:3 | c6:3 a5:3 g5:2 a5:4 r:4""",
            force = 104..104, delay = 0.14f, reverb = 0.14f,
        )
        voice(
            BASS, "bass-pluck",
            """r:2 a2 r a2:1 a3 r:2 a2 g2 a2 | r:2 a2 r a2:1 a3 r:2 c3 b2 g2 |
               r:2 a2 r a2:1 a3 r:2 a2 g2 a2 | r:2 f2 r f2:1 f3 r:2 g2 f2 g2 |
               r:2 a2 r a2:1 a3 r:2 a2 g2 a2 | r:2 a2 r a2:1 a3 r:2 c3 b2 g2 | r:2 f2 r f2:1 f3 r:2 g2 r g2 | r:2 a2 r a2:1 a3 a2:4 r""",
            force = 98..98, gain = -3f, duck = 0.3f,
        )
        voice(COUNTER, "donk", "r:8 e4:2 r:6 | r:8 r:4 e4:1 g4:1 r:2", force = 84..84, gain = -8f, pan = 0.3f)
        voice(
            HARMONY, "chord-stab", "r:3 a4:1 r:6 a4:1 r:5 | r:3 a4:1 r:6 g4:1 r:5", on = 5..8, force = 72..72, gain = -12f, pan = -0.3f,
            duck = 0.3f,
        )
        beat(
            Kit.TR909, Drum.KICK to "X... X... X... X...", Drum.CLAP to ".... x... .... x...", Drum.HAT_OPEN to "..x. ..x. ..x. ..x.",
            force = 82..82, gain = -8f,
        )
    }

    private val hammock = loop(
        "rede-de-algodao", "Rede de Algodão", "Cotton Hammock", CALL, "Um violão que balança de tarde e não faz questão de pressa.",
        bpm = 132.0, bars = 8, key = Key(4, false),
    ) {
        voice(
            MELODY, "guitar",
            """d#5:3! g#5:3 b5:4 a#5:2 b5:4 | g#5:6 e5:4 d#5:2 e5:4 | g#5:3! a5:3 e5:4 c#5:2 a5:4 | g#5:6 f#5:2 d#5:4 r:4 |
               d#5:3! g#5:3 b5:4 a#5:2 b5:4 | g#5:6 f5:4 e5:2 f5:4 | a5:3! g#5:3 e5:4 f#5:2 a5:4 | g#5:3 f#5:3 d#5:2 e5:4 r:4""",
            force = 112..112, reverb = 0.18f,
        )
        voice(
            HARMONY, "guitar",
            """e2:3 g#3+b3+d#4:3 g#3+b3+d#4:2 b2:2 g#3+b3+d#4:4 r:2 | c#3:3 e3+b3+d#4:3 e3+b3+d#4:2 g#2:2 e3+b3+d#4:4 r:2 |
               f#2:3 a3+c#4+e4:3 a3+c#4+e4:2 c#3:2 a3+c#4+e4:4 r:2 | b2:3 a3+d#4+g#4:3 a3+d#4+g#4:2 f#2:2 a3+d#4+f#4:4 r:2 |
               e2:3 g#3+b3+d#4:3 g#3+b3+d#4:2 b2:2 g#3+b3+d#4:4 r:2 | c#3:3 f3+b3+d#4:3 f3+b3+d#4:2 g#2:2 f3+b3+d#4:4 r:2 |
               f#2:3 a3+c#4+e4:3 a3+c#4+e4:2 c#3:2 a3+c#4+e4:4 r:2 | b2:3 a3+d#4+f#4:3 a3+d#4+f#4:2 e2:2 g#3+b3+d#4:4 r:2""",
            force = 72..72, gain = -6f, pan = -0.2f, reverb = 0.14f,
        )
        beat(Kit.BRAZIL, Drum.SHAKER to "xoxo xoxo xoxo xoxo", Drum.RIM to "x..x ..x. ..x. .x..", force = 52..52, gain = -15f, pan = 0.3f)
    }

    private val clayChapel = loop(
        "capela-de-barro", "Capela de Barro", "Clay Chapel", CALL, "Um coro pequeno chama pelo nome, e a pedra devolve.",
        bpm = 96.0, bars = 8, key = Key(5, false), master = MasterSound(reverbSize = 0.65f, reverbDamp = 0.4f),
    ) {
        val tune = """c5:4 a5:6 g5:2 bb5:4 | a5:4 f5:4 g5:8 | c5:4 a5:6 g5:2 c6:4 | bb5:2 a5:2 g5:4 f5:8 |
            d5:4 bb5:6 a5:2 c6:4 | bb5:4 g5:4 a5:8 | f5:4 a5:6 g5:2 e5:4 | g5:2 e5:2 d5:4 c5:8"""
        voice(MELODY, "synth-choir", tune, force = 104..104, reverb = 0.28f, hold = 0.95f)
        voice(COUNTER, "celesta", tune, force = 84..84, gain = -4f, reverb = 0.28f, shift = { it + 12 })
        voice(
            PAD, "synth-choir",
            """f3+c4+a4:16 | d3+a3+f4:8 c4+e4+g4:8 | f3+c4+a4:16 | bb3+d4+g4:8 f3+c4+a4:8 |
               bb3+d4+f4:16 | g3+d4+bb4:8 f3+c4+a4:8 | d3+a3+f4:16 | g3+d4+bb4:8 c4+e4+g4:8""",
            force = 70..70, gain = -10f, reverb = 0.28f, hold = 0.97f,
        )
    }

    private val tinSamba = loop(
        "samba-de-lata", "Samba de Lata", "Tin Can Samba", CALL, "A turma da esquina batucando em lata, com o agogô puxando a conversa.",
        bpm = 128.0, bars = 8, key = Key(7, false),
    ) {
        voice(
            MELODY, "agogo",
            """g5:2! g5:1 b5:2 b5:1 g5:2 d5:2 g5:1 a5:2 a5:1 b5:2 | a5:2! a5:1 f#5:2 f#5:1 a5:2 d5:2 a5:1 g5:2 g5:1 r:2 |
               g5:2! g5:1 b5:2 b5:1 c6:2 b5:2 g5:1 a5:2 a5:1 f#5:2 | g5:2 d5:1 g5:2 b5:1 g5:2 r:4 g5:1 g5:1 g5:2 |
               g5:2! g5:1 b5:2 b5:1 g5:2 d5:2 g5:1 a5:2 a5:1 b5:2 | a5:2! a5:1 f#5:2 f#5:1 a5:2 d5:2 a5:1 g5:2 g5:1 r:2 |
               c6:2! c6:1 a5:2 a5:1 b5:2 b5:2 g5:1 a5:2 f#5:1 d5:2 | g5:2 b5:1 a5:2 f#5:1 g5:2 r:4 d5:1 d5:1 d5:2""",
            force = 104..104, reverb = 0.2f,
        )
        beat(
            Kit.BRAZIL, Drum.TAMBORIM to "x.x. xx.x .x.x .xx.", Drum.TAMBOURINE to "Xoox Xoox Xoox Xoox", force = 74..74, gain = -11f,
            pan = -0.25f,
        )
        beat(Kit.BRAZIL, Drum.SURDO_MUTE to "x... .... x... ....", Drum.SURDO to ".... X... .... X..x", force = 86..86, gain = -10f)
        beat(
            Kit.BRAZIL, Drum.CUICA_LOW to ".... .... .... .... | .... .... .... ..x.",
            Drum.CUICA_HIGH to ".... .... .... .... | .... .... .... x..x",
            force = 84..84, gain = -9f, pan = 0.3f,
        )
    }

    private val waterline = loop(
        "linha-dagua", "Linha d'Água", "Waterline", CALL, "Só ondas puras, como anéis que se abrem quando a pedra toca o lago.",
        bpm = 100.0, bars = 8, key = Key(4, false), master = MasterSound(reverbSize = 0.55f, delayBeats = 0.75f, delayFeedback = 0.35f),
    ) {
        val tune = """b5:2! g#6:2 b5:2 f#6:2 e6:4 r:4 | a5:2! f#6:2 a5:2 e6:2 c#6:4 r:4 | g#5:2! e6:2 g#5:2 b6:2 a6:2 f#6:2 r:4 |
            b5:2 d#6:2 f#6:2 d#6:2 e6:4 r:4"""
        voice(MELODY, "sine", tune, force = 98..98, delay = 0.3f, reverb = 0.24f)
        voice(
            COUNTER, "sine",
            "r:4 g#6:4 r:2 b6:4 r:2 | r:4 c#7:4 r:2 a6:4 r:2 | r:4 b6:4 r:2 c#7:4 r:2 | r:4 a6:4 r:2 g#6:4 r:2", on = 5..8, force = 78..78,
            gain = -8f, pan = 0.4f, delay = 0.3f, reverb = 0.3f,
        )
        voice(
            HARMONY, "triangle", "e4+b4:12 r:4 | a4+c#5:12 r:4 | c#4+g#4:12 r:4 | b4+d#5:8 e4+b4:6 r:2", force = 66..66, gain = -13f,
            reverb = 0.24f,
        )
    }

    private val glassStairs = loop(
        "escada-de-vidro", "Escada de Vidro", "Glass Stairs", CALL, "Cinco degraus por compasso: desce um lance, sobe outro.",
        bpm = 160.0, bars = 8, key = Key(9, true), meter = 5 to 4, master = MasterSound(reverbSize = 0.5f),
    ) {
        voice(
            MELODY, "glass",
            """a6:4! e6:4 c6:4 d6:2 e6:2 b5:4 | g6:4! d6:4 b5:4 c6:2 d6:2 a5:4 |
               f6:4! c6:4 a5:4 b5:2 c6:2 g5:4 | e6:4! b5:4 g#5:4 b5:2 d6:2 e6:4 |
               a5:4! c6:4 e6:4 d6:2 c6:2 a6:4 | b5:4! d6:4 g6:4 f6:2 d6:2 b6:4 | c6:4! e6:4 a6:4 g6:2 e6:2 c7:4 | b6:4! g#6:4 e6:4 r:8""",
            force = 100..100, reverb = 0.2f,
        )
        voice(
            BASS, "pizzicato",
            """a3:4 r:8 e4:4 r:4 | g3:4 r:8 d4:4 r:4 | f3:4 r:8 c4:4 r:4 | e3:4 r:8 b3:4 r:4 | a3:4 r:8 e4:4 r:4 | g3:4 r:8 d4:4 r:4 |
               f3:4 r:8 c4:4 r:4 | e3:4 r:8 e4:4 r:4""",
            force = 84..84, gain = -4f,
        )
        voice(
            HARMONY, "pizzicato",
            """r:4 a4+c5:4 r:8 a4+c5:4 | r:4 g4+b4:4 r:8 g4+b4:4 | r:4 f4+a4:4 r:8 f4+a4:4 | r:4 e4+g#4:4 r:8 e4+g#4:4 |
               r:4 a4+c5:4 r:8 a4+c5:4 | r:4 g4+b4:4 r:8 g4+b4:4 | r:4 f4+a4:4 r:8 f4+a4:4 | r:4 e4+g#4:4 r:8 r:4""",
            force = 66..66, gain = -7f, pan = -0.3f,
        )
    }

    private val warmBay = loop(
        "baia-morna", "Baía Morna", "Warm Bay", CALL, "Tambor de aço, pé na água e sol baixo.",
        bpm = 116.0, bars = 8, key = Key(0, false),
    ) {
        voice(
            MELODY, "steel-pan",
            """g5:3! c6:3 e6:2 d6:3 b5:3 c6:2 | a5:3 c6:3 f6:2 e6:4 r:4 | e6:3! d6:3 b5:2 d6:3 c6:3 a5:2 | b5:3 d6:3 g6:2 e6:4 r:4 |
               g5:3! c6:3 e6:2 d6:3 b5:3 c6:2 | a5:3 c6:3 f6:2 g6:4 r:4 | f6:3! e6:3 c6:2 d6:3 b5:3 g5:2 | c6:3 e6:3 g5:2 c6:4 r:4""",
            force = 102..102, reverb = 0.16f,
        )
        voice(
            HARMONY, "steel-pan",
            """r:2 e4+g4:2 r e4+g4 r e4+g4 r e4+g4 | r:2 f4+a4:2 r f4+a4 r e4+g4 r e4+g4 | r:2 g4+b4:2 r g4+b4 r f4+a4 r f4+a4 |
               r:2 g4+b4:2 r g4+b4 r e4+g4 r e4+g4 | r:2 e4+g4:2 r e4+g4 r e4+g4 r e4+g4 | r:2 f4+a4:2 r f4+a4 r g4+b4 r g4+b4 |
               r:2 f4+a4:2 r f4+a4 r g4+b4 r g4+b4 | r:2 e4+g4:2 r e4+g4 r e4+g4 r:4""",
            force = 64..64, gain = -8f, pan = -0.3f,
        )
        voice(
            BASS, "bass-round",
            """c3:3 g2:3 c3:2 g2:4 b2:4 | f2:3 c3:3 f2:2 c3:4 c3:4 | g2:3 d3:3 g2:2 f2:4 a2:4 | g2:3 d3:3 g2:2 c3:4 c3:4 |
               c3:3 g2:3 c3:2 g2:4 b2:4 | f2:3 c3:3 f2:2 g2:4 g2:4 | f2:3 c3:3 f2:2 g2:4 b2:4 | c3:3 g2:3 g2:2 c3:4 r""",
            force = 82..82, gain = -6f, hold = 0.8f,
        )
        beat(
            Kit.BRAZIL, Drum.SHAKER to "xoXo xoXo xoXo xoXo", Drum.CONGA_OPEN to ".... ..x. .... ..xx", Drum.RIM to "x..x ..x. ..x. x...",
            force = 66..66, gain = -11f, pan = 0.3f,
        )
    }

    private val spool = loop(
        "carretel", "Carretel", "Runaway Spool", CALL, "Um carretel escapa da mesa e sai pulando na ponta dos pés.",
        bpm = 126.0, bars = 8, key = Key(2, true),
    ) {
        voice(
            MELODY, "clarinet",
            """d6:2! d6 a5 bb5 a5 g#5 a5 r | f6:2 e6 c#6 d6 a5:4 r:4 | g5:2! bb5 d6 g6 f6 e6 d6 r | c#6:2 e6 g6 bb5 a5:4 r:4 |
               d6:2! d6 a5 bb5 a5 g#5 a5 r | f6:2 e6 g6 f6 a5:4 r:4 | bb5:2! a5 f6 d6 e6 f6 c#6 r | d6:2 a5 f5 a5 d5:4 r:4""",
            force = 104..104, reverb = 0.14f, hold = 0.6f,
        )
        voice(
            BASS, "bassoon",
            """d3:2 r a3 r d3 r a3 r | d3:2 r a3 r d3 f3 e3 d3 | g3:2 r d3 r g3 r bb3 r | a3:2 r e3 r a3 g3 f3 e3 |
               d3:2 r a3 r d3 r a3 r | d3:2 r a3 r f3 e3 d3 c3 | bb2:2 r f3 r g3 r a3 r | d3:2 r a3 r d3:4 r""",
            force = 80..80, gain = -9f, pan = -0.2f, hold = 0.7f,
        )
        voice(
            COUNTER, "pizzicato", "r:16 | r:8 r:2 a4:2 c#5 e5 | r:16 | r:8 r:2 c#5:2 d5 e5", force = 90..90, gain = -6f, pan = 0.3f,
        )
        beat(
            Kit.ORCHESTRA, Drum.WOODBLOCK to "x... x... x... x.x.", Drum.TRIANGLE_OPEN to ".... .... .... x...", force = 60..60,
            gain = -13f,
        )
    }

    val all = listOf(
        coconut, clockspring, gust, firefly, rubberFloor, hammock, clayChapel, tinSamba, waterline, glassStairs, warmBay, spool,
    )
}
