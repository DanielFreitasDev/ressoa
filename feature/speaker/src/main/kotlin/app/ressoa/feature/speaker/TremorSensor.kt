package app.ressoa.feature.speaker

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock

/** Quem conta como o celular está se mexendo. */
internal interface TremorSensor {
    val available: Boolean

    /** [onReading] recebe o instante, no relógio de `System.nanoTime`, e os três eixos em m/s². Pode vir de outra thread. */
    fun start(onReading: (nanos: Long, x: Float, y: Float, z: Float) -> Unit)
    fun stop()
}

internal class Accelerometer(context: Context) : TremorSensor {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var listener: SensorEventListener? = null
    private var thread: HandlerThread? = null

    override val available: Boolean get() = sensor != null

    override fun start(onReading: (Long, Float, Float, Float) -> Unit) {
        stop()
        // O sensor conta o tempo desde que o celular ligou, com o que ele passou dormindo; o áudio, sem isso.
        val asleep = SystemClock.elapsedRealtimeNanos() - System.nanoTime()
        val next = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) =
                onReading(event.timestamp - asleep, event.values[0], event.values[1], event.values[2])

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        val worker = HandlerThread("tremor").also { it.start() }
        thread = worker
        listener = next
        manager?.registerListener(next, sensor, PERIOD_MICROS, Handler(worker.looper))
    }

    override fun stop() {
        listener?.let { manager?.unregisterListener(it) }
        thread?.quitSafely()
        listener = null
        thread = null
    }

    private companion object {
        /** 200 leituras por segundo: o máximo sem a permissão HIGH_SAMPLING_RATE_SENSORS. */
        const val PERIOD_MICROS = 5_000
    }
}

/** Guarda as leituras que chegam de outra thread. */
internal class TremorLog {
    private var nanos = LongArray(1024)
    private var axes = Array(3) { FloatArray(1024) }
    private var size = 0

    @Synchronized
    fun clear() {
        size = 0
    }

    @Synchronized
    fun add(at: Long, x: Float, y: Float, z: Float) {
        // Leitura repetida ou fora de ordem não serve para comparar com a onda.
        if (size > 0 && at <= nanos[size - 1]) return
        if (size == nanos.size) {
            nanos = nanos.copyOf(size * 2)
            axes = Array(3) { axes[it].copyOf(size * 2) }
        }
        nanos[size] = at
        axes[0][size] = x
        axes[1][size] = y
        axes[2][size] = z
        size++
    }

    /** As leituras no tempo da varredura, que [seconds] calcula a partir do relógio do celular. */
    @Synchronized
    fun track(seconds: (Long) -> Double): TremorTrack {
        val first = (0 until size).firstOrNull { seconds(nanos[it]) >= 0 } ?: size
        return TremorTrack(
            DoubleArray(size - first) { seconds(nanos[first + it]) },
            axes[0].copyOfRange(first, size), axes[1].copyOfRange(first, size), axes[2].copyOfRange(first, size),
        )
    }
}
