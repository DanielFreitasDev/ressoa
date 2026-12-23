package app.ressoa.feature.speaker

import android.content.Context
import androidx.compose.runtime.Stable
import app.ressoa.data.RessoaData
import app.ressoa.playback.SoundHub
import kotlinx.coroutines.CoroutineScope

/** A caixinha em uso e a medida que está sendo feita nela. */
@Stable
class SpeakerState(private val context: Context, private val hub: SoundHub, private val data: RessoaData, private val scope: CoroutineScope)
