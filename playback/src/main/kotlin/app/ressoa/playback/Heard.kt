package app.ressoa.playback

import app.ressoa.theory.Song
import app.ressoa.theory.edit.SongEditor
import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.skins.Skin

/** O que a pessoa mudou no tocador. Tudo no padrão é a música como foi escrita. */
data class Changes(
    val speed: Double = 1.0,
    val semitones: Int = 0,
    val skin: Skin = Skin.INSTRUMENTS,
    val varied: Boolean = false,
    /** Camadas da música que estão caladas. */
    val silent: Set<Layer> = emptySet(),
)

/** Uma música com a velocidade e o tom do tocador já escritos nas notas, e o que nela é diferente da original. */
class Heard(val song: Song, val changes: Changes) {
    /** Calar camadas ou trocar notas muda o volume, e a música precisa sair tão forte quanto as outras. A conta é longa para a tela. */
    fun leveled() = Heard(song.copy(master = song.master.copy(gainDb = AutoMix.level(song))), changes)
}

/**
 * [song], que saiu deste tocador já com a roupagem, a variação e sem as camadas caladas, ganha também a velocidade e o tom com que está
 * tocando. Se ela não é a que está aberta aqui, volta como veio.
 */
fun SongDeck.heard(song: Song): Heard {
    val now = state.value
    val plain = now.skin == Skin.INSTRUMENTS && now.variation == null
    // Pelas faixas, e não só pelo id: a lista também compartilha a original de uma música que está aberta com outra roupagem.
    val open = listOfNotNull(now.song, now.original.takeIf { plain })
        .firstOrNull { it.id == song.id && song.tracks.isNotEmpty() && it.tracks.containsAll(song.tracks) } ?: return Heard(song, Changes())
    val transport = transport.value
    val silent = now.silent.filterTo(LinkedHashSet()) { it.isIn(open) && !it.isIn(song) }
    val quick = if (transport.speed == 1.0) song else song.copy(tempos = song.tempos.map { it.copy(bpm = it.bpm * transport.speed) })
    val tuned = if (transport.transpose == 0) quick else SongEditor(quick).transpose(transport.transpose).song
    return Heard(tuned, Changes(transport.speed, transport.transpose, now.skin, now.variation != null, silent))
}
