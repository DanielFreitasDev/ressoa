package app.ressoa.feature.factory

import androidx.compose.runtime.Stable
import app.ressoa.data.RessoaData
import app.ressoa.playback.SoundHub
import kotlinx.coroutines.CoroutineScope

/** O timbre que está na bancada e os que a pessoa guardou. */
@Stable
class FactoryState(private val hub: SoundHub, private val data: RessoaData, private val scope: CoroutineScope)
