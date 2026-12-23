package app.ressoa.feature.play

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Espaço. Um toque rápido acende uma estrela, que fica no céu; o dedo parado faz nascer um planeta que gira e zune; o dedo que
 * corre vira foguete.
 */
internal class Space(sound: KidSound) : World(sound, Voices.space, seed = 12) {
    private class Star {
        var x = 0f
        var y = 0f
        var size = 0f
        var heat = 0f
        var birth = 0f
        var midi = 60
        var turn = 0f
        var arms = 4
    }

    private class Planet {
        var alive = false
        var finger = -1
        var x = 0f
        var y = 0f
        var radius = 0f
        var full = 0f
        var spin = 0f
        var speed = 0f
        var tilt = 0f
        var ring = false
        var heat = 0f
        var age = 0f
        var free = 0f
        var midi = 60
        var note = 0
        var seed = 0
    }

    private class Rocket {
        var alive = false
        var finger = -1
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var toX = 0f
        var toY = 0f
        var heading = 0f
        var heat = 0f
        var midi = 60
        var note = 0
        var smoke = 0f
        var stepX = 0f
        var stepY = 0f
    }

    private class Touch {
        var on = false
        var x = 0f
        var y = 0f
        var age = 0f
        var planet: Planet? = null
        var rocket: Rocket? = null
    }

    private val notes = voices.scale.notesBetween(45, 85)
    private val sky = Array(90) { Star() }
    private var skyCount = 0
    private var skyNext = 0
    private val planets = Array(FINGERS) { Planet() }
    private val rockets = Array(FINGERS) { Rocket() }
    private val touches = Array(FINGERS) { Touch() }
    private val grains = Grains(3_800)
    private val dustX = FloatArray(DUST)
    private val dustY = FloatArray(DUST)
    private val dustSize = FloatArray(DUST)

    // Pontos espalhados por igual em uma esfera (espiral de Fibonacci).
    private val ballX = FloatArray(BALL)
    private val ballY = FloatArray(BALL)
    private val ballZ = FloatArray(BALL)
    private val hull = figure(8, step = 0.05f, spread = 0.018f) {
        bend(1.25f, 0f, 0.86f, -0.40f, 0.30f, -0.44f, -0.62f, -0.34f)
        bend(1.25f, 0f, 0.86f, 0.40f, 0.30f, 0.44f, -0.62f, 0.34f)
        line(-0.62f, -0.34f, -0.62f, 0.34f)
        bend(-0.10f, -0.42f, -0.46f, -0.62f, -0.74f, -0.80f, -1.02f, -0.80f)
        bend(-1.02f, -0.80f, -0.92f, -0.60f, -0.80f, -0.44f, -0.62f, -0.34f)
        bend(-0.10f, 0.42f, -0.46f, 0.62f, -0.74f, 0.80f, -1.02f, 0.80f)
        bend(-1.02f, 0.80f, -0.92f, 0.60f, -0.80f, 0.44f, -0.62f, 0.34f)
        arc(0.42f, 0f, 0.19f, 0.19f)
        weight = 0.75f
        bend(0.84f, -0.28f, 0.74f, -0.1f, 0.74f, 0.1f, 0.84f, 0.28f)
        weight = 0.5f
        fill(-0.14f, 0f, 0.40f, 0.28f, 0.6f)
    }

    init {
        for (i in 0 until BALL) {
            // Um tremor tira o ar de bola espelhada, que a espiral exata teria.
            val z = (1 - 2 * (i + 0.5f) / BALL + 0.022f * dice.bell()).coerceIn(-1f, 1f)
            val r = sqrt(1 - z * z)
            val a = i * 2.3999632f + 0.03f * dice.bell()
            ballX[i] = r * cos(a)
            ballY[i] = z
            ballZ[i] = r * sin(a)
        }
    }

    override fun layout() {
        grains.clear()
        skyCount = 0
        skyNext = 0
        planets.forEach { it.alive = false }
        rockets.forEach { it.alive = false }
        touches.forEach { it.on = false }
        for (i in 0 until DUST) {
            dustX[i] = dice.next() * width
            dustY[i] = dice.next() * height
            // Quase todas miúdas, poucas grandes, como no céu.
            val d = dice.next()
            dustSize[i] = 0.4f + 1.5f * d * d * d * d
        }
    }

    override fun greet() {
        val x = width / 2
        val y = lerp(ceiling, height, 0.45f)
        ignite(x - 92 * dp, y - 70 * dp)
        val p = grow(-1, x, y) ?: return
        p.radius = p.full * 0.7f
        sound.release(p.note)
    }

    /** Metade do comprimento do foguete. */
    private val ship get() = 30 * spread * dp

    private fun pitch(y: Float) = notes.rung((height - y) / (height - ceiling * 0.8f))

    override fun down(finger: Int, x: Float, y: Float) {
        val t = touches[finger]
        t.on = true
        t.x = x
        t.y = y
        t.age = 0f
        t.planet = null
        t.rocket = null
        ignite(x, y)
    }

    private fun ignite(x: Float, y: Float) {
        val star = sky[skyNext]
        skyNext = (skyNext + 1) % sky.size
        skyCount = max(skyCount, skyNext)
        star.x = x
        star.y = y
        star.midi = pitch(y)
        star.size = lerp(44f, 24f, (star.midi - 45) / 40f) * spread * dp
        star.heat = 1f
        star.birth = 0f
        star.turn = dice.signed() * 0.3f
        star.arms = if (dice.next() < 0.6f) 4 else 5
        sound.start(PING, star.midi, 0.75f)
        val tint = ink.note(star.midi)
        repeat(some(34)) {
            val a = dice.next() * 2 * PI.toFloat()
            val push = dice.between(30f, 190f) * dp
            grains.add(
                x, y, cos(a) * push, sin(a) * push, speck * dice.between(0.7f, 1.2f), tint, 1f, 0.35f, dice.between(0.7f, 1.5f), 3.2f, 0f,
                wait = 0.1f,
            )
        }
    }

    private fun grow(finger: Int, x: Float, y: Float): Planet? {
        val oldest = { planets.filter { it.finger < 0 }.maxByOrNull { it.free }?.also(::crumble) }
        val p = planets.firstOrNull { !it.alive } ?: oldest() ?: return null
        val midi = pitch(y)
        p.alive = true
        p.finger = finger
        p.x = x
        p.y = y
        p.midi = midi
        p.full = lerp(88f, 40f, (midi - 45) / 40f) * dp * if (wide) 0.8f * spread * spread else spread
        p.radius = 4 * dp
        p.spin = dice.next() * 6f
        p.speed = lerp(1.1f, 3.4f, (midi - 45) / 40f)
        p.tilt = dice.between(0.25f, 0.6f) * if (dice.next() < 0.5f) -1 else 1
        p.seed = (dice.next() * 1000).toInt()
        p.ring = p.seed % 5 < 3
        p.heat = 0.7f
        p.age = 0f
        p.free = 0f
        p.note = sound.start(HUM, midi, 0.8f)
        return p
    }

    private fun crumble(p: Planet) {
        p.alive = false
        sound.release(p.note)
        for (i in 0 until BALL) if (i % 3 != 0 && ballZ[i] > -0.2f) {
            grains.add(
                p.x + ballX[i] * p.radius, p.y + ballY[i] * p.radius, ballX[i] * 26 * dp + dice.bell() * 8 * dp,
                ballY[i] * 26 * dp + dice.bell() * 8 * dp,
                speck, ink.note(p.midi), p.heat, 0.4f, dice.between(0.8f, 2.6f), 0.7f, 0f,
            )
        }
    }

    override fun move(finger: Int, x: Float, y: Float) {
        val t = touches[finger]
        if (!t.on) return down(finger, x, y)
        val rocket = t.rocket
        if (rocket != null) {
            rocket.toX = x
            rocket.toY = y
            if (hypot(x - rocket.stepX, y - rocket.stepY) > 46 * dp) {
                rocket.stepX = x
                rocket.stepY = y
                val midi = pitch(y)
                if (midi != rocket.midi) {
                    rocket.midi = midi
                    sound.release(rocket.note)
                    rocket.note = sound.start(ENGINE, midi, 0.75f)
                }
                rocket.heat = 1f
            }
            return
        }
        if (hypot(x - t.x, y - t.y) < 30 * dp) return
        t.planet?.let {
            it.finger = -1
            sound.release(it.note)
            t.planet = null
        }
        val r = rockets.firstOrNull { !it.alive } ?: return
        r.alive = true
        r.finger = finger
        r.x = t.x
        r.y = t.y
        r.toX = x
        r.toY = y
        r.stepX = x
        r.stepY = y
        r.vx = 0f
        r.vy = 0f
        r.heading = atan2(y - t.y, x - t.x)
        r.midi = pitch(y)
        r.heat = 1f
        r.smoke = 0f
        r.note = sound.start(ENGINE, r.midi, 0.8f)
        t.rocket = r
    }

    override fun up(finger: Int) {
        val t = touches[finger]
        t.on = false
        t.planet?.let {
            it.finger = -1
            sound.release(it.note)
        }
        t.rocket?.let {
            it.finger = -1
            sound.release(it.note)
            // Solto, ele acelera para onde estava apontado e some no alto.
            sound.start(ENGINE, notes[(notes.indexOf(it.midi) + 3).coerceAtMost(notes.lastIndex)], 0.6f)
        }
        t.planet = null
        t.rocket = null
    }

    /** Quanto de cada planeta se desenha: com muitos no céu, todos ficam mais ralos em vez de alguns sumirem. */
    private var share = 1f

    override fun step(dt: Float): Boolean {
        share += (min(1f, 4f / planets.count { it.alive }.coerceAtLeast(1)) - share) * ease(dt, 0.15f)
        var busy = false
        touches.forEachIndexed { finger, t ->
            if (!t.on) return@forEachIndexed
            busy = true
            t.age += dt
            if (t.age > 0.28f && t.planet == null && t.rocket == null) t.planet = grow(finger, t.x, t.y)
        }
        for (i in 0 until skyCount.coerceAtLeast(if (skyNext > 0) skyNext else 0)) {
            val s = sky[i]
            if (s.birth < 1f || s.heat > 0.01f) {
                busy = true
                s.birth = (s.birth + dt / 0.22f).coerceAtMost(1f)
                s.heat *= exp(-dt / 0.95f)
            }
        }
        for (p in planets) {
            if (!p.alive) continue
            busy = true
            p.age += dt
            p.radius += (p.full - p.radius) * ease(dt, 0.28f)
            p.spin += p.speed * dt * if (reduced) 0.4f else 1f
            if (p.finger >= 0) p.heat += (1f - p.heat) * ease(dt, 0.25f)
            else {
                p.free += dt
                p.heat *= exp(-dt / 0.9f)
                // Sem o dedo ele vai parando de girar e, já sem som, se desfaz.
                p.speed *= exp(-dt / 1.6f)
                if (p.free > 3.2f) crumble(p)
            }
        }
        for (r in rockets) if (r.alive) {
            busy = true
            fly(r, dt)
        }
        grains.step(dt)
        return busy || grains.count > 0
    }

    private fun fly(r: Rocket, dt: Float) {
        val beforeX = r.x
        val beforeY = r.y
        if (r.finger >= 0) {
            r.x += (r.toX - r.x) * ease(dt, 0.07f)
            r.y += (r.toY - r.y) * ease(dt, 0.07f)
            r.vx = lerp(r.vx, (r.x - beforeX) / dt, 0.3f)
            r.vy = lerp(r.vy, (r.y - beforeY) / dt, 0.3f)
        } else {
            r.vx += cos(r.heading) * 900 * dp * dt
            r.vy += sin(r.heading) * 900 * dp * dt
            r.x += r.vx * dt
            r.y += r.vy * dt
        }
        val speed = hypot(r.vx, r.vy)
        if (speed > 24 * dp) {
            var turn = atan2(r.vy, r.vx) - r.heading
            turn -= floor((turn + PI.toFloat()) / (2 * PI.toFloat())) * 2 * PI.toFloat()
            r.heading += turn * ease(dt, 0.08f)
        }
        r.heat += ((if (speed > 24 * dp) 1f else 0.5f) - r.heat) * ease(dt, 0.2f)
        r.smoke += dt * some(260)
        val tail = ship * 0.7f
        while (r.smoke >= 1) {
            r.smoke--
            val t = dice.next()
            val side = dice.bell() * 0.30f
            val push = -dice.between(70f, 230f) * dp
            grains.add(
                lerp(beforeX, r.x, t) - cos(r.heading) * tail - sin(r.heading) * side * ship * 0.8f,
                lerp(beforeY, r.y, t) - sin(r.heading) * tail + cos(r.heading) * side * ship * 0.8f,
                cos(r.heading + side * 0.8f) * push + r.vx * 0.15f, sin(r.heading + side * 0.8f) * push + r.vy * 0.15f,
                speck * dice.between(0.8f, 1.9f), ink.note(r.midi),
                1f, 0.38f, dice.between(0.5f, 1.7f), 2.4f, 0f, wait = 0.12f,
            )
        }
        val out = 90 * dp
        if (r.finger < 0 && (r.x < -out || r.y < -out || r.x > width + out || r.y > height + out)) r.alive = false
    }

    override fun fill(mesh: GrainMesh) {
        val dust = min(DUST, (width * height / (dp * dp) / 1_000).toInt())
        for (i in 0 until dust) mesh.dot(dustX[i], dustY[i], speck * dustSize[i], fade(ink.resting, 0.35f + 0.3f * dustSize[i]))
        for (i in 0 until skyCount) draw(mesh, sky[i], i)
        grains.draw(mesh, ink, streak = 0.012f)
        for (p in planets) if (p.alive) draw(mesh, p)
        for (r in rockets) if (r.alive) draw(mesh, r)
    }

    /** Raios que afinam para a ponta: a figura que a luz de uma estrela faz no olho. */
    private fun draw(mesh: GrainMesh, s: Star, at: Int) {
        val warm = s.heat
        val long = s.size * smooth(0f, 1f, s.birth) * (0.30f + 0.70f * smooth(0f, 0.7f, warm))
        val color = mix(ink.resting, ink.note(s.midi), warm * 1.8f)
        val each = 5 + (15 * smooth(0f, 0.5f, warm)).toInt()
        for (arm in 0 until s.arms) {
            val a = s.turn + arm * 2 * PI.toFloat() / s.arms - PI.toFloat() / 2
            for (i in 0 until each) {
                val t = (i + 0.4f) / each
                val off = (hash(at * 131 + arm * 37 + i) - 0.5f) * (1 - t) * (1 - t) * 0.34f
                mesh.dot(
                    s.x + (cos(a) * t - sin(a) * off) * long, s.y + (sin(a) * t + cos(a) * off) * long, speck * lerp(1.7f, 0.6f, t),
                    fade(color, 1f - 0.45f * t),
                )
            }
        }
        mesh.dot(s.x, s.y, speck * (1.6f + 1.6f * warm), color)
    }

    private fun draw(mesh: GrainMesh, p: Planet) {
        val tint = ink.note(p.midi)
        val c = cos(p.tilt)
        val s = sin(p.tilt)
        val cs = cos(p.spin)
        val sn = sin(p.spin)
        val limit = (BALL * smooth(8 * dp, 62 * dp, p.radius).coerceAtLeast(0.4f) * share).toInt()
        val skip = if (limit >= BALL) 1f else BALL / limit.toFloat()
        // O disco tapa as estrelas de trás.
        mesh.disc(p.x, p.y, p.radius * 1.42f, ink.plate)
        for (k in 0 until limit) {
            val i = (k * skip).toInt()
            val x = ballX[i] * cs + ballZ[i] * sn
            val z = -ballX[i] * sn + ballZ[i] * cs
            if (z < 0f) continue
            val y = ballY[i]
            // Faixas de nuvens que ondulam com a longitude, como em Júpiter.
            val wave = y * 7f + p.seed + sin(atan2(ballZ[i], ballX[i]) * 3) * 0.35f
            val band = smooth(-0.55f, 0.55f, sin(wave))
            // A luz vem de cima, à esquerda.
            val light = (0.25f + 0.75f * ((-x * 0.55f - y * 0.6f + z * 0.58f).coerceAtLeast(0f)))
            val shade = light * (0.22f + 0.78f * band)
            val color = mix(mix(ink.plate, ink.resting, 0.35f + 0.65f * shade), mix(ink.plate, tint, 0.35f + 0.75f * shade), p.heat * 1.3f)
            mesh.dot(
                p.x + (x * c - y * s) * p.radius, p.y + (x * s + y * c) * p.radius,
                speck * spread * (0.6f + 1.05f * shade) * (0.8f + 0.2f * z), color,
            )
        }
        val rim = some((p.radius * 5.2f / dp * share).toInt())
        for (i in 0 until rim) {
            val a = i * 2 * PI.toFloat() / rim
            val light = (0.35f + 0.65f * (-cos(a) * 0.65f - sin(a) * 0.72f).coerceAtLeast(0f))
            val r = p.radius * (1.0f + 0.012f * (hash(i) - 0.5f))
            mesh.dot(p.x + cos(a) * r, p.y + sin(a) * r, speck * 0.9f, fade(mix(ink.resting, tint, p.heat * 1.3f), light))
        }
        if (!p.ring) return
        val loop = some((p.radius * 13f / dp * share).toInt())
        for (i in 0 until loop) {
            val a = i * 2 * PI.toFloat() / loop + p.spin * 0.3f
            val lane = if (i % 3 == 0) 1.92f else 1.55f
            val r = p.radius * (lane + 0.26f * (hash(i + 5) - 0.5f))
            val x = cos(a) * r
            val z = sin(a) * r
            val y = z * 0.26f
            // A metade de trás passa por baixo do planeta.
            if (z < 0 && x * x + y * y < p.radius * p.radius * 1.04f) continue
            mesh.dot(
                p.x + x * c - y * s, p.y + x * s + y * c, speck * (0.8f + 0.3f * z / r),
                fade(mix(ink.resting, tint, p.heat * 1.2f), if (z < 0) 0.55f else 0.95f),
            )
        }
    }

    private fun draw(mesh: GrainMesh, r: Rocket) {
        val c = cos(r.heading)
        val s = sin(r.heading)
        val color = mix(ink.grain, ink.note(r.midi), r.heat * 0.9f)
        val scale = ship
        mesh.streak(r.x + c * scale * 0.2f, r.y + s * scale * 0.2f, c, s, scale * 1.1f, scale * 0.46f, ink.plate)
        for (i in 0 until hull.count) {
            mesh.dot(
                r.x + (hull.x[i] * c - hull.y[i] * s) * scale, r.y + (hull.x[i] * s + hull.y[i] * c) * scale,
                speck * (0.8f + 0.5f * hash(i)), fade(color, hull.weight[i]),
            )
        }
    }

    private companion object {
        const val PING = 0
        const val HUM = 1
        const val ENGINE = 2
        const val DUST = 760
        const val BALL = 2_400

    }
}
