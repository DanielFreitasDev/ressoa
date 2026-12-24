package app.ressoa.theory

/** Família do timbre: organiza a lista na tela e ajuda as roupagens a escolher um parente próximo. */
enum class TimbreFamily(val pt: String, val en: String) {
    WAVES("Ondas", "Waves"),
    KEYS("Teclas", "Keys"),
    PLUCKED("Dedilhados", "Plucked"),
    BOWED("Cordas", "Strings"),
    WIND("Sopros", "Winds"),
    BELLS("Sinos e lâminas", "Bells & mallets"),
    BASS("Baixos", "Basses"),
    PADS("Camadas", "Pads"),
    LEADS("Solos", "Leads"),
    PERCUSSION("Percussão", "Percussion"),
    EFFECTS("Efeitos", "Effects"),
}

/**
 * Ficha de um timbre. O som em si (parâmetros de síntese ou amostras) mora no motor, com o mesmo [id].
 * [low] e [high] são a faixa em que ele soa bem; o motor toca fora dela, mas quem compõe deve respeitá-la.
 */
data class TimbreInfo(
    val id: String,
    val pt: String,
    val en: String,
    val family: TimbreFamily,
    val sampled: Boolean,
    val low: Int,
    val high: Int,
    /** Continua soando enquanto a tecla está presa. */
    val sustains: Boolean = true,
)

object Timbres {
    private fun synth(id: String, pt: String, en: String, family: TimbreFamily, low: Int, high: Int, sustains: Boolean = true) =
        TimbreInfo(id, pt, en, family, sampled = false, low, high, sustains)

    private fun real(id: String, pt: String, en: String, family: TimbreFamily, low: Int, high: Int, sustains: Boolean = true) =
        TimbreInfo(id, pt, en, family, sampled = true, low, high, sustains)

    /** Construídos só com frequências. */
    val synthesized: List<TimbreInfo> = listOf(
        synth("sine", "Seno", "Sine", TimbreFamily.WAVES, 24, 108),
        synth("triangle", "Triângulo", "Triangle", TimbreFamily.WAVES, 24, 108),
        synth("square", "Quadrada", "Square", TimbreFamily.WAVES, 24, 96),
        synth("saw", "Serra", "Saw", TimbreFamily.WAVES, 24, 96),
        synth("pulse", "Pulso", "Pulse", TimbreFamily.WAVES, 24, 96),
        synth("sub", "Sub", "Sub", TimbreFamily.BASS, 21, 52),
        synth("bass-808", "808", "808", TimbreFamily.BASS, 21, 55, sustains = false),
        synth("bass-round", "Baixo redondo", "Round bass", TimbreFamily.BASS, 24, 60),
        synth("bass-pluck", "Baixo saltitante", "Bouncy bass", TimbreFamily.BASS, 24, 60, sustains = false),
        synth("bass-acid", "Baixo ácido", "Acid bass", TimbreFamily.BASS, 24, 64),
        synth("bass-reese", "Baixo encorpado", "Reese bass", TimbreFamily.BASS, 24, 60),
        synth("bass-growl", "Baixo rasgado", "Growl bass", TimbreFamily.BASS, 24, 60),
        synth("bass-wobble", "Baixo que balança", "Wobble bass", TimbreFamily.BASS, 24, 60),
        synth("bass-gallop", "Baixo galopante", "Gallop bass", TimbreFamily.BASS, 24, 60, sustains = false),
        synth("bass-synthwave", "Baixo pulsante", "Pulsing bass", TimbreFamily.BASS, 24, 60),
        synth("bass-slap-house", "Baixo gordo", "Fat bass", TimbreFamily.BASS, 24, 60, sustains = false),
        synth("log-drum", "Tambor grave", "Log drum", TimbreFamily.BASS, 28, 64, sustains = false),
        synth("donk", "Donk", "Donk", TimbreFamily.BASS, 36, 76, sustains = false),
        synth("bell", "Sino", "Bell", TimbreFamily.BELLS, 48, 100, sustains = false),
        synth("glass", "Vidro", "Glass", TimbreFamily.BELLS, 55, 103, sustains = false),
        synth("mallet", "Lâmina", "Mallet", TimbreFamily.BELLS, 45, 98, sustains = false),
        synth("steel-pan", "Tambor de aço", "Steel pan", TimbreFamily.BELLS, 52, 91, sustains = false),
        synth("toy-box", "Caixinha sintética", "Toy box", TimbreFamily.BELLS, 60, 103, sustains = false),
        // As gravações livres achadas pedem cadastro: esta é um modelo físico das lâminas.
        synth("music-box", "Caixinha de música", "Music box", TimbreFamily.BELLS, 60, 100, sustains = false),
        synth("organ", "Órgão", "Organ", TimbreFamily.KEYS, 36, 96),
        synth("fm-keys", "Teclas FM", "FM keys", TimbreFamily.KEYS, 36, 96, sustains = false),
        synth("house-organ", "Órgão de pista", "House organ", TimbreFamily.KEYS, 36, 84),
        synth("chord-stab", "Acorde metálico", "Chord stab", TimbreFamily.KEYS, 40, 84, sustains = false),
        synth("chip-lead", "8-bit", "8-bit", TimbreFamily.LEADS, 48, 100),
        synth("chip-bass", "Baixo 8-bit", "8-bit bass", TimbreFamily.BASS, 28, 64),
        synth("chip-arp", "Arpejo 8-bit", "8-bit arp", TimbreFamily.LEADS, 48, 100),
        synth("supersaw", "Supersaw", "Supersaw", TimbreFamily.LEADS, 40, 98),
        synth("lead-soft", "Solo macio", "Soft lead", TimbreFamily.LEADS, 48, 96),
        synth("lead-sharp", "Solo cortante", "Sharp lead", TimbreFamily.LEADS, 48, 96),
        synth("lead-hoover", "Aspirador", "Hoover", TimbreFamily.LEADS, 40, 88),
        synth("theremin", "Teremim", "Theremin", TimbreFamily.LEADS, 48, 96),
        synth("pluck", "Dedilhado", "Pluck", TimbreFamily.PLUCKED, 40, 100, sustains = false),
        synth("string-pluck", "Corda sintética", "Synth string", TimbreFamily.PLUCKED, 36, 91, sustains = false),
        synth("pad-warm", "Camada quente", "Warm pad", TimbreFamily.PADS, 36, 91),
        synth("pad-air", "Camada de ar", "Airy pad", TimbreFamily.PADS, 48, 96),
        synth("pad-dark", "Camada escura", "Dark pad", TimbreFamily.PADS, 33, 79),
        synth("pad-pulse", "Camada pulsante", "Pulsing pad", TimbreFamily.PADS, 40, 91),
        synth("synth-strings", "Cordas sintéticas", "Synth strings", TimbreFamily.PADS, 36, 96),
        synth("synth-choir", "Coro sintético", "Synth choir", TimbreFamily.PADS, 43, 84),
        synth("synth-brass", "Metais sintéticos", "Synth brass", TimbreFamily.LEADS, 40, 88),
        synth("synth-flute", "Flauta sintética", "Synth flute", TimbreFamily.WIND, 55, 96),
        synth("fx-riser", "Subida", "Riser", TimbreFamily.EFFECTS, 36, 84),
        synth("fx-downlifter", "Descida", "Downlifter", TimbreFamily.EFFECTS, 36, 84),
        synth("fx-impact", "Impacto", "Impact", TimbreFamily.EFFECTS, 24, 60, sustains = false),
        synth("fx-sweep", "Vento", "Noise sweep", TimbreFamily.EFFECTS, 36, 84),
        synth("fx-siren", "Sirene", "Siren", TimbreFamily.EFFECTS, 48, 84),
    )

    /** Tocados a partir de gravações de instrumentos reais. */
    val sampled: List<TimbreInfo> = listOf(
        real("piano", "Piano", "Piano", TimbreFamily.KEYS, 21, 108, sustains = false),
        real("harpsichord", "Cravo", "Harpsichord", TimbreFamily.KEYS, 29, 89, sustains = false),
        real("pipe-organ", "Órgão de tubos", "Pipe organ", TimbreFamily.KEYS, 36, 96),
        real("celesta", "Celesta", "Celesta", TimbreFamily.BELLS, 60, 108, sustains = false),
        real("glockenspiel", "Glockenspiel", "Glockenspiel", TimbreFamily.BELLS, 72, 108, sustains = false),
        real("vibraphone", "Vibrafone", "Vibraphone", TimbreFamily.BELLS, 53, 89, sustains = false),
        real("marimba", "Marimba", "Marimba", TimbreFamily.BELLS, 36, 96, sustains = false),
        real("xylophone", "Xilofone", "Xylophone", TimbreFamily.BELLS, 65, 108, sustains = false),
        real("tubular-bells", "Sinos tubulares", "Tubular bells", TimbreFamily.BELLS, 60, 79, sustains = false),
        real("kalimba", "Kalimba", "Kalimba", TimbreFamily.PLUCKED, 57, 88, sustains = false),
        real("guitar", "Violão", "Classical guitar", TimbreFamily.PLUCKED, 40, 83, sustains = false),
        real("harp", "Harpa", "Harp", TimbreFamily.PLUCKED, 24, 103, sustains = false),
        real("ukulele", "Ukulele", "Ukulele", TimbreFamily.PLUCKED, 57, 90, sustains = false),
        real("violin", "Violino", "Violin", TimbreFamily.BOWED, 55, 100),
        real("viola", "Viola", "Viola", TimbreFamily.BOWED, 48, 88),
        real("cello", "Violoncelo", "Cello", TimbreFamily.BOWED, 36, 79),
        real("double-bass", "Contrabaixo", "Double bass", TimbreFamily.BASS, 28, 62),
        real("string-ensemble", "Naipe de cordas", "String section", TimbreFamily.BOWED, 36, 96),
        real("pizzicato", "Pizzicato", "Pizzicato", TimbreFamily.PLUCKED, 36, 91, sustains = false),
        real("flute", "Flauta", "Flute", TimbreFamily.WIND, 60, 96),
        real("clarinet", "Clarinete", "Clarinet", TimbreFamily.WIND, 50, 91),
        real("oboe", "Oboé", "Oboe", TimbreFamily.WIND, 58, 88),
        real("bassoon", "Fagote", "Bassoon", TimbreFamily.WIND, 34, 74),
        real("saxophone", "Saxofone", "Saxophone", TimbreFamily.WIND, 49, 81),
        real("trumpet", "Trompete", "Trumpet", TimbreFamily.WIND, 54, 86),
        real("horn", "Trompa", "French horn", TimbreFamily.WIND, 36, 77),
        real("trombone", "Trombone", "Trombone", TimbreFamily.WIND, 40, 72),
        real("tuba", "Tuba", "Tuba", TimbreFamily.WIND, 28, 58),
        real("accordion", "Sanfona", "Accordion", TimbreFamily.KEYS, 41, 89),
        real("timpani", "Tímpano", "Timpani", TimbreFamily.PERCUSSION, 38, 60, sustains = false),
        real("surdo", "Surdo", "Surdo", TimbreFamily.PERCUSSION, 36, 60, sustains = false),
        real("pandeiro", "Pandeiro", "Pandeiro", TimbreFamily.PERCUSSION, 48, 72, sustains = false),
        real("agogo", "Agogô", "Agogô", TimbreFamily.PERCUSSION, 60, 84, sustains = false),
    )

    val all: List<TimbreInfo> = synthesized + sampled
    private val byId = all.associateBy { it.id }

    /** Começo do id de todo timbre criado por uma pessoa. O som dele mora no banco do app, e não aqui. */
    const val MINE = "user:"

    operator fun get(id: String): TimbreInfo? = byId[id]
}

/** Conjuntos de bateria. As peças seguem [Drum], com os números do General MIDI. */
enum class Kit(
    val id: String, val pt: String, val en: String,
    /** Nota em que a cauda do bumbo foi feita, nos conjuntos em que ela dura o bastante para se ouvir: quem compõe a afina. */
    val kickNote: Int? = null,
) {
    ACOUSTIC("kit-acoustic", "Bateria acústica", "Acoustic kit"),
    BRAZIL("kit-brazil", "Percussão brasileira", "Brazilian percussion"),
    ORCHESTRA("kit-orchestra", "Percussão de orquestra", "Orchestral percussion"),
    TR808("kit-808", "808", "808"),
    TR909("kit-909", "909", "909"),
    TECHNO("kit-techno", "Techno", "Techno"),
    HARD("kit-hard", "Bumbo pesado", "Hard kick", kickNote = 31),
    BREAKS("kit-breaks", "Bateria quebrada", "Breaks"),
    TRAP("kit-trap", "Trap", "Trap"),
    LOFI("kit-lofi", "Lo-fi", "Lo-fi"),
    TAMBORZAO("kit-tamborzao", "Tamborzão", "Tamborzão"),
    SYNTHWAVE("kit-synthwave", "Anos 80", "80s kit"),
    CHIP("kit-chip", "8-bit", "8-bit"),
    WAVES("kit-waves", "Só ondas", "Waves only"),
    ;

    /** Gravada de peças de verdade, e não feita por síntese. */
    val recorded: Boolean get() = this == ACOUSTIC || this == BRAZIL || this == ORCHESTRA

    companion object {
        fun byId(id: String): Kit? = entries.firstOrNull { it.id == id }
    }
}

/** Peças da bateria e o número de cada uma no General MIDI (as brasileiras vêm do GM2). */
enum class Drum(val midi: Int, val pt: String, val en: String) {
    KICK(36, "Bumbo", "Kick"),
    KICK_SOFT(35, "Bumbo leve", "Soft kick"),
    RIM(37, "Aro", "Rim"),
    SNARE(38, "Caixa", "Snare"),
    CLAP(39, "Palma", "Clap"),
    SNARE_ALT(40, "Caixa 2", "Snare 2"),
    TOM_LOW(41, "Tom grave", "Low tom"),
    HAT_CLOSED(42, "Chimbal fechado", "Closed hat"),
    HAT_PEDAL(44, "Chimbal no pé", "Pedal hat"),
    TOM_MID(45, "Tom médio", "Mid tom"),
    HAT_OPEN(46, "Chimbal aberto", "Open hat"),
    CRASH(49, "Prato de ataque", "Crash"),
    TOM_HIGH(50, "Tom agudo", "High tom"),
    RIDE(51, "Prato de condução", "Ride"),
    TAMBOURINE(54, "Pandeiro", "Tambourine"),
    COWBELL(56, "Cowbell", "Cowbell"),
    CONGA_MUTE(62, "Atabaque abafado", "Muted conga"),
    CONGA_OPEN(63, "Atabaque", "Open conga"),
    CONGA_LOW(64, "Atabaque grave", "Low conga"),
    AGOGO_HIGH(67, "Agogô agudo", "High agogô"),
    AGOGO_LOW(68, "Agogô grave", "Low agogô"),
    SHAKER(70, "Ganzá", "Shaker"),
    GUIRO(73, "Reco-reco", "Güiro"),
    CLAVES(75, "Clave", "Claves"),
    WOODBLOCK(76, "Bloco de madeira", "Woodblock"),
    CUICA_LOW(78, "Cuíca grave", "Low cuíca"),
    CUICA_HIGH(79, "Cuíca aguda", "High cuíca"),
    TRIANGLE_MUTE(80, "Triângulo abafado", "Muted triangle"),
    TRIANGLE_OPEN(81, "Triângulo", "Open triangle"),
    SURDO_MUTE(86, "Surdo abafado", "Muted surdo"),
    SURDO(87, "Surdo", "Surdo"),
    TAMBORIM(88, "Tamborim", "Tamborim"),
    ;

    companion object {
        fun byMidi(midi: Int): Drum? = entries.firstOrNull { it.midi == midi }
    }
}
