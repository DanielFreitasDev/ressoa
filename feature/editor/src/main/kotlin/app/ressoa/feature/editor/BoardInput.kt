package app.ressoa.feature.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Os gestos da placa. Um dedo mexe nas notas: toca para pôr, arrasta, puxa pela ponta, toca na escolhida para apagar, segura para
 * marcar uma área. Dois dedos andam e aproximam, cada direção por si. Na régua e nas teclas, um dedo só também anda.
 *
 * A caneta pega com mais precisão e, com o botão dela apertado, apaga. O mouse apaga com o botão direito.
 */
internal fun Modifier.boardInput(state: EditorState, ruler: Float, keys: Float, scope: CoroutineScope, haptic: HapticFeedback): Modifier =
    pointerInput(ruler, keys) { awaitEachGesture { with(BoardGesture(state, Offset(keys, ruler), scope, haptic)) { follow() } } }
        .pointerInput(ruler, keys) { awaitPointerEventScope { while (true) wheel(awaitPointerEvent(), state.view, Offset(keys, ruler)) } }

/** Roda do mouse e dois dedos no trackpad: rola; com Shift, no tempo; com Ctrl, aproxima. */
private fun AwaitPointerEventScope.wheel(event: PointerEvent, view: BoardView, corner: Offset) {
    if (event.type != PointerEventType.Scroll) return
    val change = event.changes.first()
    val by = change.scrollDelta
    val step = 48.dp.toPx()
    val at = change.position - corner
    view.halt()
    view.following = false
    when {
        event.keyboardModifiers.isCtrlPressed && event.keyboardModifiers.isShiftPressed -> view.zoomPitch(exp(-by.y * 0.12f), at.y)
        event.keyboardModifiers.isCtrlPressed -> view.zoomTime(exp(-by.y * 0.12f), at.x)
        event.keyboardModifiers.isShiftPressed -> view.pan(-(by.x + by.y) * step, 0f)
        else -> view.pan(-by.x * step, -by.y * step)
    }
    change.consume()
}

private enum class Start { TAP, DRAG, HOLD, SECOND, LOST }

private class BoardGesture(
    private val state: EditorState, private val corner: Offset, private val scope: CoroutineScope, private val haptic: HapticFeedback,
) {
    private val view = state.view
    private lateinit var down: PointerInputChange
    private var last = Offset.Zero

    /** O dedo cobre o que toca, então a ponta da nota é larga para ele; a caneta e o mouse apontam. */
    private val fine get() = down.type != PointerType.Touch

    suspend fun AwaitPointerEventScope.follow() {
        down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
        down.consume()
        view.halt()
        last = down.position
        val at = down.position - corner
        when {
            at.y < 0 -> slideOr(moves = { view.pan(it.x, 0f) }) { if (at.x >= 0) state.seek(
                state.bars.snap(view.tickAt(at.x).toInt(), state.grid)
            ) }
            at.x < 0 -> keys(at)
            state.editor == null -> Unit
            erasing() -> erase(at)
            view.steps -> steps(at)
            else -> roll(at)
        }
        state.touched = null
    }

    private fun AwaitPointerEventScope.erasing(): Boolean {
        val buttons = currentEvent.buttons
        return when (down.type) {
            PointerType.Eraser -> true
            PointerType.Stylus -> buttons.isPrimaryPressed || buttons.isSecondaryPressed
            PointerType.Mouse -> buttons.isSecondaryPressed
            else -> false
        }
    }

    /** Espera o dedo dizer a que veio. */
    private suspend fun AwaitPointerEventScope.start(hold: Boolean = true): Start {
        val slop = if (fine) 3.dp.toPx() else viewConfiguration.touchSlop
        suspend fun AwaitPointerEventScope.watch(): Start {
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1) return Start.SECOND
                val change = event.changes.firstOrNull { it.id == down.id } ?: return Start.LOST
                last = change.position
                if (!change.pressed) {
                    change.consume()
                    return Start.TAP
                }
                if ((change.position - down.position).getDistance() > slop) {
                    change.consume()
                    return Start.DRAG
                }
            }
        }
        if (!hold) return watch()
        return try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) { watch() }
        } catch (_: PointerEventTimeoutCancellationException) {
            Start.HOLD
        }
    }

    /** Segue o dedo até ele sair. Se outro encostar, para e devolve falso: agora é a placa que anda. */
    private suspend fun AwaitPointerEventScope.track(each: (Offset) -> Unit): Boolean {
        each(last - corner)
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } > 1) return false
            val change = event.changes.firstOrNull { it.id == down.id } ?: return true
            change.consume()
            if (!change.pressed) return true
            each(change.position - corner)
        }
    }

    // O rolo de notas.

    private suspend fun AwaitPointerEventScope.roll(at: Offset) {
        val tick = view.tickAt(at.x).toInt()
        val pitch = view.pitchAt(at.y)
        val hit = state.hit(at.x, pitch, (if (fine) 6.dp else 14.dp).toPx())
        when (start()) {
            // Um toque logo depois da ponta quer uma nota nova ali, e não a que acabou.
            Start.TAP -> tap(hit?.takeIf { it.inside }, tick, pitch)
            Start.DRAG -> {
                view.following = false
                if (hit == null) draw(tick, pitch) else if (hit.edge) stretch(hit.note, at) else move(hit.note, at)
            }
            Start.HOLD -> area(hit, tick, pitch)
            Start.SECOND -> pinch()
            Start.LOST -> Unit
        }
    }

    private fun tap(hit: Hit?, tick: Int, pitch: Int) {
        val chosen = state.chosen
        view.following = false
        when {
            // Tocar fora de um grupo só o solta: uma nota a mais ali seria surpresa.
            hit == null && chosen.size > 1 -> state.clearSelection()
            hit == null -> {
                state.addNote(state.bars.floor(tick, state.grid), pitch)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            chosen.singleOrNull() == hit.note -> {
                state.erase(hit.note)
                haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
            }
            else -> {
                state.select(listOf(hit.note))
                state.preview(hit.note.pitch, hit.note.velocity)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
    }

    private suspend fun AwaitPointerEventScope.draw(tick: Int, pitch: Int) {
        val start = state.bars.floor(tick, state.grid)
        dragging { at ->
            val reached = view.tickAt(at.x).toInt()
            val here = view.pitchAt(at.y)
            state.touched = Touched(here, EditorState.VELOCITY)
            // Só estica quando o dedo anda de lado; subindo ou descendo, escolhe a altura.
            state.drawNote(start, state.bars.snap(reached, state.grid).takeIf { abs(reached - tick) * view.scale > MEANT.toPx() }, here)
        }
    }

    private suspend fun AwaitPointerEventScope.move(note: Note, from: Offset) {
        if (note !in state.chosen) state.select(listOf(note))
        var pitch = note.pitch
        dragging { at ->
            val raw = note.start + ((at.x - from.x) / view.scale).roundToInt()
            // Quem só muda a altura não quer que a nota escorregue no tempo.
            val ticks = if (abs(at.x - from.x) < MEANT.toPx()) 0 else state.bars.snap(raw.coerceAtLeast(0), state.grid) - note.start
            val here = view.pitchAt(at.y).let { if (abs(at.y - from.y) < MEANT.toPx() / 2) note.pitch else it }
            state.move(ticks, here - note.pitch)
            state.touched = Touched(here, note.velocity)
            if (here != pitch) {
                pitch = here
                state.preview(here, note.velocity)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
    }

    private suspend fun AwaitPointerEventScope.stretch(note: Note, from: Offset) {
        if (note !in state.chosen) state.select(listOf(note))
        var end = note.end
        dragging { at ->
            val raw = note.end + ((at.x - from.x) / view.scale).roundToInt()
            val here = state.bars.snap(raw, state.grid).coerceAtLeast(note.start + minOf(state.grid.ticks, note.length))
            state.stretch(here - note.end)
            state.touched = Touched(note.pitch, note.velocity)
            if (here != end) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            end = here
        }
    }

    private suspend fun AwaitPointerEventScope.area(hit: Hit?, tick: Int, pitch: Int) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        view.following = false
        var moved = false
        val finished = track { at ->
            val here = view.tickAt(at.x).toInt()
            val high = view.pitchAt(at.y)
            moved = moved || abs(here - tick) * view.scale > MEANT.toPx() || high != pitch
            if (!moved) return@track
            val area = Area(minOf(tick, here), maxOf(tick, here), minOf(pitch, high), maxOf(pitch, high))
            if (area != view.area) {
                view.area = area
                state.selectArea(area)
            }
        }
        view.area = null
        if (!moved && hit != null) state.select(listOf(hit.note))
        if (!finished) pinch()
    }

    private suspend fun AwaitPointerEventScope.erase(at: Offset) {
        dragging(first = at) { here ->
            if (view.steps) {
                stepAt(here)?.let { if (state.step(it.drum, it.bar, it.column) > 0) state.setStep(it.drum, it.bar, it.column, 0) }
            } else {
                state.hit(here.x, view.pitchAt(here.y), 0f)?.let {
                    state.erase(it.note)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }
    }

    /** Um arrasto inteiro, que vira um passo só de desfazer. Se outro dedo encostar, nada aconteceu. */
    private suspend fun AwaitPointerEventScope.dragging(first: Offset? = null, each: (Offset) -> Unit) {
        state.startDrag()
        var finished = false
        try {
            first?.let(each)
            finished = track(each)
        } finally {
            // Gesto que o sistema tomou no meio também não pode deixar meia mudança.
            if (finished) state.endDrag() else state.cancelDrag()
        }
        if (!finished) pinch()
    }

    // A bateria em passos.

    private class Step(val drum: Drum, val bar: Int, val column: Int)

    private fun stepAt(at: Offset): Step? {
        val drum = state.rows().getOrNull(view.stepRowAt(at.y)) ?: return null
        val from = state.steps.at(drum, view.tickAt(at.x).toInt())
        val bar = state.bars.index(from)
        return Step(drum, bar, (from - state.bars.starts[bar]).coerceAtLeast(0) / state.grid.ticks)
    }

    private suspend fun AwaitPointerEventScope.steps(at: Offset) {
        val step = stepAt(at)
        val before = step?.let { state.step(it.drum, it.bar, it.column) } ?: 0
        val began = start()
        if (began == Start.SECOND) return pinch()
        if (step == null || began == Start.LOST) return
        view.following = view.following && began == Start.TAP
        when (began) {
            Start.TAP -> put(step, if (before > 0) 0 else EditorState.VELOCITY)
            Start.HOLD -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                force(step, before)
            }
            else -> (last - down.position).let { if (abs(it.y) > abs(it.x)) force(step, before) else paint(step, before) }
        }
    }

    private fun put(step: Step, velocity: Int) {
        state.setStep(step.drum, step.bar, step.column, velocity)
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        if (velocity > 0) state.preview(step.drum.midi, velocity)
    }

    /** O primeiro passo decide: se estava vazio, o dedo põe batidas; se estava cheio, tira. Sempre na mesma peça. */
    private suspend fun AwaitPointerEventScope.paint(first: Step, before: Int) {
        val velocity = if (before > 0) 0 else EditorState.VELOCITY
        val done = HashSet<Pair<Int, Int>>()
        dragging(first = down.position - corner) { at ->
            val here = stepAt(at.copy(y = (down.position - corner).y)) ?: return@dragging
            if (done.add(here.bar to here.column)) put(Step(first.drum, here.bar, here.column), velocity)
        }
    }

    /** Subir o dedo deixa a batida mais forte; descer, mais fraca. */
    private suspend fun AwaitPointerEventScope.force(step: Step, before: Int) {
        val from = if (before > 0) before else EditorState.VELOCITY
        var heard = 0
        dragging { at ->
            val lift = ((down.position - corner).y - at.y) / RANGE.toPx()
            val velocity = (from + lift * 127).roundToInt().coerceIn(8, 127)
            state.setStep(step.drum, step.bar, step.column, velocity)
            state.touched = Touched(step.drum.midi, velocity)
            // Um toque a cada degrau, para o ouvido comparar sem virar uma rajada.
            if (velocity / 16 != heard / 16) {
                heard = velocity
                state.preview(step.drum.midi, velocity)
                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
    }

    // Andar e aproximar.

    private suspend fun AwaitPointerEventScope.keys(at: Offset) {
        val pitch = if (view.steps) state.rows().getOrNull(view.stepRowAt(at.y))?.midi else view.pitchAt(at.y)
        pitch?.let {
            state.touched = Touched(it, EditorState.VELOCITY)
            state.preview(it, EditorState.VELOCITY)
        }
        slideOr(moves = { view.pan(0f, it.y) }) {}
    }

    /** Um dedo que anda leva a placa com ele; um que só toca faz [tap]. */
    private suspend fun AwaitPointerEventScope.slideOr(moves: (Offset) -> Unit, tap: () -> Unit) {
        when (start(hold = false)) {
            Start.TAP -> tap()
            Start.DRAG -> {
                view.following = false
                val tracker = VelocityTracker()
                var before = down.position - corner
                val alone = track { at ->
                    tracker.addPosition(currentEvent.changes.first().uptimeMillis, at)
                    moves(at - before)
                    before = at
                }
                if (!alone) return pinch()
                val speed = tracker.calculateVelocity()
                // A placa só segue para o lado em que este dedo a leva.
                val vertical = (down.position - corner).let { it.x < 0 && it.y >= 0 }
                view.fling(scope, if (vertical) 0f else speed.x, if (vertical) speed.y else 0f)
            }
            Start.SECOND -> pinch()
            else -> Unit
        }
    }

    private suspend fun AwaitPointerEventScope.pinch() {
        view.following = false
        val tracker = VelocityTracker()
        var before = pair(currentEvent) ?: return
        // Dedos quase alinhados em uma direção não aproximam nela: o menor tremor viraria um salto.
        val apart = 44.dp.toPx()
        val wide = abs(before.first.x - before.second.x) > apart
        val tall = abs(before.first.y - before.second.y) > apart
        while (true) {
            val event = awaitPointerEvent()
            event.changes.forEach { it.consume() }
            val now = pair(event)
            if (now == null) {
                if (event.changes.none { it.pressed }) break
                before = pair(event) ?: before
                // Um dedo saiu antes do outro: a placa espera os dois.
                continue
            }
            val middle = (now.first + now.second) / 2f
            val was = (before.first + before.second) / 2f
            view.pan(middle.x - was.x, middle.y - was.y)
            if (wide) view.zoomTime(ratio(now.first.x - now.second.x, before.first.x - before.second.x), middle.x)
            if (tall) view.zoomPitch(ratio(now.first.y - now.second.y, before.first.y - before.second.y), middle.y)
            tracker.addPosition(event.changes.first().uptimeMillis, middle)
            before = now
        }
        val speed = tracker.calculateVelocity()
        view.fling(scope, speed.x, speed.y)
    }

    private fun ratio(now: Float, before: Float): Float = (abs(now).coerceAtLeast(24f) / abs(before).coerceAtLeast(24f)).coerceIn(0.5f, 2f)

    private fun pair(event: PointerEvent): Pair<Offset, Offset>? {
        val pressed = event.changes.filter { it.pressed }
        return if (pressed.size < 2) null else pressed[0].position - corner to pressed[1].position - corner
    }

    private companion object {
        /** Quanto o dedo precisa andar em uma direção para ela contar. */
        val MEANT = 9.dp

        /** O caminho do dedo da batida mais fraca à mais forte. */
        val RANGE = 150.dp
    }
}

/** A nota da faixa sob o dedo. A ponta dela vale até [reach] pixels depois do fim, porque em nota curta não sobra lugar dentro. */
internal fun EditorState.hit(x: Float, pitch: Int, reach: Float): Hit? {
    val marks = marks(track)
    val tick = view.tickAt(x)
    var inside: Note? = null
    var edge: Note? = null
    marks.between(tick - reach / view.scale, tick + 1) { i ->
        if (marks.pitch[i] != pitch) return@between
        // Bloco fininho também se deixa pegar: ele nunca é desenhado com menos que isto.
        val end = maxOf(view.x(marks.end[i]), view.x(marks.start[i]) + reach * 0.5f)
        val wide = end - view.x(marks.start[i])
        if (x < end) inside = marks.notes[i]
        // Dentro, a ponta toma no máximo um terço do bloco: o resto é para arrastar.
        if (reach > 0 && x >= end - minOf(reach, wide / 3) && x <= end + reach) edge = marks.notes[i]
    }
    val body = inside
    val tip = edge
    return when {
        body != null -> Hit(body, edge = body == tip, inside = true)
        // Fora do bloco, só a nota que já está escolhida estica: ao lado das outras dá para pôr uma nova.
        tip != null && tip in chosen -> Hit(tip, edge = true, inside = false)
        else -> null
    }
}
