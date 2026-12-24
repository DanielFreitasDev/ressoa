package app.ressoa.feature.speaker

import android.app.Application
import app.ressoa.data.RessoaData
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EngineOutput
import app.ressoa.engine.SoundBank
import app.ressoa.playback.KnownSpeaker
import app.ressoa.playback.SoundHub
import app.ressoa.shots.isBusyOn
import app.ressoa.shots.stopAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import kotlin.test.assertTrue

/** Uma saída que não toca, mas atrasa como uma caixinha Bluetooth. O tempo só anda quando o teste manda. */
internal class LateOutput(private val engine: AudioEngine) : EngineOutput {
    @Volatile
    override var running = false
    override val latencyMillis = 150.0
    override val dropouts = 0
    override var syncOffset = 0f

    override fun start(live: Boolean): Boolean {
        running = true
        return true
    }

    override fun stop() {
        running = false
    }

    override fun audibleFrame(nanos: Long): Long = framesAt(nanos) - LATE - (syncOffset * AudioEngine.SAMPLE_RATE).toLong()

    override fun close() = engine.close()

    companion object {
        const val LATE = AudioEngine.SAMPLE_RATE * 15L / 100
        fun framesAt(nanos: Long) = Math.round(nanos * (AudioEngine.SAMPLE_RATE / 1e9))
    }
}

/** Um acelerômetro que entrega o que o teste preparou, na hora certa. */
internal class PlannedSensor(override val available: Boolean = true) : TremorSensor {
    private var send: ((Long, Float, Float, Float) -> Unit)? = null
    val listening get() = send != null

    override fun start(onReading: (Long, Float, Float, Float) -> Unit) {
        send = onReading
    }

    override fun stop() {
        send = null
    }

    fun feel(nanos: Long, x: Float, y: Float, z: Float) = send?.invoke(nanos, x, y, z)
}

/** A tela Caixinha com o motor de verdade e um relógio que o teste empurra. */
internal class SpeakerRig(private val app: Application, val sensor: PlannedSensor = PlannedSensor()) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    val data = RessoaData(app, scope)
    val hub = SoundHub(app, scope, SoundBank({ error("sem gravações") }), ::LateOutput)
    var nanos = 0L
        private set
    val state = SpeakerState(hub, data, scope, sensor, { nanos })

    /** Tudo que o motor tocou, no canal esquerdo. */
    var heard = FloatArray(0)
        private set

    init {
        // O que o app faz por conta própria: o que está guardado da caixinha vale para o motor.
        scope.launch {
            state.here.collect { saved ->
                hub.setKnownSpeaker(saved?.let { KnownSpeaker(it.deviceKey, it.bassLimitHz?.toDouble(), it.syncOffsetMs / 1000f) })
            }
        }
        scope.launch { state.settings.collect { hub.protection = it.speakerProtection } }
        state.enter()
        idle(50)
    }

    private fun idle(millis: Long) = shadowOf(app.mainLooper).idleFor(Duration.ofMillis(millis))

    /** Deixa [seconds] passarem: o motor toca, o sensor sente o que [track] diz e a tela reage. */
    fun pass(seconds: Double, track: Pair<Long, TremorTrack>? = null, until: () -> Boolean = { false }) {
        var next = track?.let { (from, t) -> t.time.indexOfFirst { from + (it * 1e9).toLong() >= nanos }.takeIf { it >= 0 } } ?: 0
        val parts = ArrayList<FloatArray>()
        repeat((seconds / 0.016).toInt()) {
            if (until()) return@repeat
            parts += hub.engine.render(STEP)
            nanos = hub.engine.frames * 1_000_000_000L / AudioEngine.SAMPLE_RATE
            if (track != null) {
                val (from, t) = track
                while (next < t.size && from + (t.time[next] * 1e9).toLong() <= nanos) {
                    sensor.feel(from + (t.time[next] * 1e9).toLong(), t.x[next], t.y[next], t.z[next])
                    next++
                }
            }
            idle(16)
            // A curva ao vivo é calculada em outra thread. O relógio daqui para até ela chegar: em um computador lento a tela seria outra.
            waitFor("a conta da curva") { !scope.coroutineContext.job.isBusyOn(Dispatchers.Default) }
        }
        val all = FloatArray(heard.size + parts.size * STEP)
        heard.copyInto(all)
        parts.forEachIndexed { p, part -> for (i in 0 until STEP) all[heard.size + p * STEP + i] = part[i * 2] }
        heard = all
    }

    fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
    }

    fun close() {
        scope.stopAll()
        hub.output.close()
    }

    companion object {
        const val STEP = 768
    }
}
