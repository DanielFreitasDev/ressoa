package app.ressoa.theory.compose

import app.ressoa.theory.Kit
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.TrackSound

/** Os estilos do compositor: 18 de gêneros variados e os 30 de pista, que moram em [ClubStyles]. */
object Styles {

    private fun melody(vararg timbres: String, velocity: Int = 88, sound: TrackSound = TrackSound(reverb = 0.22f)) =
        Layer(Role.MELODY, timbres.toList(), Part.Melody, velocity = velocity, sound = sound)

    private fun counter(vararg timbres: String, from: Double = 0.66, velocity: Int = 62, pan: Float = 0.25f) =
        Layer(Role.COUNTER, timbres.toList(), Part.Counter, from, 1.0, velocity, TrackSound(gainDb = -3f, pan = pan, reverb = 0.3f))

    private fun bass(
        vararg timbres: String, from: Double = 0.3, velocity: Int = 86, part: Part.Bass = Part.Bass(),
        sound: TrackSound = TrackSound(reverb = 0.03f, mono = true),
    ) =
        Layer(Role.BASS, timbres.toList(), part, from, 1.0, velocity, sound)

    private fun pad(vararg timbres: String, from: Double = 0.6, voices: Int = 3, low: Int = 52, high: Int = 74, velocity: Int = 52) =
        Layer(
            Role.PAD, timbres.toList(), Part.Sustain(voices, low, high), from, 1.0, velocity,
            TrackSound(gainDb = -5f, reverb = 0.4f, chorus = 0.2f, lowCutHz = 140f),
        )

    val LULLABY = Style(
        "ninar", "Ninar", "Lullaby", 66.0..92.0, 3, 4, cellBars = 1,
        tonics = listOf(0, 2, 5, 7), rhythms = Rhythms.LULLABY, feels = Grooves.NONE,
        modes = listOf(ModeChoice(ScaleKind.MAJOR, Harmonies.FOLK_MAJOR, 1.4), ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.FOLK_MINOR)),
        layers = listOf(
            melody("music-box", "celesta", "kalimba", "flute", velocity = 78, sound = TrackSound(reverb = 0.35f)),
            Layer(
                Role.ARPEGGIO, listOf("harp", "guitar", "vibraphone"),
                Part.Comp(
                    listOf("0-1-2-3-2-1-", "0---2-3-2-1-", "0-2-1-2-3-2-"), 4, 54, 76,
                ), velocity = 56, sound = TrackSound(pan = -0.2f, reverb = 0.3f),
            ),
            bass("cello", "double-bass", from = 0.35, velocity = 62, part = Part.Bass(36, 47)),
            pad("pad-warm", "synth-strings", from = 0.56, low = 55),
            counter("flute", "clarinet", from = 0.7),
        ),
        master = MasterSound(reverbSize = 0.7f, glue = 0.15f),
    )

    val WALTZ = Style(
        "valsa", "Valsa", "Waltz", 132.0..186.0, 3, 4, cellBars = 2,
        tonics = listOf(0, 2, 5, 7, 10), rhythms = Rhythms.WALTZ, feels = Grooves.WALTZ,
        modes = listOf(ModeChoice(ScaleKind.MAJOR, Harmonies.WALTZ_MAJOR), ModeChoice(ScaleKind.HARMONIC_MINOR, Harmonies.WALTZ_MINOR)),
        layers = listOf(
            melody("violin", "accordion", "clarinet", "piano"),
            // O "tchá-tchá" do segundo e do terceiro tempo.
            Layer(
                Role.HARMONY, listOf("piano", "guitar", "accordion"), Part.Comp(listOf("..x-x-..x-x-", "..x.x...x.x."), 3, 52, 71),
                velocity = 58, sound = TrackSound(pan = -0.2f),
            ),
            bass("double-bass", "tuba", from = 0.0, velocity = 76),
            Layer(Kit.ACOUSTIC, from = 0.5, velocity = 58),
            pad("string-ensemble", "synth-strings", from = 0.62),
            counter("cello", "horn", "viola", from = 0.7),
        ),
        lift = 0.25,
    )

    val CIRANDA = Style(
        "ciranda", "Ciranda", "Ciranda", 84.0..112.0, 4, 4, cellBars = 1,
        tonics = listOf(0, 2, 5, 7), rhythms = Rhythms.SONG, feels = Grooves.CIRANDA,
        modes = listOf(ModeChoice(ScaleKind.MAJOR, Harmonies.FOLK_MAJOR, 1.3), ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.FOLK_MINOR)),
        layers = listOf(
            melody("trumpet", "flute", "saxophone", "accordion"),
            Layer(
                Role.HARMONY, listOf("ukulele", "guitar"), Part.Comp(listOf("x---x-o-x---x-o-", "x---o-x-o-x-o-x-"), 4, 55, 76),
                velocity = 60, sound = TrackSound(pan = -0.25f),
            ),
            bass("double-bass", "tuba", from = 0.3),
            Layer(Kit.BRAZIL, from = 0.15, velocity = 78),
            counter("trombone", "horn", from = 0.64),
            pad("accordion", "string-ensemble", from = 0.74, low = 55),
        ),
        ending = Ending.STOP,
    )

    val BAIAO = Style(
        "baiao", "Baião", "Baião", 96.0..124.0, 2, 4, cellBars = 2,
        tonics = listOf(0, 2, 7, 9), rhythms = Rhythms.BAIAO, feels = Grooves.BAIAO,
        modes = listOf(
            ModeChoice(ScaleKind.MIXOLYDIAN, Harmonies.BAIAO_MIXO, 1.4), ModeChoice(ScaleKind.NORTHEASTERN, Harmonies.BAIAO_MIXO),
            ModeChoice(ScaleKind.DORIAN, Harmonies.BAIAO_DORIAN, 1.2),
        ),
        layers = listOf(
            melody("accordion", "flute", "violin"),
            Layer(
                Role.HARMONY, listOf("guitar", "ukulele", "fm-keys"),
                Part.Comp(listOf("..x-x-x-..x-x-x-", "..x...x...x...x.", "..x-..xx..x-..xx"), 3, 57, 76), velocity = 60,
                sound = TrackSound(pan = -0.25f),
            ),
            bass("double-bass", "bass-pluck", from = 0.3, part = Part.Bass(28, 47)),
            Layer(Kit.BRAZIL, from = 0.1, velocity = 82),
            counter("clarinet", "viola", from = 0.66),
            pad("synth-strings", "string-ensemble", from = 0.8, low = 57),
        ),
        ending = Ending.STOP,
    )

    val XOTE = Style(
        "xote", "Xote", "Xote", 68.0..90.0, 2, 4, cellBars = 2, swing = 0.35f,
        tonics = listOf(0, 2, 7, 9), rhythms = Rhythms.XOTE, feels = Grooves.XOTE,
        modes = listOf(
            ModeChoice(ScaleKind.MAJOR, Harmonies.WALTZ_MAJOR, 1.2), ModeChoice(ScaleKind.MIXOLYDIAN, Harmonies.BAIAO_MIXO),
            ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.REGGAE_MINOR),
        ),
        layers = listOf(
            melody("accordion", "flute", "clarinet"),
            // Acorde no contratempo, como a sanfona e a guitarra do forró pé de serra.
            Layer(
                Role.HARMONY, listOf("guitar", "ukulele"), Part.Comp(listOf("..x...x...x...x.", "..x..ox...x..ox."), 4, 55, 76),
                velocity = 62, sound = TrackSound(pan = -0.2f),
            ),
            bass("double-bass", "bass-round", from = 0.3),
            Layer(Kit.BRAZIL, from = 0.1, velocity = 80),
            counter("cello", "saxophone", from = 0.66),
            pad("synth-strings", "pad-warm", from = 0.78, low = 55),
        ),
    )

    val SAMBA = Style(
        "samba", "Samba", "Samba", 84.0..108.0, 2, 4, cellBars = 2, swing = 0.12f,
        tonics = listOf(0, 2, 5, 7, 9), rhythms = Rhythms.SAMBA, feels = Grooves.SAMBA,
        modes = listOf(
            ModeChoice(ScaleKind.MAJOR, Harmonies.SAMBA_MAJOR, 1.2), ModeChoice(ScaleKind.HARMONIC_MINOR, Harmonies.SAMBA_MINOR),
        ),
        layers = listOf(
            melody("flute", "clarinet", "trombone", "saxophone"),
            // O cavaquinho repete a frase do tamborim.
            Layer(
                Role.HARMONY, listOf("ukulele", "guitar"), Part.Comp(listOf("x.x.xx.x.x.x.xx.", "x.xox..x.x.xox.x"), 4, 57, 78),
                velocity = 62, sound = TrackSound(pan = -0.3f),
            ),
            Layer(
                Role.ARPEGGIO, listOf("guitar"), Part.Comp(listOf("0-2-3-1-0-2-3-1-", "0--23-1-0--23-1-"), 4, 50, 69), from = 0.55,
                velocity = 52, sound = TrackSound(pan = 0.3f),
            ),
            bass("double-bass", "bass-round", from = 0.3),
            Layer(Kit.BRAZIL, from = 0.12, velocity = 80),
            counter("trombone", "saxophone", from = 0.7),
        ),
        ending = Ending.STOP,
    )

    val BOSSA = Style(
        "bossa", "Bossa nova", "Bossa nova", 112.0..152.0, 4, 4, cellBars = 2,
        tonics = listOf(0, 2, 3, 5, 7, 10), rhythms = Rhythms.BOSSA, feels = Grooves.BOSSA,
        modes = listOf(ModeChoice(ScaleKind.MAJOR, Harmonies.BOSSA_MAJOR, 1.2), ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.BOSSA_MINOR)),
        layers = listOf(
            melody("flute", "vibraphone", "piano", "saxophone", velocity = 80),
            // A puxada: o polegar fica com o baixo e os dedos tocam o acorde adiantado.
            Layer(
                Role.HARMONY, listOf("guitar"), Part.Comp(listOf("x--x--x-..x--x--", "..x--x--x--x--x-", "x-x--x-x.x--x-x-"), 4, 50, 70),
                velocity = 62, sound = TrackSound(pan = -0.2f),
            ),
            bass("double-bass", "bass-round", from = 0.3, velocity = 74),
            Layer(Kit.ACOUSTIC, from = 0.4, velocity = 62),
            pad("string-ensemble", "pad-warm", from = 0.68, voices = 4, low = 55, high = 76, velocity = 44),
            counter("saxophone", "cello", "horn", from = 0.72, velocity = 56),
        ),
    )

    val MARCH = Style(
        "marchinha", "Marchinha", "Carnival march", 108.0..138.0, 2, 4, cellBars = 2,
        tonics = listOf(0, 3, 5, 7, 10), rhythms = Rhythms.MARCH, feels = Grooves.MARCH,
        modes = listOf(
            ModeChoice(ScaleKind.MAJOR, Harmonies.MARCH_MAJOR, 1.4), ModeChoice(ScaleKind.HARMONIC_MINOR, Harmonies.MARCH_MINOR),
        ),
        layers = listOf(
            melody("trumpet", "clarinet", "saxophone", velocity = 92),
            Layer(
                Role.HARMONY, listOf("ukulele", "accordion", "guitar"),
                Part.Comp(listOf("..x...x...x...x.", "..x...xx..x...xx"), 3, 55, 76), velocity = 62, sound = TrackSound(pan = -0.25f),
            ),
            bass("tuba", from = 0.0, velocity = 84),
            Layer(Kit.ACOUSTIC, from = 0.15, velocity = 80),
            counter("trombone", "horn", from = 0.62, velocity = 72),
            pad("synth-brass", "horn", from = 0.8, low = 55),
        ),
        ending = Ending.STOP, lift = 0.5,
    )

    val ROCK = Style(
        "rock", "Rock", "Rock", 104.0..152.0, 4, 4, cellBars = 1,
        tonics = listOf(4, 7, 9, 2), rhythms = Rhythms.ROCK, feels = Grooves.ROCK,
        modes = listOf(ModeChoice(ScaleKind.MIXOLYDIAN, Harmonies.ROCK_MIXO), ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.ROCK_MINOR)),
        layers = listOf(
            melody("lead-sharp", "organ", "square", sound = TrackSound(reverb = 0.18f, delay = 0.15f, drive = 0.25f)),
            Layer(
                Role.HARMONY, listOf("saw", "supersaw"),
                Part.Comp(listOf("x---x-x-x---x-x-", "x--x--x-x-x-x-x-", "x.x.x.x.x.x.x.x."), 3, 50, 69, power = true), velocity = 66,
                sound = TrackSound(gainDb = -4f, pan = -0.3f, drive = 0.6f, lowCutHz = 110f),
            ),
            bass("bass-round", "bass-gallop", from = 0.3, sound = TrackSound(mono = true, drive = 0.2f, reverb = 0f)),
            Layer(Kit.ACOUSTIC, from = 0.15, velocity = 92),
            pad("organ", from = 0.66, low = 55, high = 76),
            counter("synth-strings", "organ", from = 0.8),
        ),
        ending = Ending.STOP, lift = 0.35,
    )

    val REGGAE = Style(
        "reggae", "Reggae", "Reggae", 66.0..88.0, 4, 4, cellBars = 1, swing = 0.2f,
        tonics = listOf(0, 2, 7, 9), rhythms = Rhythms.LAZY, feels = Grooves.REGGAE,
        modes = listOf(
            ModeChoice(ScaleKind.MAJOR, Harmonies.REGGAE_MAJOR, 1.2), ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.REGGAE_MINOR),
        ),
        layers = listOf(
            melody("saxophone", "trombone", "organ", sound = TrackSound(reverb = 0.2f, delay = 0.2f)),
            // Batida deslocada: a guitarra só fala no contratempo.
            Layer(
                Role.HARMONY, listOf("string-pluck", "piano", "guitar"),
                Part.Comp(listOf("..x...x...x...x.", "..xx..x...xx..x."), 3, 57, 76), velocity = 70,
                sound = TrackSound(pan = -0.3f, reverb = 0.12f, delay = 0.1f),
            ),
            Layer(
                Role.ARPEGGIO, listOf("house-organ"), Part.Comp(listOf(".x.x.x.x.x.x.x.x", "..o.x.o...o.x.o."), 3, 55, 72), from = 0.52,
                velocity = 44, sound = TrackSound(pan = 0.3f),
            ),
            bass(
                "bass-round", "sub", from = 0.25, velocity = 94,
                sound = TrackSound(gainDb = 2f, mono = true, reverb = 0f, highCutHz = 900f),
            ),
            Layer(Kit.ACOUSTIC, from = 0.15, velocity = 80, sound = TrackSound(reverb = 0.15f, delay = 0.08f)),
            counter("trombone", "horn", from = 0.68),
        ),
    )

    val LOFI = Style(
        "lofi", "Lo-fi", "Lo-fi", 68.0..90.0, 4, 4, cellBars = 1, swing = 0.45f,
        tonics = listOf(0, 2, 3, 5, 9, 10), rhythms = Rhythms.LAZY, feels = Grooves.LOFI,
        modes = listOf(ModeChoice(ScaleKind.MAJOR, Harmonies.LOFI_MAJOR), ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.LOFI_MINOR)),
        layers = listOf(
            melody(
                "vibraphone", "kalimba", "piano", "guitar", velocity = 74,
                sound = TrackSound(reverb = 0.25f, delay = 0.2f, highCutHz = 6500f),
            ),
            Layer(
                Role.HARMONY, listOf("fm-keys", "piano"),
                Part.Comp(listOf("x-----..x---....", "x------x--------", "x---------x---.."), 4, 52, 72), velocity = 56,
                sound = TrackSound(chorus = 0.3f, highCutHz = 4500f),
            ),
            bass("bass-round", "double-bass", from = 0.3, velocity = 82),
            Layer(Kit.LOFI, from = 0.35, velocity = 76),
            pad("pad-warm", "pad-dark", from = 0.62, low = 55),
            counter("clarinet", "saxophone", from = 0.72, velocity = 52),
        ),
        master = MasterSound(reverbSize = 0.45f, delayBeats = 0.75f, glue = 0.45f),
    )

    val HOUSE = Style(
        "house", "House", "House", 118.0..128.0, 4, 4, cellBars = 1, swing = 0.1f,
        tonics = listOf(0, 2, 5, 7, 9), rhythms = Rhythms.CLUB, feels = Grooves.HOUSE,
        modes = listOf(ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.CLUB_MINOR, 1.2), ModeChoice(ScaleKind.MAJOR, Harmonies.CLUB_MAJOR)),
        layers = listOf(
            melody("pluck", "organ", "lead-soft", sound = TrackSound(reverb = 0.25f, delay = 0.25f, sidechain = 0.2f)),
            Layer(
                Role.HARMONY, listOf("piano", "house-organ", "chord-stab"),
                Part.Comp(listOf("x--x--x---x--x--", "x..x..x...x.x...", "..x..x...x..x..."), 4, 55, 76), velocity = 74,
                sound = TrackSound(pan = -0.1f, sidechain = 0.35f),
            ),
            bass(
                "bass-pluck", "bass-round", from = 0.3, velocity = 92, part = Part.Bass(28, 47),
                sound = TrackSound(mono = true, reverb = 0f, sidechain = 0.5f),
            ),
            Layer(Kit.TR909, from = 0.18, velocity = 94),
            pad("pad-warm", "synth-strings", from = 0.62, low = 57, high = 79),
            Layer(Role.EFFECTS, listOf("fx-riser"), Part.Transition, velocity = 70, sound = TrackSound(gainDb = -6f, reverb = 0.4f)),
        ),
        forms = Forms.CLUB, ending = Ending.STOP, master = MasterSound(delayBeats = 0.75f, glue = 0.5f),
    )

    val TRAP = Style(
        "trap", "Trap", "Trap", 128.0..152.0, 4, 4, cellBars = 2,
        tonics = listOf(0, 2, 4, 5, 7, 9), rhythms = Rhythms.SONG, feels = Grooves.TRAP,
        modes = listOf(ModeChoice(ScaleKind.HARMONIC_MINOR, Harmonies.TRAP_MINOR), ModeChoice(ScaleKind.PHRYGIAN, Harmonies.TRAP_PHRYGIAN)),
        layers = listOf(
            melody("bell", "pluck", "synth-flute", "piano", sound = TrackSound(reverb = 0.3f, delay = 0.2f)),
            Layer(
                Role.ARPEGGIO, listOf("glass", "pluck", "string-pluck"),
                Part.Comp(listOf("0-2-3-2-1-2-3-2-", "0-1-3-1-2-1-3-1-"), 4, 60, 81), from = 0.0, velocity = 50,
                sound = TrackSound(pan = 0.25f, reverb = 0.35f, delay = 0.25f),
            ),
            bass(
                "bass-808", from = 0.3, velocity = 100,
                sound = TrackSound(gainDb = 1f, mono = true, legato = true, reverb = 0f, drive = 0.25f),
            ),
            Layer(Kit.TRAP, from = 0.35, velocity = 90),
            pad("synth-choir", "pad-dark", "synth-strings", from = 0.6, low = 55),
            counter("synth-strings", "synth-brass", from = 0.76),
            Layer(Role.EFFECTS, listOf("fx-impact"), Part.Transition, velocity = 84, sound = TrackSound(gainDb = -4f, reverb = 0.4f)),
        ),
        ending = Ending.STOP, master = MasterSound(reverbSize = 0.6f, glue = 0.45f),
    )

    val EPIC = Style(
        "epico", "Épico", "Epic", 76.0..112.0, 4, 4, cellBars = 1,
        tonics = listOf(0, 2, 4, 5, 7), rhythms = Rhythms.EPIC, feels = Grooves.EPIC,
        modes = listOf(
            ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.EPIC_MINOR, 1.2), ModeChoice(ScaleKind.MIXOLYDIAN, Harmonies.EPIC_MAJOR),
        ),
        layers = listOf(
            melody("trumpet", "violin", "horn", velocity = 92, sound = TrackSound(reverb = 0.4f)),
            // Cordas em notas curtas empurram a música para a frente.
            Layer(
                Role.ARPEGGIO, listOf("pizzicato", "string-ensemble"),
                Part.Comp(listOf("0.2.1.2.0.2.1.2.", "0.0.2.0.0.0.3.0.", "0.12.12.0.12.12."), 4, 50, 72), velocity = 62,
                sound = TrackSound(pan = -0.25f, reverb = 0.3f),
            ),
            bass("double-bass", "tuba", from = 0.3, velocity = 88, sound = TrackSound(reverb = 0.2f)),
            Layer(Kit.ORCHESTRA, from = 0.4, velocity = 92, sound = TrackSound(reverb = 0.35f)),
            pad("synth-choir", "string-ensemble", "synth-strings", from = 0.53, voices = 4, low = 52, high = 76, velocity = 62),
            counter("cello", "horn", from = 0.72, velocity = 74),
        ),
        lift = 0.6, master = MasterSound(reverbSize = 0.85f, glue = 0.35f),
    )

    val SUSPENSE = Style(
        "suspense", "Suspense", "Suspense", 60.0..104.0, 4, 4, cellBars = 1,
        tonics = listOf(0, 2, 4, 5, 9), rhythms = Rhythms.CALM, feels = Grooves.SUSPENSE,
        modes = listOf(
            ModeChoice(ScaleKind.HARMONIC_MINOR, Harmonies.SUSPENSE_MINOR), ModeChoice(ScaleKind.PHRYGIAN, Harmonies.TRAP_PHRYGIAN),
        ),
        layers = listOf(
            melody("celesta", "glass", "clarinet", "theremin", velocity = 76, sound = TrackSound(reverb = 0.45f, delay = 0.15f)),
            Layer(
                Role.ARPEGGIO, listOf("pizzicato", "marimba", "harp"),
                Part.Comp(listOf("0.1.2.1.0.1.2.1.", "0...1...2.1.0...", "0.0...1.0.0...2."), 3, 54, 71), velocity = 54,
                sound = TrackSound(pan = -0.2f, reverb = 0.35f),
            ),
            bass("cello", "double-bass", from = 0.3, velocity = 74, part = Part.Bass(36, 47), sound = TrackSound(reverb = 0.25f)),
            Layer(Kit.ORCHESTRA, from = 0.4, velocity = 66, sound = TrackSound(reverb = 0.35f)),
            pad("pad-dark", "synth-strings", from = 0.55, low = 55),
            counter("bassoon", "viola", from = 0.7),
        ),
        master = MasterSound(reverbSize = 0.8f, glue = 0.2f),
    )

    val CHIP = Style(
        "8bit", "8-bit", "8-bit", 124.0..172.0, 4, 4, cellBars = 1,
        tonics = listOf(0, 2, 4, 7, 9), rhythms = Rhythms.CHIP, feels = Grooves.CHIP,
        modes = listOf(ModeChoice(ScaleKind.MAJOR, Harmonies.REGGAE_MAJOR), ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.CHIP_MINOR)),
        layers = listOf(
            melody("chip-lead", "pulse", sound = TrackSound(reverb = 0.05f, delay = 0.12f)),
            // O arpejo ligeiro finge um acorde: o console só tocava uma nota por canal.
            Layer(
                Role.ARPEGGIO, listOf("chip-arp"), Part.Comp(listOf("0123012301230123", "0121012101210121", "0-1-2-3-2-1-2-1-"), 4, 57, 79),
                velocity = 54, sound = TrackSound(gainDb = -4f, pan = 0.2f, reverb = 0.05f),
            ),
            bass("chip-bass", from = 0.25, part = Part.Bass(28, 49), sound = TrackSound(mono = true, reverb = 0f)),
            Layer(Kit.CHIP, from = 0.4, velocity = 82, sound = TrackSound(reverb = 0f)),
            counter("square", "triangle", from = 0.68, velocity = 52, pan = -0.3f),
        ),
        ending = Ending.STOP, lift = 0.5, master = MasterSound(reverbSize = 0.2f, glue = 0.3f),
    )

    val AMBIENT = Style(
        "ambiente", "Ambiente", "Ambient", 54.0..78.0, 4, 4, cellBars = 1,
        tonics = listOf(0, 2, 4, 5, 7, 9), rhythms = Rhythms.SPARSE, feels = Grooves.AMBIENT,
        modes = listOf(
            ModeChoice(ScaleKind.LYDIAN, Harmonies.AMBIENT_LYDIAN), ModeChoice(ScaleKind.MAJOR, Harmonies.AMBIENT_MAJOR),
            ModeChoice(ScaleKind.DORIAN, Harmonies.AMBIENT_DORIAN),
        ),
        layers = listOf(
            melody("bell", "piano", "synth-flute", velocity = 68, sound = TrackSound(reverb = 0.6f, delay = 0.35f)),
            Layer(
                Role.PAD, listOf("pad-air", "pad-warm", "pad-dark"), Part.Sustain(4, 52, 74), velocity = 56,
                sound = TrackSound(gainDb = -3f, reverb = 0.55f, chorus = 0.25f),
            ),
            Layer(
                Role.ARPEGGIO, listOf("glass", "harp", "vibraphone"),
                Part.Comp(listOf("0---2---3---1---", "..0---1---3---2-", "0-----2-----3---"), 4, 57, 79), from = 0.5, velocity = 42,
                sound = TrackSound(pan = 0.3f, reverb = 0.6f, delay = 0.4f),
            ),
            bass("sub", "bass-round", from = 0.36, velocity = 64),
            Layer(Kit.WAVES, from = 0.72, velocity = 56, sound = TrackSound(reverb = 0.5f)),
            counter("synth-choir", "cello", from = 0.68, velocity = 46),
        ),
        master = MasterSound(reverbSize = 0.95f, delayFeedback = 0.5f, glue = 0.15f),
    )

    val BOOM = Style(
        "treme-caixa", "Treme-caixa", "Speaker shaker", 62.0..84.0, 4, 4, cellBars = 1,
        // Em Mi e Fá, os acordes escolhidos têm o baixo entre 41 e 65 Hz.
        tonics = listOf(4, 5), rhythms = Rhythms.CALM, feels = Grooves.BOOM,
        modes = listOf(
            ModeChoice(ScaleKind.NATURAL_MINOR, Harmonies.BOOM_MINOR), ModeChoice(ScaleKind.MAJOR, Harmonies.BOOM_MAJOR),
            ModeChoice(ScaleKind.PHRYGIAN, Harmonies.BOOM_PHRYGIAN),
        ),
        layers = listOf(
            melody("bell", "lead-soft", "synth-flute", velocity = 76, sound = TrackSound(reverb = 0.3f, delay = 0.25f, lowCutHz = 200f)),
            bass(
                "bass-808", "sub", from = 0.0, velocity = 108, part = Part.Bass(28, 36),
                sound = TrackSound(gainDb = 4f, mono = true, reverb = 0f, sidechain = 0.35f),
            ),
            Layer(Kit.TR808, from = 0.25, velocity = 96, sound = TrackSound(reverb = 0.03f)),
            pad("pad-dark", "pad-warm", from = 0.55, low = 57, high = 76, velocity = 46),
            counter("synth-choir", "theremin", from = 0.72, velocity = 48),
            Layer(Role.EFFECTS, listOf("fx-impact"), Part.Transition, velocity = 80, sound = TrackSound(gainDb = -4f, reverb = 0.3f)),
        ),
        ending = Ending.RITARDANDO, master = MasterSound(reverbSize = 0.4f, glue = 0.4f),
    )

    /** Os 18 do pedido original. */
    val songs: List<Style> = listOf(
        LULLABY, WALTZ, CIRANDA, BAIAO, XOTE, SAMBA, BOSSA, MARCH, ROCK, REGGAE, LOFI, HOUSE, TRAP, EPIC, SUSPENSE, CHIP, AMBIENT, BOOM,
    )

    /** Na ordem em que aparecem para a pessoa. */
    val all: List<Style> = songs + ClubStyles.all
    private val byId = all.associateBy { it.id }

    operator fun get(id: String): Style? = byId[id]
}
