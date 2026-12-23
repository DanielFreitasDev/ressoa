package app.ressoa.engine

/** Porta de entrada do motor em C++. Só [AudioEngine] fala com ela. */
internal object NativeEngine {
    init {
        // Nos testes do computador, a biblioteca vem de um caminho; no celular, do próprio APK.
        val path = System.getProperty("ressoa.native")
        if (path != null) System.load(path) else System.loadLibrary("ressoa")
    }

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
}

/** Comandos do motor, com os mesmos números de `Cmd` em `engine.h`. */
internal object Cmd {
    const val TONE_PARAM = 1
    const val TONE_PLAY = 4
    const val TONE_LEVEL = 5
    const val GUARD = 6
    const val TONE_RAMP = 7
    const val KIDS = 8
    const val ECO = 9
}
