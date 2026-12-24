package app.ressoa.feature.editor

/** De que altura a que altura vão as notas entre [from] e [to]. Nulo se nenhuma aparece ali. */
internal fun Marks.span(from: Double, to: Double): IntRange? {
    var low = Int.MAX_VALUE
    var high = Int.MIN_VALUE
    between(from, to) {
        low = minOf(low, pitch[it])
        high = maxOf(high, pitch[it])
    }
    return if (low <= high) low..high else null
}

/** As alturas das notas entre [from] e [to], na ordem em que elas vêm, juntas a [base] até a primeira que não cabe em [rows] linhas. */
internal fun Marks.reach(from: Double, to: Double, rows: Int, base: IntRange? = null): IntRange? {
    var low = base?.first ?: Int.MAX_VALUE
    var high = base?.last ?: Int.MIN_VALUE
    var room = true
    between(from, to) {
        val under = minOf(low, pitch[it])
        val over = maxOf(high, pitch[it])
        room = room && over - under < rows
        if (room) {
            low = under
            high = over
        }
    }
    return if (low <= high) low..high else null
}

/** Decide quando a placa sobe ou desce atrás do que soa. Ela só sai do lugar se uma nota sairia da vista, e não a cada nota. */
internal class Chase {
    /** Quanto tempo cada altura soa no trecho que vem. */
    private val time = DoubleArray(128)

    /**
     * As alturas para onde a placa deve ir, ou nulo se [shown], as que ela mostra agora, ainda servem. O que soa vai de [from] a [to];
     * as notas até [until] só ajudam a escolher um lugar que dure.
     */
    fun next(marks: Marks, from: Double, to: Double, until: Double, rows: Int, shown: IntRange): IntRange? {
        val span = marks.span(from, to) ?: return null
        if (span.first >= shown.first && span.last <= shown.last) return null
        if (span.last - span.first < rows) return marks.reach(to, until, rows, span)
        // Nem tudo cabe: vale o pedaço que mais soa. Só uma vantagem clara tira a placa do lugar, ou ela iria e voltaria sem parar.
        time.fill(0.0)
        marks.between(from, to) { time[marks.pitch[it]] += minOf(to, marks.end[it].toDouble()) - maxOf(from, marks.start[it].toDouble()) }
        val start = (span.first..span.last - rows + 1).maxBy { heard(it until it + rows) }
        val best = start until start + rows
        val now = heard(shown)
        return best.takeIf { now == 0.0 || heard(it) - now >= time.sum() / 4 }
    }

    private fun heard(pitches: IntRange): Double = pitches.sumOf { time.getOrElse(it) { 0.0 } }
}
