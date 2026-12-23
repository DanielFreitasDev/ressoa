package app.ressoa.theory.compose

import app.ressoa.theory.Note

/**
 * Melodia escrita à mão, em texto: `a4:3 c5:3 e:2 | g:8 r:8`. Depois da nota vem a duração em semicolcheias; sem ela, vale a
 * da nota anterior. Sem oitava, vale a mais próxima da nota anterior. `r` é pausa, `+` junta notas no mesmo ataque, `!` acentua
 * e a barra confere a conta do compasso.
 */
object Tune {
    class Parsed(val notes: List<Note>, val bars: Int)

    private const val STEP = 120
    private val token = Regex("([a-g][#b]?-?\\d?(?:\\+[a-g][#b]?-?\\d?)*|r)(?::(\\d+))?(!?)")
    private val name = Regex("([a-g])([#b]?)(-?\\d?)")
    private val classes = mapOf('c' to 0, 'd' to 2, 'e' to 4, 'f' to 5, 'g' to 7, 'a' to 9, 'b' to 11)

    fun parse(text: String, barTicks: Int = 1920, velocity: Int = 80): Parsed {
        val notes = mutableListOf<Note>()
        var at = 0
        var last = 69
        var length = 4
        val bars = text.trim().trim('|').split('|')
        bars.forEachIndexed { i, bar ->
            bar.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { word ->
                val match = requireNotNull(token.matchEntire(word)) { "nota inválida: $word em $bar" }
                val (what, size, accent) = match.destructured
                if (size.isNotEmpty()) length = size.toInt()
                if (what != "r") {
                    val pitches = what.split('+').map { pitch(it, last).also { p -> last = p } }
                    last = pitches.first()
                    pitches.forEach { notes += Note(at, length * STEP, it, velocity + if (accent.isEmpty()) 0 else 14) }
                }
                at += length * STEP
            }
            // Uma nota pode atravessar a barra, mas não cair no meio do compasso seguinte sem que se perceba.
            require(at >= (i + 1) * barTicks) { "compasso ${i + 1} com ${(at - i * barTicks) / STEP} passos: $bar" }
            if (i == bars.lastIndex) require(at == bars.size * barTicks) { "o último compasso passa do fim: $bar" }
        }
        return Parsed(notes, bars.size)
    }

    private fun pitch(text: String, last: Int): Int {
        val (letter, accidental, octave) = requireNotNull(name.matchEntire(text)) { "nota inválida: $text" }.destructured
        val pc = classes.getValue(letter[0]) + when (accidental) { "#" -> 1; "b" -> -1; else -> 0 }
        if (octave.isNotEmpty()) return pc + 12 * (octave.toInt() + 1)
        val up = (pc - last).mod(12)
        return if (up <= 6) last + up else last + up - 12
    }
}
