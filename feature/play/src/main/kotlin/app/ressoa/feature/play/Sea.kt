package app.ressoa.feature.play

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin

/**
 * Fundo do mar. O dedo chama um bicho feito de grãos: perto da superfície, um cardume miúdo e agudo; mais fundo, peixe,
 * água-viva e baleia, cada vez maiores e mais graves. Enquanto o dedo segura, o bicho o segue; solto, nada embora no eco.
 */
internal class Sea(sound: KidSound) : World(sound, Voices.sea, seed = 77) {
    private enum class Kind { SHOAL, FISH, JELLY, WHALE }

    private inner class Creature {
        var kind = Kind.FISH
        var figure = fish
        var finger = -1
        var alive = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var scale = 1f

        /** Para que lado olha: vira de um lado para o outro passando pelo meio, como uma folha. */
        var side = 1f
        var facing = 1f
        var phase = 0f
        var age = 0f
        var heat = 0f
        var midi = 60
        var note = 0
        val px = FloatArray(MOST)
        val py = FloatArray(MOST)

        fun appear() {
            for (i in 0 until figure.count) {
                val a = hash(i) * 2 * PI.toFloat()
                val r = scale * (0.6f + 1.3f * hash(i + 999))
                px[i] = x + cos(a) * r
                py[i] = y + sin(a) * r
            }
        }

        fun follow(dt: Float) {
            val gather = smooth(0f, 0.35f, age)
            val tilt = if (kind == Kind.JELLY) 0f else (vy / (220 * dp)).coerceIn(-0.5f, 0.5f) * sign(side)
            val beat = sin(phase)
            for (i in 0 until figure.count) {
                var u = figure.x[i]
                var v = figure.y[i]
                when (kind) {
                    Kind.JELLY -> if (figure.part[i] == 0) {
                        u *= 1 + 0.10f * beat
                        v *= 1 - 0.10f * beat
                    } else {
                        u = u * (1 + 0.10f * beat) + sin(phase * 0.8f - v * 3.4f + figure.part[i]) * 0.13f * v
                        v += 0.06f * beat
                    }
                    Kind.SHOAL -> {
                        val own = figure.part[i] * 1.7f
                        v += sin(phase * 0.5f + own) * 0.18f
                        u += cos(phase * 0.4f + own) * 0.12f
                    }
                    else -> {
                        // O corpo ondula da cabeça para a cauda, cada vez mais largo.
                        val back = (1 - u) * 0.5f
                        v += sin(phase + u * 2.4f) * 0.17f * back * back
                    }
                }
                val tx = x + (u * side - v * tilt) * scale
                val ty = y + (v + u * side * tilt) * scale
                val k = (dt / (0.02f + 0.05f * hash(i))).coerceAtMost(1f) * (0.12f + 0.88f * gather)
                px[i] += (tx - px[i]) * k
                py[i] += (ty - py[i]) * k
            }
        }
    }

    private val notes = voices.scale.notesBetween(41, 81)
    private val fish = figure(3, step = 0.026f, spread = 0.012f) {
        bend(1f, 0.02f, 0.70f, -0.50f, -0.10f, -0.56f, -0.58f, -0.08f)
        bend(1f, 0.02f, 0.70f, 0.46f, -0.10f, 0.52f, -0.58f, 0.08f)
        bend(-0.58f, -0.08f, -0.78f, -0.18f, -0.92f, -0.40f, -1.12f, -0.46f)
        bend(-1.12f, -0.46f, -0.94f, -0.18f, -0.94f, 0.18f, -1.12f, 0.46f)
        bend(-0.58f, 0.08f, -0.78f, 0.18f, -0.92f, 0.40f, -1.12f, 0.46f)
        bend(0.30f, -0.42f, 0.10f, -0.74f, -0.26f, -0.70f, -0.36f, -0.30f)
        arc(0.28f, 0.02f, 0.16f, 0.34f, -78f, 78f)
        weight = 0.75f
        arc(-0.02f, 0.02f, 0.13f, 0.28f, -75f, 75f)
        arc(-0.28f, 0.01f, 0.09f, 0.20f, -75f, 75f)
        weight = 0.5f
        fill(0.1f, 0.0f, 0.66f, 0.34f, 0.22f)
        weight = 1f
        fill(0.66f, -0.09f, 0.055f, 0.055f, 5f)
    }
    private val fry = figure(4, step = 0.055f, spread = 0.02f) {
        val places = listOf(
            0.7f to -0.2f, 0.05f to -0.72f, -0.05f to 0.15f, 0.42f to 0.62f, -0.75f to -0.32f, -0.55f to 0.72f, -1.25f to 0.2f,
        )
        places.forEachIndexed { i, (cx, cy) ->
            part = i
            weight = 1f
            bend(cx + 0.3f, cy, cx + 0.1f, cy - 0.17f, cx - 0.1f, cy - 0.12f, cx - 0.2f, cy)
            bend(cx + 0.3f, cy, cx + 0.1f, cy + 0.17f, cx - 0.1f, cy + 0.12f, cx - 0.2f, cy)
            line(cx - 0.2f, cy, cx - 0.36f, cy - 0.13f)
            line(cx - 0.2f, cy, cx - 0.36f, cy + 0.13f)
            line(cx - 0.36f, cy - 0.13f, cx - 0.36f, cy + 0.13f)
            fill(cx + 0.05f, cy, 0.17f, 0.07f, 0.5f)
        }
    }
    private val jelly = figure(5, step = 0.026f, spread = 0.011f) {
        arc(0f, 0f, 0.74f, 0.82f, 180f, 360f)
        // A barra do sino, em ondinhas.
        for (i in 0 until 5) arc(-0.592f + 0.296f * i, 0f, 0.148f, 0.10f, 0f, 180f)
        weight = 0.6f
        arc(0f, -0.06f, 0.50f, 0.56f, 190f, 350f)
        arc(0f, -0.06f, 0.24f, 0.60f, 195f, 345f)
        fill(0f, -0.36f, 0.56f, 0.32f, 0.20f)
        for (i in 0 until 7) {
            part = i + 1
            weight = 0.95f - 0.1f * (i % 3)
            val at = -0.54f + 0.18f * i
            val long = 1.15f + 0.4f * (i % 2)
            curve { t -> at * (1 - 0.25f * t) to 0.08f + long * t }
        }
    }
    private val whale = figure(6, step = 0.0165f, spread = 0.007f) {
        bend(1f, 0.02f, 0.92f, -0.42f, 0.10f, -0.54f, -0.78f, -0.07f)
        bend(1f, 0.02f, 0.96f, 0.30f, 0.30f, 0.44f, -0.78f, 0.05f)
        bend(-0.78f, -0.07f, -0.92f, -0.10f, -1.02f, -0.30f, -1.24f, -0.31f)
        bend(-1.24f, -0.31f, -1.08f, -0.10f, -1.08f, 0.02f, -1.18f, 0.23f)
        bend(-0.78f, 0.05f, -0.92f, 0.04f, -1.02f, 0.18f, -1.18f, 0.23f)
        bend(0.98f, 0.06f, 0.76f, 0.10f, 0.62f, 0.02f, 0.46f, 0.06f)
        weight = 0.7f
        for (i in 0 until 4) bend(
            0.90f - 0.05f * i, 0.12f + 0.045f * i, 0.62f, 0.14f + 0.06f * i, 0.36f, 0.16f + 0.055f * i, 0.02f - 0.05f * i,
            0.13f + 0.045f * i,
        )
        weight = 1f
        bend(0.30f, 0.20f, 0.20f, 0.46f, 0.02f, 0.58f, -0.14f, 0.58f)
        bend(-0.14f, 0.58f, -0.04f, 0.44f, 0.02f, 0.30f, 0.06f, 0.18f)
        fill(0.60f, -0.06f, 0.026f, 0.026f, 6f)
        weight = 0.45f
        fill(0.12f, -0.14f, 0.78f, 0.22f, 0.13f)
        weight = 0.9f
        bend(0.52f, -0.42f, 0.52f, -0.62f, 0.44f, -0.76f, 0.32f, -0.74f)
        bend(0.52f, -0.42f, 0.54f, -0.62f, 0.62f, -0.78f, 0.74f, -0.74f)
    }
    private val creatures = Array(10) { Creature() }
    private val grains = Grains(2_400)
    private val bed = Dune(dice, 2_400)
    private var weedX = FloatArray(0)
    private var weedY = FloatArray(0)
    private var weedTip = FloatArray(0)
    private var tide = 0f

    /** Quanto o mar está agitado: as algas só balançam enquanto algo soa. */
    private var swell = 0f
    private val lastX = FloatArray(FINGERS)
    private val lastY = FloatArray(FINGERS)

    override fun layout() {
        grains.clear()
        creatures.forEach { it.alive = false }
        val base = (if (wide) 30 else 54) * dp
        bed.resize(width, height, base) { t -> base * (0.8f + 0.42f * sin(t * 4.2f + 2.4f) + 0.07f * sin(t * width / (13 * dp))) }
        plant()
    }

    private fun plant() {
        val x = ArrayList<Float>()
        val y = ArrayList<Float>()
        val tip = ArrayList<Float>()
        val roots = (width / (92 * dp)).toInt().coerceAtLeast(4)
        for (i in 0 until roots) {
            // Dois tufos nos lados e quase nada no meio: o centro fica para brincar.
            val t = (i + 0.5f) / roots
            val rx = (t + 0.05f * dice.signed()) * width
            val edge = abs(t - 0.5f) * 2
            repeat(3) { strand ->
                val long = (34 + 118 * edge * dice.between(0.55f, 1f)) * dp * if (wide) 0.6f else 1f
                val lean = (strand - 1) * 0.16f + dice.signed() * 0.08f
                val from = bed.surface(rx) + 3 * dp
                val total = (long / (1.5f * dp)).toInt()
                for (k in 0 until total) {
                    val s = k / total.toFloat()
                    val leaf = sin(s * 17f + strand) * 3.6f * dp * (1 - s) + dice.bell() * 0.7f * dp
                    x += rx + (strand - 1) * 6 * dp + lean * long * s * s + leaf
                    y += from - long * s
                    tip += s
                }
            }
        }
        weedX = x.toFloatArray()
        weedY = y.toFloatArray()
        weedTip = tip.toFloatArray()
    }

    override fun greet() {
        val c = summon(-1, width * 0.42f, lerp(ceiling, height, 0.42f)) ?: return
        sound.release(c.note)
    }

    override fun down(finger: Int, x: Float, y: Float) {
        lastX[finger] = x
        lastY[finger] = y
        summon(finger, x, y)
    }

    private fun depth(y: Float) = ((y - ceiling * 0.8f) / (height - ceiling * 0.8f)).coerceIn(0f, 1f)

    private fun summon(finger: Int, x: Float, y: Float): Creature? {
        val oldest = { creatures.filter { it.finger < 0 }.maxByOrNull { it.age }?.also(::dissolve) }
        val c = creatures.firstOrNull { !it.alive } ?: oldest() ?: return null
        val deep = depth(y)
        c.alive = true
        c.finger = finger
        c.kind = Kind.entries[(deep * 4.3f).toInt().coerceIn(0, 3)]
        c.figure = when (c.kind) { Kind.SHOAL -> fry; Kind.FISH -> fish; Kind.JELLY -> jelly; Kind.WHALE -> whale }
        val build = when (c.kind) { Kind.JELLY -> 0.72f; Kind.WHALE -> 1.12f; else -> 1f }
        c.scale = lerp(38f, 108f, deep) * build * (if (wide) 0.8f else 1f) * spread * dp
        c.x = x
        c.y = y
        c.vx = 0f
        c.vy = 0f
        // Nada para o lado que tem mais mar.
        c.facing = if (x < width / 2) 1f else -1f
        c.side = c.facing
        c.age = 0f
        c.phase = dice.next() * 6f
        c.heat = 1f
        c.midi = notes.rung(1 - deep)
        c.note = sound.start(SONG, c.midi, 0.8f)
        c.appear()
        swell = 1f
        breathe(c.x, c.y - c.scale * 0.3f, 5, c.midi)
        return c
    }

    /** Bolhinhas de ar: anéis de poucos grãos que sobem juntos. */
    private fun breathe(x: Float, y: Float, count: Int, midi: Int) {
        repeat(count) {
            val cx = x + dice.bell() * 16 * dp
            val cy = y + dice.bell() * 12 * dp
            val r = dice.between(1.6f, 5.5f) * dp
            val rise = -dice.between(26f, 60f) * dp
            val total = (6 + r / dp * 3).toInt()
            for (i in 0 until total) {
                val a = i * 2 * PI.toFloat() / total
                grains.add(
                    cx + cos(a) * r, cy + sin(a) * r, dice.signed() * 0.2f * dp, rise, speck * 0.8f, ink.note(midi), 0.9f, 0.6f, 2.2f,
                    0.7f, rise * 1.1f,
                )
            }
        }
    }

    override fun move(finger: Int, x: Float, y: Float) {
        val c = creatures.firstOrNull { it.alive && it.finger == finger } ?: return down(finger, x, y)
        val far = hypot(x - lastX[finger], y - lastY[finger])
        if (far < 30 * dp) return
        lastX[finger] = x
        lastY[finger] = y
        breathe(c.x, c.y, 1, c.midi)
        val midi = notes.rung(1 - depth(y))
        if (midi != c.midi) {
            c.midi = midi
            c.heat = 1f
            sound.release(c.note)
            c.note = sound.start(SONG, midi, 0.65f)
        }
        targetX[finger] = x
        targetY[finger] = y
        steered[finger] = true
    }

    private val targetX = FloatArray(FINGERS)
    private val targetY = FloatArray(FINGERS)
    private val steered = BooleanArray(FINGERS)

    override fun up(finger: Int) {
        steered[finger] = false
        for (c in creatures) if (c.alive && c.finger == finger) {
            c.finger = -1
            sound.release(c.note)
        }
    }

    private fun dissolve(c: Creature) {
        c.alive = false
        sound.release(c.note)
        for (i in 0 until c.figure.count) if (i % 2 == 0) {
            grains.add(
                c.px[i], c.py[i], c.vx * 0.4f + dice.bell() * 12 * dp, dice.bell() * 10 * dp, speck, ink.note(c.midi), c.heat, 0.5f, 6f,
                1.6f, dice.between(34f, 80f) * dp,
            )
        }
    }

    override fun step(dt: Float): Boolean {
        var busy = false
        for (c in creatures) {
            if (!c.alive) continue
            busy = true
            c.age += dt
            c.phase += dt * lerp(11f, 3.6f, depth(c.y)) * if (c.kind == Kind.JELLY) 0.8f else 1f
            val hand = c.finger
            if (hand >= 0) {
                c.heat += (0.85f - c.heat) * ease(dt, 0.4f)
                swell = 1f
                if (steered[hand]) {
                    val pull = ease(dt, 0.10f)
                    val nx = lerp(c.x, targetX[hand], pull)
                    val ny = lerp(c.y, targetY[hand], pull)
                    c.vx = lerp(c.vx, (nx - c.x) / dt, 0.25f)
                    c.vy = lerp(c.vy, (ny - c.y) / dt, 0.25f)
                    c.x = nx
                    c.y = ny
                    if (abs(c.vx) > 30 * dp) c.facing = sign(c.vx)
                }
            } else {
                c.heat *= exp(-dt / 1.15f)
                val speed = lerp(84f, 38f, depth(c.y)) * dp
                val drifts = c.kind == Kind.JELLY
                val swimX = if (drifts) sin(c.phase * 0.2f) * 8 * dp else c.facing * speed
                // A água-viva sobe aos empurrões, um a cada vez que o sino se fecha.
                val swimY = if (drifts) (0.325f * sin(c.phase) - 0.675f) * 46 * dp else sin(c.phase * 0.23f) * 10 * dp
                c.vx = lerp(c.vx, swimX, ease(dt, 0.5f))
                c.vy = lerp(c.vy, swimY, ease(dt, 0.4f))
                c.x += c.vx * dt
                c.y += c.vy * dt
                if (c.heat < 0.06f || c.x < -c.scale * 1.4f || c.x > width + c.scale * 1.4f) {
                    dissolve(c)
                    continue
                }
            }
            c.side += (c.facing - c.side) * ease(dt, 0.12f)
            c.follow(dt)
        }
        grains.step(dt)
        var i = 0
        while (i < grains.count) {
            if (grains.vy[i] > 0 && grains.y[i] >= bed.surface(grains.x[i])) {
                bed.drop(grains.x[i], 0.12f * dp)
                grains.remove(i)
            } else i++
        }
        val sliding = bed.step(dt)
        swell *= exp(-dt / 1.6f)
        if (swell > 0.01f) tide += dt * 1.6f * swell
        return busy || sliding || swell > 0.01f || grains.count > 0
    }

    override fun fill(mesh: GrainMesh) {
        // Linhas da água, mais apagadas quanto mais fundo.
        val lines = if (wide) 4 else 6
        val total = some((width / (4.2f * dp)).toInt())
        for (k in 0 until lines) {
            val level = lerp(ceiling + 14 * dp, height - 120 * dp, k / lines.toFloat())
            for (i in 0 until total) {
                val x = (i + hash(i + k * 977)) / total * width
                val y = level + sin(x / (58 * dp) + k * 1.9f + tide) * (6 - 0.7f * k) * dp + sin(x / (23 * dp) - k + tide * 1.4f) * 2 * dp
                mesh.dot(x, y + (hash(i * 3 + k) - 0.5f) * 2 * dp, speck * 0.75f, fade(ink.resting, 0.42f - 0.05f * k))
            }
        }
        for (i in weedX.indices) {
            val sway = sin(tide * 1.7f + weedY[i] / (64 * dp) + weedX[i] / (180 * dp)) * weedTip[i] * weedTip[i] * 9 * dp
            mesh.dot(weedX[i] + sway, weedY[i], speck * 0.9f, fade(ink.resting, 0.85f - 0.35f * weedTip[i]))
        }
        bed.draw(mesh, ink, speck)
        for (c in creatures) if (c.alive) {
            val color = mix(ink.grain, ink.note(c.midi), c.heat * 1.6f)
            val size = speck * lerp(1.05f, 1.2f, depth(c.y)) * spread
            for (i in 0 until c.figure.count) mesh.dot(c.px[i], c.py[i], size * (0.75f + 0.5f * hash(i)), fade(color, c.figure.weight[i]))
        }
        grains.draw(mesh, ink)
    }

    private companion object {
        const val SONG = 0
        const val MOST = 1_400
    }
}
