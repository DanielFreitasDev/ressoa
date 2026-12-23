package app.ressoa.feature.play

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import app.ressoa.visual.PlateModes
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Uma pedra de areia na silhueta de um timbre. Soando, os grãos se juntam em linhas: quanto mais agudo, mais linhas. */
internal class Stone(val shape: Shape, val midi: Int, seed: Int) {
    var x = 0f
    var y = 0f
    var radius = 1f
    var heat = 0f
    private var swell = 0f
    private var swellSpeed = 0f
    private val dice = Dice(seed)
    private val angle = FloatArray(MOST) { dice.next() * 2 * PI.toFloat() }
    private val depth = FloatArray(MOST) { sqrt(dice.next()) }
    private val lines = 2f + (midi - 48) / 7f

    /** Acende e dá um pulo no lugar. */
    fun ring() {
        heat = 1f
        swellSpeed += 2.6f
    }

    /** [glow] é o calor que ela não perde: uma pedra que espera resposta fica acesa. */
    fun step(dt: Float, glow: Float = 0f): Boolean {
        heat = max(heat * exp(-dt / 0.42f), glow)
        swellSpeed += (-swell * 240f - swellSpeed * 9f) * dt
        swell += swellSpeed * dt
        return heat > glow + 0.01f || abs(swell) > 0.002f || abs(swellSpeed) > 0.03f
    }

    fun holds(px: Float, py: Float, slack: Float = 1.12f) = hypot(px - x, py - y) < radius * shape.fit * slack

    fun draw(mesh: GrainMesh, ink: Ink, speck: Float, dp: Float, quality: Float, most: Int = MOST) {
        val color = mix(ink.resting, ink.note(midi), heat * 1.6f)
        val r = radius * shape.fit * (1 + swell)
        val silhouette = shape.silhouette
        val gather = smooth(0f, 0.5f, heat) / (2 * PI.toFloat() * lines) * 0.9f
        val inside = min(min(MOST, most), (radius * radius / (dp * dp) * 0.26f * quality).toInt())
        for (i in 0 until inside) {
            var d = depth[i]
            d += gather * sin(d * 2 * PI.toFloat() * lines)
            val reach = r * d * 0.95f * silhouette.at(angle[i])
            mesh.dot(
                x + cos(angle[i]) * reach, y + sin(angle[i]) * reach, speck * (0.8f + 0.5f * hash(i)), fade(color, 0.6f + 0.4f * heat),
            )
        }
        val rim = (radius * 6.6f / dp * quality).toInt()
        for (i in 0 until rim) {
            val a = (i + hash(i)) / rim * 2 * PI.toFloat()
            val reach = r * silhouette.at(a) * (1 + (hash(i + 7) - 0.5f) * 0.03f)
            mesh.dot(
                x + cos(a) * reach, y + sin(a) * reach, speck * (0.95f + 0.35f * hash(i + 3)), mix(ink.grain, ink.note(midi), heat * 1.6f),
            )
        }
    }

    private companion object {
        const val MOST = 2_600
    }
}

/** A areia da placa inteira, atrás dos jogos. Acertar faz a placa vibrar e desenhar uma figura de Chladni na cor da nota. */
internal class PlateSand(private val dice: Dice, count: Int) {
    private val u = FloatArray(count) { dice.next() }
    private val v = FloatArray(count) { dice.next() }
    private val field = NodalField(COLUMNS, ROWS)
    private var tint = 0
    private var heat = 0f
    private var force = 0f

    fun celebrate(tint: Int, figure: Int, aspect: Float) {
        this.tint = tint
        heat = 1f
        force = 1f
        val (a, b, sign) = FIGURES[figure % FIGURES.size]
        field.shape { x, y -> PlateModes.mode(a, b, sign, (x * 2 - 1).toDouble(), ((y * 2 - 1) * aspect).toDouble()).toFloat() }
    }

    fun step(dt: Float, aspect: Float): Boolean {
        heat *= exp(-dt / 1.3f)
        force *= exp(-dt / 0.7f)
        if (force < 0.02f) return heat > 0.01f
        val run = force * dt
        for (i in u.indices) {
            val here = field.at(u[i], v[i])
            val gx = field.at(u[i] + 0.02f, v[i]) - field.at(u[i] - 0.02f, v[i])
            val gy = field.at(u[i], v[i] + 0.02f / aspect) - field.at(u[i], v[i] - 0.02f / aspect)
            val push = run * 5f * here
            val kick = (0.007f + 0.08f * here) * sqrt(run)
            u[i] = bounce(u[i] - gx * push + dice.signed() * kick)
            v[i] = bounce(v[i] + (-gy * push + dice.signed() * kick) / aspect)
        }
        return true
    }

    private fun bounce(t: Float) = if (t < 0f) -t else if (t > 1f) 2 - t else t

    inline fun draw(
        mesh: GrainMesh, ink: Ink, width: Float, height: Float, size: Float, limit: Int, clear: Float, covered: (Float, Float) -> Boolean,
    ) {
        for (i in 0 until min(limit, u.size)) {
            val x = u[i] * width
            val y = v[i] * height
            // Atrás do arco de figuras a areia rareia até sumir, para não disputar com elas.
            if (y > clear * (0.7f + 0.4f * hash(i + 17)) && !covered(x, y)) mesh.dot(x, y, size * (0.75f + 0.5f * hash(i)), tone(ink))
        }
    }

    fun tone(ink: Ink) = fade(mix(ink.resting, tint, heat * 1.5f), 0.5f + 0.5f * smooth(0f, 0.4f, heat))

    private companion object {
        const val COLUMNS = 64
        const val ROWS = 96
        val FIGURES = listOf(
            Triple(2f, 3f, -1f), Triple(1f, 4f, 1f), Triple(3f, 4f, -1f), Triple(2f, 5f, 1f), Triple(3f, 5f, -1f), Triple(1f, 6f, 1f),
            Triple(4f, 5f, 1f),
        )
    }
}

/** A mão que mostra o gesto: chega, encosta, e o toque abre um anel. */
internal class Hand {
    private var x = 0f
    private var y = 0f
    private var age = GONE

    fun show(x: Float, y: Float) {
        this.x = x
        this.y = y
        age = 0f
    }

    fun hide() {
        if (age < LEAVE) age = LEAVE
    }

    fun step(dt: Float): Boolean {
        if (age >= GONE) return false
        age += dt
        return true
    }

    fun draw(scope: DrawScope, ink: Ink, dp: Float) = with(scope) {
        if (age >= GONE) return@with
        val seen = smooth(0f, 0.25f, age) * (1 - smooth(LEAVE, GONE, age))
        val far = (1 - smooth(0f, TOUCH, age)) + smooth(TOUCH + 0.35f, GONE, age) * 0.6f
        val press = smooth(TOUCH - 0.12f, TOUCH, age) * (1 - smooth(TOUCH + 0.2f, TOUCH + 0.4f, age))
        val ring = (age - TOUCH) / 0.6f
        val line = Color(ink.grain)
        if (ring in 0f..1f) drawCircle(line, (8 + 34 * ring) * dp, Offset(x, y), alpha = (1 - ring) * seen, style = Stroke(2.5f * dp))
        val scale = 3.3f * dp * (1 - 0.07f * press)
        withTransform({
            translate(x + far * 46 * dp, y + far * 70 * dp)
            scale(scale, scale, Offset.Zero)
            translate(-10.8f, -3.2f)
        }) {
            drawPath(shape, Color(ink.plate), alpha = seen)
            drawPath(shape, line, alpha = seen, style = Stroke(0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    private companion object {
        const val TOUCH = 0.7f
        const val LEAVE = 1.4f
        const val GONE = 1.8f

        val shape: Path = PathParser().parsePathString(
            "M9.2 13.2V4.7a1.6 1.6 0 0 1 3.2 0V10a1.5 1.5 0 0 1 2.7 .3a1.5 1.5 0 0 1 2.6 .6" +
                "a1.4 1.4 0 0 1 2.3 1.2V16a5.6 5.6 0 0 1 -5.6 5.6" +
                "h-1.6a5.4 5.4 0 0 1 -4.2 -2L4.7 15.2a1.5 1.5 0 0 1 2.2 -2Z",
        ).toPath()
    }
}

/**
 * O que os três jogos têm em comum: uma fila de coisas marcadas para acontecer, a festa da placa e a mão que ensina. Não há placar
 * nem castigo; [wins] só decide quando ficar um pouco mais difícil.
 */
internal abstract class Game(sound: KidSound, seed: Int, voices: VoiceSet = Voices.games) : World(sound, voices, seed) {
    private class Cue(var wait: Float, val run: () -> Unit)

    var wins = 0
        private set

    /** O jogo espera a criança. */
    var waiting = false
        protected set
    protected val hand = Hand()
    protected val grains = Grains(1_600)
    private val sand = PlateSand(dice, SAND)
    private val cues = ArrayList<Cue>()
    private var idle = 0f
    private var hints = 0
    private val aspect get() = height / width

    protected fun after(seconds: Float, run: () -> Unit) {
        cues += Cue(seconds, run)
    }

    override fun greet() {
        wins = 0
        hints = 0
        idle = 0f
        round()
    }

    /** Começa uma rodada nova. */
    protected abstract fun round()

    /** Repete o som da vez e mostra onde tocar. */
    protected abstract fun hint()

    /** Move o que é só deste jogo. */
    protected abstract fun play(dt: Float): Boolean
    protected abstract fun covers(x: Float, y: Float): Boolean

    /** A vez da criança. Na primeira rodada a mão mostra o gesto na hora. */
    protected fun yourTurn() {
        waiting = true
        idle = if (wins == 0 && hints == 0) HINT_AFTER - 0.5f else 0f
    }

    protected fun forgetCues() = cues.clear()

    protected fun touched() {
        idle = 0f
        hints = hints.coerceAtMost(1)
        hand.hide()
    }

    protected fun win(midi: Int) {
        waiting = false
        wins++
        sand.celebrate(ink.note(midi), wins - 1, aspect)
        // Três notas que sobem, sempre da escala.
        val ladder = voices.scale.notesBetween(64, 88)
        val from = ladder.indexOfFirst { it > midi }.coerceIn(0, ladder.size - 4)
        for (k in 0 until 3) after(0.34f + 0.13f * k) { sound.strike(CHIME, ladder[from + k], 0.6f) }
        after(PARTY) { round() }
    }

    /** Grãos que saltam de onde o som nasceu. */
    protected fun burst(x: Float, y: Float, radius: Float, midi: Int, count: Int) = repeat(some(count)) {
        val a = dice.next() * 2 * PI.toFloat()
        val push = dice.between(60f, 260f) * dp
        grains.add(
            x + cos(a) * radius, y + sin(a) * radius, cos(a) * push, sin(a) * push - 60 * dp, speck * dice.between(0.9f, 1.7f),
            ink.note(midi),
            1f, 0.45f, dice.between(0.8f, 1.8f), 2.4f, 300 * dp, wait = 0.15f,
        )
    }

    override fun step(dt: Float): Boolean {
        var i = 0
        while (i < cues.size) {
            cues[i].wait -= dt
            if (cues[i].wait <= 0f) cues.removeAt(i).run() else i++
        }
        if (waiting && hints < MOST_HINTS) {
            idle += dt
            if (idle > HINT_AFTER) {
                idle = 0f
                hints++
                hint()
            }
        }
        var busy = play(dt)
        if (hand.step(dt)) busy = true
        if (sand.step(dt, aspect)) busy = true
        grains.step(dt)
        // Depois de lembrar algumas vezes, o jogo descansa até alguém tocar: a tela parada não gasta bateria.
        return busy || cues.isNotEmpty() || grains.count > 0 || waiting && hints < MOST_HINTS
    }

    override fun fill(mesh: GrainMesh) {
        sand.draw(mesh, ink, width, height, speck, some(SAND), ceiling) { x, y -> covers(x, y) }
        pieces(mesh)
        grains.draw(mesh, ink, streak = 0.012f)
    }

    protected abstract fun pieces(mesh: GrainMesh)

    override fun front(scope: DrawScope) = hand.draw(scope, ink, dp)

    /**
     * Arruma [count] peças em zigue-zague ao longo do lado maior da área, com o maior raio que cabe até [most]. Devolve centro e raio
     * de cada uma.
     */
    protected fun zigzag(count: Int, left: Float, top: Float, right: Float, bottom: Float, most: Float): FloatArray {
        val tall = bottom - top > right - left
        val long = if (tall) bottom - top else right - left
        val short = if (tall) right - left else bottom - top
        var r = min(most, short / 2)
        // Diminui até nenhuma encostar na vizinha nem na seguinte do mesmo lado.
        while (r > 1f) {
            val pitch = (long - 2 * r) / (count - 1)
            if (hypot(pitch, sway(r, short)) >= r * GAP && pitch * 2 >= r * GAP) break
            r *= 0.98f
        }
        val pitch = min((long - 2 * r) / (count - 1), r * 2.7f)
        val start = (long - pitch * (count - 1)) / 2
        val out = FloatArray(count * 3)
        for (i in 0 until count) {
            val along = start + pitch * i
            val across = short / 2 + sway(r, short) * if (i % 2 == 0) -0.5f else 0.5f
            out[i * 3] = left + if (tall) across else along
            out[i * 3 + 1] = top + if (tall) along else across
            out[i * 3 + 2] = r
        }
        return out
    }

    private fun sway(r: Float, short: Float) = min(short - 2 * r, r * 1.7f)

    protected companion object {
        const val CHIME = 4
        const val PARTY = 2f

        /** Distância entre dois centros, em raios. */
        private const val GAP = 2.12f
        private const val SAND = 4_600
        private const val HINT_AFTER = 6f
        private const val MOST_HINTS = 4

        fun voiceOf(shape: Shape) = min(shape.ordinal, CHIME)
    }
}
