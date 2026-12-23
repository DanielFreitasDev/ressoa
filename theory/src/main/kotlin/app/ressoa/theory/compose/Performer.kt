package app.ressoa.theory.compose

import app.ressoa.theory.Note

/** Dá vida às notas: acento do compasso, desenho da frase, respiração e crescimento de cada trecho. */
class Performer(private val style: Style, private val mood: Mood) {
    /** Entre -1 (subdivisão fraca) e 1 (primeiro tempo). */
    private fun accent(tick: Int): Double {
        val inBar = tick % style.barTicks
        val beat = 480 * 4 / style.unit
        return when {
            inBar == 0 -> 1.0
            inBar in style.strongBeats -> 0.6
            inBar % beat == 0 -> 0.1
            inBar % (beat / 2) == 0 -> -0.4
            else -> -0.8
        }
    }

    fun melody(notes: List<Note>, sections: List<SectionPlan>, base: Int): List<Note> {
        val phrase = style.phraseTicks
        return notes.mapIndexed { i, n ->
            val section = sections.last { it.start <= n.start }
            val inPhrase = (n.start - section.start) % phrase / phrase.toDouble()
            // Cada frase cresce até perto do fim e alivia na cadência.
            val swell = if (inPhrase < 0.65) -5 + 12 * inPhrase / 0.65 else 7 - 11 * (inPhrase - 0.65) / 0.35
            val height = (n.pitch - 70) * 0.35
            val force = base + mood.force + 7 * accent(n.start) + swell + height + lift(section, n.start)
            val next = notes.getOrNull(i + 1)
            n.copy(length = sounding(n, next, section), velocity = force.toInt().coerceIn(28, 122))
        }
    }

    private fun sounding(note: Note, next: Note?, section: SectionPlan): Int {
        val gap = next?.let { it.start - note.end } ?: 0
        val cell = (note.start - section.start) / style.cellTicks
        val closesPhrase = cell % Style.PHRASE_CELLS == Style.PHRASE_CELLS - 1 && note.length >= 480
        return when {
            next == null -> note.length
            // Respira antes da frase seguinte.
            closesPhrase && gap == 0 && next.start % style.cellTicks == 0 -> maxOf(note.length * 7 / 8, note.length - 120)
            note.length >= 480 -> (note.length * maxOf(mood.gate, 0.86)).toInt()
            else -> maxOf((note.length * mood.gate).toInt(), minOf(note.length, 60))
        }
    }

    fun backing(notes: List<Note>, sections: List<SectionPlan>, accents: Double): List<Note> {
        var index = 0
        return notes.sortedWith(compareBy<Note> { it.start }.thenBy { it.pitch }).map { n ->
            while (index + 1 < sections.size && sections[index + 1].start <= n.start) index++
            val force = n.velocity + mood.force * 0.6 + accents * accent(n.start) + lift(sections[index], n.start)
            n.copy(velocity = force.toInt().coerceIn(14, 124))
        }
    }

    /** Cada trecho começa um pouco abaixo e termina um pouco acima da sua força média. */
    private fun lift(section: SectionPlan, tick: Int): Double {
        val place = (tick - section.start) / (section.cells * style.cellTicks).toDouble()
        return (section.energy - 0.6) * 18 + (place - 0.5) * 7
    }
}
