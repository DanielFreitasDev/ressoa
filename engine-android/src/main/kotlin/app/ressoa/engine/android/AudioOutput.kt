package app.ressoa.engine.android

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EngineOutput

internal object NativeOutput {
    external fun create(engine: Long): Long
    external fun destroy(handle: Long)
    external fun start(handle: Long, live: Boolean): Boolean
    external fun stop(handle: Long)
    external fun running(handle: Long): Boolean
    external fun audibleFrame(handle: Long, nanos: Long): Long
    external fun latencyMillis(handle: Long): Double
    external fun xruns(handle: Long): Int
}

/** Leva o som do motor para o alto-falante, o fone ou a caixinha. */
class AudioOutput(private val engine: AudioEngine) : EngineOutput {
    private val handle = NativeOutput.create(engine.handle)

    @Volatile
    override var syncOffset: Float = 0f

    override val running: Boolean get() = NativeOutput.running(handle)
    override val latencyMillis: Double get() = NativeOutput.latencyMillis(handle)
    override val dropouts: Int get() = NativeOutput.xruns(handle)

    override fun start(live: Boolean): Boolean = NativeOutput.start(handle, live)

    override fun stop() = NativeOutput.stop(handle)

    override fun audibleFrame(nanos: Long): Long =
        (NativeOutput.audibleFrame(handle, nanos) - (syncOffset * AudioEngine.SAMPLE_RATE).toLong()).coerceAtLeast(0)

    override fun close() = NativeOutput.destroy(handle)
}
