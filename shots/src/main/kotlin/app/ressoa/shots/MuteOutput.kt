package app.ressoa.shots

import android.content.Context
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EngineOutput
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

/** Um [SoundHub] mudo, só com os sons de síntese: as gravações não entram nos testes de tela. */
fun muteHub(context: Context, scope: CoroutineScope) = SoundHub(context, scope, SoundBank({ throw IOException("sem gravações: $it") }), ::MuteOutput)
