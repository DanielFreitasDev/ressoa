package app.ressoa.theory.compose

import kotlin.math.abs
import kotlin.math.ln

/**
 * Forma da música de pista. O andamento é a identidade do gênero e quase não cede; quem se ajusta à duração pedida é o tamanho
 * dos trechos, que cresce sempre em dobro (4, 8, 16, 32 compassos) para a dança não perder a conta.
 */
object ClubForms {
    /** A partir desta duração cabe a forma inteira: introdução, subida, drop, pausa, segundo drop e final. */
    private const val FULL_FROM = 70

    private val SHAPES = listOf(
        "U D B O",
        "I A U D B O",
        "I A U D K U E O",
        "I A B U D K U E O",
        "I A U D K U E D O",
        "I A B U D K C U E D O",
        "I A B U D K C U E K U D E O",
    )

    private val SIZES = mapOf(
        'I' to listOf(2, 4, 8, 16), 'A' to listOf(4, 8, 16), 'B' to listOf(4, 8, 16), 'C' to listOf(4, 8, 16), 'U' to listOf(2, 4, 8),
        'D' to listOf(4, 8, 16, 32), 'E' to listOf(4, 8, 16, 32), 'K' to listOf(4, 8, 16), 'O' to listOf(2, 4, 8),
    )
    private val WEIGHTS = mapOf(
        'I' to 1.4, 'A' to 2.0, 'B' to 1.8, 'C' to 1.4, 'U' to 1.0, 'D' to 2.8, 'E' to 3.2, 'K' to 1.6, 'O' to 1.0,
    )

    fun plan(style: Style, mood: Mood, seconds: Int, rng: Rng): FormPlan {
        val wanted = style.bpm.start + (style.bpm.endInclusive - style.bpm.start) * mood.pace
        val bars = seconds * wanted / 60 / style.beats / style.cellBars
        val best = SHAPES.map { it.split(' ') }.mapNotNull { form ->
            if (seconds >= FULL_FROM && ("K" !in form)) return@mapNotNull null
            val sizes = fit(form, bars)
            val total = sizes.sum()
            val average = total / form.size.toDouble()
            // Trechos de 4 compassos picotam a dança; muitos de 32 cansam.
            val comfort = abs(ln(average / 9.0)) * 0.5
            Triple(form, sizes, 14 * abs(ln(total / bars)) + comfort + rng.nextDouble() * 0.12)
        }.minBy { it.third }
        val total = best.second.sum()
        val bpm = (total * style.beats * style.cellBars * 60.0 / seconds).coerceIn(style.bpm)
        return FormPlan(Forms.layOut(style, best.first, best.second, rng), bpm, total * style.cellTicks)
    }

    /** Começa pelo tamanho ideal de cada trecho e troca degraus até o total chegar perto de [bars]. */
    private fun fit(form: List<String>, bars: Double): List<Int> {
        val whole = form.sumOf { WEIGHTS.getValue(it[0]) }
        val ideal = form.map { bars * WEIGHTS.getValue(it[0]) / whole }
        val steps = form.map { SIZES.getValue(it[0]) }
        val at = form.indices.map { i -> steps[i].indices.minBy { abs(ln(steps[i][it] / ideal[i])) } }.toMutableList()
        fun total() = at.indices.sumOf { steps[it][at[it]] }
        repeat(40) {
            val gap = bars - total()
            val move = at.indices.flatMap { i -> listOf(i to 1, i to -1) }
                .filter { (i, d) -> at[i] + d in steps[i].indices }
                .minByOrNull { (i, d) ->
                    val change = steps[i][at[i] + d] - steps[i][at[i]]
                    abs(gap - change) + 0.8 * abs(ln(steps[i][at[i] + d] / ideal[i]))
                } ?: return@repeat
            val change = steps[move.first][at[move.first] + move.second] - steps[move.first][at[move.first]]
            if (abs(gap - change) >= abs(gap)) return@repeat
            at[move.first] += move.second
        }
        return at.indices.map { steps[it][at[it]] }
    }
}
