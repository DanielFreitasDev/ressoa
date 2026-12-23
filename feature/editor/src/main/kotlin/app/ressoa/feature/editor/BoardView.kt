package app.ressoa.feature.editor

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** O retângulo da seleção, em tiques e alturas. */
internal data class Area(val fromTick: Int, val toTick: Int, val low: Int, val high: Int)

/**
 * Que pedaço da música está à vista e em que tamanho. O rolo e os passos dividem o lugar no tempo, e cada um guarda o seu tamanho.
 *
 * Tudo em pixels, a partir do canto das notas: a régua e as teclas ficam fora.
 */
@Stable
internal class BoardView {
    /** Tique na borda esquerda. */
    var left by mutableDoubleStateOf(0.0)
        private set

    /** Altura da nota na borda de cima, com fração. */
    var top by mutableFloatStateOf(PITCHES - 40f)
        private set

    /** Quanto a lista de peças da bateria já rolou. */
    var down by mutableFloatStateOf(0f)
        private set

    var width by mutableFloatStateOf(0f)
        private set
    var height by mutableFloatStateOf(0f)
        private set

    /** Altura de um semitom. */
    var row by mutableFloatStateOf(0f)
        private set

    /** A altura de semitom que a pessoa escolheu. Em uma placa baixa a de verdade é menor, e volta a esta quando houver lugar. */
    private var wanted = 0f
    private var rollScale by mutableFloatStateOf(0f)
    private var stepScale by mutableFloatStateOf(0f)

    /** A faixa à vista é de bateria. */
    var steps by mutableStateOf(false)
    var stepRow by mutableFloatStateOf(1f)
        private set
    private var stepRows = 0

    var area by mutableStateOf<Area?>(null)

    /** A placa anda junto com o som. Mexer nela com o dedo a prende. */
    var following by mutableStateOf(true)

    private var unit = 1f
    private var end = 0
    private var aim: IntRange? = null
    private var first: Int? = null
    private var fling: Job? = null

    /** Pixels por tique. */
    val scale: Float get() = if (steps) stepScale else rollScale

    val right: Double get() = tickAt(width)
    val low: Int get() = ceil(top - height / row).toInt()

    fun x(tick: Int): Float = ((tick - left) * scale).toFloat()
    fun y(pitch: Int): Float = (top - pitch) * row
    fun tickAt(x: Float): Double = left + x / scale
    fun pitchAt(y: Float): Int = ceil(top - y / row).toInt().coerceIn(0, 127)
    fun stepRowAt(y: Float): Int = floor((y + down) / stepRow).toInt()

    /** A tela mudou de tamanho. Na primeira vez, [unit] (um dp) e os tiques de um compasso decidem o tamanho das notas e dos passos. */
    fun resize(width: Float, height: Float, unit: Float, bar: Int) {
        val fresh = rollScale == 0f
        if (width == this.width && height == this.height && !fresh) return
        // O que estava no meio continua no meio: girar o celular ou dividir a tela não pode levar as notas embora.
        val middle = if (this.height > 0f) top - this.height / row / 2 else null
        this.unit = unit
        this.width = width
        this.height = height
        if (fresh) {
            wanted = ROW * unit
            rollScale = 0.13f * unit
            // Um compasso inteiro na tela, sem passos maiores que o dedo.
            stepScale = minOf(width / bar, 46 * unit / Grid.SIXTEENTH.ticks)
        }
        fitRow()
        if (middle != null) top = middle + height / row / 2
        aim?.let(::center)
        clamp()
    }

    /** Sempre há [LEAST_ROWS] linhas à vista, por mais baixa que a placa seja. */
    private fun fitRow() {
        row = minOf(wanted, maxOf(height / LEAST_ROWS, 7 * unit))
    }

    /** Outra música: do começo, no tamanho de sempre. */
    fun reset() {
        rollScale = 0f
        left = 0.0
        down = 0f
        following = true
        width = 0f
        height = 0f
    }

    /** Até onde dá para rolar, e as fileiras da bateria. */
    fun bound(end: Int, stepRows: Int) {
        this.end = end
        this.stepRows = stepRows
        if (stepRows > 0) {
            val before = stepRow
            // Em uma placa baixa, as fileiras encolhem até ainda caberem umas quatro.
            val least = minOf(54 * unit, maxOf(height / 4, 22 * unit))
            stepRow = (height / stepRows).coerceIn(least, 88 * unit)
            down *= stepRow / before
        }
        clamp()
        if (width > 0f) first?.let {
            first = null
            reveal(it)
        }
    }

    /** Deixa as alturas [pitches] no meio. */
    fun center(pitches: IntRange) {
        aim = pitches.takeIf { height == 0f }
        if (height == 0f) return
        top = (pitches.first + pitches.last - 1) / 2f + height / row / 2
        clamp()
    }

    fun sees(pitches: IntRange): Boolean = height > 0 && pitches.last <= top && pitches.first >= low

    /** Traz [tick] para a vista, um pouco depois da borda. */
    fun reveal(tick: Int) {
        if (width > 0 && (tick < left || tick > right - width / scale * 0.1)) moveTo(tick - width / scale * 0.2)
    }

    /** O mesmo, ao abrir a música: se a placa ainda não tem tamanho, espera por ele. */
    fun revealFirst(tick: Int) {
        if (width > 0f) reveal(tick) else first = tick
    }

    /** Traz a fileira [index] da bateria inteira para a vista. */
    fun revealStepRow(index: Int) {
        down = down.coerceIn(minOf((index + 1) * stepRow - height, index * stepRow), index * stepRow)
        clamp()
    }

    fun moveTo(left: Double) {
        this.left = left
        clamp()
    }

    fun pan(dx: Float, dy: Float) {
        left -= dx / scale
        if (steps) down -= dy else top += dy / row
        clamp()
    }

    /** Aproxima no tempo, com o tique sob [x] parado no lugar. */
    fun zoomTime(by: Float, x: Float) {
        val held = tickAt(x)
        val next = (scale * by).coerceIn(0.012f * unit, 0.9f * unit)
        if (steps) stepScale = next else rollScale = next
        left = held - x / next
        clamp()
    }

    /** Aproxima na altura, com a nota sob [y] parada no lugar. As peças da bateria não mudam de tamanho. */
    fun zoomPitch(by: Float, y: Float) {
        if (steps) return
        val held = top - y / row
        wanted = (row * by).coerceIn(7 * unit, 44 * unit)
        fitRow()
        top = held + y / row
        clamp()
    }

    /** Segue rolando depois que os dedos saem, cada vez mais devagar. Velocidades em pixels por segundo. */
    fun fling(scope: CoroutineScope, vx: Float, vy: Float) {
        halt()
        fling = scope.launch {
            launch { glide(vx) { pan(it, 0f) } }
            launch { glide(vy) { pan(0f, it) } }
        }
    }

    private suspend fun glide(speed: Float, move: (Float) -> Unit) {
        if (abs(speed) < 60 * unit) return
        var last = 0f
        AnimationState(0f, speed).animateDecay(exponentialDecay(1.6f)) {
            move(value - last)
            last = value
        }
    }

    fun halt() {
        fling?.cancel()
    }

    private fun clamp() {
        if (width == 0f) return
        left = left.coerceIn(0.0, (end - width / scale).toDouble().coerceAtLeast(0.0))
        top = top.coerceIn(minOf(height / row - 1, PITCHES), PITCHES)
        down = down.coerceIn(0f, (stepRows * stepRow - height).coerceAtLeast(0f))
    }

    companion object {
        /** Altura de um semitom ao abrir, em dp. */
        const val ROW = 18

        /** A nota mais aguda, na borda de cima. */
        const val PITCHES = 127f
        const val LEAST_ROWS = 6
    }
}
