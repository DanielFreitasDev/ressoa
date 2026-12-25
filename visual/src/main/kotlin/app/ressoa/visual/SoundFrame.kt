package app.ressoa.visual

import app.ressoa.engine.SongPhase
import app.ressoa.engine.SongScore
import app.ressoa.theory.Chord
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind

/**
 * O que está sendo ouvido agora, para um quadro do efeito. É um objeto só, reaproveitado a cada quadro: criar listas
 * 120 vezes por segundo faria a coleta de memória engasgar a animação.
 */
class SoundFrame {
    /** Tempo do áudio ouvido, em segundos desde que o motor nasceu. */
    var seconds: Double = 0.0

    /** Segundos desde o quadro anterior. */
    var delta: Float = 1f / 60f

    /** Volume percebido agora, de 0 a 1, e o pico do trecho. */
    var level: Float = 0f
    var peak: Float = 0f

    /** Grave, médio e agudo, de 0 a 1. */
    var bass: Float = 0f
    var mid: Float = 0f
    var treble: Float = 0f

    /** Salta para perto de 1 em cada bumbo ou batida e cai sozinho. Em música com bumbo, sai na hora exata da nota. */
    var beat: Float = 0f

    /** Conta as batidas: quem guarda o valor anterior solta uma coisa por batida, sem procurar o salto em [beat]. */
    var beatCount: Int = 0

    /**
     * O chimbal de um arquivo do celular: salta com cada um e some em menos de um décimo de segundo. Nas músicas do app ele fica em 0,
     * porque ali cada peça da bateria é uma voz, e cada efeito já escolheu o que faz com ela.
     */
    var cymbal: Float = 0f
    var cymbalCount: Int = 0

    /**
     * A música carregada, com todas as notas, inclusive as que ainda vão chegar. Continua aqui em pausa e depois do fim; é nula nas ondas,
     * nas notas ao vivo e nos arquivos do celular.
     */
    var score: SongScore? = null

    /** Onde a música está, em tiques de [score], e a velocidade de agora em batidas por minuto. */
    var tick: Double = 0.0
    var bpm: Double = 0.0
    var phase: SongPhase = SongPhase.STOPPED

    /** Faixas que o usuário calou (um bit por faixa) e quantos semitons ele subiu ou desceu. */
    var mutedTracks: Int = 0
    var transpose: Int = 0

    /** Toca um arquivo do celular: as vozes saem do espectro, são até [HeardNotes.MAX], e não há partitura. */
    var fromFile: Boolean = false

    /** Quanto a subida antes do drop já cresceu, de 0 a 1. Como [section], [chord] e [tension], só existe com a música soando. */
    var build: Float = 0f
    var section: SectionKind? = null

    /** Conta as trocas de seção: quem guarda o valor anterior percebe a mudança. */
    var sectionCount: Int = 0

    /** Som ligado: mesmo sem nota agora, algo está tocando. */
    var playing: Boolean = false

    /** Janela do áudio, a mais recente no fim. */
    val waveLeft = FloatArray(WAVE_SIZE)
    val waveRight = FloatArray(WAVE_SIZE)

    /** Espectro em faixas de um terço de tom, de [BAND_LOW_HZ] a cerca de 16 kHz, cada uma de 0 a 1. */
    val bands = FloatArray(BANDS)

    /** Tudo que se ouve agora: ondas da área Frequência ou notas. As de uma faixa calada ficam de fora. */
    val voices = Array(MAX_VOICES) { SoundVoice() }
    var voiceCount: Int = 0

    var chord: Chord? = null

    /** De 0 (repouso) a 1 (pede resolução). */
    var tension: Float = 0f

    /** Frequência da última vez: a placa abre com a figura dela já assentada. Zero é sem figura. */
    var idleHz: Double = 60.0

    /** Altura que dá a cor da tela, em número MIDI com fração. */
    var leadMidi: Double = 60.0

    companion object {
        const val WAVE_SIZE = 4096
        const val BANDS = 72
        const val BAND_LOW_HZ = 27.5
        const val MAX_VOICES = 32
    }
}

/** De onde vem uma nota. Cada origem conta as suas desde o começo: sem ela no número, duas notas diferentes pareceriam a mesma. */
internal enum class Origin {
    SONG, LIVE, TONE, FILE;

    /** Os números do motor cabem em 24 bits. Só as ondas contam do zero. */
    fun mark(id: Int) = id or (ordinal shl 24)
}

/** Uma onda ou nota que está soando. */
class SoundVoice {
    /** Não se repete, nem entre a música e o que a pessoa toca junto. Nunca é zero. */
    var id: Int = 0

    /** Onda da área Frequência, que soa sem parar e muda de altura no caminho. Falso para notas, que nascem e morrem. */
    var tone: Boolean = false
    var hz: Double = 440.0

    /** Intensidade agora, de 0 a 1, seguindo o envelope. */
    var level: Float = 0f
    var velocity: Float = 0f
    var pan: Float = 0f

    /** Segundos desde o ataque; negativo se a nota ainda não chegou. */
    var age: Float = 0f
    var releasing: Boolean = false
    var role: Role = Role.MELODY

    /** Forma do timbre: seno redondo, triângulo de pontas suaves, quadrada com cantos, serra com lâminas. Soma 1. */
    var sine: Float = 1f
    var triangle: Float = 0f
    var square: Float = 0f
    var saw: Float = 0f

    /** Quanto é ruído, de 0 a 1. */
    var noise: Float = 0f
}
