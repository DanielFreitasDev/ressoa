package app.ressoa.feature.play

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tambores vistos de cima, com areia espalhada na pele. Cada pancada acorda os modos da membrana conforme o lugar em que caiu, e
 * a areia corre para as linhas paradas: no meio nascem círculos; na borda, estrelas de diâmetros apontadas para o dedo.
 */
internal class Drums(sound: KidSound) : World(sound, Voices.drums, seed = 23) {
    private inner class Drum(val midi: Int, grains: Int) {
        var x = 0f
        var y = 0f
        var radius = 1f
        val px = FloatArray(grains)
        val py = FloatArray(grains)

        /** Altura do pulo de cada grão, só para o brilho. */
        val hop = FloatArray(grains)
        val field = NodalField(GRID, GRID)
        var force = 0f
        var heat = 0f

        /** Raio da onda que sai do dedo, da borda em diante não existe mais. */
        var wave = 9f
        var hitX = 0f
        var hitY = 0f

        fun spread() {
            for (i in px.indices) {
                val a = dice.next() * 2 * PI.toFloat()
                val r = sqrt(dice.next()) * 0.95f
                px[i] = r * cos(a)
                py[i] = r * sin(a)
            }
        }

        fun strike(hx: Float, hy: Float) {
            val r = min(hypot(hx, hy), 0.97f)
            val rim = smooth(0.3f, 0.8f, r)
            // As duas batidas soam juntas, e o lugar decide quanto de cada uma: a passagem do meio à borda não tem degrau.
            if (rim < 0.85f) sound.strike(MIDDLE, midi, 0.9f * sqrt(1 - rim))
            if (rim > 0.15f) sound.strike(RIM, midi, 0.85f * sqrt(rim))
            val towards = atan2(hy, hx)
            val picked = modes(r)
            field.shape { u, v ->
                val qx = u * 2 - 1
                val qy = v * 2 - 1
                val q = hypot(qx, qy)
                val a = atan2(qy, qx) - towards
                var sum = 0f
                for (k in picked.indices step 2) {
                    val mode = DrumMode.all[picked[k].toInt()]
                    sum += picked[k + 1] * mode.reach(min(q, 1f)) * cos(mode.diameters * a)
                }
                sum
            }
            force = 1f
            heat = 1f
            wave = 0f
            hitX = hx
            hitY = hy
        }

        /** Os dois modos que mais respondem a uma pancada a [r] do centro: número e força, um depois do outro. */
        private fun modes(r: Float): FloatArray {
            val out = FloatArray(4)
            DrumMode.all.forEachIndexed { i, mode ->
                // O modo fundamental move a pele inteira e não tem linha parada: sente-se no som, não na areia.
                if (i == 0) return@forEachIndexed
                val size = 1 - abs(mode.ratio - taste) / 3.2f
                val answer = abs(mode.reach(r)) * max(size, 0.05f)
                if (answer > out[1]) {
                    out[2] = out[0]
                    out[3] = out[1]
                    out[0] = i.toFloat()
                    out[1] = answer
                } else if (answer > out[3]) {
                    out[2] = i.toFloat()
                    out[3] = answer
                }
            }
            out[3] *= 0.06f
            return out
        }

        /** Tambor grande tem espaço para desenhos com mais linhas. */
        private val taste get() = lerp(2.2f, 3.6f, ((radius / dp - 45) / 95).coerceIn(0f, 1f))

        fun step(dt: Float): Boolean {
            heat *= exp(-dt / 0.75f)
            force *= exp(-dt / 0.5f)
            wave += dt * 5.5f
            if (force < 0.01f) {
                force = 0f
                hop.fill(0f)
                return heat > 0.01f
            }
            val e = 1f / (GRID - 1)
            val run = force.coerceAtMost(1f) * dt
            // Logo depois da pancada a areia pula para todo lado. Sem isso, o desenho novo herdaria os buracos do anterior.
            val burst = 2f * (force.coerceAtMost(1f) - 0.55f).coerceAtLeast(0f)
            for (i in px.indices) {
                val u = (px[i] + 1) / 2
                val v = (py[i] + 1) / 2
                val here = field.at(u, v)
                val gx = field.at(u + e, v) - field.at(u - e, v)
                val gy = field.at(u, v + e) - field.at(u, v - e)
                // Perto da linha parada quase nada empurra: é por isso que ela tem grossura e não vira um fio.
                val push = run * 34f * here
                val kick = (0.017f + 0.16f * here + burst) * sqrt(run)
                px[i] += -gx * push + dice.signed() * kick
                py[i] += -gy * push + dice.signed() * kick
                hop[i] = here * force
                val r = hypot(px[i], py[i])
                if (r > 0.965f) {
                    px[i] *= 0.965f / r
                    py[i] *= 0.965f / r
                }
            }
            return true
        }

        fun draw(mesh: GrainMesh) {
            val tint = ink.note(midi)
            val limit = some(px.size)
            for (i in 0 until limit) {
                var gx = px[i]
                var gy = py[i]
                val dx = gx - hitX
                val dy = gy - hitY
                val far = hypot(dx, dy)
                val crest = if (wave < 2.4f) exp(-(far - wave) * (far - wave) * 26f) * (1 - wave / 2.4f) else 0f
                if (far > 0.01f) {
                    gx += dx / far * crest * 0.05f
                    gy += dy / far * crest * 0.05f
                }
                val lift = hop[i]
                val color = mix(ink.resting, tint, heat * 1.3f + crest)
                mesh.dot(
                    x + gx * radius, y + gy * radius - lift * 5 * dp, speck * (0.8f + 0.5f * hash(i) + 0.4f * lift + 0.3f * crest),
                    fade(color, 0.8f + 0.2f * heat),
                )
            }
        }
    }

    private val drums = listOf(Drum(48, 3_600), Drum(55, 1_900), Drum(57, 1_800), Drum(60, 1_050), Drum(64, 950), Drum(67, 900))
    private val fingerDrum = arrayOfNulls<Drum>(FINGERS)
    private val lastX = FloatArray(FINGERS)
    private val lastY = FloatArray(FINGERS)

    override fun layout() {
        val top = ceiling + 6 * dp
        val tall = height - top
        val places = if (wide) WIDE else TALL
        val unit = if (wide) min(tall, width * 0.34f) else min(width, tall * 0.62f)
        val shiftX = width / 2
        val shiftY = top + tall / 2
        drums.forEachIndexed { i, drum ->
            drum.x = shiftX + places[i * 3] * unit
            drum.y = shiftY + places[i * 3 + 1] * unit
            drum.radius = places[i * 3 + 2] * unit
            drum.force = 0f
            drum.heat = 0f
            drum.wave = 9f
            drum.spread()
        }
    }

    override fun greet() = drums[0].strike(0.62f, -0.3f)

    override fun down(finger: Int, x: Float, y: Float) {
        // Fora das peles, vale o tambor mais perto: o dedo da criança nem sempre cai dentro.
        val drum = drums.minBy { hypot(it.x - x, it.y - y) - it.radius }
        fingerDrum[finger] = drum
        lastX[finger] = x
        lastY[finger] = y
        val reach = hypot(x - drum.x, y - drum.y) / drum.radius
        val k = if (reach > 0.95f) 0.95f / reach else 1f
        drum.strike((x - drum.x) / drum.radius * k, (y - drum.y) / drum.radius * k)
    }

    override fun move(finger: Int, x: Float, y: Float) {
        val over = drums.firstOrNull { hypot(it.x - x, it.y - y) < it.radius } ?: return
        if (over !== fingerDrum[finger] || hypot(x - lastX[finger], y - lastY[finger]) > 46 * dp) down(finger, x, y)
    }

    override fun up(finger: Int) {
        fingerDrum[finger] = null
    }

    override fun step(dt: Float): Boolean {
        var busy = false
        for (d in drums) if (d.step(dt)) busy = true
        return busy
    }

    override fun backdrop(scope: DrawScope) = with(scope) {
        val skin = Color(ink.panel)
        val hoop = Color(ink.outline)
        val lug = Color(mix(ink.outline, ink.resting, 0.55f))
        for (d in drums) {
            val at = Offset(d.x, d.y)
            drawCircle(skin, d.radius, at)
            drawCircle(hoop, d.radius + 2.5f * dp, at, style = Stroke(5 * dp))
            drawCircle(lug, d.radius + 5.5f * dp, at, style = Stroke(1 * dp))
            if (d.heat > 0.02f) drawCircle(
                Color(ink.note(d.midi)), d.radius + 2.5f * dp, at, alpha = d.heat.coerceAtMost(1f), style = Stroke(2.2f * dp),
            )
            // As tarraxas que esticam a pele: quanto maior o tambor, mais delas.
            val count = if (d.radius > 100 * dp) 10 else if (d.radius > 66 * dp) 8 else 6
            for (i in 0 until count) {
                val a = (i + 0.5f) * 2 * PI.toFloat() / count
                drawCircle(lug, 2.6f * dp, Offset(d.x + cos(a) * (d.radius + 5 * dp), d.y + sin(a) * (d.radius + 5 * dp)))
            }
        }
    }

    override fun fill(mesh: GrainMesh) = drums.forEach { it.draw(mesh) }

    override val spots: List<Spot>
        get() = drums.mapIndexed { i, d -> Spot(DRUM_LABELS[i], d.x, d.y, d.radius) { d.strike(0.3f, 0.2f) } }

    private companion object {
        const val MIDDLE = 0
        const val RIM = 1
        const val GRID = 56

        /** Centro e raio de cada tambor, do maior ao menor, em volta do meio da área livre. */
        val TALL = floatArrayOf(
            0.02f, 0.46f, 0.335f, -0.27f, -0.14f, 0.205f, 0.245f, -0.10f, 0.195f, -0.32f, -0.57f, 0.135f, 0.02f, -0.60f, 0.125f, 0.345f,
            -0.53f, 0.12f,
        )
        val WIDE = floatArrayOf(
            0.11f, 0.02f, 0.46f, -0.67f, 0.17f, 0.27f, 0.89f, 0.17f, 0.27f, -1.13f, -0.05f, 0.18f, -0.71f, -0.31f, 0.17f, 0.93f, -0.31f,
            0.16f,
        )
        val DRUM_LABELS = intArrayOf(
            R.string.play_drum_1, R.string.play_drum_2, R.string.play_drum_3, R.string.play_drum_4, R.string.play_drum_5,
            R.string.play_drum_6,
        )
    }
}
