package app.ressoa.theory.compose

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Track
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/** O que só vale para a música de pista. Como o resto do [Critic], olha apenas para a música pronta. */
internal class ClubCritic(private val song: Song) {
    private class Block(val kind: SectionKind, val start: Int, var end: Int)

    private val bar = song.meters.first().barTicks
    private val drums = song.tracks.filter { it.role == Role.DRUMS }
    private val bass = song.tracks.filter { it.role == Role.BASS }
    private val subs = song.tracks.filter { it.role == Role.SUB }
    private val lowest = subs.ifEmpty { bass }

    /** Trechos vizinhos de mesma função contam como um só. */
    private val blocks: List<Block> = song.sections.foldIndexed(mutableListOf()) { i, list, mark ->
        val end = song.sections.getOrNull(i + 1)?.tick ?: song.lengthTicks
        if (list.lastOrNull()?.kind == mark.kind) list.last().end = end else list += Block(mark.kind, mark.tick, end)
        list
    }
    private val drops = blocks.filter { it.kind == SectionKind.DROP }

    fun review(): List<RuleResult> = listOf(form(), lowBass(), monoSub(), sidechain(), dropOverBreak(), biggerSecondDrop(), motion(),
        bareBreak(), cleanEnding())

    private fun form(): RuleResult {
        val problems = buildList {
            val loose = drops.count { d -> blocks.getOrNull(blocks.indexOf(d) - 1)?.kind != SectionKind.BUILD }
            if (drops.isEmpty()) add("sem drop")
            if (loose > 0) add("$loose drops sem subida antes")
            if (TempoMap(song).seconds(song.lengthTicks) >= FULL_SECONDS) {
                if (blocks.first().kind != SectionKind.INTRO) add("sem introdução")
                if (blocks.last().kind != SectionKind.OUTRO) add("sem final")
                if (drops.size < 2) add("sem segundo drop")
                val pause = drops.size >= 2 && blocks.any {
                    it.kind == SectionKind.BREAK && it.start >= drops.first().end && it.end <= drops.last().start
                }
                if (drops.size >= 2 && !pause) add("sem pausa entre os drops")
            }
        }
        return RuleResult(Rule.CLUB_FORM, problems.isEmpty(),
            blocks.joinToString(" ") { "${it.kind}:${(it.end - it.start) / bar}" } + " $problems")
    }

    private fun lowBass(): RuleResult {
        // Em Dó♯, Ré e Ré♯ a tônica não existe na faixa; ela se estende até alcançar a primeira.
        val range = if (song.key.pitchClass in Blueprint.OUT_OF_REACH) 28..39 else 28..36
        val out = lowest.flatMap { it.notes }.count { it.pitch !in range } + bass.flatMap { it.notes }.count { it.pitch < range.first }
        return RuleResult(Rule.CLUB_BASS, lowest.isNotEmpty() && out == 0, "$out notas do grave fora de $range")
    }

    private fun monoSub(): RuleResult {
        val wide = lowest.filter { t ->
            !t.sound.mono || t.sound.pan != 0f || t.sound.chorus > 0f || t.automation.any { it.target == AutomationTarget.PAN }
        }
        return RuleResult(Rule.SUB_MONO, lowest.isNotEmpty() && wide.isEmpty(), wide.joinToString { "${it.timbre} aberto" })
    }

    private fun sidechain(): RuleResult {
        val kicks = drums.flatMap { it.notes }.filter { it.pitch in DrumWriter.KICKS }.map { it.start }.toSet()
        val bars = (0 until song.lengthTicks step bar).map { from -> (0 until bar step Song.PPQ).count { from + it in kicks } }
        val straight = bars.count { it == bar / Song.PPQ } >= 0.5 * bars.count { it > 0 }.coerceAtLeast(1)
        val dry = (bass + subs).filter { it.sound.sidechain <= 0f }
        return RuleResult(
            Rule.SIDECHAIN, !straight || dry.isEmpty(),
                if (straight) "bumbo reto; ${dry.map { it.timbre }} sem abrir espaço" else "bumbo quebrado",
        )
    }

    /** Média de faixas soando em cada grupo de 4 compassos. */
    private fun layers(b: Block): Double = (b.start until b.end step 4 * bar).map { from ->
        song.tracks.count { t -> t.role != Role.EFFECTS && t.notes.any { it.start < from + 4 * bar && it.end > from } }
    }.average()

    /** Força média por compasso: soma das notas, pesadas por intensidade, duração e volume da faixa. */
    private fun force(b: Block): Double = song.tracks.filter { it.role != Role.EFFECTS }.sumOf { t ->
        10.0.pow(t.sound.gainDb / 20.0) * t.notes.filter { it.start in b.start until b.end }
            .sumOf { it.velocity / 127.0 * minOf(it.length, 960) / 480 }
    } / ((b.end - b.start) / bar)

    private fun dropOverBreak(): RuleResult {
        val pauses = blocks.filter { it.kind == SectionKind.BREAK }
        val weak = drops.filter { d -> pauses.any { k -> layers(d) <= layers(k) || force(d) < 1.3 * force(k) } }
        val detail = "drops ${drops.joinToString { "%.1f/%.0f".format(layers(it), force(it)) }}; " +
            "pausas ${pauses.joinToString { "%.1f/%.0f".format(layers(it), force(it)) }}"
        return RuleResult(Rule.DROP_OVER_BREAK, weak.isEmpty(), "camadas/força: $detail")
    }

    private fun biggerSecondDrop(): RuleResult {
        if (drops.size < 2) return RuleResult(Rule.SECOND_DROP, true, "um drop só")
        val (a, b) = drops.first() to drops.last()
        val passed = layers(b) > layers(a) && force(b) >= 1.05 * force(a)
        return RuleResult(
            Rule.SECOND_DROP, passed, "camadas %.1f para %.1f, força %.1f para %.1f".format(layers(a), layers(b), force(a), force(b)),
        )
    }

    private fun bareBreak(): RuleResult {
        val heavy = blocks.filter { it.kind == SectionKind.BREAK }.flatMap { k ->
            (drums + subs).filter { t -> t.notes.any { it.start in k.start until k.end } }
                .map { "${it.role} no compasso ${k.start / bar + 1}" }
        }
        return RuleResult(Rule.BARE_BREAK, heavy.isEmpty(), heavy.joinToString())
    }

    /** Um semitom segurado contra a última nota soa como erro: no fim não há acorde seguinte que o explique. */
    private fun cleanEnding(): RuleResult {
        val last = song.track(Role.MELODY)?.notes?.lastOrNull() ?: return RuleResult(Rule.CLEAN_ENDING, false, "sem melodia")
        val rubbing = song.tracks.filter { it.role.pitched }.filter { t ->
            t.notes.any {
                minOf(it.end, last.end) - maxOf(it.start, last.start) >= Song.PPQ / 2 && (it.pitch - last.pitch).mod(12) in setOf(1, 11)
            }
        }
        return RuleResult(Rule.CLEAN_ENDING, rubbing.isEmpty(), rubbing.joinToString { it.timbre })
    }

    /** A cada 8 compassos, contados do começo de cada trecho, alguma camada entra ou sai e algum controle da mesa anda de verdade. */
    private fun motion(): RuleResult {
        val turns = (song.sections.map { it.tick } + song.lengthTicks).zipWithNext()
            .flatMap { (from, to) -> (from until to step 8 * bar).map { it until minOf(it + 8 * bar, to) } }
        val casts = turns.map { cast(it) }
        val same = turns.indices.drop(1).filter { casts[it] == casts[it - 1] }.map { turns[it] }
        val still = turns.filter { t -> song.tracks.none { track -> track.notes.any { it.start in t } && moves(track, t.first, t.last + 1) } }
        fun bars(list: List<IntRange>) = list.map { it.first / bar + 1 }
        return RuleResult(
            Rule.MOTION, same.isEmpty() && still.isEmpty(),
            "mesmas camadas da volta anterior nos compassos ${bars(same)}; mesa parada nos compassos ${bars(still)}",
        )
    }

    /**
     * Quem está em cena: as faixas que soam em mais de um quarto dos compassos de [turn] e, na bateria, as peças batidas em mais de um
     * quarto. Um prato no primeiro tempo marca a virada, mas não muda o arranjo.
     */
    private fun cast(turn: IntRange): Set<Pair<Int, Int>> {
        val bars = (turn.last + 1 - turn.first) / bar
        return song.tracks.flatMapIndexed { i, track ->
            val drums = track.role == Role.DRUMS
            track.notes.filter { it.start <= turn.last && (if (drums) it.start + 1 else it.end) > turn.first }.flatMap { n ->
                val last = if (drums) n.start else n.end - 1
                ((maxOf(n.start, turn.first) - turn.first) / bar..(minOf(last, turn.last) - turn.first) / bar)
                    .map { (i to if (drums) n.pitch else 0) to it }
            }
        }.distinct().groupingBy { it.first }.eachCount().filterValues { it * 4 > bars }.keys
    }

    private fun moves(track: Track, from: Int, to: Int): Boolean = track.automation.any { lane ->
        val values = (listOf(valueAt(lane, from), valueAt(lane,
            to - 1)) + lane.points.filter { it.tick in from until to }.map { it.value.toDouble() })
        val (low, high) = values.min() to values.max()
        when (lane.target) {
            AutomationTarget.LOW_PASS_HZ, AutomationTarget.HIGH_PASS_HZ -> abs(ln(maxOf(high, 1.0) / maxOf(low, 1.0))) >= ln(2.0) / 4
            AutomationTarget.GAIN_DB -> high - low >= 2
            AutomationTarget.PITCH_SEMITONES -> high - low >= 1
            else -> high - low >= 0.1
        }
    }

    private fun valueAt(lane: AutomationLane, tick: Int): Double {
        val after = lane.points.firstOrNull { it.tick >= tick } ?: return lane.points.last().value.toDouble()
        val before = lane.points.lastOrNull { it.tick < tick } ?: return after.value.toDouble()
        val place = (tick - before.tick) / (after.tick - before.tick).toDouble()
        return before.value + (after.value - before.value) * place
    }

    private companion object {
        /** Abaixo disto a forma pode ser mais curta; fica um pouco acima do limite de [ClubForms] por causa do arredondamento. */
        const val FULL_SECONDS = 76.0
    }
}
