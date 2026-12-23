package app.ressoa.theory.compose

import app.ressoa.theory.SectionKind
import kotlin.math.abs
import kotlin.math.ln

enum class Cadence { HALF, FULL }

/** Trecho da música já com tamanho e intenção definidos. */
data class SectionPlan(
    val kind: SectionKind,
    /** Nome que aparece na tela: A, A', B... */
    val label: String,
    /** Letra do material que o trecho toca; null quando não há melodia. */
    val material: Char?,
    val start: Int,
    val cells: Int,
    val energy: Double,
    val cadences: List<Cadence>,
    /** Quantas vezes esse material já apareceu antes. */
    val visit: Int,
    val transpose: Int = 0,
)

data class FormPlan(val sections: List<SectionPlan>, val bpm: Double, val lengthTicks: Int)

object Forms {
    /**
     * Cada letra é um trecho: `I` introdução, `A`/`B`/`C` partes com melodia, `K` pausa, `U` subida, `D` drop com o
     * material de A, `E` drop com o de B e `O` final.
     */
    val SONG = listOf(
        "A B O",
        "A B A O",
        "I A B A O",
        "I A A B A O",
        "I A A B A B O",
        "I A A B A K B A O",
        "I A A B A C A B K A O",
        "I A A B A C A B K C A B A O",
    )

    val CLUB = listOf(
        "A D B O",
        "I A D B D O",
        "I A B U D K D O",
        "I A B U D K B U D O",
        "I A A B U D B K C U D E O",
        "I A A B U D B D K C U D E D O",
    )

    /** Tamanho mínimo e máximo pedidos ao compositor, em segundos. */
    val SECONDS = 30..300

    private const val INTRO_CELLS = 4

    /** Se nem a forma mais curta cabe no pedido, o andamento passa um pouco do costume do estilo, e não a duração. */
    private const val HURRY = 1.05

    /** Escolhe forma, tamanho dos trechos e andamento para caber em [seconds]. */
    fun plan(style: Style, mood: Mood, seconds: Int, rng: Rng): FormPlan {
        if (style.club != null) return ClubForms.plan(style, mood, seconds, rng)
        val wanted = style.bpm.start + (style.bpm.endInclusive - style.bpm.start) * mood.pace
        val jitter = 1 + (rng.nextDouble() - 0.5) * 0.04
        val target = (wanted * jitter).coerceIn(style.bpm)
        val beatsPerCell = style.cellTicks / 480.0

        class Option(val form: List<String>, val phrases: Int, val intro: Int, val outro: Int, val bpm: Double, val cost: Double)

        val options = mutableListOf<Option>()
        style.forms.forEachIndexed { index, text ->
            val form = text.split(' ')
            for (phrases in listOf(1, 2, 4)) for (intro in listOf(2, INTRO_CELLS)) for (outro in listOf(2, 4)) {
                if ('I' !in text && intro != 2) continue
                val cells = form.sumOf { cellsOf(it, phrases, intro, outro) }
                // O ralentando do fim toma o tempo de quase uma célula a mais.
                val extra = if (style.ending == Ending.RITARDANDO) 0.55 else 0.0
                val bpm = (cells + extra) * beatsPerCell * 60.0 / seconds
                if (bpm < style.bpm.start * 0.88 || bpm > style.bpm.endInclusive * 1.145) continue
                val clipped = bpm.coerceIn(style.bpm.start, style.bpm.endInclusive * HURRY)
                val beyond = abs(ln(bpm / bpm.coerceIn(style.bpm)))
                var cost = 6 * abs(ln(bpm / target)) + 8 * beyond
                cost += when (phrases) { 1 -> 0.9; 2 -> 0.0; else -> 0.7 }
                // Forma curta com pedido longo fica repetitiva; o contrário fica picotada.
                cost += if (index == 0) 0.6 else 0.0
                cost += if (outro == 2) 0.15 else 0.0
                cost += rng.nextDouble() * 0.35
                options += Option(form, phrases, intro, outro, clipped, cost)
            }
        }
        val best = requireNotNull(options.minByOrNull { it.cost }) { "sem forma para ${style.id} em $seconds s" }
        return FormPlan(layOut(style, best.form, best.form.map { cellsOf(it, best.phrases, best.intro, best.outro) }, rng), best.bpm, 0)
            .let { it.copy(lengthTicks = it.sections.last().run { start + cells * style.cellTicks }) }
    }

    private fun cellsOf(token: String, phrases: Int, intro: Int, outro: Int): Int = when (token[0]) {
        'I' -> intro
        'O' -> outro
        'K' -> Style.PHRASE_CELLS * minOf(phrases, 2)
        'U' -> Style.PHRASE_CELLS
        else -> Style.PHRASE_CELLS * phrases
    }

    internal fun layOut(style: Style, form: List<String>, sizes: List<Int>, rng: Rng): List<SectionPlan> {
        val lastReturn = form.indexOfLast { it[0] in "AD" }
        val lifts = form.count { it[0] in "AD" } >= 3 && rng.chance(style.lift)
        val visits = mutableMapOf<Char, Int>()
        var at = 0
        var shift = 0
        return form.mapIndexed { i, token ->
            val letter = token[0]
            val material = when (letter) { 'A', 'D' -> 'A'; 'B', 'E' -> 'B'; 'C' -> 'C'; else -> null }
            val cells = sizes[i]
            if (lifts && i == lastReturn) shift = 2
            val visit = material?.let { m -> (visits[m] ?: 0).also { visits[m] = it + 1 } } ?: 0
            val phraseCount = cells / Style.PHRASE_CELLS
            val closesHere =
                material != null && (visit % 2 == 1 || i == form.lastIndex - 1 || material == 'B' && 'B' !in form.drop(i + 1).map { it[0] })
            val cadences = when {
                phraseCount == 1 -> listOf(if (closesHere) Cadence.FULL else Cadence.HALF)
                else -> List(phraseCount) { if (it % 2 == 0) Cadence.HALF else Cadence.FULL }
            }
            SectionPlan(
                kindOf(letter), labelOf(token, material, visit), material, at, cells, energyOf(letter, visit, i, form), cadences, visit,
                shift,
            )
                .also { at += cells * style.cellTicks }
        }
    }

    private fun kindOf(letter: Char) = when (letter) {
        'I' -> SectionKind.INTRO
        'A' -> SectionKind.A
        'B' -> SectionKind.B
        'C' -> SectionKind.C
        'K' -> SectionKind.BREAK
        'U' -> SectionKind.BUILD
        'D', 'E' -> SectionKind.DROP
        else -> SectionKind.OUTRO
    }

    private fun labelOf(token: String, material: Char?, visit: Int) = when (token[0]) {
        'I' -> "Intro"
        'K' -> "Pausa"
        'U' -> "Subida"
        'O' -> "Final"
        else -> "$material" + "'".repeat(visit)
    }

    fun energyOf(letter: Char, visit: Int, index: Int, form: List<String>): Double {
        val progress = index / (form.size - 1.0)
        return when (letter) {
            'I' -> 0.2
            'A' -> (0.42 + 0.14 * visit + 0.12 * progress).coerceAtMost(0.88)
            'B' -> (0.7 + 0.08 * visit).coerceAtMost(0.92)
            'C' -> 0.38
            'K' -> 0.15
            'U' -> 0.5
            'D', 'E' -> (0.93 + 0.03 * visit).coerceAtMost(1.0)
            else -> 0.5
        }
    }
}
