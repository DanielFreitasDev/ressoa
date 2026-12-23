package app.ressoa.feature.editor

import androidx.compose.runtime.Stable
import app.ressoa.data.RessoaData
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import kotlinx.coroutines.CoroutineScope

/** A música aberta no editor. [deck] é o mesmo da área Criar: ao voltar, ela continua tocando do mesmo ponto. */
@Stable
class EditorState(private val hub: SoundHub, private val deck: SongDeck, private val data: RessoaData, private val scope: CoroutineScope)
