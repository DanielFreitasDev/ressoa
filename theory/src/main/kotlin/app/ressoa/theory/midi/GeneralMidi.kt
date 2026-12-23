package app.ressoa.theory.midi

import app.ressoa.theory.Drum
import app.ressoa.theory.Kit

/** Ponte entre os timbres do Ressoa e os 128 programas do General MIDI (contados a partir de zero). */
object GeneralMidi {
    const val DRUM_CHANNEL = 9

    private val programs: Map<String, Int> = mapOf(
        "sine" to 79, "triangle" to 82, "square" to 80, "saw" to 81, "pulse" to 80, "sub" to 39, "bass-808" to 39,
        "bass-round" to 33, "bass-pluck" to 36, "bass-acid" to 38, "bass-reese" to 87, "bass-growl" to 38, "bass-wobble" to 38,
        "bass-gallop" to 38, "bass-synthwave" to 38, "bass-slap-house" to 37, "log-drum" to 117, "donk" to 118,
        "bell" to 100, "glass" to 98, "mallet" to 12, "steel-pan" to 114, "toy-box" to 10, "organ" to 16, "fm-keys" to 5,
        "house-organ" to 18, "chord-stab" to 55, "chip-lead" to 80, "chip-bass" to 38, "chip-arp" to 80, "supersaw" to 90,
        "lead-soft" to 83, "lead-sharp" to 84, "lead-hoover" to 86, "theremin" to 103, "pluck" to 24, "string-pluck" to 107,
        "pad-warm" to 89, "pad-air" to 88, "pad-dark" to 97, "pad-pulse" to 95, "synth-strings" to 50, "synth-choir" to 54,
        "synth-brass" to 62, "synth-flute" to 75, "fx-riser" to 119, "fx-downlifter" to 119, "fx-impact" to 127,
        "fx-sweep" to 122, "fx-siren" to 124,
        "piano" to 0, "harpsichord" to 6, "pipe-organ" to 19, "celesta" to 8, "music-box" to 10, "glockenspiel" to 9,
        "vibraphone" to 11, "marimba" to 12, "xylophone" to 13, "tubular-bells" to 14, "kalimba" to 108, "guitar" to 24,
        "harp" to 46, "ukulele" to 105, "violin" to 40, "viola" to 41, "cello" to 42, "double-bass" to 32,
        "string-ensemble" to 48, "pizzicato" to 45, "flute" to 73, "clarinet" to 71, "oboe" to 68, "bassoon" to 70,
        "saxophone" to 65, "trumpet" to 56, "horn" to 60, "trombone" to 57, "tuba" to 58, "accordion" to 21, "timpani" to 47,
        "surdo" to 116, "pandeiro" to 115, "agogo" to 113,
    )

    // Um timbre para cada programa, na ordem do padrão. Preferimos o instrumento real quando ele existe.
    private val timbres: List<String> = listOf(
        "piano", "piano", "piano", "piano", "fm-keys", "fm-keys", "harpsichord", "harpsichord",
        "celesta", "glockenspiel", "music-box", "vibraphone", "marimba", "xylophone", "tubular-bells", "harp",
        "organ", "organ", "house-organ", "pipe-organ", "pipe-organ", "accordion", "accordion", "accordion",
        "guitar", "guitar", "guitar", "guitar", "guitar", "lead-sharp", "lead-sharp", "guitar",
        "double-bass", "bass-round", "bass-round", "bass-round", "bass-pluck", "bass-slap-house", "bass-synthwave", "bass-round",
        "violin", "viola", "cello", "double-bass", "string-ensemble", "pizzicato", "harp", "timpani",
        "string-ensemble", "string-ensemble", "synth-strings", "synth-strings", "synth-choir", "synth-choir", "synth-choir", "chord-stab",
        "trumpet", "trombone", "tuba", "trumpet", "horn", "synth-brass", "synth-brass", "synth-brass",
        "saxophone", "saxophone", "saxophone", "saxophone", "oboe", "oboe", "bassoon", "clarinet",
        "flute", "flute", "flute", "synth-flute", "synth-flute", "synth-flute", "synth-flute", "sine",
        "square", "saw", "triangle", "lead-soft", "lead-sharp", "synth-choir", "supersaw", "bass-reese",
        "pad-air", "pad-warm", "supersaw", "synth-choir", "pad-air", "pad-dark", "pad-air", "pad-pulse",
        "glass", "pad-dark", "glass", "pad-air", "bell", "pad-dark", "pad-air", "theremin",
        "string-pluck", "ukulele", "string-pluck", "string-pluck", "kalimba", "oboe", "violin", "oboe",
        "bell", "agogo", "steel-pan", "pandeiro", "surdo", "log-drum", "donk", "fx-riser",
        "fx-sweep", "fx-sweep", "fx-sweep", "fx-sweep", "fx-siren", "fx-sweep", "fx-sweep", "fx-impact",
    )

    fun program(timbre: String): Int = programs[timbre] ?: 0

    fun timbre(program: Int): String = timbres[program.coerceIn(0, 127)]

    /** Programa do canal 10, que no GS e no GM2 escolhe o tipo de bateria. */
    fun drumProgram(kitId: String): Int = when (Kit.byId(kitId)) {
        Kit.TR808, Kit.TRAP, Kit.TAMBORZAO -> 25
        Kit.TR909, Kit.TECHNO, Kit.HARD, Kit.SYNTHWAVE, Kit.CHIP, Kit.WAVES -> 24
        Kit.ORCHESTRA -> 48
        else -> 0
    }

    fun kit(program: Int): Kit = when (program) {
        24 -> Kit.TR909
        25 -> Kit.TR808
        48 -> Kit.ORCHESTRA
        else -> Kit.ACOUSTIC
    }

    /** Peça do Ressoa mais parecida com a do General MIDI; null quando não há parente. */
    fun drum(midi: Int): Drum? = Drum.byMidi(midi) ?: when (midi) {
        43 -> Drum.TOM_LOW
        47 -> Drum.TOM_MID
        48 -> Drum.TOM_HIGH
        52, 55, 57 -> Drum.CRASH
        53, 59 -> Drum.RIDE
        58 -> Drum.GUIRO
        60 -> Drum.CONGA_MUTE
        61 -> Drum.CONGA_LOW
        65 -> Drum.CONGA_OPEN
        66 -> Drum.CONGA_LOW
        69, 82 -> Drum.SHAKER
        74 -> Drum.GUIRO
        77 -> Drum.WOODBLOCK
        else -> null
    }
}
