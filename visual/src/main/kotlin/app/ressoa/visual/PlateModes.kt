package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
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

    /**
     * Quatro números por modo escolhido: a, b, sinal e peso. Pronto para o shader. A segunda metade é a figura que está chegando: no
     * quadro da troca o desenho ainda é o antigo, e a areia já precisa saber para onde vai.
     */
    val selected = FloatArray(SELECTED * 4 * 2)
    var count = 0
        private set
    var nextCount = 0
        private set
    var nextHalfWave = 1f
        private set

    /** A música trocou de figura neste quadro. */
    var changed = false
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

    /** A nota dessa figura, sem as oitavas que a subida acrescenta: é ela que dá a cor. */
    var figureMidi = 60.0
        private set
    private val sparse = SparseLead()
    private val tally = FloatArray(128)

    /** A nota do drop, lida na partitura no instante em que ele cai, ou -1. */
    private var dropNote = -1

    /** De 0 a 1, quanto o que soa junto está em atrito. */
    private var strain = 0f
    private var lastBuild = 0f

    /** Segundos desde que ela mudou. */
    var figureAge = 0f
        private set

    /** A frequência da figura de antes do primeiro som, ou nulo depois dele: a partir daí fica a última que soou. */
    private var idleHz: Double? = 0.0

    /** A figura mudou neste quadro sem som nenhum: a areia não tem como andar até ela. */
    var changedAtRest = false
        private set

    /** Ainda não se sabe que figura mostrar: nada soou, e a frequência da última vez não chegou. */
    val blank: Boolean get() = idleHz == 0.0

    fun update(frame: SoundFrame, dt: Float = frame.delta) {
        target.fill(0f)
        lead.update(frame, dt)
        changed = false
        val energy = if (lead.active) followMusic(frame, dt) else followVoices(frame)
        if (energy > 0f) for (i in target.indices) target[i] = target[i] / energy
        if (energy > 0f) idleHz = null
        changedAtRest = idleHz != null && frame.idleHz != idleHz
        if (changedAtRest) {
            idleHz = frame.idleHz
            if (frame.idleHz > 0) excite(frame.idleHz, 1f)
            target.copyInto(weight)
        }
        val rubs = if (frame.score != null || frame.fromFile) frame.tension else discord(frame)
        // Tétrades suaves ainda são repouso: a figura só se torce quando o acorde pede para sair dali.
        strain += (((rubs - 0.3f) / 0.7f).coerceIn(0f, 1f) - strain) * (1f - exp(-dt / 0.20f))
        // A placa tem inércia: o desenho antigo some enquanto o novo cresce. Em silêncio o último desenho fica.
        if (energy > 0.001f) {
            // No drop não há passagem: a figura nova já está lá quando a areia cai.
            val k = if (lead.active && lead.sinceDrop < 0.4f && figureAge == 0f) 1f else 1f - exp(-dt / 0.09f)
            for (i in weight.indices) weight[i] += (target[i] - weight[i]) * k
        }
        count = select(weight, 0)
        halfWave = wave
        if (changed) {
            nextCount = select(target, SELECTED)
            nextHalfWave = wave
        }
    }

    /**
     * Com a música inteira soando, uma nota só faz a figura: dez vozes disputando os modos dariam uma mancha. Na subida antes do drop as
     * linhas vão ficando mais finas, um degrau de cada vez, e no drop a figura abre de novo.
     */
    private fun followMusic(frame: SoundFrame, dt: Float): Float {
        figureAge += dt
        val climb = (frame.build * CLIMB_STEPS).toInt().toDouble() / CLIMB_STEPS
        sparse.update(frame)
        if (lead.dropped) dropNote = firstNote(frame)
        val midi = when {
            dropNote >= 0 && lead.sinceDrop < DROP_HOLD -> dropNote.toDouble()
            sparse.active -> sparse.midi
            else -> lead.midi
        }
        val wanted = if (midi >= 0) Pitch.midiToHz(midi) * 2.0.pow(climb * CLIMB_OCTAVES) else 0.0
        // Sem partitura, as notas do drop chegam uns milésimos depois dele: vale esperar por elas para trocar uma vez só.
        val ready = figureAge >= SHORTEST && lead.sinceDrop > 0.03f && !dropIsNear(frame, dt) || lead.dropped && dropNote >= 0
        lastBuild = frame.build
        if (wanted > 0.0 && wanted != figureHz && (figureHz == 0.0 || ready)) {
            figureHz = wanted
            figureMidi = midi
            figureAge = 0f
            changed = true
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

    /**
     * A nota que vai mandar no segundo que começa agora, ou -1. O ouvido só a separa das outras depois de um tempo, e no drop a areia
     * precisa saltar já na direção da figura certa.
     */
    private fun firstNote(frame: SoundFrame): Int {
        val score = frame.score ?: return -1
        val from = frame.tick - Song.PPQ / 16
        val until = frame.tick + frame.bpm / 60 * Song.PPQ
        tally.fill(0f)
        var best = -1
        var i = score.firstFrom(from)
        while (i < score.size && score.start[i] < until) {
            val note = score.pitch[i] + frame.transpose
            if (frame.mutedTracks ushr score.track[i] and 1 == 0 && note in tally.indices) {
                val lasts = min(score.end[i].toDouble(), until) - score.start[i]
                tally[note] += weight(score.role(i)) * sqrt(score.velocity[i]) * lasts.toFloat()
                if (tally[note] > 0f && (best < 0 || tally[note] > tally[best])) best = note
            }
            i++
        }
        return best
    }

    private fun weight(role: Role) = when (role) {
        Role.MELODY -> 1f
        Role.COUNTER, Role.BASS -> 0.45f
        Role.SUB, Role.HARMONY, Role.ARPEGGIO -> 0.3f
        Role.PAD -> 0.2f
        Role.DRUMS, Role.EFFECTS -> 0f
    }

    /** Nos últimos instantes da subida a figura espera: trocada agora, ela seguraria a do drop. */
    private fun dropIsNear(frame: SoundFrame, dt: Float): Boolean {
        val climbed = frame.build - lastBuild
        return frame.build > 0.5f && climbed > 0f && (1f - frame.build) / climbed * dt < SHORTEST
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

    /** O maior atrito entre duas ondas que soam juntas. Uma só, oitavas, quintas e terças não têm nenhum, ou quase. */
    private fun discord(frame: SoundFrame): Float {
        var worst = 0f
        for (i in 0 until frame.voiceCount) for (k in 0 until i) {
            val a = frame.voices[i]
            val b = frame.voices[k]
            if (a.noise > 0.5f || b.noise > 0.5f || a.role == Role.DRUMS || b.role == Role.DRUMS) continue
            val apart = abs(12 * log2(a.hz / b.hz)) % 12
            val n = apart.toInt()
            val rub = RUB[n] + (RUB[(n + 1) % 12] - RUB[n]) * (apart - n).toFloat()
            // A mais fraca das duas diz quanto o atrito se ouve.
            worst = max(worst, rub * min(1f, 2f * min(a.level, b.level) / max(max(a.level, b.level), 1e-3f)))
        }
        return worst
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

    /** Escolhe os modos mais fortes de [weight], grava-os a partir da vaga [first] e diz quantos são. A meia onda deles fica em [wave]. */
    private fun select(weight: FloatArray, first: Int): Int {
        var count = 0
        var floor = 0f
        repeat(SELECTED) {
            var best = -1
            var bestWeight = 1e-5f
            for (i in weight.indices) {
                val w = weight[i]
                if (w > bestWeight && !taken(i, count)) {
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
            val at = (first + k) * 4
            selected[at] = m.a.toFloat()
            selected[at + 1] = m.b.toFloat()
            // Em repouso as duas metades do modo pesam igual e a figura tem os oito lados iguais. O atrito desequilibra as duas: as linhas
            // se torcem, e a simetria das diagonais se perde.
            selected[at + 2] = m.sign * (1f - TWIST * strain)
            selected[at + 3] = w * m.phase
            order += m.order * w * w
            total += w * w
        }
        wave = if (total > 0) (1.0 / sqrt(order / total)).toFloat().coerceIn(0.02f, 1f) else 1f
        return count
    }

    private val picked = IntArray(SELECTED)
    private var wave = 1f

    private fun taken(i: Int, count: Int): Boolean {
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
        private const val DROP_HOLD = 1.6f
        private const val TWIST = 0.6f

        /** Quanto cada distância em semitons arranha, de uníssono a sétima maior. */
        private val RUB = floatArrayOf(0f, 1f, 0.45f, 0.08f, 0.04f, 0f, 0.8f, 0f, 0.08f, 0.06f, 0.35f, 0.7f)
        private const val CLIMB_STEPS = 8
        private const val CLIMB_OCTAVES = 1.6
    }
}

/**
 * Quem escolhe a figura quando quase nada soa. Em um piano calmo cada nota da melodia é um acontecimento, e esperar a mais ouvida dos
 * últimos segundos deixaria a placa parada enquanto a música anda.
 */
internal class SparseLead {
    /** Verdade com menos de umas três notas por segundo e sem bumbo. */
    var active = false
        private set

    /** A última nota que entrou na voz mais importante, ou -1. */
    var midi = -1.0
        private set
    private var perSecond = 0f
    private var rank = 9
    private var age = 0f

    fun update(frame: SoundFrame) {
        if (frame.fromFile || frame.score?.hasKicks != false) {
            active = false
            midi = -1.0
            return
        }
        age += frame.delta
        var newest: SoundVoice? = null
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.releasing || v.age > frame.delta || rank(v.role) > 4) continue
            val best = newest
            if (best == null || rank(v.role) < rank(best.role) || v.role == best.role && v.hz > best.hz) newest = v
        }
        perSecond *= exp(-frame.delta / MEMORY)
        if (newest != null) {
            perSecond += 1f / MEMORY
            // O acompanhamento só toma a figura quando a melodia faz uma pausa longa.
            if (rank(newest.role) <= rank || age > 1.5f) {
                midi = Pitch.hzToMidi(newest.hz)
                rank = rank(newest.role)
                age = 0f
            }
        }
        active = midi >= 0 && perSecond < if (active) 4.5f else 3.5f
    }

    private fun rank(role: Role) = when (role) {
        Role.MELODY -> 0
        Role.COUNTER -> 1
        Role.HARMONY, Role.ARPEGGIO -> 2
        Role.PAD -> 3
        Role.BASS, Role.SUB -> 4
        Role.DRUMS, Role.EFFECTS -> 9
    }

    private companion object {
        const val MEMORY = 2f
    }
}
