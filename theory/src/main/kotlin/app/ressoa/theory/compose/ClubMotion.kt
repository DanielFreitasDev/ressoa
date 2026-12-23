package app.ressoa.theory.compose

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import kotlin.math.pow

/** Transforma os [Motion] de uma camada em curvas da mesa que acompanham a forma. */
internal class ClubMotion(private val sections: List<SectionPlan>, private val cell: Int, private val end: Int) {
    private val stages = ClubStage.letters(sections)

    fun lane(motion: Motion): AutomationLane {
        val points = mutableListOf<AutomationPoint>()
        sections.forEachIndexed { i, section ->
            val drawn = when (motion.shape) {
                Motion.Shape.OPEN -> open(section, stages[i], motion.bars)
                Motion.Shape.WAVE -> wave(section, stages[i], motion.bars)
                Motion.Shape.RISE -> rise(section)
                Motion.Shape.ENTER -> enter(section, i, stages[i])
                Motion.Shape.STEPS -> steps(section, motion)
            }
            drawn.forEach { (tick, place) -> points.put(tick, value(motion, place)) }
        }
        return AutomationLane(motion.target, thin(points))
    }

    /**
     * O volume da camada pela forma: guarda um pouco até o segundo drop, recolhe na pausa e cresce na subida. Sem isso a pausa troca a
     * bateria por acordes e fica quase tão alta quanto o drop, e o segundo drop não tem para onde crescer.
     */
    fun level(role: Role, gainDb: Float): AutomationLane? {
        if (role == Role.EFFECTS || stages.none { it == 'K' || it == 'E' }) return null
        val calm = CALM[role] ?: 0f
        val arrival = stages.indexOf('E')
        val points = mutableListOf<AutomationPoint>()
        sections.forEachIndexed { i, s ->
            val base = gainDb - if (i < arrival) HELD_BACK else 0f
            val from = when (stages[i]) { 'K' -> calm; 'U' -> calm / 2; else -> 0f }
            points.put(s.start, base + from)
            points.put(s.start + s.cells * cell, base + if (stages[i] == 'K') calm else 0f)
        }
        return AutomationLane(AutomationTarget.GAIN_DB, thin(points))
    }

    private fun MutableList<AutomationPoint>.put(tick: Int, value: Float) {
        val at = tick.coerceAtMost(end)
        // Mudança seca: o valor antigo vale até o tique anterior.
        val last = lastOrNull()
        if (last != null && last.tick >= at) {
            removeLast()
            if (at > 0) add(AutomationPoint(at - 1, last.value))
        }
        add(AutomationPoint(at, value))
    }

    private fun value(motion: Motion, place: Double): Float {
        val p = place.coerceIn(0.0, 1.0)
        val v = if (motion.target in FREQUENCIES) motion.low * (motion.high / motion.low.toDouble()).pow(p)
        else motion.low + (motion.high - motion.low) * p
        // Três algarismos bastam para o ouvido e deixam o arquivo pequeno.
        val unit = if (v >= 1000) 10.0 else if (v >= 100) 1.0 else 100.0
        return (if (v >= 100) Math.round(v / unit) * unit else Math.round(v * unit) / unit).toFloat()
    }

    private fun open(s: SectionPlan, stage: Char, bars: Int): List<Pair<Int, Double>> {
        val stop = s.start + s.cells * cell
        val middle = (s.start + stop) / 2
        return when (stage) {
            'I' -> listOf(s.start to 0.0, stop to 0.38)
            'A' -> listOf(s.start to 0.34, middle to 0.5, stop to 0.62)
            'B' -> listOf(s.start to 0.5, middle to 0.72, stop to 0.58)
            'C' -> listOf(s.start to 0.55, middle to 0.3, stop to 0.5)
            'U' -> listOf(s.start to 0.2, middle to 0.45, stop to 1.0)
            'K' -> listOf(s.start to 0.7, middle to 0.18, stop to 0.42)
            'O' -> listOf(s.start to 0.85, stop to 0.12)
            else -> breathe(s, bars, 0.8, 1.0)
        }
    }

    private fun breathe(s: SectionPlan, bars: Int, low: Double, high: Double): List<Pair<Int, Double>> {
        val half = maxOf(1, bars / 2)
        return (0..s.cells step half).map { c -> s.start + c * cell to if (c / half % 2 == 0) high else low }
    }

    private fun wave(s: SectionPlan, stage: Char, bars: Int): List<Pair<Int, Double>> {
        val (low, high) = when (stage) {
            'I' -> 0.0 to 0.4
            'K', 'O' -> 0.0 to 0.5
            'D' -> 0.15 to 0.9
            'E' -> 0.2 to 1.0
            'U' -> return listOf(s.start to 0.1, s.start + s.cells * cell to 1.0)
            else -> 0.05 to 0.7
        }
        val half = maxOf(1, bars / 2)
        return (0..s.cells step half).map { c -> s.start + c * cell to if (c / half % 2 == 0) low else high }
    }

    private fun rise(s: SectionPlan): List<Pair<Int, Double>> {
        val stop = s.start + s.cells * cell
        return if (s.kind == SectionKind.BUILD) listOf(s.start to 0.0, (s.start + stop) / 2 to 0.3, stop to 1.0)
        else listOf(s.start to 0.0, stop to 0.0)
    }

    private fun enter(s: SectionPlan, index: Int, stage: Char): List<Pair<Int, Double>> {
        val stop = s.start + s.cells * cell
        return when {
            stage == 'I' -> listOf(s.start to 0.0, stop to 0.75)
            stage == 'O' -> listOf(s.start to 1.0, stop to 0.1)
            index == 1 && stages[0] == 'I' -> listOf(s.start to 0.75, stop to 1.0)
            else -> listOf(s.start to 1.0, stop to 1.0)
        }
    }

    private fun steps(s: SectionPlan, motion: Motion): List<Pair<Int, Double>> {
        val step = motion.bars * cell / motion.steps.size
        return (0 until s.cells * cell / step).flatMap { i ->
            val place = motion.steps[i % motion.steps.size].toDouble()
            listOf(s.start + i * step to place, s.start + (i + 1) * step to place)
        }
    }

    /** Tira os pontos que estão no meio de um trecho parado. */
    private fun thin(points: List<AutomationPoint>): List<AutomationPoint> = points.filterIndexed { i, p ->
        i == 0 || i == points.lastIndex || p.value != points[i - 1].value || p.value != points[i + 1].value
    }

    private companion object {
        /**
         * O que cada papel muda na pausa, em dB. A melodia recua mais: sozinha, ela segura o volume da música inteira. A cama sobe,
         * porque há compassos em que só ela toca, e sem isso a pausa vira um buraco.
         */
        val CALM = mapOf(Role.MELODY to -4.5f, Role.COUNTER to -3.5f, Role.HARMONY to -4.5f, Role.ARPEGGIO to -3.5f, Role.PAD to 2f)

        /** O que tudo antes do segundo drop toca abaixo dele, em dB. */
        const val HELD_BACK = 1.5f
        val FREQUENCIES = setOf(AutomationTarget.LOW_PASS_HZ, AutomationTarget.HIGH_PASS_HZ)
    }
}
