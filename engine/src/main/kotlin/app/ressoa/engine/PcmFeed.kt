package app.ressoa.engine

/**
 * Leva ao motor o áudio de um arquivo do celular. A thread que decodifica escreve aqui, em estéreo intercalado e na taxa
 * do arquivo; o motor converte a taxa e passa tudo pelos controles de saída. Ligue com [AudioEngine.attach].
 *
 * Quem escreve olha [room] ou o retorno de [write] e espera quando a fila enche.
 */
class PcmFeed(val rate: Int, seconds: Float = 1f) : AutoCloseable {
    init {
        require(rate in 8_000..192_000) { "taxa de $rate Hz" }
    }

    // Todas as chamadas são curtas, e a trava é só do lado de cá: a thread de áudio nunca passa por ela.
    private var handle = NativeEngine.fileCreate(rate, seconds)

    private inline fun <T> native(block: (Long) -> T): T = synchronized(this) {
        check(handle != 0L) { "fila de áudio fechada" }
        block(handle)
    }

    /** Quadros que cabem agora. */
    val room: Int get() = native { NativeEngine.fileRoom(it) }

    /** Copia até [frames] quadros a partir do quadro [offset] e devolve quantos couberam. */
    fun write(interleaved: FloatArray, offset: Int = 0, frames: Int = interleaved.size / 2 - offset): Int =
        native { NativeEngine.fileWrite(it, interleaved, offset, frames) }

    /** Ao pular: joga fora o que está na fila. O próximo [write] é o quadro [position] do arquivo. */
    fun flush(position: Long) = native { NativeEngine.fileFlush(it, position) }

    /** O arquivo acabou: toca até a última amostra e então [ended] vira verdadeiro. */
    fun finish() = native { NativeEngine.fileFinish(it) }

    /** Começa parado. Ligar e desligar passa em 10 ms, sem estalo. */
    var playing: Boolean = false
        set(value) {
            native { NativeEngine.filePlay(it, value) }
            field = value
        }

    /** Quadro do arquivo que está saindo do motor. O que se ouve agora está em [SongField.FILE_FRAME]. */
    val position: Long get() = native { NativeEngine.filePosition(it) }
    val ended: Boolean get() = native { NativeEngine.fileEnded(it) }

    /** Vezes em que a fila secou no meio do arquivo: a decodificação não deu conta. */
    val underruns: Int get() = native { NativeEngine.fileUnderruns(it) }

    internal fun attachTo(engine: Long): Boolean = native { NativeEngine.fileAttach(engine, it) }

    /** Pode fechar com o motor ainda tocando: ele guarda a parte dele até trocar de arquivo. */
    override fun close() = synchronized(this) {
        if (handle != 0L) NativeEngine.fileDestroy(handle)
        handle = 0
    }
}
