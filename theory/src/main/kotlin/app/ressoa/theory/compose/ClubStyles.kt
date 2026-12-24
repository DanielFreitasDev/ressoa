package app.ressoa.theory.compose

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.TrackSound

/** Os 30 estilos eletrônicos. Cada receita usa até 8 faixas, que é o que o editor abre. */
object ClubStyles {
    private fun opening(low: Float, high: Float, bars: Int = 8) = Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, low, high, bars)
    private fun waving(target: AutomationTarget, low: Float, high: Float, bars: Int = 8) = Motion(target, Motion.Shape.WAVE, low, high,
        bars)

    /** O corta-grave sobe na subida e some no drop: o grave volta de uma vez. */
    private fun lifting(high: Float) = Motion(AutomationTarget.HIGH_PASS_HZ, Motion.Shape.RISE, 20f, high)

    private fun lead(
        vararg timbres: String, velocity: Int = 90, gain: Float = 0f, reverb: Float = 0.25f, delay: Float = 0.22f, drive: Float = 0f,
        low: Float = 1500f, high: Float = 13000f,
    ) = Layer(
        Role.MELODY, timbres.toList(), Part.Melody, velocity = velocity,
        sound = TrackSound(gainDb = gain, reverb = reverb, delay = delay, drive = drive, lowCutHz = 180f, sidechain = 0.15f),
        motions = listOf(opening(low, high), waving(AutomationTarget.DELAY, delay * 0.6f, delay * 1.4f, 16)),
    )

    private fun stabs(
        vararg timbres: String, patterns: List<String>, on: String = "aBDEk", voices: Int = 4, from: Int = 54, to: Int = 76,
        velocity: Int = 74, gain: Float = -3f, duck: Float = 0.4f, low: Float = 500f, high: Float = 9000f,
            extra: List<Motion> = emptyList(),
    ) = Layer(
        Role.HARMONY, timbres.toList(), Part.Comp(patterns, voices, from, to), velocity = velocity,
        sound = TrackSound(gainDb = gain, pan = -0.1f, reverb = 0.22f, delay = 0.12f, lowCutHz = 180f, sidechain = duck),
        cue = Stages(on), motions = listOf(opening(low, high)) + extra,
    )

    private fun arp(
        vararg timbres: String, patterns: List<String>, on: String = "aBUDEK", voices: Int = 4, from: Int = 57, to: Int = 81,
        velocity: Int = 58, gain: Float = -4f, pan: Float = 0.2f, low: Float = 700f, high: Float = 9000f, bars: Int = 8,
    ) = Layer(
        Role.ARPEGGIO, timbres.toList(), Part.Comp(patterns, voices, from, to), velocity = velocity,
        sound = TrackSound(gainDb = gain, pan = pan, reverb = 0.28f, delay = 0.3f, lowCutHz = 250f, sidechain = 0.35f),
        cue = Stages(on), motions = listOf(opening(low, high, bars)),
    )

    private fun pad(
        vararg timbres: String, on: String = "iKUE", from: Int = 55, to: Int = 77, voices: Int = 4, velocity: Int = 54, gain: Float = -6f,
        duck: Float = 0.6f, low: Float = 400f, high: Float = 6500f,
    ) = Layer(
        Role.PAD, timbres.toList(), Part.Sustain(voices, from, to), velocity = velocity,
        sound = TrackSound(gainDb = gain, reverb = 0.42f, chorus = 0.25f, lowCutHz = 200f, sidechain = duck),
        cue = Stages(on), motions = listOf(opening(low, high)),
    )

    private fun counter(vararg timbres: String, on: String = "E", velocity: Int = 60, pan: Float = 0.25f) = Layer(
        Role.COUNTER, timbres.toList(), Part.Counter, velocity = velocity,
        sound = TrackSound(gainDb = -4f, pan = pan, reverb = 0.32f, delay = 0.18f, lowCutHz = 200f, sidechain = 0.3f),
        cue = Stages(on), motions = listOf(opening(900f, 9000f)),
    )

    /** O tema dobrado por um timbre mais largo, só onde a música precisa crescer. */
    private fun double(vararg timbres: String, on: String = "E", semitones: Int = 0, velocity: Int = 78, gain: Float = -5f) = Layer(
        Role.COUNTER, timbres.toList(), Part.Double(semitones), velocity = velocity,
        sound = TrackSound(gainDb = gain, reverb = 0.3f, delay = 0.15f, chorus = 0.2f, lowCutHz = 250f, sidechain = 0.35f),
        cue = Stages(on), motions = listOf(opening(1500f, 14000f)),
    )

    /** Baixo que anda sozinho: a fundamental é o próprio grave. */
    private fun deepBass(
        vararg timbres: String, on: String = "aBDEO", velocity: Int = 100, duck: Float = 0.5f, drive: Float = 0.1f, gain: Float = 0f,
        legato: Boolean = false, highCut: Float = 0f, motions: List<Motion> = listOf(opening(180f, 1800f)),
    ) = Layer(
        Role.BASS, timbres.toList(), Part.Bass(28, 36), velocity = velocity,
        sound = TrackSound(
            gainDb = gain, reverb = 0f, drive = drive, sidechain = duck, mono = true, legato = legato, highCutHz = highCut,
        ),
        cue = Stages(on), motions = motions,
    )

    /** Baixo médio, com corta-grave: o peso fica com [sub]. */
    private fun midBass(
        vararg timbres: String, on: String = "aBDEO", velocity: Int = 94, duck: Float = 0.45f, drive: Float = 0.15f, gain: Float = -1f,
        legato: Boolean = false, high: Int = 48, motions: List<Motion> = listOf(opening(250f, 4000f)),
    ) = Layer(
        Role.BASS, timbres.toList(), Part.Bass(28, high, top = 36), velocity = velocity,
        sound = TrackSound(gainDb = gain, reverb = 0.02f, drive = drive, lowCutHz = 90f, sidechain = duck, mono = true, legato = legato),
        cue = Stages(on), motions = motions,
    )

    private fun sub(on: String = "aBDEO", timbre: String = "sub", duck: Float = 0.6f, gain: Float = 0f, velocity: Int = 100) = Layer(
        Role.SUB, listOf(timbre), Part.Sub, velocity = velocity,
        sound = TrackSound(gainDb = gain, reverb = 0f, highCutHz = 160f, sidechain = duck, mono = true), cue = Stages(on),
    )

    private fun drums(kit: Kit, velocity: Int = 96, on: String = "IABCUDEO", reverb: Float = 0.06f, drive: Float = 0f, lift: Float = 260f) =
        Layer(
            Role.DRUMS, listOf(kit.id), Part.Drums, velocity = velocity, sound = TrackSound(reverb = reverb, drive = drive),
            cue = Stages(on),
            motions = listOf(lifting(lift), Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.ENTER, 3000f, 20000f)),
        )

    private val RISER = Layer(
        Role.EFFECTS, listOf("fx-riser"), Part.Transition, velocity = 74, sound = TrackSound(gainDb = -6f, reverb = 0.4f),
            cue = Stages("U"),
    )

    /** Tônicas entre 41 e 65 Hz, das mais usadas em cada família. */
    private val DARK = listOf(4, 5, 6, 7, 8, 9)
    private val WARM = listOf(0, 5, 7, 9, 10, 11)
    private val WIDE = listOf(4, 5, 6, 7, 8, 9, 10, 11, 0)

    private val SOUL = listOf(ModeChoice(ScaleKind.NATURAL_MINOR, ClubHarmonies.SOUL_MINOR, 1.2), ModeChoice(ScaleKind.MAJOR,
        ClubHarmonies.SOUL_MAJOR))
    private val PEDAL = listOf(ModeChoice(ScaleKind.NATURAL_MINOR, ClubHarmonies.PEDAL_MINOR), ModeChoice(ScaleKind.DORIAN,
        ClubHarmonies.PEDAL_DORIAN))
    private val SHADOW = PEDAL + ModeChoice(ScaleKind.PHRYGIAN, ClubHarmonies.PEDAL_PHRYGIAN)
    private val ANTHEM = listOf(ModeChoice(ScaleKind.NATURAL_MINOR, ClubHarmonies.ANTHEM_MINOR, 1.3), ModeChoice(ScaleKind.MAJOR,
        ClubHarmonies.ANTHEM_MAJOR))
    private val DISCO = listOf(ModeChoice(ScaleKind.NATURAL_MINOR, ClubHarmonies.DISCO_MINOR), ModeChoice(ScaleKind.MAJOR,
        ClubHarmonies.DISCO_MAJOR, 1.2))
    private val HEAVY = listOf(ModeChoice(ScaleKind.HARMONIC_MINOR, ClubHarmonies.HEAVY_MINOR), ModeChoice(ScaleKind.PHRYGIAN,
        ClubHarmonies.PEDAL_PHRYGIAN))
    private val BLOOM = listOf(ModeChoice(ScaleKind.MAJOR, ClubHarmonies.BLOOM_MAJOR, 1.3), ModeChoice(ScaleKind.NATURAL_MINOR,
        ClubHarmonies.BLOOM_MINOR))

    private val FLOOR = Club(roll = Drum.SNARE)
    private val CLAPS = Club(roll = Drum.CLAP)

    private fun style(
        id: String, pt: String, en: String, bpm: Int, tonics: List<Int>, modes: List<ModeChoice>, rhythms: RhythmBook, feels: List<Feel>,
        layers: List<Layer>, swing: Float = 0f, club: Club = FLOOR,
        master: MasterSound = MasterSound(reverbSize = 0.55f, delayBeats = 0.75f, glue = 0.5f),
    ) = Style(
        // O andamento é parte do gênero: o clima só o empurra um pouco.
        id, pt, en, bpm - 2.0..bpm + 2.0, 4, 4, cellBars = 1, swing = swing, tonics = tonics, modes = modes, rhythms = rhythms,
            feels = feels,
        layers = layers, ending = Ending.STOP, master = master, club = club,
    )

    val CHICAGO_HOUSE = style(
        "chicago-house", "Chicago house", "Chicago house", 122, WARM, SOUL, Rhythms.CLUB, ClubGrooves.CHICAGO, swing = 0.15f, club = CLAPS,
        layers = listOf(
            lead("house-organ", "pluck", "lead-soft"),
            stabs("piano", patterns = listOf("x..x..x...x.x...", "x..x..x..x..x-..", "..x..x...x..x..."), on = "aBDEK", velocity = 82,
                gain = -1f),
            midBass("bass-pluck", high = 48), sub(), drums(Kit.TR909), pad("synth-strings", "pad-warm"), RISER,
        ),
    )

    val DEEP_HOUSE = style(
        "deep-house", "Deep house", "Deep house", 120, WARM, SOUL, Rhythms.CLUB, ClubGrooves.DEEP, swing = 0.25f, club = CLAPS,
        layers = listOf(
            lead("fm-keys", "lead-soft", "synth-flute", velocity = 80, reverb = 0.32f, high = 7000f),
            stabs(
                "house-organ", "fm-keys", patterns = listOf("..x--...x--.....", "x-....x-..x--...", "..x-..x-.....x-."), on = "ABDEK",
                velocity = 62, low = 350f, high = 2600f,
            ),
            deepBass("bass-round", duck = 0.4f, drive = 0.05f), drums(Kit.TR909, velocity = 86, reverb = 0.12f),
            pad("pad-warm", "pad-dark", on = "IKUE", high = 3500f), counter("synth-flute", "synth-strings"), RISER,
        ),
        master = MasterSound(reverbSize = 0.7f, delayBeats = 0.75f, delayFeedback = 0.45f, glue = 0.4f),
    )

    val ACID_HOUSE = style(
        "acid-house", "Acid house", "Acid house", 125, DARK, PEDAL, ClubRhythms.HYPNO, ClubGrooves.ACID, club = CLAPS,
        layers = listOf(
            lead("lead-sharp", "chord-stab", "square", velocity = 80, gain = -2f),
            stabs("chord-stab", patterns = listOf("......x.........", "x..x............", "..x.....x......."), on = "bDEk", velocity = 70),
            midBass(
                "bass-acid", on = "iABUDEKO", legato = true, drive = 0.35f, gain = 0f,
                motions = listOf(waving(AutomationTarget.LOW_PASS_HZ, 260f, 5200f, 16), waving(AutomationTarget.RESONANCE, 0.35f, 0.85f,
                    8)),
            ),
            sub(on = "ABDEO", gain = -2f), drums(Kit.TR909, velocity = 98), pad("pad-dark", on = "KE"), RISER,
        ),
    )

    val DETROIT_TECHNO = style(
        "detroit-techno", "Detroit techno", "Detroit techno", 130, DARK, PEDAL, ClubRhythms.HYPNO, ClubGrooves.DETROIT, swing = 0.2f,
        layers = listOf(
            lead("lead-soft", "pluck", "bell", delay = 0.35f),
            stabs(
                "chord-stab", patterns = listOf("...x..x.........", "x..x..x...x.....", "..x..x....x..x.."), on = "ABDEK", velocity = 78,
                high = 7000f,
            ),
            midBass("bass-pluck", "bass-round"), sub(), drums(Kit.TR909), pad("synth-strings", on = "IKUE", high = 5000f), RISER,
        ),
        master = MasterSound(reverbSize = 0.7f, delayBeats = 0.75f, delayFeedback = 0.5f, glue = 0.5f),
    )

    val HARD_TECHNO = style(
        "techno-pesado", "Techno pesado", "Hard techno", 138, listOf(4, 5, 6, 7), SHADOW, ClubRhythms.HYPNO, ClubGrooves.HARD_TECHNO,
        layers = listOf(
            lead("lead-hoover", "lead-sharp", velocity = 84, gain = -2f, drive = 0.25f, high = 7000f),
            arp(
                "chord-stab", "square", patterns = listOf("0.0.1.0.2.0.1.0.", "0..0..1.0..2..1."), on = "iaBUDEk", low = 300f, high = 5500f,
            ),
            // A cauda do bumbo: baixo escuro, sem ataque, que a batida empurra para baixo.
            deepBass("bass-reese", "sub", on = "IABDEO", duck = 0.85f, drive = 0.4f, highCut = 220f, motions = emptyList()),
            drums(Kit.TECHNO, velocity = 108, drive = 0.25f), pad("pad-dark", on = "KE", high = 2500f), RISER,
        ),
        master = MasterSound(reverbSize = 0.75f, delayBeats = 0.75f, glue = 0.7f),
    )

    val MELODIC_TECHNO = style(
        "melodic-techno", "Melodic techno", "Melodic techno", 124, DARK, listOf(ModeChoice(ScaleKind.NATURAL_MINOR,
            ClubHarmonies.ANTHEM_MINOR)) + PEDAL,
        ClubRhythms.HYPNO, ClubGrooves.MELODIC,
        layers = listOf(
            lead("lead-soft", "synth-choir", "theremin", reverb = 0.4f, delay = 0.35f, high = 8000f),
            arp(
                "pluck", "string-pluck", patterns = listOf("0.2.3.1.2.0.3.2.", "0120312032103201", "0..2..3..1..2.3."), on = "IABUDEK",
                    velocity = 62,
                low = 400f, high = 8000f, bars = 16,
            ),
            midBass("bass-reese", "bass-synthwave"), sub(), drums(Kit.TECHNO, velocity = 94), pad("pad-dark", "synth-strings", on = "KUE",
                high = 4000f),
            stabs("synth-brass", "supersaw", patterns = listOf("x-----..........", "x---......x-...."), on = "E", velocity = 60,
                voices = 3), RISER,
        ),
        master = MasterSound(reverbSize = 0.8f, delayBeats = 0.75f, delayFeedback = 0.5f, glue = 0.45f),
    )

    val MINIMAL = style(
        "minimal", "Minimal", "Minimal", 126, DARK, SHADOW, ClubRhythms.HYPNO, ClubGrooves.MINIMAL, swing = 0.18f,
        layers = listOf(
            lead("mallet", "glass", "pluck", velocity = 74, delay = 0.35f, high = 8000f),
            arp("pluck", "square", patterns = listOf("0.....1.........", "..0..0.....2....", "0......2..1....."), on = "aBUDEk", low = 400f,
                high = 5000f),
            deepBass("bass-round", "bass-pluck", on = "iABDEO"), drums(Kit.TECHNO, velocity = 84), pad("pad-air", "pad-dark", on = "KE",
                gain = -9f),
            RISER,
        ),
        master = MasterSound(reverbSize = 0.5f, delayBeats = 0.75f, delayFeedback = 0.55f, glue = 0.35f),
    )

    val TRANCE = style(
        "trance", "Trance", "Trance", 138, WIDE, ANTHEM, ClubRhythms.ANTHEM, ClubGrooves.TRANCE, club = Club(gap = 1),
        layers = listOf(
            lead("supersaw", "lead-soft", velocity = 94, reverb = 0.35f, delay = 0.3f, low = 1200f),
            arp("pluck", patterns = listOf("0123012301230123", "0121012301210123", "0213021302130213"), on = "IABUDEK", low = 500f,
                high = 10000f, bars = 16),
            stabs("supersaw", patterns = listOf("x-x-..x-..x-x-..", "x--x--x-x--x--x-"), on = "bE", velocity = 66, gain = -6f, duck = 0.6f),
            deepBass("bass-gallop", "bass-synthwave", duck = 0.6f, motions = listOf(opening(250f, 3000f))), drums(Kit.TR909),
            pad("synth-strings", "synth-choir", on = "IKUDE", gain = -7f), double("lead-sharp", semitones = 12, gain = -9f), RISER,
        ),
        master = MasterSound(reverbSize = 0.8f, delayBeats = 0.75f, delayFeedback = 0.45f, glue = 0.5f),
    )

    val PSYTRANCE = style(
        "psytrance", "Psytrance", "Psytrance", 145, listOf(4, 5, 6, 7), SHADOW, ClubRhythms.HYPNO, ClubGrooves.PSY,
        layers = listOf(
            lead("lead-sharp", "theremin", "square", velocity = 82, delay = 0.35f),
            arp("lead-sharp", "pluck", patterns = listOf("0.12.01.2.10.213", "01.2.0.1302.1.0.", "0.0.3.1.0.2.1.3."), on = "aBUDEK",
                velocity = 60, low = 400f, high = 8000f, bars = 4),
            deepBass("bass-gallop", on = "IABDEO", duck = 0.55f, drive = 0.15f, motions = listOf(opening(300f, 2600f, 4))),
            drums(Kit.TECHNO, velocity = 102), pad("pad-dark", "synth-choir", on = "KE"),
            Layer(
                Role.EFFECTS, listOf("fx-siren", "fx-riser"), Part.Transition, velocity = 66, sound = TrackSound(gainDb = -9f,
                    reverb = 0.45f, delay = 0.4f),
                cue = Stages("U"),
            ),
        ),
    )

    val PROGRESSIVE_HOUSE = style(
        "progressive-house", "Progressive house", "Progressive house", 126, WIDE, ANTHEM, ClubRhythms.ANTHEM, ClubGrooves.PROGRESSIVE,
            club = CLAPS,
        layers = listOf(
            lead("lead-soft", "pluck", reverb = 0.35f, delay = 0.3f),
            stabs("supersaw", "synth-brass", patterns = listOf("x--x--x-x--x--x-", "x-..x-..x-x-..x-"), on = "bDE", velocity = 68,
                gain = -5f, duck = 0.6f),
            arp("pluck", "string-pluck", patterns = listOf("0-2-1-3-2-1-3-2-", "0.12.3.10.12.3.2"), on = "IABUEK", bars = 16),
            midBass("bass-synthwave", "bass-reese"), sub(), drums(Kit.TR909), pad("pad-warm", "synth-strings", on = "iKUE"), RISER,
        ),
        master = MasterSound(reverbSize = 0.75f, delayBeats = 0.75f, delayFeedback = 0.42f, glue = 0.5f),
    )

    val ELECTRO_HOUSE = style(
        "electro-house", "Electro house", "Electro house", 128, DARK, HEAVY + PEDAL, Rhythms.CLUB, ClubGrooves.ELECTRO_HOUSE, club = CLAPS,
        layers = listOf(
            lead("lead-sharp", "saw", velocity = 90, drive = 0.2f, delay = 0.15f),
            stabs("square", "chord-stab", patterns = listOf("x..x..x.........", "x.x...x..x......"), on = "BE", velocity = 64),
            midBass(
                "bass-growl", drive = 0.45f, gain = 1f,
                motions = listOf(opening(400f, 9000f, 4), waving(AutomationTarget.MODULATION, 0.1f, 0.9f, 2)),
            ),
            sub(), drums(Kit.TR909, velocity = 104), pad("pad-dark", "synth-strings", on = "KUE"), RISER,
        ),
        master = MasterSound(reverbSize = 0.45f, glue = 0.65f),
    )

    val BIG_ROOM = style(
        "big-room", "Big room", "Big room", 128, listOf(4, 5, 6, 7, 9), ANTHEM, ClubRhythms.ANTHEM, ClubGrooves.BIG_ROOM,
            club = Club(gap = 2),
        layers = listOf(
            lead("lead-sharp", "supersaw", velocity = 98, delay = 0.12f, drive = 0.15f),
            stabs("supersaw", patterns = listOf("x-..x-..x-..x-..", "x--x--x-........"), on = "BuK", velocity = 70, duck = 0.5f),
            // O bumbo é o baixo: o sub estica a cauda dele.
            deepBass("sub", "bass-808", on = "aBDEO", duck = 0.35f, drive = 0.2f, velocity = 108, gain = 1f, motions = emptyList()),
            drums(Kit.HARD, velocity = 112, lift = 400f), pad("synth-choir", "synth-strings", on = "IKUE", high = 8000f),
            double("supersaw", semitones = 12, gain = -6f), RISER,
        ),
        master = MasterSound(reverbSize = 0.85f, glue = 0.7f),
    )

    val FRENCH_HOUSE = style(
        "french-house", "French house", "French house", 124, WIDE, DISCO, Rhythms.CLUB, ClubGrooves.FRENCH, swing = 0.12f, club = CLAPS,
        layers = listOf(
            lead("synth-brass", "lead-soft", "pluck", velocity = 86),
            stabs(
                "string-pluck", "fm-keys", patterns = listOf("..x.x..x..x.x...", "x..x.x..x..x.x.."), on = "IABUDEK", velocity = 76,
                    duck = 0.7f,
                low = 300f, high = 11000f,
            ),
            midBass("bass-pluck", "bass-round", high = 48), sub(), drums(Kit.TR909, velocity = 100),
            Layer(
                Role.PAD, listOf("synth-strings"), Part.Sustain(4, 60, 82), velocity = 62,
                sound = TrackSound(gainDb = -6f, reverb = 0.3f, chorus = 0.4f, lowCutHz = 300f, sidechain = 0.75f),
                cue = Stages("BUKE"), motions = listOf(waving(AutomationTarget.LOW_PASS_HZ, 350f, 9000f, 8)),
            ),
            RISER,
        ),
        master = MasterSound(reverbSize = 0.4f, glue = 0.75f),
    )

    val EURODANCE = style(
        "eurodance", "Eurodance", "Eurodance", 140, WIDE, ANTHEM, ClubRhythms.ANTHEM, ClubGrooves.EURO, club = CLAPS,
        layers = listOf(
            lead("lead-sharp", "supersaw", "square", velocity = 96),
            stabs("piano", "house-organ", patterns = listOf("x..x..x.x..x..x.", "x.x..x..x.x..x.."), on = "ABDEK", velocity = 74),
            midBass("bass-pluck", "bass-synthwave", high = 48), sub(), drums(Kit.TR909, velocity = 100),
            pad("synth-strings", on = "IKUE"), double("supersaw", semitones = 12, gain = -8f), RISER,
        ),
    )

    val HARDSTYLE = style(
        "hardstyle", "Hardstyle", "Hardstyle", 150, listOf(4, 5, 6, 7, 8), ANTHEM, ClubRhythms.ANTHEM, ClubGrooves.HARDSTYLE,
        layers = listOf(
            lead("supersaw", "lead-sharp", velocity = 100, reverb = 0.35f, low = 1500f),
            arp("pluck", patterns = listOf("0.1.2.3.2.1.0.1.", "0-1-2-1-3-2-1-2-"), on = "aBUK"),
            deepBass("bass-reese", "bass-growl", drive = 0.5f, duck = 0.7f, velocity = 104, motions = listOf(opening(220f, 1600f, 4))),
            drums(Kit.HARD, velocity = 114, drive = 0.3f, lift = 350f), pad("synth-choir", "synth-strings", on = "IKUDE"),
            double("lead-sharp", semitones = 12, gain = -7f), RISER,
        ),
        master = MasterSound(reverbSize = 0.8f, glue = 0.75f),
    )

    val HARDCORE = style(
        "hardcore", "Hardcore", "Hardcore", 175, listOf(4, 5, 6, 7), HEAVY + ANTHEM, ClubRhythms.FAST, ClubGrooves.HARDCORE,
        layers = listOf(
            lead("lead-hoover", "supersaw", velocity = 98, drive = 0.3f),
            stabs("piano", "chord-stab", patterns = listOf("x...x...x..x..x.", "x..x..x...x...x."), on = "BKE", velocity = 80),
            deepBass("bass-reese", "bass-growl", drive = 0.6f, duck = 0.75f, velocity = 104, motions = listOf(opening(200f, 1500f, 4))),
            drums(Kit.HARD, velocity = 118, drive = 0.5f), pad("synth-choir", "pad-dark", on = "IKUE"), RISER,
        ),
        master = MasterSound(reverbSize = 0.65f, glue = 0.8f),
    )

    val DRUM_AND_BASS = style(
        "drum-and-bass", "Drum and bass", "Drum and bass", 174, DARK, listOf(ModeChoice(ScaleKind.NATURAL_MINOR,
            ClubHarmonies.SOUL_MINOR)) + PEDAL,
        ClubRhythms.FAST, ClubGrooves.DRUM_AND_BASS,
        layers = listOf(
            lead("lead-soft", "pluck", "bell", reverb = 0.38f, delay = 0.3f),
            arp("pluck", "glass", patterns = listOf("0-1-2-3-1-2-0-2-", "0---2---3-2-1---"), on = "IABUEK"),
            midBass(
                "bass-reese", drive = 0.3f, high = 43,
                motions = listOf(opening(300f, 5000f), waving(AutomationTarget.MODULATION, 0.1f, 0.8f, 4)),
            ),
            sub(), drums(Kit.BREAKS, velocity = 102), pad("pad-air", "pad-dark", on = "IcKUDE"), stabs("fm-keys",
                patterns = listOf("x-----..........", "......x-----...."), on = "E"),
            RISER,
        ),
        master = MasterSound(reverbSize = 0.7f, delayBeats = 0.75f, glue = 0.55f),
    )

    val JUNGLE = style(
        "jungle", "Jungle", "Jungle", 165, WIDE, PEDAL + SOUL.first(), ClubRhythms.FAST, ClubGrooves.JUNGLE,
        layers = listOf(
            lead("lead-soft", "synth-flute", "bell", reverb = 0.35f, delay = 0.35f),
            // Órgão no contratempo: a herança do reggae.
            stabs("house-organ", "fm-keys", patterns = listOf("....x.......x...", "....x..x....x..."), on = "ABDEK", velocity = 66),
            deepBass("bass-round", "sub", duck = 0.25f, velocity = 108, highCut = 700f, motions = listOf(opening(180f, 700f))),
            drums(Kit.BREAKS, velocity = 104), pad("pad-air", "pad-warm", on = "IKUE"), counter("synth-strings", "synth-choir"), RISER,
        ),
        master = MasterSound(reverbSize = 0.7f, delayBeats = 0.75f, delayFeedback = 0.5f, glue = 0.5f),
    )

    val BREAKBEAT = style(
        "breakbeat", "Breakbeat", "Breakbeat", 132, WIDE, PEDAL + ANTHEM, ClubRhythms.SYNCOPATED, ClubGrooves.BREAKBEAT, swing = 0.12f,
        layers = listOf(
            lead("square", "lead-sharp", "house-organ", delay = 0.2f),
            stabs("chord-stab", "piano", patterns = listOf("x..x..x.....x...", "..x..x....x..x.."), on = "aBDEK", velocity = 78),
            midBass("bass-acid", "bass-growl", drive = 0.25f, motions = listOf(waving(AutomationTarget.LOW_PASS_HZ, 350f, 5000f, 8))),
            sub(), drums(Kit.BREAKS, velocity = 102), pad("synth-strings", on = "IKUE"), RISER,
        ),
    )

    val UK_GARAGE = style(
        "uk-garage", "UK garage", "UK garage", 132, WARM, SOUL, ClubRhythms.SYNCOPATED, ClubGrooves.GARAGE, swing = 0.55f, club = CLAPS,
        layers = listOf(
            lead("lead-soft", "mallet", "bell", velocity = 84, delay = 0.25f),
            stabs("house-organ", "fm-keys", patterns = listOf("..x..x....x..x..", "x..x...x..x....."), on = "ABDEK", velocity = 70,
                high = 6000f),
            midBass("bass-round", "bass-pluck", high = 48), sub(duck = 0.3f), drums(Kit.TR909, velocity = 96), pad("pad-warm", "pad-air",
                on = "IKUE"),
            RISER,
        ),
    )

    val DUBSTEP = style(
        "dubstep", "Dubstep", "Dubstep", 140, listOf(4, 5, 6, 7), HEAVY + PEDAL.first(), ClubRhythms.HALF_TIME, ClubGrooves.DUBSTEP,
            club = Club(gap = 2),
        layers = listOf(
            lead("lead-soft", "bell", "theremin", reverb = 0.4f, delay = 0.3f),
            arp("glass", "pluck", patterns = listOf("0---2---1---3---", "0-..2-..3-..1-.."), on = "IaUKO", velocity = 52),
            midBass(
                "bass-wobble", on = "bDEO", drive = 0.4f, gain = 2f, high = 43,
                motions = listOf(
                    opening(500f, 7000f, 4),
                    // A roda de modulação muda a velocidade do balanço: colcheia, tercina, semicolcheia.
                    Motion(
                        AutomationTarget.MODULATION, Motion.Shape.STEPS, 0f, 1f, bars = 4,
                        steps = listOf(0.25f, 0.25f, 0.5f, 0.75f, 0.25f, 0.5f, 1f, 0.5f),
                    ),
                ),
            ),
            sub(on = "ABDEO", duck = 0.35f), drums(Kit.TRAP, velocity = 108), pad("pad-dark", "synth-choir", on = "IKUE"),
            stabs("synth-brass", "lead-hoover", patterns = listOf("x-..........x-..", "......x-..x-...."), on = "E", velocity = 72,
                voices = 3), RISER,
        ),
        master = MasterSound(reverbSize = 0.75f, glue = 0.65f),
    )

    val TRAP = style(
        "trap-eletronico", "Trap eletrônico", "EDM trap", 145, listOf(4, 5, 6, 7, 8), HEAVY, ClubRhythms.HALF_TIME, ClubGrooves.TRAP,
            club = Club(gap = 2),
        layers = listOf(
            lead("lead-hoover", "bell", "pluck", velocity = 92, delay = 0.2f),
            arp("pluck", "string-pluck", patterns = listOf("0-2-3-2-1-2-3-1-", "0.1.2.0.1.2.3.2."), on = "IaUK"),
            deepBass("bass-808", duck = 0.3f, drive = 0.35f, legato = true, velocity = 108, gain = 1f, motions = listOf(opening(250f,
                2500f))),
            drums(Kit.TRAP, velocity = 104), pad("synth-choir", "pad-dark", on = "IKUE"), stabs("synth-brass",
                patterns = listOf("x-....x-........", "x-..x-....x-...."), on = "bDE", velocity = 78, voices = 3),
            RISER,
        ),
        master = MasterSound(reverbSize = 0.65f, glue = 0.65f),
    )

    val FUTURE_BASS = style(
        "future-bass", "Future bass", "Future bass", 150, WIDE, BLOOM, ClubRhythms.HALF_TIME, ClubGrooves.FUTURE, club = Club(gap = 1),
        layers = listOf(
            lead("lead-soft", "bell", "pluck", velocity = 92, reverb = 0.35f),
            // Acordes que pulsam: a cada colcheia o volume abre e fecha, e o filtro respira por cima.
            stabs(
                "supersaw", patterns = listOf("X.x.x.X.x.x.X.x.", "X-..x.x.X-..x.x."), on = "bDE", velocity = 82, gain = -2f, from = 55,
                    to = 79, duck = 0.6f,
                low = 700f, high = 12000f,
                extra = listOf(
                    Motion(
                        AutomationTarget.GAIN_DB, Motion.Shape.STEPS, -9f, -1f, bars = 2,
                        steps = listOf(1f, 0.6f, 0.9f, 0.5f, 1f, 0.7f, 1f, 0.4f),
                    ),
                ),
            ),
            arp("pluck", "glass", patterns = listOf("0-1-2-3-2-1-2-3-", "0.12.3.20.12.3.1"), on = "IABUEK"),
            midBass("bass-reese", "bass-synthwave", high = 43), sub(duck = 0.3f), drums(Kit.TRAP, velocity = 102), pad("pad-warm",
                "pad-air", on = "IKU"), RISER,
        ),
        master = MasterSound(reverbSize = 0.75f, glue = 0.6f),
    )

    val MIAMI_BASS = style(
        "miami-bass", "Miami bass", "Miami bass", 128, listOf(4, 5, 6, 7), PEDAL + ANTHEM, ClubRhythms.SYNCOPATED, ClubGrooves.MIAMI,
            club = Club(roll = Drum.SNARE),
        layers = listOf(
            lead("square", "lead-sharp", "pluck", velocity = 82, reverb = 0.15f),
            stabs("chord-stab", "synth-brass", patterns = listOf("x.....x.........", "..x..x..........", "x..x......x....."), on = "BDEk",
                velocity = 74),
            deepBass("bass-808", on = "ABDEO", duck = 0.25f, velocity = 114, gain = 3f, drive = 0.15f, motions = listOf(opening(120f, 900f,
                16))),
            drums(Kit.TR808, velocity = 100, reverb = 0.03f), arp("chip-arp", "square", patterns = listOf("0.1.2.1.0.1.3.1.",
                "0..1..2..1..3.2."), on = "bEK", gain = -7f),
            pad("synth-strings", on = "KUE", gain = -9f), RISER,
        ),
        master = MasterSound(reverbSize = 0.3f, glue = 0.5f),
    )

    val ELECTRO = style(
        "electro", "Electro", "Electro", 120, DARK, PEDAL + SHADOW.last(), ClubRhythms.SYNCOPATED, ClubGrooves.ELECTRO, club = CLAPS,
        layers = listOf(
            lead("lead-sharp", "chip-lead", "theremin", velocity = 84, delay = 0.25f),
            arp("square", "chip-arp", patterns = listOf("0.0.1.0.2.0.1.0.", "0.01.0.20.01.0.3"), on = "aBUDEK", velocity = 56),
            midBass("bass-synthwave", "chip-bass", high = 48), sub(duck = 0.35f), drums(Kit.TR808, velocity = 100, reverb = 0.05f),
            pad("synth-strings", "synth-choir", on = "KUE"), RISER,
        ),
        master = MasterSound(reverbSize = 0.45f, delayBeats = 0.5f, glue = 0.5f),
    )

    val SYNTHWAVE = style(
        "synthwave", "Synthwave", "Synthwave", 100, WIDE, ANTHEM, Rhythms.SONG, ClubGrooves.SYNTHWAVE,
        layers = listOf(
            lead("lead-soft", "synth-brass", "fm-keys", reverb = 0.38f, delay = 0.3f),
            arp("pluck", "fm-keys", patterns = listOf("0.1.2.3.2.1.2.3.", "0123210123210121"), on = "aBUDEK"),
            midBass("bass-synthwave", on = "IABDEO", high = 48), sub(on = "ABDEO", duck = 0.4f), drums(Kit.SYNTHWAVE, velocity = 98,
                reverb = 0.22f),
            pad("synth-strings", "pad-warm", on = "IBKUDE"), stabs("synth-brass", patterns = listOf("x-....x---......",
                "x---......x-x-.."), on = "E", velocity = 68), RISER,
        ),
        master = MasterSound(reverbSize = 0.8f, delayBeats = 0.75f, glue = 0.5f),
    )

    val FUNK_CARIOCA = style(
        "funk-carioca", "Funk carioca", "Baile funk", 130, listOf(4, 5, 6, 7, 8), PEDAL + ANTHEM.last(), ClubRhythms.SYNCOPATED,
            ClubGrooves.TAMBORZAO,
        layers = listOf(
            lead("lead-sharp", "synth-brass", "chip-lead", velocity = 88, reverb = 0.12f),
            stabs("synth-brass", "chord-stab", patterns = listOf("x..x..x.........", "...x..x.....x..."), on = "BDEk", velocity = 80,
                voices = 3),
            deepBass("bass-808", on = "ABDEO", duck = 0.3f, velocity = 110, gain = 1.5f, drive = 0.2f), drums(Kit.TAMBORZAO,
                velocity = 108, reverb = 0.05f),
            arp("mallet", "pluck", patterns = listOf("0..1..2...1.0...", "...0..1.....2.1."), on = "iaEK"), pad("synth-choir", on = "KUE"),
                RISER,
        ),
        master = MasterSound(reverbSize = 0.3f, glue = 0.6f),
    )

    val BRAZILIAN_BASS = style(
        "brazilian-bass", "Brazilian bass", "Brazilian bass", 122, listOf(4, 5, 6, 7, 9), listOf(ModeChoice(ScaleKind.NATURAL_MINOR,
            ClubHarmonies.ANTHEM_MINOR, 1.4)) + PEDAL + ANTHEM.last(),
        ClubRhythms.SYNCOPATED, ClubGrooves.BRAZILIAN_BASS, club = Club(gap = 2, roll = Drum.CLAP),
        layers = listOf(
            lead("pluck", "lead-soft", "synth-flute", velocity = 84, delay = 0.25f),
            stabs("piano", "string-pluck", patterns = listOf("x-----x---......", "x---..x-..x-...."), on = "ABkE", velocity = 66),
            midBass("bass-slap-house", on = "bDEO", drive = 0.25f, gain = 2f, legato = true, high = 48, motions = listOf(opening(300f,
                3500f, 4))),
            sub(on = "BDEO"), drums(Kit.TR909, velocity = 100), pad("pad-warm", "pad-dark", on = "IKUE"), RISER,
        ),
        master = MasterSound(reverbSize = 0.5f, glue = 0.6f),
    )

    val AMAPIANO = style(
        "amapiano", "Amapiano", "Amapiano", 112, WARM, SOUL, ClubRhythms.SYNCOPATED, ClubGrooves.AMAPIANO, swing = 0.18f,
            club = Club(gap = 1, roll = Drum.RIM),
        layers = listOf(
            lead("fm-keys", "synth-flute", "mallet", velocity = 80, reverb = 0.32f),
            stabs("piano", "fm-keys", patterns = listOf("x--...x--.......", "..x--.....x--...", "x-....x-..x-...."), on = "ABDEK",
                velocity = 64),
            midBass("log-drum", on = "bDEO", velocity = 106, drive = 0.2f, gain = 2f, high = 48, motions = listOf(opening(400f, 5000f))),
            sub(on = "BDEO", duck = 0.35f), drums(Kit.TR909, velocity = 88, reverb = 0.12f), pad("pad-warm", "pad-air", on = "IaKUE"),
                RISER,
        ),
        master = MasterSound(reverbSize = 0.7f, delayBeats = 0.75f, glue = 0.4f),
    )

    val DOWNTEMPO = style(
        "downtempo", "Downtempo", "Downtempo", 85, WARM, SOUL + PEDAL.last(), Rhythms.CALM, ClubGrooves.DOWNTEMPO, swing = 0.22f,
        layers = listOf(
            lead("fm-keys", "bell", "synth-flute", velocity = 78, reverb = 0.45f, delay = 0.38f, high = 8000f),
            arp("glass", "string-pluck", patterns = listOf("0---2---3---1---", "..0---1-..3---2-"), on = "aBUDEK", velocity = 46),
            deepBass("bass-round", "sub", on = "ABDEO", duck = 0.25f, velocity = 98), drums(Kit.LOFI, velocity = 88, reverb = 0.18f),
            pad("pad-warm", "pad-air", on = "IBKUDE"), counter("synth-strings", "synth-choir"), RISER,
        ),
        master = MasterSound(reverbSize = 0.9f, delayBeats = 0.75f, delayFeedback = 0.5f, glue = 0.35f),
    )

    /** Na ordem da lista A do pedido. */
    val all: List<Style> = listOf(
        CHICAGO_HOUSE, DEEP_HOUSE, ACID_HOUSE, DETROIT_TECHNO, HARD_TECHNO, MELODIC_TECHNO, MINIMAL, TRANCE, PSYTRANCE, PROGRESSIVE_HOUSE,
        ELECTRO_HOUSE, BIG_ROOM, FRENCH_HOUSE, EURODANCE, HARDSTYLE, HARDCORE, DRUM_AND_BASS, JUNGLE, BREAKBEAT, UK_GARAGE, DUBSTEP, TRAP,
        FUTURE_BASS, MIAMI_BASS, ELECTRO, SYNTHWAVE, FUNK_CARIOCA, BRAZILIAN_BASS, AMAPIANO, DOWNTEMPO,
    )
}
