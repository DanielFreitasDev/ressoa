package app.ressoa.theory.vary

import app.ressoa.theory.Song
import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.suggest.Harmony
import kotlin.random.Random

enum class RhythmChange {
    KEEP,
    /** Compasso de quatro tempos, com baixo e acorde alternados. */
    COMMON_TIME,
    WALTZ,
    SAMBA,
    /** Quatro tempos lentos, acompanhamento dedilhado. */
    BALLAD,
    /** Mesmo compasso e mesmo acompanhamento; a melodia adianta as notas dos tempos fracos. */
    SYNCOPATED,
}

enum class ModeChange { KEEP, MAJOR, MINOR, OPPOSITE }

enum class Ornament {
    /** Nota, vizinha de cima e nota de volta, bem rápido, no ataque. */
    MORDENT,
    /** Preenche os saltos pequenos com as notas da escala que ficam no meio. */
    PASSING,
    /** Bordadura: nota longa que vai até a vizinha e volta. */
    NEIGHBOR,
    /** Acordes em bloco viram dedilhado. */
    ARPEGGIO,
}

data class Variation(
    val rhythm: RhythmChange = RhythmChange.KEEP,
    val mode: ModeChange = ModeChange.KEEP,
    val ornaments: Set<Ornament> = emptySet(),
    val seed: Long = 0,
) {
    /** O acompanhamento é escrito de novo, e o volume medido no arranjo original deixa de valer. */
    val rewritesBacking: Boolean get() = rhythm != RhythmChange.KEEP && rhythm != RhythmChange.SYNCOPATED
}

/**
 * Recria a música mantendo o tema: o ritmo muda quando as notas soam, o modo muda a cor delas e os enfeites só acrescentam.
 * Vem com a cifra preenchida, mesmo que a original não tivesse.
 */
fun Song.vary(variation: Variation): Song {
    // Um sorteio por etapa: mudar os enfeites não muda o ritmo escolhido com a mesma semente.
    val withChords = copy(chords = Harmony.of(this))
    val moded = ModeSwap.apply(withChords, variation.mode)
    val grooved = RhythmSwap.apply(moded, variation.rhythm, Random(variation.seed))
    val ornamented = Ornaments.apply(grooved, variation.ornaments, Random(variation.seed + 1))
    return if (variation.rewritesBacking) AutoMix.mix(ornamented) else ornamented
}
