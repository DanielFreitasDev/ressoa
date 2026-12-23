package app.ressoa.feature.editor

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.edit.SongEditor

/** A música com no máximo oito faixas. [place] diz em qual delas foi parar cada faixa da original. */
internal class Fitted(val song: Song, val place: List<Int>)

/** Papéis que mais se parecem: quando já não há duas faixas iguais para juntar, a primeira de cada par entra na segunda. */
private val cousins = listOf(Role.SUB to Role.BASS, Role.PAD to Role.HARMONY, Role.ARPEGGIO to Role.COUNTER, Role.EFFECTS to Role.COUNTER)

/**
 * Junta faixas até caberem no editor, e só até aí. Primeiro as do mesmo papel, começando pela que tem menos notas a perder o timbre
 * dela; a faixa que fica é a que tem mais notas, com o som e o nome dela.
 */
internal fun fitTracks(song: Song, most: Int = SongEditor.MAX_TRACKS): Fitted {
    val tracks = song.tracks.toMutableList()
    val place = song.tracks.indices.toMutableList()
    while (tracks.size > most) {
        val (from, into) = smallestLoss(tracks)
        tracks[into] = tracks[into].joinedWith(tracks[from])
        tracks.removeAt(from)
        place.replaceAll { at -> (if (at == from) into else at).let { if (it > from) it - 1 else it } }
    }
    return Fitted(song.copy(tracks = tracks), place)
}

/** O par que muda menos o som: a faixa que some e a que a recebe. */
private fun smallestLoss(tracks: List<Track>): Pair<Int, Int> {
    val pairs = tracks.indices.flatMap { a -> tracks.indices.filter { it != a }.map { a to it } }
    fun loss(pair: Pair<Int, Int>) = tracks[pair.first].let { if (it.timbre == tracks[pair.second].timbre) 0 else it.notes.size }
    val same = pairs.filter { (a, b) -> tracks[a].role == tracks[b].role }
    if (same.isNotEmpty()) return same.minWith(compareBy(::loss, { -tracks[it.second].notes.size }))
    // Com oito papéis diferentes na mesa, dois primos sempre se encontram entre nove faixas.
    return cousins.firstNotNullOf { (a, b) ->
        val from = tracks.indexOfFirst { it.role == a }
        val into = tracks.indexOfFirst { it.role == b }
        (from to into).takeIf { from >= 0 && into >= 0 }
    }
}

/** Duas notas iguais no mesmo instante viram uma, a mais comprida: juntas elas soariam dobradas. */
private fun Track.joinedWith(other: Track): Track {
    val kept = HashMap<Pair<Int, Int>, Note>()
    for (note in notes + other.notes) {
        val twin = kept[note.start to note.pitch]
        if (twin == null || note.length > twin.length) kept[note.start to note.pitch] = note
    }
    return copy(notes = kept.values.sortedWith(compareBy({ it.start }, { it.pitch })))
}
