package app.ressoa.feature.play

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Bolhas. Crescem enquanto o dedo segura, sobem quando ele solta, quicam umas nas outras e estouram: grande é grave. */
internal class Bubbles(sound: KidSound) : World(sound, Voices.bubbles, seed = 7) {
    private class Bubble {
        var alive = false
        var finger = -1
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var radius = 0f
        var age = 0f
        var life = 0f
        var midi = 60
        var breath = 0
        var heat = 0f

        /** A pele balança como a de uma bolha de verdade: um modo oval e um de três pontas, cada um no seu ritmo. */
        var oval = 0f
        var ovalSpeed = 0f
        var three = 0f
        var threeSpeed = 0f
        var turn = 0f

        /** Parada no fundo até alguém tocar. */
        var resting = false
    }

    private val notes = voices.scale.notesBetween(47, 86)
    private val bubbles = Array(44) { Bubble() }
    private val grains = Grains(2_600)
    private val startX = FloatArray(FINGERS)
    private val startY = FloatArray(FINGERS)
    private val unit get() = min(1f, min(width, height) / (384 * dp)) * dp

    override fun layout() {
        grains.clear()
        bubbles.forEach { it.alive = false }
        // Umas bolhas já moram no fundo, encostadas umas nas outras: a primeira coisa que dá vontade de tocar.
        val sizes = floatArrayOf(44f, 27f, 36f, 18f, 52f, 22f, 31f, 15f, 40f, 24f)
        var x = 0f
        var i = 0
        while (x < width) {
            val r = sizes[i % sizes.size] * unit
            val b = bubbles[i]
            b.alive = true
            b.resting = true
            b.finger = -1
            b.radius = r
            b.x = x + r * 0.92f
            b.y = height - r - (i % 3) * 5 * dp
            b.midi = pitch(r)
            b.heat = 0f
            b.oval = 0f
            b.three = 0f
            b.turn = dice.next() * 6f
            x += r * 1.86f
            i++
        }
    }

    override fun greet() {
        val b = free() ?: return
        blow(b, -1, width / 2, lerp(ceiling, height, 0.55f))
        b.radius = 58 * unit
        b.midi = pitch(b.radius)
        letGo(b)
    }

    override fun down(finger: Int, x: Float, y: Float) {
        startX[finger] = x
        startY[finger] = y
        val touched = bubbles.filter { it.alive && it.finger < 0 && hypot(it.x - x, it.y - y) < it.radius * 1.12f + 6 * dp }
        if (touched.isNotEmpty()) return touched.forEach(::pop)
        free()?.let { blow(it, finger, x, y) }
    }

    override fun move(finger: Int, x: Float, y: Float) {
        val held = bubbles.firstOrNull { it.alive && it.finger == finger }
        if (held != null) {
            held.vx = (x - held.x) * 9
            held.vy = (y - held.y) * 9
            held.x = x
            held.y = y
            // Arrastando, o dedo solta uma fileira de bolhas pequenas.
            if (hypot(x - startX[finger], y - startY[finger]) > 62 * dp) {
                letGo(held)
                startX[finger] = x
                startY[finger] = y
                free()?.let { blow(it, finger, x, y) }
            }
        } else bubbles.forEach { if (it.alive && it.finger < 0 && hypot(it.x - x, it.y - y) < it.radius) pop(it) }
    }

    override fun up(finger: Int) {
        bubbles.forEach { if (it.alive && it.finger == finger) letGo(it) }
    }

    private fun free() = bubbles.firstOrNull { !it.alive }

    private fun pitch(radius: Float) = notes.rung(1 - (radius / unit - 14f) / 82f)

    private fun blow(b: Bubble, finger: Int, x: Float, y: Float) {
        b.alive = true
        b.resting = false
        b.finger = finger
        b.x = x
        b.y = y
        b.vx = 0f
        b.vy = 0f
        b.radius = 15 * unit
        b.age = 0f
        b.life = dice.between(3.5f, 7f)
        b.midi = pitch(b.radius)
        b.breath = if (finger >= 0) sound.hold(BLOW, b.midi, 0.7f) else 0
        b.heat = 1f
        b.oval = 0.10f
        b.ovalSpeed = 0f
        b.three = 0.05f
        b.threeSpeed = 0f
        b.turn = dice.next() * 6f
    }

    private fun letGo(b: Bubble) {
        sound.release(b.breath)
        // A bolha se fecha com um pingo: mesmo o toque mais rápido tem o seu som.
        sound.strike(POP, b.midi, 0.5f)
        b.finger = -1
        b.age = 0f
        b.vy -= 40 * dp
        b.ovalSpeed += 1.4f
    }

    private fun pop(b: Bubble) {
        b.alive = false
        sound.release(b.breath)
        sound.strike(POP, b.midi, 0.85f)
        val tint = ink.note(b.midi)
        val total = some((b.radius / dp * 3.2f).toInt() + 24)
        for (i in 0 until total) {
            val a = i * 2 * PI.toFloat() / total
            val r = edge(b, a)
            // A pele se rasga e as gotas correm para fora, umas mais que as outras.
            val push = (90 + 190 * dice.next() * dice.next()) * dp
            grains.add(
                b.x + cos(a) * r, b.y + sin(a) * r, cos(a) * push + b.vx * 0.3f, sin(a) * push + b.vy * 0.3f,
                speck * dice.between(0.9f, 2.1f), tint,
                1f, 0.4f, dice.between(0.9f, 2.4f), 3.4f, 260 * dp, wait = 0.16f,
            )
        }
        for (other in bubbles) if (other.alive && !other.resting) {
            val far = hypot(other.x - b.x, other.y - b.y)
            if (far < b.radius * 3 + other.radius) other.ovalSpeed += 1.8f * (1 - far / (b.radius * 3 + other.radius))
        }
    }

    private fun edge(b: Bubble, angle: Float) = b.radius * (1 + b.oval * cos(2 * (angle - b.turn)) + b.three * cos(3 * angle + b.turn))

    override fun step(dt: Float): Boolean {
        var busy = false
        for (b in bubbles) {
            if (!b.alive || b.resting) continue
            busy = true
            b.age += dt
            val small = 60 * dp / b.radius
            b.ovalSpeed += (-b.oval * 210 * small - b.ovalSpeed * 2.6f) * dt
            b.oval += b.ovalSpeed * dt
            b.threeSpeed += (-b.three * 520 * small - b.threeSpeed * 3.4f) * dt
            b.three += b.threeSpeed * dt
            if (b.finger >= 0) {
                val full = (if (reduced) 74 else 96) * unit
                b.radius += (full - b.radius) * dt / 0.95f
                b.y = b.y.coerceAtMost(height)
                val midi = pitch(b.radius)
                if (midi != b.midi) {
                    b.midi = midi
                    sound.slide(b.breath, midi, 0.06f)
                    b.ovalSpeed += 0.5f
                }
                b.heat = 1f
                continue
            }
            b.heat *= exp(-dt / 1.5f)
            // Bolha grande sobe mais depressa: o empuxo cresce com o volume e o freio só com o tamanho.
            val rise = -sqrt(b.radius / dp) * 17 * dp
            b.vy += (rise - b.vy) * ease(dt, 0.5f)
            b.vx += (sin(b.age * 2.1f + b.turn) * 20 * dp - b.vx) * ease(dt, 0.7f)
            b.x += b.vx * dt
            b.y += b.vy * dt
            if (b.x < b.radius) { b.x = b.radius; b.vx = abs(b.vx) * 0.7f; b.ovalSpeed += 0.6f }
            if (b.x > width - b.radius) { b.x = width - b.radius; b.vx = -abs(b.vx) * 0.7f; b.ovalSpeed += 0.6f }
            if (b.y < ceiling + b.radius * 0.6f || b.age > b.life) pop(b)
        }
        bounce()
        grains.step(dt)
        return busy || grains.count > 0
    }

    private fun bounce() {
        for (i in bubbles.indices) for (j in i + 1 until bubbles.size) {
            val a = bubbles[i]
            val b = bubbles[j]
            if (!a.alive || !b.alive || a.resting || b.resting) continue
            val dx = b.x - a.x
            val dy = b.y - a.y
            val near = a.radius + b.radius
            val far = hypot(dx, dy)
            if (far >= near || far < 1f) continue
            val push = (near - far) * 0.5f
            val nx = dx / far
            val ny = dy / far
            if (a.finger < 0) { a.x -= nx * push; a.y -= ny * push; a.vx -= nx * 26 * dp; a.vy -= ny * 26 * dp }
            if (b.finger < 0) { b.x += nx * push; b.y += ny * push; b.vx += nx * 26 * dp; b.vy += ny * 26 * dp }
            a.ovalSpeed += 0.35f
            b.ovalSpeed -= 0.35f
        }
    }

    override fun fill(mesh: GrainMesh) {
        for (b in bubbles) if (b.alive) draw(mesh, b)
        grains.draw(mesh, ink, streak = 0.012f)
    }

    private fun draw(mesh: GrainMesh, b: Bubble) {
        val body = if (b.resting) ink.resting else mix(ink.resting, ink.grain, 0.5f)
        val tint = ink.note(b.midi)
        val color = mix(body, tint, b.heat)
        val total = some((2 * PI.toFloat() * b.radius / (1.25f * dp)).toInt().coerceAtLeast(40))
        for (i in 0 until total) {
            val a = i * 2 * PI.toFloat() / total
            // A pele é mais grossa embaixo, porque a água escorre, e por isso fica mais cheia de grãos ali.
            val thick = 0.5f + 0.5f * sin(a)
            val grit = hash(i)
            val r = edge(b, a) - grit * grit * (2.2f + 5.5f * thick) * dp
            mesh.dot(
                b.x + cos(a) * r, b.y + sin(a) * r, speck * (0.75f + 0.5f * hash(i + 71)),
                fade(color, 0.45f + 0.55f * thick + 0.3f * b.heat),
            )
        }
        // O reflexo da janela e o do chão.
        glint(mesh, b, -2.55f, 0.62f, 0.76f, fade(mix(ink.grain, tint, b.heat * 0.35f), 0.95f), 1.25f)
        glint(mesh, b, 0.75f, 0.34f, 0.80f, fade(color, 0.7f), 0.9f)
    }

    private fun glint(mesh: GrainMesh, b: Bubble, middle: Float, half: Float, depth: Float, argb: Int, size: Float) {
        val total = some((half * 2 * b.radius / (1.1f * dp)).toInt().coerceAtLeast(6))
        for (i in 0 until total) {
            val t = i / (total - 1f) * 2 - 1
            val a = middle + t * half
            val r = edge(b, a) * (depth + (hash(i + 13) - 0.5f) * 0.07f * (1 - t * t))
            mesh.dot(b.x + cos(a) * r, b.y + sin(a) * r, speck * size * (0.6f + 0.6f * (1 - t * t)), argb)
        }
    }

    private companion object {
        const val POP = 0
        const val BLOW = 1
    }
}

/** Um valor fixo de 0 a 1 para cada grão: a textura não ferve de um quadro para outro. */
internal fun hash(i: Int): Float {
    val a = i * 0x27D4EB2D
    val b = (a xor (a ushr 15)) * 0x2C1B3C6D
    return ((b xor (b ushr 12)) ushr 8) * (1f / (1 shl 24))
}
