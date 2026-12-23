package app.ressoa.feature.notes

import androidx.compose.runtime.Stable
import app.ressoa.data.RessoaData
import app.ressoa.playback.SoundHub
import kotlinx.coroutines.CoroutineScope

/** O que a área Notas mostra e lembra enquanto o app vive. */
@Stable
class NotesState(private val hub: SoundHub, private val data: RessoaData, private val scope: CoroutineScope)
