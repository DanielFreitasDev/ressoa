package app.ressoa.songs.tones

import app.ressoa.songs.ToneKind.ALARM
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Key
import app.ressoa.theory.Kit
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Role.ARPEGGIO
import app.ressoa.theory.Role.BASS
import app.ressoa.theory.Role.COUNTER
import app.ressoa.theory.Role.EFFECTS
import app.ressoa.theory.Role.HARMONY
import app.ressoa.theory.Role.MELODY
import app.ressoa.theory.Role.PAD
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind

/** Oito alarmes: começam mansos e ganham força e vozes até o fim do laço. */
object AlarmTones {
    private val dew = loop(
        "orvalho", "Orvalho", "Dewdrops", ALARM, "Uma gota, depois outra, até a folha inteira brilhar.",
        bpm = 96.0, bars = 8, key = Key(2, false), master = MasterSound(reverbSize = 0.55f),
    ) {
        val tune = """a5:2 d6:2 f#6:4 e6:4 r:4 | b5:2 e6:2 g6:4 f#6:4 r:4 | a5:2 d6:2 a6:4 g6:2 f#6:2 e6:4 | f#6:4 d6:4 e6:4 r:4 |
            a5:2 d6:2 f#6:4 e6:2 f#6:2 a6:4 | b6:4 g6:4 e6:2 f#6:2 d6:4 | a5:2 d6:2 f#6:2 a6:2 d7:4 c#7:2 b6:2 | a6:4 f#6:2 g6:2 a6:4 r:4"""
        voice(MELODY, "harp", tune, force = 50..108, reverb = 0.28f)
        voice(
            COUNTER, "celesta", tune.split('|').drop(2).joinToString("|"), on = 3..8, force = 30..108, gain = -3f, pan = 0.2f,
            reverb = 0.22f,
        )
        voice(
            HARMONY, "harp",
            """d4:2 a4 d5 a4 d4 a4 d5 a4 | e4:2 b4 e5 b4 d4 a4 d5 a4 | f#4:2 a4 d5 a4 e4 a4 c#5 a4 | d4:2 a4 d5 a4 a3 e4 a4 e4 |
               d4:2 a4 d5 a4 d4 a4 d5 a4 | g4:2 b4 d5 b4 d4 a4 d5 a4 | f#4:2 a4 d5 a4 g4 b4 d5 b4 | a3:2 e4 a4 e4 a3 e4 a4 r""",
            force = 34..90, gain = -7f, pan = -0.25f, reverb = 0.2f,
        )
        voice(
            PAD, "string-ensemble", "d4+f#4+a4:16 | g4+b4+d5:8 d4+f#4+a4:8 | d4+a4+f#5:8 g4+b4+d5:8 | a4+c#5+e5:14 r:2", on = 5..8,
            force = 10..98,
            gain = -5f, reverb = 0.25f,
        )
        voice(
            ARPEGGIO, "glockenspiel",
            "d7:1 a6 f#6 a6 d7 a6 f#6 a6 d7 b6 g6 b6 d7 b6 g6 b6 | c#7:1 a6 e6 a6 c#7 a6 e6 a6 e7 c#7 a6 c#7 e7:2 r:2", on = 7..8,
            force = 0..92, gain = -9f, pan = 0.3f, reverb = 0.2f,
        )
    }

    private val tinRooster = loop(
        "galo-de-lata", "Galo de Lata", "Tin Rooster", ALARM,
        "Um galo de brinquedo canta, a galinha resmunga, e ele insiste cada vez mais alto.",
        bpm = 140.0, bars = 10, key = Key(0, false),
    ) {
        voice(
            MELODY, "chip-lead",
            """c6:1 r c6 r e6:2 a6:6 g6:2 r:2 | r:4 g5:1 r g5 r e5:4 r:4 | d6:1 r d6 r f6:2 b6:6 a6:2 r:2 | r:4 a5:1 r a5 r f5:4 r:4 |
               e6:1 r e6 r g6:2 c7:6 b6:2 r:2 | b5:1 r b5 r g5:2 b5 d6 g6:4 r:2 | c7:1 g6 e6 g6 c7:2 e6 a6:6 g6:2 |
               d7:1 a6 f6 a6 d7:2 f6 b6:6 a6:2 | e7:2! c7 g6 c7 e7! c7 g6 c7 | d7:2! b6 g6 b6 c7:4! r:4""",
            force = 34..122, hold = 0.9f, delay = 0.08f,
        )
        voice(
            BASS, "chip-bass",
            """c3:2 r g3 r c3 r g3 r | g2:2 r d3 r g2 b2 d3 g3 | c3:2 c4 c3 c4 a2 a3 a2 a3 | d3:2 d4 d3 d4 g2 g3 g2 g3 |
               c3:2 c4 g3 c4 c3 c4 g3 c4 | g2:2 g3 g2 g3 c3:4 r""",
            on = 5..10, force = 10..106, gain = -5f, hold = 0.7f,
        )
        voice(
            HARMONY, "chip-arp", "c5:8 a4:8 | d5:8 g4:8 | c5:16 | g4:8 c5:4 r:4", on = 7..10, force = 10..96, gain = -13f, pan = 0.35f,
        )
        beat(Kit.CHIP, Drum.HAT_CLOSED to "x.x. x.x. x.x. x.x.", on = 3..10, force = 28..100, gain = -11f)
        beat(Kit.CHIP, Drum.KICK to "X... ..x. X... ..x.", Drum.SNARE to ".... X... .... X...", on = 7..10, force = 30..104, gain = -8f)
    }

    private val birds = loop(
        "passarada", "Passarada", "Dawn Chorus", ALARM, "Um passarinho, dois, o telhado inteiro: já é dia.",
        bpm = 110.0, bars = 8, key = Key(2, false), master = MasterSound(reverbSize = 0.5f),
    ) {
        voice(
            MELODY, "clarinet",
            """a5:2 r:1 a5:1 d6:4 b5:2 a5:2 r:4 | b5:2 r:1 b5:1 e6:4 d6:2 b5:2 r:4 | a5:1 b5 d6:2 f#6:4 e6:2 d6 b5:4 | d6:2 e6 a5:8 r:4 |
               a5:1 d6 f#6:2 d6 e6 a5:1 d6 f#6:2 e6 b5 | b5:1 e6 g6:2 f#6 e6 b5:1 e6 g6:2 f#6 d6 | f#6:3 e6:1 d6:2 e6 f#6 g6 f#6 e6 |
               d6:2 f#6 a5 d6 e6:4 r:4""",
            force = 48..122, reverb = 0.18f, hold = 0.9f,
        )
        voice(
            COUNTER, "sine", "r:10 b6:1 b6 r b6 r:2 | r:16", force = 40..104, gain = -6f, pan = -0.5f, reverb = 0.3f,
            bend = Bend(4f, -3f, 90),
        )
        voice(
            COUNTER, "sine", "r:12 f#7:1 a7 f#7 a7 | r:6 a7:1 f#7 a7 r:7", on = 3..8, force = 26..98, gain = -9f, pan = 0.55f,
            reverb = 0.3f,
            bend = Bend(-2f, 2f, 80),
        )
        voice(
            COUNTER, "sine", "d7:2 r:2 d7 r:10 | r:8 d7:2 r:2 e7 r:2", on = 5..8, force = 14..92, gain = -8f, pan = 0.1f, reverb = 0.3f,
            bend = Bend(0f, 5f, 200),
        )
        voice(
            HARMONY, "guitar",
            """d3:2 a3 d4 a3 f#4 a3 d4 a3 | g3:2 b3 e4 b3 g4 b3 e4 b3 | d3:2 a3 f#4 a3 b2 b3 d4 b3 | g3:2 b3 d4 b3 a2 a3 c#4 a3 |
               d3:2 a3 f#4 a3 b2 f#3 d4 b3 | e3:2 b3 g4 b3 e3 b3 g4 b3 | g3:2 b3 d4 b3 g3 b3 d4 b3 | a2:2 a3 c#4 a3 e4:4 r""",
            force = 40..96, gain = -8f, pan = -0.2f,
        )
        voice(
            PAD, "string-ensemble", "d4+f#4+a4:16 | e4+g4+b4:16 | d4+g4+b4:16 | a4+c#5+e5:12 r:4", on = 5..8, force = 6..92, gain = -9f,
            reverb = 0.25f,
        )
        beat(Kit.BRAZIL, Drum.SHAKER to "xoXo xoXo xoXo xoXo", on = 5..8, force = 20..80, gain = -13f)
    }

    private val fife = loop(
        "pife-na-praca", "Pife na Praça", "Fife in the Square", ALARM, "A banda de pífanos vem de longe e para bem embaixo da janela.",
        bpm = 132.0, bars = 10, key = Key(9, false),
    ) {
        // Segunda voz uma terça acima; onde o pífano não alcança, ela vai para a sexta de baixo.
        val third = Scale(9, ScaleKind.MIXOLYDIAN).above(2)
        val tune = """e6:2 e6:1 f#6 g6:2 e6 c#6 d6 e6:4 | g6:2 g6:1 f#6 e6:2 d6 c#6 b5 a5:4 |
            a5:1 c#6 e6:2 e6 d6 f#6 e6 d6:4 | c#6:2 e6 b5 d6 a5:4 r:4"""
        val finish = "a6:2 a6:1 g6 f#6:2 g6 e6 f#6 g6:4 | e6:2 g6 d6 f#6 a6:4! r:4"
        voice(MELODY, "flute", "$tune | $tune | $finish", force = 46..120, reverb = 0.12f, hold = 0.88f)
        voice(
            COUNTER, "flute", "$tune | $finish", on = 5..10, force = 20..112, gain = -4f, pan = 0.3f, reverb = 0.12f, hold = 0.88f,
            shift = { third(it).let { up -> if (up > 96) up - 12 else up } },
        )
        beat(Kit.BRAZIL, Drum.SNARE to "xoox ooxo xoox oxxo", force = 16..104, gain = -16f, pan = -0.2f)
        beat(
            Kit.BRAZIL, Drum.SURDO to "X..x .... x..x ....", Drum.SURDO_MUTE to ".... ..x. .... ..x.", on = 3..10, force = 34..112,
            gain = -8f,
        )
        beat(
            Kit.BRAZIL, Drum.TRIANGLE_MUTE to "xo.x xo.x xo.x xo.x", Drum.TRIANGLE_OPEN to "..x. ..x. ..x. ..x.", on = 5..10,
            force = 20..90, gain = -14f, pan = 0.3f,
        )
        beat(Kit.BRAZIL, Drum.TAMBOURINE to "Xoxo Xoxo Xoxo Xoxo", on = 7..10, force = 20..92, gain = -10f, pan = 0.2f)
    }

    private val pulsar = loop(
        "pulsar", "Pulsar", "Pulsar", ALARM, "Uma estrela que bate no escuro: primeiro um sinal, depois todos os sinais.",
        bpm = 120.0, bars = 8, key = Key(4, true), master = MasterSound(reverbSize = 0.5f, delayBeats = 0.75f, delayFeedback = 0.3f),
    ) {
        val tune = """e6:1 r e6 r:5 b6:1 r:7 | e6:1 r e6 r:5 b6:1 r b6 r:5 | e6:1 r e6 r b6 r b6 r e6 r e6 r d6 r d6 r |
            e6:1 r e6 r b6 r b6 r g6 r g6 r f#6 r f#6 r | e6:1 b6 e6 b6 r:4 d6:1 a6 d6 a6 r:4 |
            e6:1 e6 b6 r g6 g6 b6 r a6 a6 b6 r g6 g6 b6 r | e6:1 e6 c7 r g6 g6 c7 r a6 a6 c7 c7 g6 g6 c7 c7 |
            b6:1! b6 e7 r b6! b6 e7 r b6! e7 b6 e7 r:4"""
        voice(MELODY, "sine", tune, force = 44..120, delay = 0.12f, reverb = 0.16f)
        voice(
            COUNTER, "triangle", tune.split('|').drop(4).joinToString("|"), on = 5..8, force = 10..112, gain = -5f, pan = 0.25f,
            shift = { it - 12 },
        )
        voice(
            COUNTER, "square", tune.split('|').drop(6).joinToString("|"), on = 7..8, force = 0..88, gain = -13f, pan = -0.25f,
            shift = { it - 12 },
        )
        voice(
            HARMONY, "sine", "e4+b4:14 r:2 | g4+b4:14 r:2 | c5+e5:14 r:2 | b4+e5:12 r:4", on = 5..8, force = 20..90, gain = -10f,
            reverb = 0.2f,
        )
    }

    private val mountainBells = loop(
        "sino-da-serra", "Sino da Serra", "Mountain Bells", ALARM, "Cinco sinos trocam de lugar a cada volta, até a vila toda ouvir.",
        bpm = 100.0, bars = 10, key = Key(7, false), meter = 3 to 4, master = MasterSound(reverbSize = 0.6f),
    ) {
        val bells = listOf("b6", "a6", "f#6", "d6", "b5")
        // Os sineiros chamam de caça simples: vizinhos trocam de par em par, e em dez voltas a ordem recomeça.
        val rows = generateSequence(listOf(0, 1, 2, 3, 4) to 0) { (row, turn) ->
            row.toMutableList().also { r -> for (i in turn % 2 until 4 step 2) r[i] = r[i + 1].also { r[i + 1] = r[i] } } to turn + 1
        }.take(10).map { it.first }.toList()
        val tune = rows.joinToString("|") { row -> row.joinToString(" ") { bells[it] + ":2" } + " r:2" }
        voice(MELODY, "bell", tune, force = 44..122, reverb = 0.18f)
        voice(
            COUNTER, "tubular-bells", "g4:12 | d5:12 | e5:12 | d5:12", on = 3..10, force = 20..104, gain = -5f, pan = -0.25f, reverb = 0.2f,
        )
        voice(
            COUNTER, "glockenspiel", tune.split('|').drop(6).joinToString("|"), on = 7..10, force = 0..100, gain = -4f, pan = 0.25f,
            shift = { it + 12 },
        )
        voice(
            PAD, "string-ensemble", "g4+b4+d5:12 | f#4+b4+d5:12 | e4+g4+b4:12 | d4+g4+b4:12", on = 5..10, force = 6..88, gain = -7f,
            reverb = 0.25f,
        )
        beat(Kit.ORCHESTRA, Drum.TRIANGLE_OPEN to "x... .... ....", on = 7..10, force = 20..90, gain = -12f)
    }

    private val rocket = loop(
        "foguete-de-garrafa", "Foguete de Garrafa", "Bottle Rocket", ALARM,
        "Começa chiando no quintal e termina no céu: contagem, subida, clarão.",
        bpm = 128.0, bars = 10, key = Key(0, true), master = MasterSound(reverbSize = 0.45f, delayBeats = 0.75f, delayFeedback = 0.25f),
    ) {
        val hook = """c6:3! g5 eb6:2 d6:3 bb5 c6:2 | f6:3! c6 eb6:2 d6:3 g5 bb5:2 |
            c6:3! g5 eb6:2 d6:3 bb5 c6:2 | f6:3! eb6 d6:2 eb6:3 c6 g5:2"""
        val climb = "g6:2! g6 eb6 g6 f6! f6 d6 f6 | eb6:1 f6 eb6 r f6 g6 f6 r g6 bb6 g6 bb6 c7:2! r:2"
        val open = lane(AutomationTarget.LOW_PASS_HZ, 1 to 1_100f, 5 to 5_000f, 9 to 15_000f, 11 to 18_000f)
        voice(MELODY, "pluck", "$hook | $hook | $climb", force = 54..118, delay = 0.12f, lanes = listOf(open))
        voice(COUNTER, "supersaw", "$hook | $climb", on = 5..10, force = 14..108, gain = -7f, reverb = 0.16f, duck = 0.4f, hold = 0.85f)
        voice(BASS, "bass-round", "c3:2 r c3 r c3 r c3 r | ab2:2 r ab2 r bb2 r bb2 r", on = 3..10, force = 30..110, gain = -6f, duck = 0.4f)
        voice(EFFECTS, "fx-riser", "c4:31 | r:1", on = 9..10, force = 70..90, gain = -14f, reverb = 0.1f)
        beat(Kit.TR909, Drum.KICK to "X... X... X... X...", on = 5..8, force = 40..112, gain = -9f)
        beat(Kit.TR909, Drum.HAT_OPEN to "..x. ..x. ..x. ..x.", on = 5..10, force = 30..96, gain = -12f)
        beat(Kit.TR909, Drum.SNARE to "x.x. x.x. x.x. x.x. | xxxx xxxx xxxx X...", on = 9..10, force = 20..100, gain = -9f)
    }

    private val kettle = loop(
        "chaleira", "Chaleira", "Kettle", ALARM, "As bolhas sobem do fundo, a água dança e a chaleira apita: o café está pronto.",
        bpm = 120.0, bars = 10, key = Key(9, true), master = MasterSound(reverbSize = 0.35f),
    ) {
        val bubbles = """e6:2 r:2 c6:1 r:3 a6:2 r:6 | e6:2 r:2 c6:1 r:3 a6:2 r:2 a5:1 r:3 | e6:1 r c6 r a6:2 r:2 a5:1 r e6 r c6:2 r:2 |
            e6:1 r c6 r a6:2 r:2 a5:1 r e6 r d6:2 b5:2 | e6:1 c6 a6 r a5 e6 c6 r d6 b5 g6 r a5 d6 b5 r |
            e6:1 c6 a6 r a5 e6 c6 r f6 d6 b6 r a5 f6 d6 r | e6:1 c6 a6 a5 e6 c6 a6 a5 d6 b5 g6 a5 d6 b5 g6 a5 |
            e6:1 c6 a6 a5 e6 c6 a6 a5 f6 d6 b6 a5 f6 d6 b6 a5 | e6:1! c6 a6 g6 e6! c6 a6 g6 f6! d6 b6 a6 f6! d6 b6 a6 |
            e6:1! c6 a6 g6 e6! c7 a6 e6 a6:4! r:4"""
        voice(MELODY, "marimba", bubbles, force = 48..118)
        voice(COUNTER, "xylophone", bubbles.split('|').drop(6).joinToString("|"), on = 7..10, force = 4..96, gain = -6f, pan = 0.3f)
        voice(
            HARMONY, "marimba", "a3:4 e4 a4 e4 | f3:4 c4 a4 c4 | g3:4 d4 g4 d4 | a3:4 e4 a4 e4", on = 3..10, force = 30..92, gain = -5f,
            pan = -0.25f,
        )
        // O apito: quase dois compassos subindo, trêmulo, até alguém tirar do fogo.
        val rise = lane(AutomationTarget.PITCH_SEMITONES, 7 to -2f, 9 to 10f, 9.5 to 12f, 11 to 12.4f)
        val steam = lane(AutomationTarget.GAIN_DB, 7 to -34f, 8 to -20f, 9.5 to -9f, 10.7 to -7f)
        voice(EFFECTS, "synth-flute", "r:4 e6:56 | | | r:4", on = 7..10, force = 90..100, pan = 0.1f, lanes = listOf(rise, steam))
        beat(Kit.WAVES, Drum.SHAKER to "xoXo xoXo xoXo xoXo", on = 5..10, force = 20..90, gain = -12f, pan = -0.3f)
    }

    val all = listOf(dew, tinRooster, birds, fife, pulsar, mountainBells, rocket, kettle)
}
