package app.ressoa.theory.compose

import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind

/**
 * As voltas de 8 compassos da pista: a cada uma, alguma camada entra ou sai. As letras de [Stages] dizem quem toca em cada trecho; aqui
 * se decide quem espera e quem descansa quando o trecho dura mais de uma volta, e quem chega na parte B que repetiria a A.
 */
internal class ClubTurns(private val sections: List<SectionPlan>, private val layers: List<Layer>) {
    private val stages = ClubStage.letters(sections)

    /** Quem pode sair sem levar o chão junto, do que mais se nota ao que menos se nota. */
    private val support = SUPPORT.flatMap { role -> layers.filter { it.role == role && it.cue is Stages } }

    /** A novidade do segundo drop: ele começa sem ela e cresce por dentro. */
    private val news = support.sortedBy { if (it.role == Role.COUNTER) 0 else 1 }.firstOrNull { it.whole('E') && !it.enters('D') }

    /** O sinal da camada na célula: `.` cala, `#` toca, e a bateria pode receber a dose de [Blocks]. */
    fun mark(layer: Layer, section: Int, index: Int): Char {
        val stage = stages[section]
        val on = layer.whole(stage) || layer.late(stage) && index >= sections[section].cells / 2
        val run = run(section)
        val turn = (run.first until section).sumOf { turns(it) } + index / TURN
        val left = run.sumOf { turns(it) } - 1 - turn
        return when {
            layer.role == Role.DRUMS && stage == 'D' && turn + left > 1 ->
                if (turn == 0 || base('D') == null && left % 2 == 1) 'm' else 'x'
            joins(layer, stage, turn, left) -> '#'
            on && !rests(layer, stage, turn, left) -> '#'
            else -> '.'
        }
    }

    private fun rests(layer: Layer, stage: Char, turn: Int, left: Int): Boolean = when (stage) {
        'E' -> if (turn == 0) left > 0 && layer === news else left % 2 == 1 && layer === base(stage)
        'D' -> turn > 0 && left % 2 == 1 && layer === base(stage)
        'B' -> turn % 2 == 1 && layer === base(stage) && nobodyLate(stage)
        // A pausa longa começa mais nua e se enche na segunda volta.
        'K' -> turn == 0 && left > 0 && layer === base(stage) && nobodyLate(stage)
        else -> false
    }

    private fun nobodyLate(stage: Char) = layers.none { it.late(stage) }

    /** O pad abre a parte B quando mais ninguém chega na primeira volta dela, e a segunda volta da parte C. */
    private fun joins(layer: Layer, stage: Char, turn: Int, left: Int): Boolean =
        layer.role == Role.PAD && layer.cue is Stages && when (stage) {
            'B' -> layers.none { (it.whole('B') || turn + left == 0 && it.late('B')) && !it.enters('A') }
            'C' -> turn > 0
            else -> false
        }

    /** Quem descansa no trecho: a primeira camada de apoio, desde que sobre outra ou que a melodia tenha baixo e bateria embaixo. */
    private fun base(stage: Char): Layer? {
        val here = support.filter { it.whole(stage) && (stage != 'E' || it !== news) }
        return here.firstOrNull().takeIf { stage != 'K' || here.size > 1 }
    }

    /** Drops vizinhos contam como um só. */
    private fun run(section: Int): IntRange {
        if (sections[section].kind != SectionKind.DROP) return section..section
        val first = (section downTo 0).takeWhile { sections[it].kind == SectionKind.DROP }.last()
        val last = (section..sections.lastIndex).takeWhile { sections[it].kind == SectionKind.DROP }.last()
        return first..last
    }

    private fun turns(section: Int): Int = (sections[section].cells + TURN - 1) / TURN

    private fun Layer.whole(stage: Char) = stage in (cue as? Stages)?.text.orEmpty()
    private fun Layer.late(stage: Char) = stage.lowercaseChar() in (cue as? Stages)?.text.orEmpty()
    private fun Layer.enters(stage: Char) = whole(stage) || late(stage)

    private companion object {
        /** Os estilos de pista escrevem uma célula por compasso. */
        const val TURN = 8
        val SUPPORT = listOf(Role.HARMONY, Role.ARPEGGIO, Role.PAD, Role.COUNTER)
    }
}
