package app.ressoa.engine

/** Controles de um canal, na ordem de `Control` em `score.h`. Os dez primeiros são os de `AutomationTarget`. */
enum class ChannelControl {
    GAIN_DB,

    /** Corta acima de tantos Hz; 0 desliga. */
    LOW_PASS_HZ,

    /** Corta abaixo de tantos Hz; 0 desliga. */
    HIGH_PASS_HZ,

    /** De 0 a 1, no corta-agudo. */
    RESONANCE,

    /** Envios de 0 a 1. */
    REVERB,
    DELAY,

    /** Distorção de 0 a 1. */
    DRIVE,

    /** De -1 (esquerda) a 1 (direita). */
    PAN,

    /** Em semitons. */
    BEND,
    MODULATION,
    CHORUS,

    /** Quanto o canal se abaixa a cada bumbo, de 0 a 1. */
    DUCK,

    /** 0 não, 1 abaixo de 120 Hz, 2 a faixa inteira. */
    MONO,
}

/** Efeitos comuns a toda a música, na ordem de `MasterParam` em `score.h`. */
enum class MasterParam {
    REVERB_SIZE,
    REVERB_DAMP,

    /** Tempo do eco em batidas. */
    DELAY_BEATS,
    DELAY_FEEDBACK,

    /** Compressor que cola a mistura, de 0 a 1. */
    GLUE,

    /** De 0 a 1: junta os dois lados abaixo de 120 Hz. */
    MONO_BASS,

    /** O volume que a música traz, depois do compressor: muda o quanto ela soa, e não como. */
    GAIN_DB,
}

/** Controles de saída, que valem para tudo que toca. A ordem é a de `OutputParam` em `mixer.h`. */
enum class OutputParam {
    BASS_DB,
    TREBLE_DB,

    /** De -1 (só o grave passa) a 1 (só o agudo passa); 0 é neutro. */
    DJ_FILTER,

    /** Onde a caixa em uso deixa de responder: abaixo daqui, [BASS_HARMONICS] cria os harmônicos. 0 desliga. */
    SPEAKER_LOW_HZ,

    /** De 0 a 1. */
    BASS_HARMONICS,

    /** Volume da música, sem mexer nas notas ao vivo nem na área Frequência. */
    MUSIC_GAIN_DB,

    /** Onde a caixinha mais treme. [SHAKE_DB] reforça o grave em volta deste ponto; 0 dB não mexe no som. */
    SHAKE_HZ,
    SHAKE_DB,
}

/** O que a música está fazendo, na ordem de `Phase` em `sequencer.h`. */
enum class SongPhase {
    STOPPED,
    COUNT_IN,
    PLAYING,
    PAUSED,

    /** Sumindo depois de [SongPlayer.stop]. */
    STOPPING,

    /** A última nota passou e a cauda dos efeitos ainda soa. */
    ENDING,
    ENDED,
    ;

    /** Ainda sai som, mesmo que já tenham mandado parar. */
    val sounds: Boolean get() = this != STOPPED && this != PAUSED && this != ENDED
}

/** Tipos de aviso de [EventReader], com os números de `EventType` em `events.h`, onde está o que vem em a, b e c. */
object EventKind {
    const val TONE_ON = 1
    const val TONE_OFF = 2
    const val NOTE_ON = 3
    const val NOTE_OFF = 4
    const val KICK = 5
    const val SECTION = 6
    const val BAR = 7
    const val BEAT = 8
    const val SONG_END = 9
}

/** Posição de cada valor que [AudioEngine.songState] preenche. */
object SongField {
    const val TICK = 0

    /** Segundos da música em velocidade normal. */
    const val SECONDS = 1

    /** Já com a velocidade escolhida. */
    const val BPM = 2
    const val PHASE = 3

    /** Índice da seção, ou -1 antes da primeira. */
    const val SECTION = 4
    const val BAR = 5

    /** Quadro do arquivo do celular que soa agora, na taxa dele. */
    const val FILE_FRAME = 6
    internal const val COMMANDS = 7
    const val COUNT = 8
}
