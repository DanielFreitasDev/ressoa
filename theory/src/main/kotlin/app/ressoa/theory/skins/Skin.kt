package app.ressoa.theory.skins

import app.ressoa.theory.Pitch
import app.ressoa.theory.Song
import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.mix.Places

/** O que a roupagem precisa saber de fora da música. */
data class SkinContext(
    /** Frequência em que a caixinha mais treme, achada na área Caixinha. */
    val sweetSpotHz: Double = 60.0,
) {
    internal val sweetSpotMidi: Double get() = Pitch.hzToMidi(sweetSpotHz.coerceIn(30.0, 200.0))
}

/** Seis jeitos de vestir a mesma música. A melodia é sempre a da original; muda quem toca e o que vai em volta. */
enum class Skin(val pt: String, val en: String) {
    INSTRUMENTS("Instrumentos", "Instruments"),
    PURE_WAVES("Ondas puras", "Pure waves"),
    CHIPTUNE("8-bit", "8-bit"),
    MUSIC_BOX("Caixinha de música", "Music box"),
    ELECTRONIC("Eletrônica", "Electronic"),
    SPEAKER_SHAKER("Treme-caixa", "Speaker shaker"),
    ;

    /** Sempre parte da música original: vestir por cima de outra roupagem perderia as faixas que ela retirou. */
    fun dress(song: Song, context: SkinContext = SkinContext()): Song {
        if (this == INSTRUMENTS || song.noteCount == 0) return song
        val layers = Layers(song)
        // Quem veste troca os instrumentos, e com eles o volume de cada faixa.
        return when (this) {
            INSTRUMENTS -> song
            PURE_WAVES -> AutoMix.mix(PureWaves(layers).dress())
            CHIPTUNE -> AutoMix.mix(Chiptune(layers).dress())
            MUSIC_BOX -> AutoMix.mix(MusicBox(layers).dress())
            ELECTRONIC -> AutoMix.mix(Electronic(layers).dress(), Places.CLUB)
            SPEAKER_SHAKER -> AutoMix.mix(SpeakerShaker(layers, context).dress(), Places.SHAKER)
        }
    }
}
