package app.ressoa.feature.play

import androidx.compose.runtime.Stable
import app.ressoa.data.RessoaData
import app.ressoa.playback.SoundHub
import kotlinx.coroutines.CoroutineScope

/** O que a área Brincar lembra enquanto o app vive. */
@Stable
class PlayState(private val hub: SoundHub, private val data: RessoaData, private val scope: CoroutineScope)
