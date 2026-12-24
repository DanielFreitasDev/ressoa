package app.ressoa.engine

/** Porta de entrada do motor em C++. Só [AudioEngine] fala com ela. */
internal object NativeEngine {
    init {
        // Nos testes do computador, a biblioteca vem de um caminho; no celular, do próprio APK.
        val path = System.getProperty("ressoa.native")
        if (path != null) System.load(path) else System.loadLibrary("ressoa")
    }

    /** Monta as tabelas de onda, que todos os motores dividem. */
    external fun prepare()
    external fun create(): Long
    external fun destroy(handle: Long)
    external fun command(handle: Long, type: Int, a: Int, b: Int, c: Int, x: Double, y: Double): Boolean
    external fun toneWave(handle: Long, layer: Int, cycle: FloatArray?): Boolean
    external fun toneScene(handle: Long, params: FloatArray, drawn: Array<FloatArray?>?): Boolean
    external fun defaultLayer(): FloatArray
    external fun idealWave(wave: Int, width: Float, out: FloatArray)
    external fun render(handle: Long, out: FloatArray, frames: Int)
    external fun frames(handle: Long): Long
    external fun toneHz(handle: Long): Double
    external fun limiterGain(handle: Long): Float
    external fun idle(handle: Long): Boolean
    external fun history(handle: Long, end: Long, left: FloatArray?, right: FloatArray?, count: Int)
    external fun snapshot(handle: Long, frame: Long, out: FloatArray): Int
    external fun events(handle: Long, cursor: LongArray, frames: LongArray, data: FloatArray): Int

    external fun songLoad(
        handle: Long, length: Int, notes: IntArray?, tempoTicks: IntArray?, tempoBpm: DoubleArray?, meters: IntArray?, sections: IntArray?,
        lanes: IntArray?, laneTicks: IntArray?, laneValues: FloatArray?, sounds: FloatArray?, flags: IntArray?, master: FloatArray?,
    ): Boolean

    external fun songState(handle: Long, frame: Long, out: DoubleArray): Boolean
    external fun outputDelay(): Int
    external fun setInstrument(handle: Long, channel: Int, instrument: Long): Boolean
    external fun retireInstrument(handle: Long, instrument: Long): Boolean

    external fun fileCreate(rate: Int, seconds: Float): Long
    external fun fileDestroy(file: Long)
    external fun fileAttach(handle: Long, file: Long): Boolean
    external fun fileWrite(file: Long, data: FloatArray, offset: Int, frames: Int): Int
    external fun fileRoom(file: Long): Int
    external fun fileFlush(file: Long, position: Long)
    external fun fileFinish(file: Long)
    external fun filePlay(file: Long, on: Boolean)
    external fun filePosition(file: Long): Long
    external fun fileEnded(file: Long): Boolean
    external fun fileUnderruns(file: Long): Int

    external fun meterCreate(): Long
    external fun meterDestroy(meter: Long)
    external fun meterReset(meter: Long)
    external fun meterAdd(meter: Long, data: FloatArray, offset: Int, frames: Int)
    external fun meterRead(meter: Long, out: FloatArray)
}

/** Comandos do motor, com os mesmos números de `Cmd` em `engine.h`. Os que levam ponteiro saem da ponte, em C++. */
internal object Cmd {
    const val TONE_PARAM = 1
    const val TONE_PLAY = 4
    const val TONE_LEVEL = 5
    const val GUARD = 6
    const val TONE_RAMP = 7
    const val KIDS = 8
    const val ECO = 9
    const val SONG_PLAY = 11
    const val SONG_PAUSE = 12
    const val SONG_STOP = 13
    const val SONG_SEEK = 14
    const val SONG_SPEED = 15
    const val SONG_TRANSPOSE = 16
    const val SONG_LOOP = 17
    const val SONG_REPEAT = 18
    const val SONG_DROP = 19
    const val TRACK_ON = 20
    const val CHANNEL_CONTROL = 21
    const val MASTER_CONTROL = 22
    const val OUTPUT_CONTROL = 23
    const val LIVE_START = 24
    const val LIVE_RELEASE = 25
    const val LIVE_SLIDE = 26
    const val LIVE_BEND = 27
    const val LIVE_MODULATION = 28
    const val LIVE_RELEASE_ALL = 29
}
