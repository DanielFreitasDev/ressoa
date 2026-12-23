package app.ressoa.theory.compose

import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.SectionKind

/** Função de cada trecho na pista, com a letra de [Stages]. Drops vizinhos contam como um só. */
object ClubStage {
    fun letters(sections: List<SectionPlan>): List<Char> {
        var drops = 0
        return sections.mapIndexed { i, s ->
            when (s.kind) {
                SectionKind.INTRO -> 'I'
                SectionKind.BUILD -> 'U'
                SectionKind.BREAK, SectionKind.BRIDGE -> 'K'
                SectionKind.OUTRO -> 'O'
                SectionKind.DROP -> {
                    if (sections.getOrNull(i - 1)?.kind != SectionKind.DROP) drops++
                    if (drops == 1) 'D' else 'E'
                }
                else -> s.material ?: 'A'
            }
        }
    }
}

/** Bateria de pista: cada trecho pede um tanto da levada, e a subida troca o bumbo por um rufo que acelera. */
internal class ClubBeat(private val style: Style, private val finalCell: Int) {
    private val cell = style.cellTicks
    private val club = requireNotNull(style.club)

    /** [mark] é o sinal de [Blocks]; `#` deixa a escolha com a função do trecho. */
    fun cell(groove: Groove, section: SectionPlan, stage: Char, index: Int, start: Int, mark: Char, velocity: Int): List<Note> {
        if (start == finalCell) return DrumWriter.write(hit(groove), start, cell, velocity)
        if (section.kind == SectionKind.BUILD && mark == '#') return rise(groove, section, index, start, velocity)
        val half = index >= section.cells / 2
        val dose = if (mark != '#') mark else when (stage) {
            'I' -> if (half) 'm' else 'l'
            'O' -> if (half) 'l' else 'm'
            'K', 'C' -> 't'
            'D' -> if (half && section.cells >= 8) 'x' else 'm'
            'E' -> 'x'
            else -> if (section.energy < 0.55 && !half) 'l' else 'm'
        }
        val closes = index % FILL_EVERY == FILL_EVERY - 1 || index == section.cells - 1
        val lines = when (dose) {
            'l' -> groove.light.ifEmpty { groove.lines }
            't' -> groove.light.ifEmpty { groove.lines }.filter { it.first.midi !in DrumWriter.KICKS }
            'x' -> (if (closes) groove.fill else groove.lines) + groove.extra
            else -> if (closes) groove.fill else groove.lines
        }
        val crash = stage in "DE" && (index == 0 || stage == 'E' && index % (2 * FILL_EVERY) == 0)
        return DrumWriter.write(lines, start, cell, velocity, index) +
            if (crash) listOf(Note(start, 120, Drum.CRASH.midi, velocity - 4)) else emptyList()
    }

    private fun rise(groove: Groove, section: SectionPlan, index: Int, start: Int, velocity: Int): List<Note> {
        val place = index / section.cells.toDouble()
        val floor = when {
            section.cells >= 4 && place < 0.5 -> groove.lines.filter { it.first.midi in DrumWriter.KICKS }
            else -> emptyList()
        }
        val last = index == section.cells - 1
        val hits = when {
            last -> listOf(4, 4, 8, 8)
            place < 0.5 -> listOf(1, 1, 1, 1)
            place < 0.75 -> listOf(2, 2, 2, 2)
            else -> listOf(4, 4, 4, 4)
        }
        val beat = cell / 4
        val roll = hits.flatMapIndexed { b, count ->
            List(count) { i ->
                val at = b * beat + i * beat / count
                val grown = (place + at / cell.toDouble() / section.cells) * 44
                Note(start + at, beat / count, club.roll.midi, (velocity - 46 + grown).toInt().coerceIn(20, 122))
            }
        }
        return DrumWriter.write(floor, start, cell, velocity - 6, index) + roll
    }

    private fun hit(groove: Groove): List<Pair<Drum, String>> {
        val low = groove.lines.map { it.first }.firstOrNull { it.midi in DrumWriter.KICKS }
        return listOfNotNull(low?.let { it to "X..............." }, Drum.CRASH to "x...............")
    }

    private companion object {
        const val FILL_EVERY = 8
    }
}
