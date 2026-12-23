package app.ressoa.engine

/** Volumes em LUFS e pico verdadeiro em dBTP. -70 LUFS é o silêncio da norma. */
data class Loudness(val integrated: Float, val shortTerm: Float, val momentary: Float, val truePeakDb: Float)

/** Medidor de volume percebido (BS.1770-4) para áudio estéreo a 48 kHz. Use fora da thread de áudio. */
class LoudnessMeter : AutoCloseable {
    private var handle = NativeEngine.meterCreate()

    private inline fun <T> native(block: (Long) -> T): T = synchronized(this) {
        check(handle != 0L) { "medidor fechado" }
        block(handle)
    }

    fun add(interleaved: FloatArray, offset: Int = 0, frames: Int = interleaved.size / 2 - offset) =
        native { NativeEngine.meterAdd(it, interleaved, offset, frames) }

    fun read(): Loudness {
        val v = FloatArray(4)
        native { NativeEngine.meterRead(it, v) }
        return Loudness(v[0], v[1], v[2], v[3])
    }

    fun reset() = native { NativeEngine.meterReset(it) }

    override fun close() = synchronized(this) {
        if (handle != 0L) NativeEngine.meterDestroy(handle)
        handle = 0
    }
}
