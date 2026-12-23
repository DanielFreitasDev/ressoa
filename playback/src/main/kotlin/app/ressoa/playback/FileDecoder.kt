package app.ressoa.playback

import android.content.Context
import android.net.Uri
import app.ressoa.engine.PcmFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

/** O arquivo abriu, mas acabou antes do primeiro som. */
internal class EmptyFileException : IOException("o arquivo não tem som")

/** Leva o som de um arquivo, no volume [gain], para a fila que o motor toca. */
internal class FileDecoder(private val context: Context, private val uri: Uri, private val gain: Float) {
    private val wanted = AtomicLong(NOTHING)

    /** Pula para [seconds]. Pode ser chamada de qualquer thread. */
    fun seek(seconds: Double) = wanted.set((seconds * 1_000_000).toLong().coerceAtLeast(0))

    /**
     * Decodifica até ser cancelada. [ready] recebe a fila assim que a taxa do arquivo é conhecida. Depois do fim, continua viva à
     * espera de um pulo para trás.
     */
    suspend fun run(ready: suspend (PcmFeed) -> Unit) = withContext(Dispatchers.IO) {
        PcmReader(context, uri).use { reader ->
            var feed: PcmFeed? = null
            var landing = NOTHING
            while (true) {
                ensureActive()
                wanted.getAndSet(NOTHING).takeIf { it != NOTHING }?.let {
                    reader.seek(it)
                    landing = it
                }
                val block = reader.next()
                val queue = feed ?: PcmFeed(block?.rate ?: throw EmptyFileException()).also {
                    feed = it
                    ready(it)
                }
                if (landing != NOTHING) {
                    // O pulo cai no começo do bloco mais próximo que o arquivo permite. Depois do fim não há bloco nenhum.
                    queue.flush((block?.micros ?: landing) * queue.rate / 1_000_000)
                    landing = NOTHING
                }
                if (block != null) {
                    deliver(block.sound, queue)
                } else {
                    queue.finish()
                    while (wanted.get() == NOTHING) delay(50)
                }
            }
        }
    }

    /** A fila cheia segura a decodificação. Um pulo no meio da espera descarta o resto do pedaço. */
    private suspend fun deliver(sound: FloatArray, feed: PcmFeed) {
        for (i in sound.indices) sound[i] *= gain
        var done = 0
        val frames = sound.size / 2
        while (done < frames && wanted.get() == NOTHING) {
            done += feed.write(sound, done, frames - done)
            if (done < frames) delay(20)
        }
    }

    private companion object {
        const val NOTHING = -1L
    }
}
