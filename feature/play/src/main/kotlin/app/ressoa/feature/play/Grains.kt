package app.ressoa.feature.play

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Grãos soltos no ar: caem, freiam, quicam e perdem a cor. Quando não cabe mais nenhum, o novo toma o lugar de um antigo. */
internal class Grains(val capacity: Int) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val size = FloatArray(capacity)

    /** Quanto da cor da nota o grão tem: 0 é areia parada, 1 é a nota soando. */
    val heat = FloatArray(capacity)

    /** Segundos até a cor cair a um terço. */
    val cool = FloatArray(capacity)
    val life = FloatArray(capacity)

    /** Segundos antes de aparecer e de começar a perder a cor. */
    val wait = FloatArray(capacity)
    val drag = FloatArray(capacity)
    val pull = FloatArray(capacity)
    val tint = IntArray(capacity)
    var count = 0
        private set
    private var oldest = 0

    fun clear() {
        count = 0
    }

    /** [pull] é a aceleração para baixo em pixels por segundo ao quadrado; negativa, o grão boia. */
    fun add(
        x: Float, y: Float, vx: Float, vy: Float, size: Float, tint: Int, heat: Float, cool: Float, life: Float, drag: Float,
        pull: Float, wait: Float = 0f,
    ) {
        val i = if (count < capacity) count++ else { oldest = (oldest + 1) % capacity; oldest }
        this.x[i] = x
        this.y[i] = y
        this.vx[i] = vx
        this.vy[i] = vy
        this.size[i] = size
        this.tint[i] = tint
        this.heat[i] = heat
        this.cool[i] = cool
        this.life[i] = life
        this.drag[i] = drag
        this.pull[i] = pull
        this.wait[i] = wait
    }

    fun step(dt: Float) {
        var i = 0
        while (i < count) {
            life[i] -= dt
            if (life[i] <= 0f) {
                remove(i)
                continue
            }
            val hold = 1f - drag[i] * dt
            val k = if (hold > 0f) hold else 0f
            vx[i] *= k
            vy[i] = vy[i] * k + pull[i] * dt
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            if (wait[i] > 0f) wait[i] -= dt else heat[i] -= heat[i] * dt / cool[i]
            i++
        }
    }

    fun remove(i: Int) {
        val last = --count
        x[i] = x[last]
        y[i] = y[last]
        vx[i] = vx[last]
        vy[i] = vy[last]
        size[i] = size[last]
        heat[i] = heat[last]
        cool[i] = cool[last]
        life[i] = life[last]
        wait[i] = wait[last]
        drag[i] = drag[last]
        pull[i] = pull[last]
        tint[i] = tint[last]
    }

    /** [streak] é quantos segundos de caminho cada grão risca: em zero, são pontos. */
    fun draw(mesh: GrainMesh, ink: Ink, streak: Float = 0f) {
        val rest = ink.resting
        for (i in 0 until count) {
            val warm = heat[i]
            val alpha = if (life[i] < 0.4f) life[i] * 2.5f else 1f
            val color = fade(mix(rest, tint[i], warm * 1.4f), alpha)
            val r = size[i] * (0.8f + 0.35f * warm)
            val long = if (streak == 0f) 0f else r + streak * sqrt(vx[i] * vx[i] + vy[i] * vy[i])
            mesh.streak(x[i], y[i], vx[i], vy[i], long, r, color)
        }
    }
}

/**
 * O monte de areia do chão. A superfície é uma fila de alturas; os grãos ficam presos a ela em um lugar sorteado, então o monte
 * muda de forma sem que ninguém simule cada grão. Muito íngreme, ele escorrega, como areia de verdade.
 */
internal class Dune(private val dice: Dice, private val count: Int) {
    private val columns = FloatArray(COLUMNS)
    private val along = FloatArray(count) { dice.next() }

    /** Fundo do monte em 1. Há mais grãos perto da superfície. */
    private val depth = FloatArray(count) { val d = dice.next(); d * d }
    private val grain = FloatArray(count) { dice.between(0.7f, 1.3f) }
    private var width = 1f
    private var floor = 0f
    private var base = 0f
    private var restless = false

    /** [shape] dá a altura de cada ponto do chão, em pixels, para uma posição de 0 a 1. */
    fun resize(width: Float, floor: Float, base: Float, shape: (Float) -> Float) {
        this.width = width
        this.floor = floor
        this.base = base
        for (i in columns.indices) columns[i] = shape(i / (COLUMNS - 1f))
    }

    fun surface(x: Float): Float {
        val at = (x / width * (COLUMNS - 1)).coerceIn(0f, COLUMNS - 1.001f)
        val i = at.toInt()
        return floor - lerp(columns[i], columns[i + 1], at - i)
    }

    /** Um punhado que caiu, ou que saiu se [amount] for negativo, em pixels de altura. */
    fun drop(x: Float, amount: Float) {
        val i = (x / width * (COLUMNS - 1) + 0.5f).toInt()
        if (i !in 0 until COLUMNS) return
        columns[i] = max(columns[i] + amount, base * 0.3f)
        restless = true
    }

    /** Verdadeiro enquanto o monte ainda escorrega. */
    fun step(dt: Float): Boolean {
        if (!restless) return false
        val steep = width / (COLUMNS - 1) * REPOSE
        var moved = 0f
        repeat(2) {
            for (i in 0 until COLUMNS - 1) {
                val lean = columns[i] - columns[i + 1]
                if (abs(lean) <= steep) continue
                val slip = (lean - if (lean > 0) steep else -steep) * 0.25f
                columns[i] -= slip
                columns[i + 1] += slip
                moved += abs(slip)
            }
        }
        // O que passa da altura de sempre se espalha para fora da placa: depois de uma tarde de fogos, o chão não engole a tela.
        val sink = ease(dt, 12f)
        for (i in columns.indices) if (columns[i] > base * 2.2f) columns[i] -= (columns[i] - base * 2.2f) * sink
        restless = moved > 0.05f
        return restless
    }

    fun draw(mesh: GrainMesh, ink: Ink, size: Float) {
        for (i in 0 until count) {
            val x = along[i] * width
            val top = surface(x)
            val shade = 1f - 0.72f * depth[i]
            mesh.dot(x, lerp(top, floor, depth[i]), size * grain[i], fade(ink.resting, shade))
        }
    }

    private companion object {
        const val COLUMNS = 96

        /** A areia seca para em pé até uns 33 graus. */
        const val REPOSE = 0.65f
    }
}
