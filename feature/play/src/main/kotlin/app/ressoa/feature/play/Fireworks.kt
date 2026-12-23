package app.ressoa.feature.play

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fogos. A areia sai do monte, sobe assobiando e abre onde o dedo tocou, na cor da nota. A altura do toque é a altura do som, e
 * o lugar para os lados escolhe a forma: redonda, triângulo, quadrada ou lâminas, cada uma com o seu timbre.
 */
internal class Fireworks(sound: KidSound) : World(sound, Voices.fireworks, seed = 41) {
    private class Rocket {
        var x = 0f
        var from = 0f
        var to = 0f
        var age = -1f
        var midi = 60
        var shape = Shape.ROUND
        var sway = 0f
    }

    private val notes = voices.scale.notesBetween(50, 84)
    private val rockets = Array(40) { Rocket() }
    private val grains = Grains(8_600)
    private val dune = Dune(dice, 2_600)
    private val lastX = FloatArray(FINGERS)
    private val lastY = FloatArray(FINGERS)

    override fun layout() {
        grains.clear()
        rockets.forEach { it.age = -1f }
        val base = (if (wide) 34 else 58) * dp
        dune.resize(width, height, base) { t -> base * (0.75f + 0.35f * sin(t * 5.1f + 0.6f) + 0.16f * sin(t * 13f)) }
    }

    override fun greet() = launch(width / 2, lerp(ceiling, height, 0.26f), Shape.ROUND)

    override fun down(finger: Int, x: Float, y: Float) {
        lastX[finger] = x
        lastY[finger] = y
        launch(x, y)
    }

    override fun move(finger: Int, x: Float, y: Float) {
        if (hypot(x - lastX[finger], y - lastY[finger]) < 54 * dp) return
        down(finger, x, y)
    }

    override fun up(finger: Int) = Unit

    private fun launch(x: Float, y: Float, shape: Shape = Shape.entries[(x / width * 4).toInt().coerceIn(0, 3)]) {
        val rocket = rockets.firstOrNull { it.age < 0f } ?: return
        val ground = dune.surface(x)
        rocket.x = x
        rocket.from = ground
        rocket.to = y.coerceIn(ceiling * 0.55f, max(ground - 96 * dp, ceiling * 0.55f))
        rocket.age = 0f
        rocket.sway = dice.signed()
        rocket.midi = notes.rung((height - y) / (height - ceiling))
        rocket.shape = shape
        sound.strike(WHISTLE, rocket.midi, 0.5f)
        dune.drop(x, -5 * dp)
        repeat(some(16)) {
            grains.add(
                x + dice.bell() * 5 * dp, ground, dice.bell() * 46 * dp, -dice.between(60f, 210f) * dp, speck, ink.note(rocket.midi),
                0.35f, 0.3f, 1.2f, 1.2f, 620 * dp,
            )
        }
    }

    private fun burst(r: Rocket) {
        sound.strike(r.shape.ordinal, r.midi, 0.8f)
        val tint = ink.note(r.midi)
        // Grave é grande e lento; agudo é pequeno e rápido.
        val low = 1 - (r.midi - notes.first()) / (notes.last() - notes.first()).toFloat()
        val reach = lerp(70f, 132f, low) * dp * (min(width, height) / (384 * dp)).coerceIn(0.85f, 1.5f)
        val drag = lerp(3.1f, 2.2f, low)
        val silhouette = r.shape.silhouette
        val spin = if (r.shape == Shape.BLADE) 0.55f else 0f
        val total = some(640)
        val spark = mix(tint, ink.grain, 0.55f)
        for (i in 0 until total) {
            val angle = (i + dice.next()) / total * 2 * PI.toFloat() * 3
            val ring = i % 5
            // Três quintos formam a casca na silhueta do timbre; os outros são um miolo menor e o recheio.
            val shell = when {
                r.shape == Shape.ROUND -> { val z = dice.signed(); sqrt(1 - z * z) * if (ring == 3) 0.5f else 1f }
                ring == 3 -> 0.5f * dice.between(0.94f, 1.06f)
                ring == 4 -> sqrt(dice.next()) * 0.95f
                else -> dice.between(0.93f, 1.03f)
            }
            val speed = reach * drag * shell * silhouette.at(angle)
            val vx = cos(angle) * speed
            val vy = sin(angle) * speed
            grains.add(
                r.x, r.to, vx - vy * spin, vy + vx * spin, speck * dice.between(0.7f, 1.45f), if (i % 9 == 0) spark else tint,
                1f, dice.between(0.5f, 0.95f), dice.between(2.6f, 5f), drag, dice.between(26f, 60f) * dp, wait = lerp(0.35f, 0.8f, low),
            )
        }
    }

    override fun step(dt: Float): Boolean {
        var busy = false
        for (r in rockets) {
            if (r.age < 0f) continue
            busy = true
            r.age += dt
            val t = r.age / FLIGHT
            if (t >= 1f) {
                burst(r)
                r.age = -1f
                continue
            }
            val y = height(r)
            repeat(some(3).coerceAtLeast(1)) {
                grains.add(
                    path(r, y) + dice.bell() * 1.5f * dp, y + dice.next() * 12 * dp, dice.bell() * 9 * dp, dice.between(10f, 70f) * dp,
                    speck * 0.9f, ink.note(r.midi),
                    0.8f, 0.22f, dice.between(0.35f, 0.8f), 2f, 90 * dp,
                )
            }
        }
        grains.step(dt)
        var i = 0
        while (i < grains.count) {
            // Sem cor o grão pesa mais: a luz segurava, a areia cai.
            if (grains.heat[i] < 0.4f && grains.wait[i] <= 0f) grains.pull[i] = (170 + 260 * hash(i)) * dp
            if (grains.vy[i] > 0 && grains.y[i] >= dune.surface(grains.x[i])) {
                dune.drop(grains.x[i], 0.24f * dp)
                grains.remove(i)
            } else i++
        }
        val sliding = dune.step(dt)
        return busy || sliding || grains.count > 0
    }

    private fun height(r: Rocket): Float {
        val left = 1 - (r.age / FLIGHT).coerceIn(0f, 1f)
        return lerp(r.to, r.from, left * left)
    }

    private fun path(r: Rocket, y: Float) = r.x + sin((y - r.to) / (46 * dp)) * r.sway * 5 * dp * smooth(0f, 60 * dp, y - r.to)

    override fun fill(mesh: GrainMesh) {
        dune.draw(mesh, ink, speck)
        grains.draw(mesh, ink, streak = 0.04f)
        for (r in rockets) if (r.age >= 0f) {
            val y = height(r)
            mesh.streak(path(r, y), y, 0f, 1f, 7 * dp, 2.1f * dp, ink.note(r.midi))
        }
    }

    private companion object {
        const val WHISTLE = 4

        /** Segundos entre o toque e a abertura. */
        const val FLIGHT = 0.36f
    }
}
