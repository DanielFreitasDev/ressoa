package app.ressoa.engine

/** Porta de entrada dos instrumentos em C++. Só [Instrument] e [SampleLibrary] falam com ela. */
internal object NativeInstruments {
    init {
        // A mesma biblioteca do motor. Carregar de novo não faz nada, e assim não importa qual das portas abre primeiro.
        val path = System.getProperty("ressoa.native")
        if (path != null) System.load(path) else System.loadLibrary("ressoa")
    }

    /** Mínimo, máximo e padrão de cada parâmetro, em sequência. */
    external fun patchSpecs(): FloatArray
    external fun sampleSpecs(): FloatArray

    external fun synth(values: FloatArray, cycles: Array<FloatArray?>, harmonics: Array<FloatArray?>, shape: Int): Long

    /** [numbers]: nota, cents e ganho de cada gravação. [whole]: notas, forças e loop, dois a dois. */
    external fun sampled(settings: FloatArray, numbers: FloatArray, whole: IntArray, shape: Int): Long
    external fun kit(settings: FloatArray, numbers: FloatArray, whole: IntArray, shape: Int): Long
    external fun synthPiece(
        kit: Long, drum: Int, choke: Int, gain: Float, pan: Float, note: Float,
        values: FloatArray, cycles: Array<FloatArray?>, harmonics: Array<FloatArray?>,
    ): Boolean

    /** [layers]: força mínima, força máxima, primeira gravação e quantas são, para cada camada. */
    external fun samplePiece(kit: Long, drum: Int, choke: Int, gain: Float, pan: Float, layers: IntArray): Boolean
    external fun drop(handle: Long)

    /** Abre um FLAC. Zero se o arquivo não serve. */
    external fun decode(flac: ByteArray): Long

    /** Guarda um som calculado, com os canais intercalados. */
    external fun recording(interleaved: FloatArray, channels: Int): Long
    external fun dropRecording(recording: Long)

    /** Fica com a gravação mesmo quando devolve falso. */
    external fun putZone(handle: Long, zone: Int, recording: Long): Boolean
    external fun takeZone(handle: Long, zone: Int)

    /** Apaga o que ninguém mais toca e devolve quantos bytes a zona ainda ocupa. */
    external fun sweepZone(handle: Long, zone: Int): Long

    external fun play(handle: Long, pitch: Float, velocity: Float, held: Float, beatsPerSecond: Float, out: FloatArray)
}
