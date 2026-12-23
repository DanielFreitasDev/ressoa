package app.ressoa.theory.tracks

import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import kotlin.math.max
import kotlin.math.min

/**
 * O que faz de um drop o melhor momento da faixa: um gancho que ainda não se ouviu e um segundo drop com mais do que o primeiro.
 * Vale só para o catálogo, que é escrito à mão; o Compor repete o tema de propósito.
 */
class Drops(private val song: Song) {
    private class Span(val kind: SectionKind, val start: Int, var end: Int)

    private val spans = song.sections.foldIndexed(mutableListOf<Span>()) { i, list, mark ->
        val end = song.sections.getOrNull(i + 1)?.tick ?: song.lengthTicks
        if (list.lastOrNull()?.kind == mark.kind) list.last().end = end else list += Span(mark.kind, mark.tick, end)
        list
    }
    private val melody = song.track(Role.MELODY)!!.notes
    private val first: Span = spans.first { it.kind == SectionKind.DROP }
    private val last: Span = spans.last { it.kind == SectionKind.DROP }

    /** Quanto do primeiro drop já se ouviu antes dele, em qualquer oitava e em qualquer compasso. */
    val heard: Double by lazy {
        val before = bars(spans.filter { it.end <= first.start }, 12)
        bars(listOf(first), 12).let { hook -> hook.count { h -> before.any { alike(it, h) } } / hook.size.toDouble() }
    }

    /** Quanto do último drop repete o primeiro, na mesma oitava. */
    val repeated: Double by lazy {
        val before = bars(listOf(first), 128)
        bars(listOf(last), 128).let { hook -> hook.count { h -> before.any { alike(it, h) } } / hook.size.toDouble() }
    }

    /** Notas por compasso das vozes afinadas, no último drop, para cada uma do primeiro. */
    val growth: Double by lazy { density(last) / density(first) }

    /** Vozes que só o último drop tem. */
    val newcomers: List<String> by lazy {
        song.tracks.filter { it.role in PITCHED && it.plays(last) && !it.plays(first) }.map { it.timbre }
    }

    /** Parte do tempo do baixo que está na fundamental do acorde. */
    val rooted: Double by lazy {
        val low = (song.track(Role.BASS) ?: song.track(Role.SUB))!!.notes
        low.filter { n -> song.chords.last { it.tick <= n.start }.chord.root == n.pitch.mod(12) }.sumOf { it.length } /
            low.sumOf { it.length }.toDouble()
    }

    /** Graus do primeiro drop, meio compasso a meio compasso. */
    val harmony: List<String> by lazy {
        (first.start until min(first.end, first.start + 8 * BAR) step BAR / 2).map { tick ->
            val chord = song.chords.last { it.tick <= tick }.chord
            "${(chord.root - song.key.tonic).mod(12)}${chord.quality}"
        }
    }

    fun problems(): List<String> = buildList {
        if (heard > 0.4) add("%.0f%% do primeiro drop já se ouviu antes".format(100 * heard))
        if (repeated > 0.6) add("%.0f%% do último drop repete o primeiro".format(100 * repeated))
        if (growth < 1.1) add("o último drop tem %.2f vez as notas do primeiro".format(growth))
        if (newcomers.isEmpty()) add("nenhuma voz nova no último drop")
        if (rooted < 0.75) add("baixo na fundamental em %.0f%% do tempo".format(100 * rooted))
    }

    private fun bars(from: List<Span>, octave: Int): List<Set<Pair<Int, Int>>> = from.flatMap { s ->
        (s.start until s.end step BAR).map { bar ->
            melody.filter { it.start in bar until bar + BAR }.map { it.start - bar to it.pitch.mod(octave) }.toSet()
        }
    }.filter { it.size > 1 }

    private fun alike(a: Set<Pair<Int, Int>>, b: Set<Pair<Int, Int>>) = (a intersect b).size >= 0.7 * max(a.size, b.size)

    private fun density(s: Span) =
        song.tracks.filter { it.role in PITCHED }.sumOf { t -> t.notes.count { it.start in s.start until s.end } } /
            ((s.end - s.start) / BAR).toDouble()

    private fun Track.plays(s: Span) = notes.any { it.start in s.start until s.end }

    private companion object {
        const val BAR = 1920
        val PITCHED = Role.entries - Role.DRUMS - Role.EFFECTS
    }
}
