package app.ressoa.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** O som da área Frequência. A tela diz em [describe] o que a tela bloqueada mostra. */
class ToneSource internal constructor(private val hub: SoundHub) : SoundSource {
    private val _playing = MutableStateFlow(false)
    override val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _now = MutableStateFlow<NowPlaying?>(null)
    override val now: StateFlow<NowPlaying?> = _now.asStateFlow()

    fun describe(title: String, detail: String, cover: ByteArray? = null) {
        _now.value = NowPlaying(title, detail, cover = cover)
    }

    override fun onPlay() {
        hub.engine.setToneRamp(rampSeconds())
        hub.engine.playTone(true)
        _playing.value = true
    }

    override fun onPause() {
        hub.engine.playTone(false)
        _playing.value = false
    }

    /** Em caixa, o grave começa baixo e sobe devagar: dá tempo de baixar o volume antes de ela sofrer. */
    private fun rampSeconds(): Float = when {
        !hub.protection || hub.route.value.kind != OutputKind.SPEAKER -> 0.05f
        hub.engine.tone.value.voices.minOf { it.hz } < GENTLE_BELOW_HZ -> 1.2f
        else -> 0.3f
    }

    private companion object {
        const val GENTLE_BELOW_HZ = 200.0
    }
}
