package app.ressoa.feature.create

import androidx.compose.runtime.Stable
import app.ressoa.data.RessoaData
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import app.ressoa.playback.SoundSource
import kotlinx.coroutines.CoroutineScope

/** O que a área Criar mostra e lembra enquanto o app vive. [deck] toca a música em que a pessoa trabalha, aqui e no editor. */
@Stable
class CreateState(private val hub: SoundHub, val deck: SongDeck, private val data: RessoaData, private val scope: CoroutineScope) {
    fun owns(source: SoundSource?): Boolean = source === deck
}
