package app.ressoa.visual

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

    /** Salta para 1 em cada bumbo ou batida e cai sozinho. */
    var beat: Float = 0f

    /** Quanto a subida antes do drop já cresceu, de 0 a 1. */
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

    /** Tudo que soa agora: ondas da área Frequência ou notas. */
    val voices = Array(MAX_VOICES) { SoundVoice() }
    var voiceCount: Int = 0

    var chord: Chord? = null

    /** De 0 (repouso) a 1 (pede resolução). */
    var tension: Float = 0f

    /** Frequência escolhida na tela, mesmo em silêncio: a placa abre com a figura dela já assentada. */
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

/** Uma onda ou nota que está soando. */
class SoundVoice {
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
