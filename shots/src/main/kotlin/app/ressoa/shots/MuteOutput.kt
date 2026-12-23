package app.ressoa.shots

import android.content.Context
import android.media.AudioManager
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EngineOutput
import app.ressoa.engine.SampleSource
import app.ressoa.engine.SoundBank
import app.ressoa.playback.SoundHub
import kotlinx.coroutines.CoroutineScope
import java.io.IOException

/** Saída muda: aceita tudo e não toca nada. O motor é o de verdade. */
class MuteOutput(private val engine: AudioEngine) : EngineOutput {
    override var running = false
        private set
    override val latencyMillis = 0.0
    override val dropouts = 0
    override var syncOffset = 0f

    override fun start(live: Boolean): Boolean {
        running = true
        return true
    }

    override fun stop() {
        running = false
    }

    override fun audibleFrame(nanos: Long): Long = engine.frames

    override fun close() = Unit
}

/** Um [SoundHub] mudo. Os instrumentos gravados entram vazios: abrir as gravações não faz falta a uma tela e demora. */
fun muteHub(context: Context, scope: CoroutineScope): SoundHub {
    // O celular de mentira nasce com o volume no zero, e toda tela mostraria esse aviso.
    context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_MUSIC, 8, 0)
    return SoundHub(context, scope, SoundBank(noRecordings), ::MuteOutput)
}

private val noRecordings = SampleSource { path ->
    if (path.endsWith("/map.json")) """{"zones":[],"pieces":[]}""".byteInputStream() else throw IOException("sem gravações: $path")
}
