package app.ressoa.feature.speaker

import android.graphics.Paint
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.ressoa.design.Material
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.engravedLine
import app.ressoa.design.upTo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** O que está marcado no relevo. Cada marca só aparece quando se sabe onde ela fica. */
internal class ReliefMarks(
    /** Onde ela treme mais, ou a frequência escolhida. */
    val spotHz: Double? = null,
    /** Até onde vai o grave dela. */
    val reachHz: Double? = null,
    /** Abaixo daqui a proteção baixa o volume: aparece o risco do volume, a areia de lá afunda junto, e o ponto fica em segundo plano. */
    val guardHz: Double? = null,
)

/**
 * A curva do tremor como um morro de areia, com o grave à esquerda. Onde o som está passando, os grãos pulam e ganham a cor da nota; em
 * silêncio, nada se mexe. Com [onPick], o dedo escolhe a frequência.
 */
@Composable
internal fun SandRelief(
    state: SpeakerState, curve: FloatArray?, marks: ReliefMarks, moving: Boolean, modifier: Modifier = Modifier,
    onPick: ((Double) -> Unit)? = null,
) {
    val m = Ressoa.material
    val still = Ressoa.reduced
    val sand = remember { Sand() }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(curve, marks.guardHz, moving) {
        sand.aim(curve, marks.guardHz)
        while (moving || !sand.settled) {
            withFrameNanos { now ->
                state.listen(now)
                sand.step(now, state.heardHz, state.heardLevel, still)
            }
            frame++
        }
    }
    val measurer = rememberTextMeasurer()
    val style = RessoaType.tiny.upTo(18.dp)
    val labels = remember(measurer, style) { AXIS.map { measurer.measure(it.toString(), style, maxLines = 1) } }
    val pick by rememberUpdatedState(onPick)
    Spacer(
        modifier
            .pointerInput(onPick != null) {
                if (pick == null) return@pointerInput
                val side = SIDE.toPx()
                fun at(x: Float) = Tremor.hzAt(((x - side) / (size.width - side * 2)).coerceIn(0f, 1f))
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (drag != null) {
                        pick?.invoke(at(drag.position.x))
                        horizontalDrag(drag.id) { it.consume(); pick?.invoke(at(it.position.x)) }
                    } else if (currentEvent.changes.all { !it.pressed && !it.isConsumed }) {
                        pick?.invoke(at(down.position.x))
                    }
                }
            }
            .drawWithCache {
                val volume = Path()
                val head = Path()
                val ground = size.height - labels.maxOf { it.size.height } - 10.dp.toPx()
                val room = Room(SIDE.toPx(), size.width - SIDE.toPx() * 2, ground, (ground - 44.dp.toPx()).coerceAtLeast(20.dp.toPx()))
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
                val colors = IntArray(Sand.LANES) { m.frequency(Tremor.hzAt((it + 0.5f) / Sand.LANES)).toArgb() }
                onDrawBehind {
                    frame
                    axis(m, room, labels)
                    reach(m, room, marks.reachHz)
                    sand(sand, m, room, paint, colors)
                    if (marks.guardHz != null) volume(m, room, volume, marks.guardHz)
                    if (marks.spotHz != null) {
                        val color = if (marks.guardHz != null) m.resting else if (moving) m.frequency(marks.spotHz) else m.grain
                        spot(room, sand, head, marks.spotHz, color)
                    }
                }
            },
    )
}

private val AXIS = listOf(30, 40, 60, 100, 150, 200)
private val SIDE = 20.dp

/** Onde o relevo fica: [ground] é a base da areia e [tall] a altura do pico. */
private class Room(val left: Float, val width: Float, val ground: Float, val tall: Float) {
    fun x(hz: Double) = left + width * Tremor.place(hz)
}

/** Volume que a proteção deixa passar em [hz]: 12 dB a menos por oitava, até 24 dB, como no motor. */
internal fun guardGain(hz: Double, guardHz: Double): Float = if (hz >= guardHz) 1f else max((hz / guardHz).pow(2).toFloat(), 0.063f)

/** Os grãos. Cada um tem lugar fixo na largura e na espessura do morro; o que muda é a altura do morro embaixo dele. */
private class Sand {
    private val random = Random(11)
    private val across = FloatArray(GRAINS) { (it + random.nextFloat()) / GRAINS }

    /** 0 é o chão e 1 a superfície: metade dos grãos fica na casca, que é o que desenha a curva. */
    private val depth = FloatArray(GRAINS) {
        if (random.nextFloat() < 0.5f) 1f - random.nextFloat().pow(2) * 0.10f else random.nextFloat().pow(0.75f) * 0.95f
    }
    private val phase = FloatArray(GRAINS) { random.nextFloat() }
    private val target = FloatArray(Tremor.POINTS)
    private val height = FloatArray(Tremor.POINTS)
    private val points = FloatArray(GRAINS * 2)
    private var previous = 0L
    private var clock = 0f
    private var place = -1f
    private var force = 0f
    private var jumps = true

    val settled: Boolean get() = force == 0f && height.indices.all { height[it] == target[it] }

    fun aim(curve: FloatArray?, guardHz: Double?) {
        for (i in target.indices) target[i] = (curve?.get(i) ?: 0f) * (if (guardHz == null) 1f else guardGain(Tremor.hz(i), guardHz))
    }

    fun step(now: Long, hz: Double, level: Float, still: Boolean) {
        val dt = if (previous == 0L) 0.008f else ((now - previous) / 1e9f).coerceIn(0f, 0.05f)
        previous = now
        clock = (clock + dt) % 1_000f
        jumps = !still
        val ease = 1f - exp(-dt * 9f)
        for (i in height.indices) {
            height[i] += (target[i] - height[i]) * ease
            if (abs(target[i] - height[i]) < 0.002f) height[i] = target[i]
        }
        if (hz > 0) place = Tremor.place(hz)
        // Grave fraco também aparece: a raiz levanta os volumes baixos da rampa e da proteção.
        val wanted = if (hz > 0) level.coerceIn(0f, 1f).pow(0.5f) else 0f
        force += (wanted - force) * (1f - exp(-dt * 14f))
        if (wanted == 0f && force < 0.01f) force = 0f
    }

    fun heightAt(place: Float): Float {
        val at = place.coerceIn(0f, 1f) * (height.size - 1)
        val i = at.toInt().coerceAtMost(height.size - 2)
        return height[i] + (height[i + 1] - height[i]) * (at - i)
    }

    /** Quanto o som mexe com a areia em [place]. */
    fun glow(place: Float): Float = if (force == 0f) 0f else force * exp(-((place - this.place) / REACH_OF_SOUND).pow(2))

    fun lay(room: Room, floor: Float, hop: Float): FloatArray {
        for (i in 0 until GRAINS) {
            val x = across[i]
            val h = heightAt(x)
            var y = (floor + h * room.tall) * depth[i]
            val stir = if (jumps) glow(x) else 0f
            if (stir > 0.02f) {
                // Cada grão quica no seu passo; o da casca, solto, vai mais longe.
                val bounce = abs(sin(PI.toFloat() * (clock * (3.2f + 2.6f * phase[i]) + phase[i] * 7f)))
                y += bounce * stir * hop * (0.35f + h) * (if (depth[i] > 0.9f) 0.3f + phase[i] * phase[i] else 0.12f)
            }
            points[i * 2] = room.left + x * room.width
            points[i * 2 + 1] = room.ground - y
        }
        return points
    }

    companion object {
        const val GRAINS = 5_200
        const val LANES = 52
        const val REACH_OF_SOUND = 0.055f
    }
}

private fun DrawScope.axis(m: Material, room: Room, labels: List<TextLayoutResult>) {
    engravedLine(m, room.ground + 2.dp.toPx())
    var taken = Float.NEGATIVE_INFINITY
    AXIS.forEachIndexed { i, hz ->
        val x = room.x(hz.toDouble())
        val text = labels[i]
        drawLine(m.resting, Offset(x, room.ground + 3.dp.toPx()), Offset(x, room.ground + 7.dp.toPx()), 1.dp.toPx())
        // Em um relevo estreito com a letra grande, o número que encostaria no de antes não é escrito: o risco dele fica.
        val left = (x - text.size.width / 2f).coerceIn(0f, size.width - text.size.width)
        if (left < taken + 2.dp.toPx()) return@forEachIndexed
        drawText(text, m.resting, Offset(left, room.ground + 9.dp.toPx()))
        taken = left + text.size.width
    }
}

/** O grave que ela não alcança: hachura na placa, à esquerda da marca. */
private fun DrawScope.reach(m: Material, room: Room, hz: Double?) {
    if (hz == null || hz <= Tremor.hz(0)) return
    val end = room.x(hz.coerceAtMost(Tremor.hz(Tremor.POINTS - 1)))
    val top = room.ground - room.tall * 0.16f
    val gap = 7.dp.toPx()
    var x = room.left - (room.ground - top)
    while (x < end) {
        val from = max(x, room.left)
        val to = (x + (room.ground - top)).coerceAtMost(end)
        if (to > from) drawLine(m.outline, Offset(from, room.ground - (from - x)), Offset(to, room.ground - (to - x)), 1.dp.toPx())
        x += gap
    }
    drawLine(m.resting, Offset(end, room.ground), Offset(end, top), 1.4.dp.toPx(), StrokeCap.Round)
}

private fun DrawScope.sand(sand: Sand, m: Material, room: Room, paint: Paint, colors: IntArray) {
    val points = sand.lay(room, 7.dp.toPx(), 24.dp.toPx())
    val quiet = lerp(m.resting, m.grain, if (m.isDark) 0.45f else 0.35f)
    paint.strokeWidth = 1.5.dp.toPx()
    val each = Sand.GRAINS / Sand.LANES
    drawIntoCanvas {
        for (lane in 0 until Sand.LANES) {
            val glow = sand.glow((lane + 0.5f) / Sand.LANES)
            paint.color = if (glow > 0.01f) lerp(quiet, Color(colors[lane]), (glow * 1.5f).coerceAtMost(1f)).toArgb() else quiet.toArgb()
            it.nativeCanvas.drawPoints(points, lane * each * 2, each * 2, paint)
        }
    }
}

/** O volume que a proteção deixa passar, como um risco por cima da areia: reto onde ela não mexe e descendo no grave. */
private fun DrawScope.volume(m: Material, room: Room, path: Path, guardHz: Double) {
    val top = room.ground - 7.dp.toPx() - room.tall
    val bend = Tremor.place(guardHz).coerceIn(0f, 1f)
    path.rewind()
    path.moveTo(room.left + room.width, top)
    for (i in 0..40) {
        val place = bend * (1 - i / 40f)
        path.lineTo(room.left + room.width * place, top + room.tall * (1 - guardGain(Tremor.hzAt(place), guardHz)))
    }
    drawPath(path, m.grain, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    // O número grande da tela mora aqui: a dobra do risco desce até o eixo.
    val x = room.left + room.width * bend
    val dash = 5.dp.toPx()
    var y = top
    while (y < room.ground) {
        drawLine(m.grain, Offset(x, y), Offset(x, (y + dash).coerceAtMost(room.ground)), 1.4.dp.toPx())
        y += dash * 2
    }
}

/** A marca do ponto: a mesma ponta da agulha da roda de frequência, pousada em cima do morro. */
private fun DrawScope.spot(room: Room, sand: Sand, head: Path, hz: Double, color: Color) {
    val x = room.x(hz.coerceIn(Tremor.hz(0), Tremor.hz(Tremor.POINTS - 1)))
    val y = room.ground - 7.dp.toPx() - sand.heightAt(Tremor.place(hz)) * room.tall
    val tip = y - 6.dp.toPx()
    val half = 7.dp.toPx()
    drawLine(color, Offset(x, tip), Offset(x, room.ground), 1.6.dp.toPx(), StrokeCap.Round)
    head.rewind()
    head.moveTo(x, tip)
    head.lineTo(x - half, tip - half * 1.3f)
    head.lineTo(x + half, tip - half * 1.3f)
    head.close()
    drawPath(head, color)
}
