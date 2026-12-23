package app.ressoa.feature.play

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.engine.EventKind
import app.ressoa.engine.EventReader
import app.ressoa.shots.muteHub
import app.ressoa.visual.StageTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

/** A área aberta com o motor de verdade e sem tela: o relógio, os dedos e o som andam juntos, um quadro por vez. */
internal class Rig(val width: Float = 384f, val height: Float = 832f) {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(Dispatchers.Main)
    val hub = muteHub(context, scope)
    val engine = hub.engine
    val state = PlayState(hub, sharedData(context), scope)
    private val reader = EventReader()

    /** As notas que o motor começou a tocar: altura e força. */
    val notes = ArrayList<Pair<Float, Float>>()

    fun open(place: Place = Place.FIREWORKS) {
        state.resize(width, height, 1f, 0f, 0f, 0f, StageTheme.DARK, reduced = false)
        state.go(place)
        state.open()
        run(0.1f)
    }

    /** Anda [seconds] e devolve o som, um canal depois do outro em cada amostra. */
    fun run(seconds: Float, each: (Float) -> Unit = {}): FloatArray {
        val frames = (seconds * RATE / STEP).toInt().coerceAtLeast(1)
        val out = FloatArray(frames * STEP * 2)
        for (k in 0 until frames) {
            each(k * STEP / RATE.toFloat())
            state.step(STEP / RATE.toFloat())
            ShadowLooper.idleMainLooper((STEP * 1000f / RATE).roundToLong(), TimeUnit.MILLISECONDS)
            engine.render(STEP).copyInto(out, k * STEP * 2)
            repeat(engine.events(reader)) { if (reader.type(it) == EventKind.NOTE_ON) notes += reader.a(it) to reader.b(it) }
        }
        return out
    }

    fun tap(x: Float, y: Float) {
        state.down(99, x, y)
        run(0.03f)
        state.up(99)
    }

    companion object {
        const val RATE = 48_000

        /** Um quadro a 60 por segundo. */
        const val STEP = 800
    }
}

private var dataOf: Pair<Context, RessoaData>? = null

/** O arquivo de preferências só aceita um dono por vez, e um teste abre várias áreas seguidas. */
internal fun sharedData(context: Context): RessoaData {
    dataOf?.let { (owner, data) -> if (owner === context) return data }
    return RessoaData(context, CoroutineScope(Dispatchers.Main)).also { dataOf = context to it }
}
