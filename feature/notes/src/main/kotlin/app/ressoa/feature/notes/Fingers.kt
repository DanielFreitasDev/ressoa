package app.ressoa.feature.notes

import android.view.MotionEvent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize

/** Quem recebe os dedos de [fingers]. */
internal interface Touched {
    fun down(finger: Long, at: Offset, size: IntSize, pen: Float?, event: PointerEvent)
    fun move(finger: Long, at: Offset, size: IntSize, pen: Float?, event: PointerEvent)

    /** Também quando o sistema toma o gesto: um dedo que desceu sempre termina aqui. */
    fun up(finger: Long)
}

/**
 * Conta cada dedo por si, do toque à soltura. `pen` é a pressão da caneta, ou nulo para um dedo. Nada pode ficar preso: se a tela gira
 * ou some no meio do gesto, todos os que restam são soltos.
 */
internal fun Modifier.fingers(key: Any?, touched: Touched): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = LinkedHashSet<Long>()
        try {
            do {
                val event = awaitPointerEvent()
                for (change in event.changes) {
                    val id = change.id.value
                    val pen = change.pen
                    when {
                        !change.pressed -> if (down.remove(id)) touched.up(id)
                        // A tela que sai chega com os dedos novos já tomados.
                        id !in down && change.isConsumed -> Unit
                        down.add(id) -> touched.down(id, change.position, size, pen, event)
                        else -> touched.move(id, change.position, size, pen, event)
                    }
                    change.consume()
                }
            } while (event.changes.any { it.pressed })
        } finally {
            down.forEach(touched::up)
        }
    }
}

private val PointerInputChange.pen: Float? get() = if (type == PointerType.Stylus) pressure.coerceIn(0f, 1f) else null

/**
 * Todas as medidas de pressão da caneta que vieram em [event], da mais velha à mais nova, com o segundo de cada uma. A tela junta em um
 * aviso só o que a caneta mediu entre dois quadros, e o Compose guarda só a posição dessas amostras: a pressão está no evento do Android.
 */
internal inline fun penSamples(event: PointerEvent, now: Float, use: (pressure: Float, seconds: Double, last: Boolean) -> Unit) {
    val source = event.motionEvent
    val index = source?.let { s -> (0 until s.pointerCount).firstOrNull { s.getToolType(it) == MotionEvent.TOOL_TYPE_STYLUS } }
    if (source == null || index == null) {
        use(now, event.changes.maxOf { it.uptimeMillis } / 1000.0, true)
        return
    }
    for (i in 0 until source.historySize) use(source.getHistoricalPressure(index, i), source.getHistoricalEventTime(i) / 1000.0, false)
    use(source.getPressure(index), source.eventTime / 1000.0, true)
}
