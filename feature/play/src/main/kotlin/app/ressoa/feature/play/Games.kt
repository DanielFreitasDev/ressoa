package app.ressoa.feature.play

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private val shapeLabels = intArrayOf(
    R.string.play_shape_round, R.string.play_shape_triangle, R.string.play_shape_square, R.string.play_shape_blade,
    R.string.play_shape_cross,
    R.string.play_shape_star,
)

/** Repita a sequência: as pedras acendem em ordem e a criança repete. A cada acerto a fila ganha mais uma. */
internal class SequenceGame(sound: KidSound) : Game(sound, seed = 61) {
    private val all = NOTES.mapIndexed { i, midi -> Stone(Shape.entries[i], midi, 300 + i) }
    private var used = 4
    private val line = ArrayList<Int>()
    private var at = 0

    /** A pedra que falta tocar. */
    val expected: Stone? get() = if (waiting) all[line[at]] else null
    val stones: List<Stone> get() = all.subList(0, used)
    val length: Int get() = line.size

    override fun layout() {
        val margin = 14 * dp
        val top = ceiling + margin
        val bottom = height - margin
        val places = zigzag(used, margin, top, width - margin, bottom, 124 * dp)
        stones.forEachIndexed { i, s ->
            s.x = places[i * 3]
            s.y = places[i * 3 + 1]
            s.radius = places[i * 3 + 2]
        }
    }

    override fun greet() {
        line.clear()
        forgetCues()
        super.greet()
    }

    override fun round() {
        val more = (4 + wins / WINS_PER_STONE).coerceAtMost(all.size)
        if (more != used) {
            used = more
            layout()
            arrangement++
        }
        // Longa demais, a fila recomeça curta: lembrar oito já é muito para quem tem quatro anos.
        if (line.size >= LONGEST) line.clear()
        var next = (dice.next() * used).toInt().coerceAtMost(used - 1)
        if (line.lastOrNull() == next) next = (next + 1) % used
        line += next
        show(0.5f)
    }

    private fun show(delay: Float) {
        waiting = false
        forgetCues()
        at = 0
        line.forEachIndexed { i, stone -> after(delay + i * BEAT) { say(all[stone]) } }
        after(delay + line.size * BEAT) { yourTurn() }
    }

    private fun say(stone: Stone) {
        stone.ring()
        sound.strike(voiceOf(stone.shape), stone.midi, 0.8f)
    }

    override fun hint() {
        val stone = all[line[at]]
        hand.show(stone.x, stone.y + stone.radius * 0.1f)
        after(0.7f) { say(stone) }
    }

    override fun down(finger: Int, x: Float, y: Float) {
        val stone = stones.filter { it.holds(x, y, 1.25f) }.minByOrNull { hypot(it.x - x, it.y - y) } ?: return
        touched()
        say(stone)
        if (!waiting) return
        if (stone !== all[line[at]]) {
            // Sem castigo: a certa soa de novo e o jogo continua esperando no mesmo lugar.
            val right = all[line[at]]
            forgetCues()
            after(0.75f) { say(right) }
            return
        }
        forgetCues()
        burst(stone.x, stone.y, stone.radius, stone.midi, 40)
        at++
        if (at == line.size) win(stone.midi)
    }

    override fun move(finger: Int, x: Float, y: Float) = Unit
    override fun up(finger: Int) = Unit

    override fun play(dt: Float): Boolean {
        var busy = false
        for (s in stones) if (s.step(dt)) busy = true
        return busy
    }

    override fun covers(x: Float, y: Float) = stones.any { it.holds(x, y, 1.08f) }
    override fun pieces(mesh: GrainMesh) = stones.forEach { it.draw(mesh, ink, speck, dp, some(100) / 100f, 9_000 / used) }

    override val spots: List<Spot> get() = stones.map { s -> Spot(shapeLabels[s.shape.ordinal], s.x, s.y, s.radius) { down(0, s.x, s.y) } }

    private companion object {
        /** Dó, mi, sol e lá, e depois dó e ré de cima. */
        val NOTES = intArrayOf(60, 64, 67, 69, 72, 74)
        const val WINS_PER_STONE = 4
        const val LONGEST = 8
        const val BEAT = 0.62f
    }
}

/**
 * Grave ou agudo: os dois bichos se apresentam, cada um com a sua nota; depois soa uma delas e a criança mostra de quem é. As notas
 * vão ficando mais perto uma da outra.
 */
internal class HighLowGame(sound: KidSound) : Game(sound, seed = 62, Voices.highLow) {
    private val big = Critter(Faces.elephant, 401, jawTop = -0.06f, closed = 0.94f)
    private val small = Critter(Faces.bird, 402, jawTop = -0.26f, closed = 0.45f)
    private var pebbleX = 0f
    private var pebbleY = 0f
    private var pebble = 9f

    /** O som da vez é o grave. */
    var low = true
        private set
    private val pair get() = PAIRS[(wins / 2).coerceAtMost(PAIRS.lastIndex)]
    private val midi get() = if (low) pair.first else pair.second
    private var streak = 0
    private var solved = false

    override fun layout() {
        val tall = height - ceiling
        if (wide) {
            val r = min(tall * 0.42f, width * 0.19f)
            big.place(width * 0.25f, ceiling + tall * 0.50f, r)
            small.place(width * 0.80f, ceiling + tall * 0.62f, r * 0.36f)
            pebbleX = width * 0.57f
            pebbleY = ceiling + tall * 0.40f
        } else {
            val r = min(width * 0.36f, tall * 0.25f)
            big.place(width * 0.47f, ceiling + tall * 0.72f, r)
            small.place(width * 0.78f, ceiling + tall * 0.33f, r * 0.36f)
            pebbleX = width * 0.32f
            pebbleY = ceiling + tall * 0.20f
        }
    }

    override fun greet() {
        forgetCues()
        streak = 0
        super.greet()
    }

    override fun round() {
        solved = false
        val next = dice.next() < 0.5f
        // Três iguais seguidos ensinariam a tocar sempre no mesmo.
        streak = if (next == low) streak + 1 else 0
        low = if (streak >= 2) !next else next
        if (streak >= 2) streak = 0
        after(0.35f) { sing(big, pair.first) }
        after(1.15f) { sing(small, pair.second) }
        after(2.15f) { ask() }
        after(2.6f) { yourTurn() }
    }

    private fun sing(critter: Critter, note: Int) {
        critter.call(0.55f, 1, if (critter === big) 0.35f else 1.2f)
        sound.strike(VOICE, note, 0.85f)
    }

    private fun ask() {
        pebble = 0f
        sound.strike(VOICE, midi, 0.85f)
    }

    override fun hint() {
        ask()
        val right = if (low) big else small
        after(0.5f) { hand.show(right.x, right.y + right.radius * 0.15f) }
    }

    override fun down(finger: Int, x: Float, y: Float) {
        touched()
        if (hypot(x - pebbleX, y - pebbleY) < 60 * dp) return ask()
        val toBig = hypot(x - big.x, y - big.y) / big.radius
        val toSmall = hypot(x - small.x, y - small.y) / (small.radius * 1.6f)
        if (min(toBig, toSmall) > 1.25f) return
        val chosen = if (toBig < toSmall) big else small
        sing(chosen, if (chosen === big) pair.first else pair.second)
        if (!waiting) return
        forgetCues()
        if ((chosen === big) == low) {
            burst(chosen.x, chosen.y, chosen.radius, midi, 90)
            solved = true
            win(midi)
        } else after(1f) { ask() }
    }

    override fun move(finger: Int, x: Float, y: Float) = Unit
    override fun up(finger: Int) = Unit

    override fun play(dt: Float): Boolean {
        val a = big.step(dt)
        val b = small.step(dt)
        if (pebble < RIPPLES) pebble += dt
        return a || b || pebble < RIPPLES
    }

    override fun covers(x: Float, y: Float) = hypot(x - big.x, y - big.y) < big.radius * 1.06f ||
        hypot(x - small.x, y - small.y) < small.radius * 1.15f || hypot(x - pebbleX, y - pebbleY) < 76 * dp

    override fun pieces(mesh: GrainMesh) {
        big.draw(mesh, ink, pair.first, speck, dp)
        small.draw(mesh, ink, pair.second, speck, dp)
        // A pedra que guarda o som. Sem cor, para o ouvido resolver; as ondas são largas no grave e apertadas no agudo.
        val color = ink.grain
        for (i in 0 until some(230)) {
            val a = hash(i) * 2 * PI.toFloat()
            val r = 17 * dp * kotlin.math.sqrt(hash(i + 500))
            mesh.dot(pebbleX + cos(a) * r, pebbleY + sin(a) * r, speck, fade(color, if (pebble < RIPPLES) 1f else 0.7f))
        }
        val length = lerp(23f, 6.5f, (midi - 48) / 36f) * dp
        val front = 22 * dp + min(pebble, 1f) * 130 * dp
        val fading = smooth(0f, 0.08f, pebble) * (1 - smooth(RIPPLES - 0.5f, RIPPLES, pebble))
        val power = if (pebble < RIPPLES) exp(-pebble * 1.3f) * fading else 0f
        var r = 25 * dp
        while (r < 74 * dp) {
            // Paradas, as ondas ficam só como um sulco leve: dá para ver que ali mora um som.
            val near = if (r < front) power else 0f
            val total = some((r * 3.6f / dp).toInt())
            val shift = if (near > 0) sin(pebble * 26f + r / length) * 1.6f * dp * near else 0f
            for (i in 0 until total) {
                val a = (i + hash(i)) / total * 2 * PI.toFloat()
                val reach = r + shift + (hash(i + r.toInt()) - 0.5f) * 1.6f * dp
                mesh.dot(
                    pebbleX + cos(a) * reach, pebbleY + sin(a) * reach, speck * (0.8f + 0.4f * near),
                    fade(mix(ink.resting, color, near * 2), 0.35f * (1 - r / (90 * dp)) + near),
                )
            }
            r += if (power > 0f || solved) length else 13 * dp
        }
    }

    override val spots: List<Spot>
        get() = listOf(
            Spot(R.string.play_big, big.x, big.y, big.radius) { down(0, big.x, big.y) },
            Spot(R.string.play_small, small.x, small.y, small.radius) { down(0, small.x, small.y) },
            Spot(R.string.play_listen, pebbleX, pebbleY, 34 * dp) { down(0, pebbleX, pebbleY) },
        )

    /** Para os testes: onde tocar para acertar ou errar. */
    fun place(right: Boolean): Pair<Float, Float> = (if (right == low) big else small).let { it.x to it.y }

    private companion object {
        const val VOICE = 1
        const val RIPPLES = 2.2f
        val PAIRS = listOf(48 to 84, 52 to 81, 55 to 76, 57 to 74, 60 to 72, 62 to 69, 64 to 67)
    }
}

/** Ache a nota: a pedra de cima soa na cor dela, e uma das de baixo, todas cinza, soa igual. Tocar mostra a cor de cada uma. */
internal class FindGame(sound: KidSound) : Game(sound, seed = 63) {
    private var target = Stone(Shape.ROUND, 60, 1)
    private val _choices = ArrayList<Stone>()
    val choices: List<Stone> get() = _choices
    var right: Stone = target
        private set
    private var rounds = 0

    override fun layout() {
        if (_choices.isEmpty()) return
        val margin = 14 * dp
        val top = ceiling + 10 * dp
        val tall = height - top
        val from: Float
        if (wide) {
            target.radius = min(tall * 0.30f, 118 * dp)
            target.x = width * 0.19f
            target.y = top + tall * 0.48f
            val places = zigzag(_choices.size, width * 0.38f, top, width - margin, height - margin, 100 * dp)
            put(places)
            return
        }
        target.radius = min(width * 0.21f, tall * 0.16f)
        target.x = width / 2
        target.y = top + target.radius * 1.12f
        from = target.y + target.radius * 1.5f
        put(zigzag(_choices.size, margin, from, width - margin, height - margin, 100 * dp))
    }

    private fun put(places: FloatArray) = _choices.forEachIndexed { i, s ->
        s.x = places[i * 3]
        s.y = places[i * 3 + 1]
        s.radius = places[i * 3 + 2]
    }

    override fun greet() {
        rounds = 0
        forgetCues()
        super.greet()
    }

    override fun round() {
        val count = (3 + wins / 3).coerceAtMost(6)
        val shape = SHAPES[rounds++ % SHAPES.size]
        val notes = pick(count, apart = (4 - wins / 3).coerceIn(1, 3))
        _choices.clear()
        notes.forEachIndexed { i, midi -> _choices += Stone(shape, midi, 700 + rounds * 10 + i) }
        right = _choices[(dice.next() * count).toInt().coerceAtMost(count - 1)]
        target = Stone(shape, right.midi, 990 + rounds)
        layout()
        arrangement++
        after(0.45f) { say(target) }
        after(1.1f) { yourTurn() }
    }

    /** Notas da escala com pelo menos [apart] degraus entre elas, para começar fácil de distinguir. */
    private fun pick(count: Int, apart: Int): List<Int> {
        val ladder = voices.scale.notesBetween(55, 84)
        var gap = apart
        while ((count - 1) * gap >= ladder.size) gap--
        val first = (dice.next() * (ladder.size - (count - 1) * gap)).toInt()
        val notes = MutableList(count) { ladder[first + it * gap] }
        for (i in count - 1 downTo 1) {
            val j = (dice.next() * (i + 1)).toInt().coerceAtMost(i)
            notes[i] = notes[j].also { notes[j] = notes[i] }
        }
        return notes
    }

    private fun say(stone: Stone) {
        stone.ring()
        sound.strike(voiceOf(stone.shape), stone.midi, 0.8f)
    }

    override fun hint() {
        say(target)
        after(0.7f) { hand.show(right.x, right.y + right.radius * 0.1f) }
    }

    override fun down(finger: Int, x: Float, y: Float) {
        touched()
        if (target.holds(x, y)) return say(target)
        val stone = _choices.filter { it.holds(x, y, 1.25f) }.minByOrNull { hypot(it.x - x, it.y - y) } ?: return
        say(stone)
        if (!waiting) return
        forgetCues()
        if (stone === right) {
            target.ring()
            burst(stone.x, stone.y, stone.radius, stone.midi, 70)
            burst(target.x, target.y, target.radius, stone.midi, 90)
            win(stone.midi)
        } else after(0.95f) { say(target) }
    }

    override fun move(finger: Int, x: Float, y: Float) = Unit
    override fun up(finger: Int) = Unit

    override fun play(dt: Float): Boolean {
        // A pergunta continua acesa enquanto espera: é a cor que a criança procura.
        var busy = target.step(dt, glow = if (waiting) 0.55f else 0f)
        for (s in _choices) if (s.step(dt)) busy = true
        return busy
    }

    override fun covers(x: Float, y: Float) = target.holds(x, y, 1.08f) || _choices.any { it.holds(x, y, 1.08f) }

    override fun pieces(mesh: GrainMesh) {
        val quality = some(100) / 100f
        target.draw(mesh, ink, speck, dp, quality)
        _choices.forEach { it.draw(mesh, ink, speck, dp, quality, 8_000 / _choices.size) }
    }

    override val spots: List<Spot>
        get() = listOf(Spot(R.string.play_listen, target.x, target.y, target.radius) { down(0, target.x, target.y) }) +
            _choices.mapIndexed { i, s -> Spot(R.string.play_stone, s.x, s.y, s.radius, i + 1) { down(0, s.x, s.y) } }

    private companion object {
        val SHAPES = listOf(Shape.ROUND, Shape.TRIANGLE, Shape.SQUARE, Shape.STAR)
    }
}
