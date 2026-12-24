package app.ressoa.feature.play

import app.ressoa.engine.toys.Toy
import app.ressoa.engine.toys.Toys
import app.ressoa.theory.Pitch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Um bicho que respira, pula e abre a boca. Serve à cena dos bichos e ao jogo de grave e agudo. */
internal class Critter(figure: Figure, seed: Int, private val jawTop: Float, private val closed: Float = 0.10f) {
    val body = SandBody(figure, seed, Faces.PARTS)
    var x = 0f
    var y = 0f
    var radius = 1f
    var heat = 0f
    private var lift = 0f
    private var speed = 0f
    private var squash = 0f
    private var squashSpeed = 0f
    private var talk = 0f
    private var talkFor = 1f
    private var beats = 1

    fun place(x: Float, y: Float, radius: Float) {
        this.x = x
        this.y = y
        this.radius = radius
        lift = 0f
        speed = 0f
        squash = 0f
        squashSpeed = 0f
        talk = 0f
        heat = 0f
        pose()
        body.settle()
    }

    /** Pula e fala por [seconds], abrindo a boca [beats] vezes. */
    fun call(seconds: Float, beats: Int, jump: Float = 1f) {
        if (lift == 0f) {
            speed = 4.4f * jump
            squash = -0.16f * jump
        }
        talk = seconds
        talkFor = seconds
        this.beats = beats
        heat = 1f
    }

    /** Verdadeiro enquanto se mexe. */
    fun step(dt: Float): Boolean {
        if (talk <= 0f && lift == 0f && abs(squash) < 0.002f && abs(squashSpeed) < 0.02f && heat < 0.01f) {
            if (body.shiver != 0f) {
                body.shiver = 0f
                pose()
                body.settle()
            }
            return false
        }
        talk = (talk - dt).coerceAtLeast(0f)
        if (talk <= 0f) heat *= exp(-dt / 0.55f)
        if (lift > 0f || speed > 0f) {
            speed -= 21f * dt
            lift += speed * dt
            if (lift <= 0f) {
                lift = 0f
                squashSpeed -= speed * 0.55f
                speed = 0f
            }
        }
        // A mola do corpo: amassa ao cair e volta balançando.
        squashSpeed += (-squash * 260f - squashSpeed * 11f) * dt
        squash += squashSpeed * dt
        body.shiver = if (talk > 0f) 0.010f * radius else 0.0001f
        pose()
        body.follow(dt)
        return true
    }

    private fun pose() {
        val t = 1 - talk / talkFor
        val open = if (talk > 0f) abs(sin(t * beats * PI.toFloat())) else 0f
        body.x = x
        body.scale = radius
        body.stretchY = 1 - squash.coerceIn(-0.25f, 0.3f)
        body.stretchX = 1 + squash.coerceIn(-0.25f, 0.3f) * 0.7f
        // Amassa a partir do chão, não do meio.
        body.y = y - lift * radius + (1 - body.stretchY) * radius * 0.8f
        val mouth = body.poses[Faces.MOUTH]
        mouth.pivotY = jawTop
        mouth.stretchY = lerp(closed, 1f, open)
        body.poses[Faces.EYES].dy = -0.03f * open
        val left = body.poses[Faces.LEFT_EAR]
        val right = body.poses[Faces.RIGHT_EAR]
        left.pivotX = -0.45f
        left.pivotY = -0.45f
        right.pivotX = 0.45f
        right.pivotY = -0.45f
        val flap = 0.22f * open + squash * 0.9f + speed * 0.03f
        left.turn = flap
        right.turn = -flap
    }

    fun draw(mesh: GrainMesh, ink: Ink, midi: Int, speck: Float, dp: Float) {
        // Em tela grande a figura cresce e o grão cresce junto; senão a linha se abre em pontos soltos.
        body.draw(mesh, mix(ink.grain, ink.note(midi), heat * 1.5f), speck * (radius / (72 * dp)).coerceIn(1f, 1.9f), ink.dark)
    }
}

/**
 * Bichos. Cada toque faz um deles pular e falar com a voz dele, levada para uma nota da escala; uma lâmina de madeira toca a
 * mesma nota por baixo. Tocar de novo anda na escala, então insistir em um bicho vira melodia.
 */
internal class Animals(sound: KidSound) : World(sound, Voices.animals, seed = 5) {
    private inner class Resident(
        figure: Figure, toyId: String, val label: Int, val seconds: Float, val beats: Int, jawTop: Float, val size: Float,
    ) {
        val toy: Toy = checkNotNull(Toys[toyId])
        val critter = Critter(figure, toyId.hashCode(), jawTop)
        val ladder = ladder(toy)
        var turn = 0
        var midi = ladder[0]
    }

    /** A nota mais perto da voz natural do bicho e as três de cima, que ainda soam como ele. */
    private fun ladder(toy: Toy): List<Int> {
        val natural = Pitch.nearest(toy.baseHz).midi
        val near = voices.scale.notesBetween(natural - 4, natural + 10)
        val first = near.indexOfFirst { it >= natural - 1 }.coerceAtLeast(0)
        return listOf(0, 1, 2, 1, 3, 2).map { near[(first + it).coerceAtMost(near.lastIndex)] }
    }

    private val residents = listOf(
        Resident(Faces.cow, "vaca", R.string.play_cow, 1.75f, 1, 0.46f, 1f),
        Resident(Faces.dog, "cachorro", R.string.play_dog, 0.62f, 2, 0.32f, 1f),
        Resident(Faces.cat, "gato", R.string.play_cat, 1.05f, 1, 0.32f, 0.97f),
        Resident(Faces.sheep, "ovelha", R.string.play_sheep, 1.0f, 1, 0.38f, 1f),
        Resident(Faces.duck, "pato", R.string.play_duck, 0.9f, 4, -0.28f, 0.92f),
        Resident(Faces.frog, "sapo", R.string.play_frog, 0.8f, 2, 0.12f, 0.98f),
        Resident(Faces.owl, "coruja", R.string.play_owl, 0.95f, 1, 0.02f, 0.96f),
        Resident(Faces.pig, "porquinho", R.string.play_pig, 0.66f, 2, 0.43f, 1f),
    )
    private val grains = Grains(1_200)
    private val under = arrayOfNulls<Resident>(FINGERS)

    override fun layout() {
        grains.clear()
        val across = if (wide) 4 else 2
        val down = residents.size / across
        val top = ceiling + 4 * dp
        val cellW = (width - 12 * dp) / across
        val cellH = (height - top - 10 * dp) / down
        val radius = min(cellW * 0.40f, cellH * 0.40f)
        residents.forEachIndexed { i, r ->
            // As fileiras não se alinham de todo: bicho em grade parece figurinha.
            val shift = if (wide) 0f else (if (i / across % 2 == 0) -1 else 1) * 7 * dp
            r.critter.place(6 * dp + (i % across + 0.5f) * cellW + shift, top + (i / across + 0.54f) * cellH, radius * r.size)
        }
    }

    override fun greet() = call(residents[2])

    private fun call(r: Resident) {
        r.midi = r.ladder[r.turn++ % r.ladder.size]
        r.critter.call(r.seconds, r.beats, if (reduced) 0.5f else 1f)
        sound.speak(r.toy, r.midi, r.seconds)
        sound.strike(0, bar(r.midi), 0.7f)
        val c = r.critter
        repeat(some(46)) {
            val side = dice.signed()
            grains.add(
                c.x + side * c.radius * 0.7f, c.y + c.radius * 0.98f, side * 120 * dp, -dice.between(20f, 130f) * dp, speck,
                ink.note(r.midi),
                0.8f, 0.35f, dice.between(0.5f, 1.2f), 2.2f, 420 * dp,
            )
        }
    }

    /** A mesma nota em uma oitava que a lâmina de madeira toca bem. */
    private fun bar(midi: Int): Int {
        var m = midi
        while (m < 52) m += 12
        while (m > 79) m -= 12
        return m
    }

    private fun nearest(x: Float, y: Float) = residents.minBy { hypot(it.critter.x - x, it.critter.y - y) }

    override fun down(finger: Int, x: Float, y: Float) {
        val r = nearest(x, y)
        under[finger] = r
        call(r)
    }

    override fun move(finger: Int, x: Float, y: Float) {
        val r = nearest(x, y)
        if (r !== under[finger] && hypot(r.critter.x - x, r.critter.y - y) < r.critter.radius) down(finger, x, y)
    }

    override fun up(finger: Int) {
        under[finger] = null
    }

    override fun step(dt: Float): Boolean {
        var busy = false
        for (r in residents) if (r.critter.step(dt)) busy = true
        grains.step(dt)
        return busy || grains.count > 0
    }

    override fun fill(mesh: GrainMesh) {
        for (r in residents) {
            val c = r.critter
            // Um punhado de areia embaixo de cada um: é onde ele senta e de onde ele pula.
            val total = some(110)
            for (i in 0 until total) {
                val t = (i + 0.5f) / total * 2 - 1
                val thick = (1 - t * t) * 7 * dp
                mesh.dot(
                    c.x + t * c.radius * 0.95f, c.y + c.radius * 1.04f - hash(i) * thick + 3 * dp, speck,
                    fade(ink.resting, 0.35f + 0.55f * (1 - abs(t))),
                )
            }
        }
        for (r in residents) r.critter.draw(mesh, ink, r.midi, speck, dp)
        grains.draw(mesh, ink)
        for (r in residents) voiceRings(mesh, r)
    }

    /** O som saindo da boca, em arcos que crescem. */
    private fun voiceRings(mesh: GrainMesh, r: Resident) {
        val c = r.critter
        if (c.heat < 0.05f) return
        val tint = ink.note(r.midi)
        for (side in -1..1 step 2) for (k in 0 until 3) {
            val radius = c.radius * (1.06f + 0.11f * k)
            val total = (radius * 0.62f / (1.9f * dp)).toInt()
            for (i in 0 until total) {
                val a = ((i / (total - 1f)) - 0.5f) * 0.62f + 0.12f
                val px = c.x + side * cos(a) * radius
                if (px < 0 || px > width) continue
                mesh.dot(px, c.y + sin(a) * radius, speck * (0.6f + 0.6f * hash(i + 31 * k)), fade(tint, c.heat * (0.85f - 0.25f * k)))
            }
        }
    }

    override val spots: List<Spot> get() = residents.map { r -> Spot(r.label, r.critter.x, r.critter.y, r.critter.radius) { call(r) } }
}
