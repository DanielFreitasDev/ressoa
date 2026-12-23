package app.ressoa.visual

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Modos de vibração de uma placa quadrada presa pelo centro.
 *
 * Cada modo é um desenho de ondas paradas: `cos(aπx)·cos(bπy) ± cos(bπx)·cos(aπy)`. Uma frequência excita mais os modos
 * vizinhos a ela, como em uma placa de verdade, então o desenho passa de um para outro sem saltos quando a frequência anda.
 */
class PlateModes {
    private class Mode(val a: Int, val b: Int, val sign: Float, val order: Double, val phase: Float)

    private val modes = buildList {
        for (a in 0..MAX_ORDER) for (b in 0..a) {
            if (a == 0) continue
            val n = (a * a + b * b).toDouble()
            // Com a = b só existe a soma.
            val flip = if ((a * 7 + b * 13) % 3 == 0) -1f else 1f
            if (a != b) add(Mode(a, b, -1f, n, flip))
            add(Mode(a, b, 1f, n, -flip))
        }
    }
    private val target = FloatArray(modes.size)
    private val weight = FloatArray(modes.size)

    /** Quatro números por modo escolhido: a, b, sinal e peso. Pronto para o shader. */
    val selected = FloatArray(SELECTED * 4)
    var count = 0
        private set

    /** Meia onda típica do desenho atual, em unidades da placa (a tela tem 2 de largura). */
    var halfWave = 1f
        private set

    /** Ordem da placa para uma frequência. Cresce menos que na física, para 22 kHz ainda caber em linhas visíveis. */
    fun order(hz: Double): Double = ORDER_AT_60 * (hz.coerceAtLeast(0.5) / 60.0).pow(EXPONENT)

    /** Quem escolhe a figura na música. Ela leva quase meio segundo para se formar: trocada logo, só se veria poeira. */
    val lead = MusicLead(hold = 1.2f)

    /** Frequência da figura que a música desenha agora, ou 0 fora dela. */
    var figureHz = 0.0
        private set
    private var lastBuild = 0f

    /** Segundos desde que ela mudou. */
    var figureAge = 0f
        private set

    fun update(frame: SoundFrame) {
        target.fill(0f)
        lead.update(frame)
        val energy = if (lead.active) followMusic(frame) else followVoices(frame)
        if (energy > 0f) for (i in target.indices) target[i] = target[i] / energy
        if (energy == 0f && count == 0) {
            excite(frame.idleHz, 1f)
            target.copyInto(weight)
        }
        // A placa tem inércia: o desenho antigo some enquanto o novo cresce. Em silêncio o último desenho fica.
        if (energy > 0.001f) {
            // No drop não há passagem: a figura nova já está lá quando a areia cai.
            val k = if (lead.active && lead.sinceDrop < 0.4f && figureAge == 0f) 1f else 1f - exp(-frame.delta / 0.09f)
            for (i in weight.indices) weight[i] += (target[i] - weight[i]) * k
        }
        select()
    }

    /**
     * Com a música inteira soando, uma nota só faz a figura: dez vozes disputando os modos dariam uma mancha. Na subida antes do drop as
     * linhas vão ficando mais finas, um degrau de cada vez, e no drop a figura abre de novo.
     */
    private fun followMusic(frame: SoundFrame): Float {
        figureAge += frame.delta
        val climb = (frame.build * CLIMB_STEPS).toInt().toDouble() / CLIMB_STEPS
        val wanted = lead.hz * 2.0.pow(climb * CLIMB_OCTAVES)
        // As notas do drop chegam uns milésimos depois dele: vale esperar por elas para trocar uma vez só.
        val ready = figureAge >= SHORTEST && lead.sinceDrop > 0.03f && !dropIsNear(frame)
        lastBuild = frame.build
        if (wanted > 0.0 && wanted != figureHz && (figureHz == 0.0 || ready)) {
            figureHz = wanted
            figureAge = 0f
        }
        if (figureHz == 0.0) return 0f
        excite(figureHz, 1f)
        val timbre = 0.5f
        if (lead.square > 0f || lead.triangle > 0f) excite(figureHz * 3, timbre * (lead.square * 0.42f + lead.triangle * 0.16f))
        if (lead.saw > 0f) {
            excite(figureHz * 2, timbre * lead.saw * 0.5f)
            excite(figureHz * 3, timbre * lead.saw * 0.3f)
        }
        return 1f
    }

    /** Nos últimos instantes da subida a figura espera: trocada agora, ela seguraria a do drop. */
    private fun dropIsNear(frame: SoundFrame): Boolean {
        val climbed = frame.build - lastBuild
        return frame.build > 0.5f && climbed > 0f && (1f - frame.build) / climbed * frame.delta < SHORTEST
    }

    /** Ondas e notas ao vivo: tudo que soa entra no desenho. */
    private fun followVoices(frame: SoundFrame): Float {
        figureHz = 0.0
        var energy = 0f
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.level <= 0f) continue
            energy += v.level
            // Os harmônicos do timbre excitam desenhos mais finos: trocar de onda muda a figura.
            excite(v.hz, v.level)
            if (v.triangle > 0f) excite(v.hz * 3, v.level * v.triangle * 0.16f)
            if (v.square > 0f) {
                excite(v.hz * 3, v.level * v.square * 0.42f)
                excite(v.hz * 5, v.level * v.square * 0.22f)
            }
            if (v.saw > 0f) {
                excite(v.hz * 2, v.level * v.saw * 0.5f)
                excite(v.hz * 3, v.level * v.saw * 0.3f)
            }
        }
        return energy
    }

    private fun excite(hz: Double, level: Float) {
        val wanted = order(hz.coerceAtMost(22_000.0))
        // Quanto mais agudo, mais modos existem perto uns dos outros. A ressonância se estreita junto, para sempre
        // sobrarem poucos: com muitos ao mesmo tempo a figura vira ruído.
        val sharpness = max(MIN_SHARPNESS, wanted / 2.6)
        // Somas e diferenças não se misturam: juntas, quebrariam a simetria de quatro lados. Conforme a frequência
        // sobe, a placa alterna entre as duas famílias, com uma passagem curta entre elas.
        val turn = sin(ln(wanted) * 4.3 + 0.9)
        val plus = (0.5 + 0.5 * tanh(turn * 9.0)).toFloat()
        for (i in modes.indices) {
            val m = modes[i]
            val r = wanted / m.order
            if (r > 4.0 || r < 0.25) continue
            val gap = 1.0 - r * r
            val response = 1.0 / sqrt(gap * gap + (r / sharpness) * (r / sharpness)) / sharpness
            val family = if (m.a == m.b) 1f else if (m.sign > 0) plus else 1f - plus
            // Elevar ao quadrado realça quem está perto da ressonância e limpa o desenho.
            target[i] += (response * response).toFloat() * level * family * if (m.a == m.b) plus else 1f
        }
    }

    private fun select() {
        count = 0
        var floor = 0f
        repeat(SELECTED) {
            var best = -1
            var bestWeight = 1e-5f
            for (i in weight.indices) {
                val w = weight[i]
                if (w > bestWeight && !taken(i)) {
                    best = i
                    bestWeight = w
                }
            }
            if (best < 0) return@repeat
            if (count == 0) floor = bestWeight * 0.02f
            if (bestWeight < floor) return@repeat
            picked[count] = best
            count++
        }
        var sum = 0f
        for (k in 0 until count) sum += weight[picked[k]] * weight[picked[k]]
        val scale = if (sum > 0f) 1f / sqrt(sum) else 0f
        var order = 0.0
        var total = 0.0
        for (k in 0 until count) {
            val m = modes[picked[k]]
            val w = weight[picked[k]] * scale
            selected[k * 4] = m.a.toFloat()
            selected[k * 4 + 1] = m.b.toFloat()
            selected[k * 4 + 2] = m.sign
            selected[k * 4 + 3] = w * m.phase
            order += m.order * w * w
            total += w * w
        }
        halfWave = if (total > 0) (1.0 / sqrt(order / total)).toFloat().coerceIn(0.02f, 1f) else 1f
    }

    private val picked = IntArray(SELECTED)
    private fun taken(i: Int): Boolean {
        for (k in 0 until count) if (picked[k] == i) return true
        return false
    }

    /** Deslocamento da placa em um ponto, com sinal; o shader faz a mesma conta. Serve aos testes e ao ícone do app. */
    fun displacement(x: Double, y: Double): Double {
        var u = 0.0
        for (k in 0 until count) u += selected[k * 4 + 3] * mode(selected[k * 4], selected[k * 4 + 1], selected[k * 4 + 2], x, y)
        return u
    }

    companion object {
        /** Um modo puro da placa em um ponto. As figuras de Chladni são os lugares onde ele vale zero. */
        fun mode(a: Float, b: Float, sign: Float, x: Double, y: Double): Double {
            val p = a * Math.PI
            val q = b * Math.PI
            return cos(p * x) * cos(q * y) + sign * cos(q * x) * cos(p * y)
        }

        const val SELECTED = 10
        private const val MAX_ORDER = 27
        private const val ORDER_AT_60 = 5.0
        private const val EXPONENT = 0.818
        private const val MIN_SHARPNESS = 9.0

        /** Na música, o menor tempo de uma figura, em segundos. */
        const val SHORTEST = 0.55f
        private const val CLIMB_STEPS = 8
        private const val CLIMB_OCTAVES = 1.6
    }
}
