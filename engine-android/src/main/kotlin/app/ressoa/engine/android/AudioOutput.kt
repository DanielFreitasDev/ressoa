package app.ressoa.engine.android

import app.ressoa.engine.AudioEngine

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
class AudioOutput(private val engine: AudioEngine) : AutoCloseable {
    private val handle = NativeOutput.create(engine.handle)

    /** Ajuste manual, em segundos, somado ao atraso que o aparelho informa. Serve às caixinhas que informam errado. */
    @Volatile
    var syncOffset: Float = 0f

    val running: Boolean get() = NativeOutput.running(handle)

    /** Tempo entre o motor calcular uma amostra e ela ser ouvida. */
    val latencyMillis: Double get() = NativeOutput.latencyMillis(handle)

    /** Quantas vezes o som falhou por falta de amostras desde que a saída abriu. */
    val dropouts: Int get() = NativeOutput.xruns(handle)

    /**
     * Abre a saída. Com [live], o menor atraso que o aparelho permite, para tocar com o dedo; sem ele, um buffer folgado,
     * que gasta menos bateria. Chamar de novo com o mesmo valor não faz nada.
     */
    fun start(live: Boolean): Boolean = NativeOutput.start(handle, live)

    fun stop() = NativeOutput.stop(handle)

    /** Amostra do motor que chega ao ouvido no instante [nanos] (relógio de `System.nanoTime`). */
    fun audibleFrame(nanos: Long): Long =
        (NativeOutput.audibleFrame(handle, nanos) - (syncOffset * AudioEngine.SAMPLE_RATE).toLong()).coerceAtLeast(0)

    override fun close() = NativeOutput.destroy(handle)
}
