package app.ressoa.theory.compose

/**
 * Ritmo escrito como texto, um caractere por passo. O tamanho do texto define a grade: 16 letras num compasso 4/4 são
 * semicolcheias. Ponto é silêncio, traço segura a nota anterior e qualquer outra letra é um ataque.
 */
data class Hit(val start: Int, val length: Int, val symbol: Char)

object Grid {
    /** O desenho da célula número [index], quando o texto alterna várias separadas por barra. */
    fun cell(text: String, index: Int): String = if ('|' !in text) text else text.split('|').let { it[index % it.size] }

    fun parse(text: String, ticks: Int): List<Hit> {
        require(ticks % text.length == 0) { "grade de ${text.length} passos não cabe em $ticks tiques: $text" }
        val step = ticks / text.length
        val out = mutableListOf<Hit>()
        text.forEachIndexed { i, c ->
            when (c) {
                '.' -> Unit
                '-' -> out.lastOrNull()?.let { last ->
                    if (last.start + last.length == i * step) out[out.size - 1] = last.copy(length = last.length + step)
                }
                else -> out += Hit(i * step, step, c)
            }
        }
        return out
    }
}
