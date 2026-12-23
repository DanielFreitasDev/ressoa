package app.ressoa.theory.compose

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt

/** As regras de composição que toda música precisa cumprir. */
enum class Rule(val pt: String, /** Só se cobra dos estilos de pista. */ val club: Boolean = false) {
    MOTIF("o motivo volta, reconhecível e transformado"),
    PHRASES("as frases terminam em cadência"),
    CONTRAST("A e B contrastam"),
    STRONG_BEATS("nota do acorde no tempo forte, ou apojatura que resolve"),
    LEAPS("salto grande é compensado"),
    BASS_AND_KICK("baixo e bumbo andam juntos"),
    LAYERS("camadas entram e saem"),
    CLIMAX("um ápice por trecho, no lugar certo"),
    ENDING("final na tônica, com a última nota mais longa"),
    RANGE("cada timbre na sua faixa"),
    LOW_CLARITY("nada embolado no grave"),
    VOICE_LEADING("acordes com condução suave"),
    HELD_CHORDS("o acompanhamento não segura nota estranha ao acorde"),
    DYNAMICS("a força varia com a frase e o compasso"),
    STRUCTURE("mapa da música completo e em compasso inteiro"),
    LENGTH("duração perto do pedido"),
    CLUB_FORM("introdução, subida, drop, pausa, segundo drop e final", club = true),
    CLUB_BASS("a base do grave fica entre 41 e 65 Hz", club = true),
    SUB_MONO("sub em mono", club = true),
    SIDECHAIN("o baixo abre espaço para o bumbo reto", club = true),
    DROP_OVER_BREAK("drop com mais camadas e força que a pausa", club = true),
    SECOND_DROP("segundo drop maior que o primeiro", club = true),
    MOTION("algo muda a cada 8 compassos", club = true),
    BARE_BREAK("pausa sem bateria e sem sub", club = true),
    CLEAN_ENDING("nada raspa na última nota da melodia", club = true),
    ;
}

/** Resultado de uma regra, com o número medido em [detail] para quem quiser conferir. */
data class RuleResult(val rule: Rule, val passed: Boolean, val detail: String)

/**
 * Mede uma música pronta. Só olha para a [Song], sem saber como ela foi feita, então também serve para conferir o que a
 * pessoa editou à mão.
 */
object Critic {
    /** Todas as regras. [seconds] é a duração pedida; sem ela, a regra de duração fica de fora. */
    fun review(song: Song, seconds: Int? = null): List<RuleResult> = Measure(song).run {
        listOfNotNull(
            motif(), phrases(), contrast(), strongBeats(), leaps(), bassAndKick(), layers(), climax(), ending(), range(),
            lowClarity(), voiceLeading(), heldChords(), dynamics(), structure(), seconds?.let { length(it) },
        ) + if (club) ClubCritic(song).review() else emptyList()
    }

    fun failures(song: Song, seconds: Int? = null): List<RuleResult> = review(song, seconds).filter { !it.passed }
}

private class Span(val kind: SectionKind, val label: String, val start: Int, val end: Int) {
    operator fun contains(tick: Int) = tick in start until end
}

private class Measure(private val song: Song) {
    private val style = song.style?.let { Styles[it] }
    val club: Boolean get() = style?.club != null
    private val meter = song.meters.first()
    private val bar = meter.barTicks
    private val cell = bar * (style?.cellBars ?: 1)
    private val phrase = cell * Style.PHRASE_CELLS
    private val strong = Style.strongBeats(meter.beats, meter.unit)
    private val melody = song.track(Role.MELODY)?.notes.orEmpty()
    private val chords = ChordLine(song.chords.map { it.tick to it.chord })
    private val spans = song.sections.mapIndexed { i, s ->
        Span(s.kind, s.label, s.tick, song.sections.getOrNull(i + 1)?.tick ?: song.lengthTicks)
    }
    private val sung = spans.filter { it.kind in SUNG && melody.any { n -> n.start in it } }

    private fun tonic(tick: Int) = song.keys.last { it.tick <= tick }.key.pitchClass
    private fun result(rule: Rule, passed: Boolean, detail: String) = RuleResult(rule, passed, detail)

    // --- Motivo ---------------------------------------------------------------------------------------------------

    private enum class Likeness { SAME, MOVED, INVERTED, STRETCHED }

    fun motif(): RuleResult {
        val first = sung.first()
        val motif = window(first.start, cell)
        val found = mutableListOf<Likeness>()
        var phrasesWith = 0
        var phraseCount = 0
        sung.forEach { span ->
            for (from in span.start until span.end step phrase) {
                phraseCount++
                val hits = (0 until 3).mapNotNull { i ->
                    val at = from + i * cell
                    if (at == first.start) Likeness.SAME else compare(motif, window(at, cell), at)
                }
                if (hits.isNotEmpty()) phrasesWith++
                found += if (from == first.start) hits.drop(1) else hits
            }
        }
        val changed = found.count { it != Likeness.SAME }
        val passed = found.size >= minOf(4, phraseCount) && changed >= 1 && phrasesWith >= 0.6 * phraseCount
        val kinds = Likeness.entries.joinToString { k -> "$k=${found.count { it == k }}" }
        return result(Rule.MOTIF, passed, "${motif.size} notas; volta ${found.size} vezes ($kinds); em $phrasesWith de $phraseCount frases")
    }

    private fun window(from: Int, size: Int): List<Note> = melody.filter { it.start in from until from + size }
        .map { it.copy(start = it.start - from) }

    /** Parecido no ritmo (3 em cada 4 ataques) e no desenho (3 em cada 4 movimentos na mesma direção, ou na oposta). */
    private fun compare(motif: List<Note>, other: List<Note>, at: Int): Likeness? {
        if (sameRhythm(motif, other)) {
            val shared = motif.mapNotNull { m -> other.firstOrNull { it.start == m.start }?.let { m to it } }
            shape(shared)?.let { direct ->
                val shift = shared.map { (m, o) -> o.pitch - m.pitch }.distinct()
                return when {
                    !direct -> Likeness.INVERTED
                    shift == listOf(tonic(at) - tonic(0)) || shift == listOf(0) -> Likeness.SAME
                    else -> Likeness.MOVED
                }
            }
        }
        val head = motif.filter { it.start < cell / 2 }
        if (head.size >= 2) {
            val stretched = head.map { it.copy(start = it.start * 2) }
            if (sameRhythm(stretched, other)) {
                val shared = stretched.mapNotNull { m -> other.firstOrNull { it.start == m.start }?.let { m to it } }
                if (shape(shared) != null) return Likeness.STRETCHED
            }
            // Só a cabeça do motivo, repetida ou com outro fim, ainda é o motivo.
            val otherHead = other.filter { it.start < cell / 2 }
            if (sameRhythm(head, otherHead) && head.size >= 3) {
                shape(head.zip(otherHead))?.let { return if (it) Likeness.MOVED else Likeness.INVERTED }
            }
            if (head.size == 2 && sameRhythm(head, otherHead) && head.map { it.start } == otherHead.map { it.start }) {
                shape(head.zip(otherHead))?.let { return if (it) Likeness.MOVED else Likeness.INVERTED }
            }
        }
        return null
    }

    private fun sameRhythm(a: List<Note>, b: List<Note>): Boolean {
        val x = a.map { it.start }.toSet()
        val y = b.map { it.start }.toSet()
        return x.isNotEmpty() && (x intersect y).size >= 0.74 * (x union y).size
    }

    /** true: mesmo desenho; false: espelhado; null: outra coisa. */
    private fun shape(pairs: List<Pair<Note, Note>>): Boolean? {
        val moves = pairs.zipWithNext { (a1, b1), (a2, b2) -> (a2.pitch - a1.pitch).sign to (b2.pitch - b1.pitch).sign }
        if (moves.isEmpty()) return null
        val same = moves.count { it.first == it.second } / moves.size.toDouble()
        val mirror = moves.count { it.first == -it.second } / moves.size.toDouble()
        return if (same >= 0.7) true else if (mirror >= 0.7) false else null
    }

    // --- Frases, contraste, ápice ------------------------------------------------------------------------------------

    fun phrases(): RuleResult {
        val problems = mutableListOf<String>()
        var count = 0
        sung.forEach { span ->
            val total = (span.end - span.start) / phrase
            if ((span.end - span.start) % phrase != 0) problems += "${span.label} não tem frases inteiras"
            for (i in 0 until total) {
                count++
                val from = span.start + i * phrase
                val lastCell = from + phrase - cell
                val goal =
                    melody.filter { it.start in lastCell until from + phrase }.maxWithOrNull(
                        compareBy<Note> { it.length }.thenBy { it.start },
                    )
                val tonic = tonic(from)
                val last = chords.at(from + phrase - 1)
                val where = "${span.label} frase ${i + 1}"
                if (goal == null) {
                    problems += "$where sem nota final"
                    continue
                }
                val chord = chords.at(goal.start)
                val function = HarmonicFunction.of(last, tonic)
                val half = function == HarmonicFunction.DOMINANT && goal.pitch in last
                val before = previousChord(from + phrase - 1)
                val full = function == HarmonicFunction.TONIC && before != null &&
                    HarmonicFunction.of(before, tonic) == HarmonicFunction.DOMINANT && (goal.pitch - tonic).mod(12) in setOf(0, 3, 4, 7) &&
                    HarmonicFunction.of(chord, tonic) == HarmonicFunction.TONIC
                val ok = if (total == 1) half || full else if (i % 2 == 0) half else full
                if (!ok) problems += "$where termina em ${last.label()} com ${goal.pitch}"
                val body = melody.filter { it.start in from until from + phrase }
                val typical = body.map { it.length }.sorted()[body.size / 2]
                if (goal.length < typical) problems += "$where não repousa"
            }
        }
        return result(
            Rule.PHRASES, problems.isEmpty() && count > 0, "$count frases de ${phrase / bar} compassos; ${problems.joinToString()}",
        )
    }

    /** Acorde diferente que veio antes do que soa em [tick]. */
    private fun previousChord(tick: Int) = song.chords.filter { it.tick <= tick }.let { list ->
        val now = list.last().chord
        list.lastOrNull { it.chord.root != now.root }?.chord
    }

    fun contrast(): RuleResult {
        val a = sung.firstOrNull { it.label.startsWith("A") }
        val b = sung.firstOrNull { it.label.startsWith("B") }
        if (a == null || b == null) return result(Rule.CONTRAST, false, "falta A ou B")
        val na = melody.filter { it.start in a }
        val nb = melody.filter { it.start in b }
        val register = nb.map { it.pitch }.average() - na.map { it.pitch }.average()
        val da = na.size / (a.end - a.start).toDouble()
        val db = nb.size / (b.end - b.start).toDouble()
        val density = maxOf(da, db) / minOf(da, db)
        val ca = harmony(a)
        val cb = harmony(b)
        val harmony = ca.zip(cb).count { (x, y) -> x != y } / minOf(ca.size, cb.size).toDouble()
        val rhythm = 1 - cosine(onsets(na, a), onsets(nb, b))
        val marks = listOf(abs(register) >= 2.0, density >= 1.2, harmony >= 0.4, rhythm >= 0.2)
        val detail = "altura %.1f, densidade %.2f, harmonia %.2f, ritmo %.2f".format(register, density, harmony, rhythm)
        return result(Rule.CONTRAST, marks.count { it } >= 2, detail)
    }

    private fun harmony(span: Span): List<Int> =
        (span.start until span.end step cell / 2).map { (chords.at(it).root - tonic(it)).mod(12) }

    private fun onsets(notes: List<Note>, span: Span): DoubleArray {
        val out = DoubleArray(cell / 120)
        notes.forEach { out[((it.start - span.start) % cell / 120).coerceAtMost(out.lastIndex)] += 1.0 }
        return out
    }

    private fun cosine(a: DoubleArray, b: DoubleArray): Double {
        val dot = a.indices.sumOf { a[it] * b[it] }
        return dot / sqrt(a.sumOf { it * it } * b.sumOf { it * it })
    }

    fun climax(): RuleResult {
        val problems = mutableListOf<String>()
        val places = sung.map { span ->
            val notes = melody.filter { it.start in span }
            val top = notes.maxOf { it.pitch }
            val peaks = notes.filter { it.pitch == top }
            val place = (peaks.first().start - span.start) / (span.end - span.start).toDouble()
            if (peaks.size > 1) problems += "${span.label} tem ${peaks.size} ápices"
            if (place !in 0.5..0.9) problems += "${span.label} com ápice em %.0f%%".format(place * 100)
            place
        }
        return result(
            Rule.CLIMAX, problems.isEmpty(), places.joinToString { "%.0f%%".format(it * 100) } + problems.joinToString(prefix = " "),
        )
    }

    // --- Notas da melodia ----------------------------------------------------------------------------------------------

    fun strongBeats(): RuleResult {
        var checked = 0
        var leaning = 0
        val wrong = mutableListOf<Int>()
        melody.forEachIndexed { i, n ->
            val beats =
                (n.start / bar * bar until n.end step bar).flatMap { b -> strong.map { b + it } }.filter { it in n.start until n.end }
            if (beats.isEmpty()) return@forEachIndexed
            checked++
            if (beats.all { n.pitch in chords.at(it) }) return@forEachIndexed
            val next = melody.getOrNull(i + 1)
            val resolves = next != null && abs(next.pitch - n.pitch) in 1..2 && next.pitch in chords.at(next.start)
            if (resolves) leaning++ else wrong += n.start / bar + 1
        }
        val detail = "$checked notas, $leaning apojaturas, erradas nos compassos $wrong"
        return result(Rule.STRONG_BEATS, wrong.isEmpty() && leaning <= checked * 0.3, detail)
    }

    fun leaps(): RuleResult {
        // Frase nova é fôlego novo: o salto entre uma e outra não pede compensação.
        val starts = sung.flatMap { s -> (s.start until s.end step phrase).toList() } + spans.map { it.start }
        var big = 0
        val wrong = mutableListOf<Int>()
        for (i in 0 until melody.size - 1) {
            val jump = melody[i + 1].pitch - melody[i].pitch
            if (abs(jump) < LineSolver.BIG_LEAP || melody[i + 1].start.let { t -> starts.any { it in melody[i].start + 1..t } }) continue
            big++
            val back = melody.getOrNull(i + 2)?.let { it.pitch - melody[i + 1].pitch } ?: 0
            if (back * jump >= 0) wrong += melody[i].start / bar + 1
        }
        val wide = melody.zipWithNext().count { (a, b) -> abs(a.pitch - b.pitch) > 12 && spans.none { it.start in a.start + 1..b.start } }
        return result(Rule.LEAPS, wrong.isEmpty() && wide == 0, "$big saltos grandes, sem compensação nos compassos $wrong")
    }

    // --- Base ------------------------------------------------------------------------------------------------------

    fun bassAndKick(): RuleResult {
        val bass = (song.track(Role.BASS) ?: song.track(Role.SUB))?.notes.orEmpty()
        val kicks = song.track(Role.DRUMS)?.notes.orEmpty().filter { it.pitch in DrumWriter.KICKS }
        val bassStarts = bass.map { it.start }.toSet()
        val kickStarts = kicks.map { it.start }.toSet()
        if (bass.isEmpty()) return result(Rule.BASS_AND_KICK, song.track(Role.DRUMS) == null, "sem baixo")
        val wrongRoots = song.chords.count { mark ->
            val first = bass.firstOrNull { it.start in mark.tick until song.lengthTicks }
            first != null && first.start < mark.tick + bar && first.pitch !in mark.chord && first.pitch.mod(12) != mark.chord.bass
        }
        if (kicks.isEmpty()) return result(Rule.BASS_AND_KICK, wrongRoots == 0, "sem bumbo; $wrongRoots acordes sem apoio")
        var bars = 0
        var locked = 0
        for (from in 0 until song.lengthTicks step cell) {
            val b = bassStarts.count { it in from until from + cell }
            val k = kickStarts.count { it in from until from + cell }
            if (b == 0 || k == 0) continue
            bars++
            val together = bassStarts.count { it in from until from + cell && it in kickStarts }
            // Baixo só nos contratempos de um bumbo reto também é encaixe: um ocupa o espaço que o outro deixa.
            val offbeats = bassStarts.count { it in from until from + cell && it % Song.PPQ == Song.PPQ / 2 }
            // No galope do psytrance, o baixo preenche as três semicolcheias que o bumbo deixa.
            val gallop = club && together == 0 && k >= 3 && b >= 3 * k - 3
            val interlock = together == 0 && k >= 4 && b >= 2 && offbeats * 2 >= b || gallop
            if (together >= 0.5 * minOf(b, k) || interlock) locked++
        }
        val share = locked / bars.coerceAtLeast(1).toDouble()
        return result(
            Rule.BASS_AND_KICK, share >= 0.9 && wrongRoots == 0,
            "juntos em %.0f%% das células; $wrongRoots acordes sem apoio".format(share * 100),
        )
    }

    fun layers(): RuleResult {
        val sets = (0 until song.lengthTicks step cell).map { from ->
            song.tracks
                .filter { t -> t.role != Role.MELODY && t.notes.any { it.start < from + cell && it.end > from } }
                .map { it.role }
                .toSet()
        }
        val pairs = sets.zipWithNext()
        val enters = pairs.count { (a, b) -> (b - a).isNotEmpty() }
        val leaves = pairs.count { (a, b) -> (a - b).isNotEmpty() }
        val passed = enters >= 1 && leaves >= 1 && sets.distinct().size >= 3 && song.tracks.size >= 3
        return result(
            Rule.LAYERS, passed, "$enters entradas, $leaves saídas, ${sets.distinct().size} combinações, ${song.tracks.size} faixas",
        )
    }

    fun ending(): RuleResult {
        val last = melody.last()
        val tonic = tonic(last.start)
        val chord = song.chords.last().chord
        val longest = melody.dropLast(1).maxOf { it.length }
        val before = previousChord(song.lengthTicks - 1)
        val bass = (song.track(Role.BASS) ?: song.track(Role.SUB))?.notes?.lastOrNull()
        val slows = song.tempos.last().bpm < song.tempos.first().bpm * 0.85
        val problems = buildList {
            if (last.pitch.mod(12) != tonic) add("melodia não termina na tônica")
            if (HarmonicFunction.of(chord, tonic) != HarmonicFunction.TONIC) add("acorde final ${chord.label()}")
            if (before == null || HarmonicFunction.of(before, tonic) != HarmonicFunction.DOMINANT) add("sem cadência antes do fim")
            if (last.length <= longest) add("última nota dura ${last.length}, a maior antes ${longest}")
            if (bass != null && bass.pitch.mod(12) != tonic) add("baixo fora da tônica")
            if (last.end != song.lengthTicks) add("melodia não vai até o fim")
            if (style?.ending == Ending.RITARDANDO && !slows) add("falta o ralentando")
            if (style?.ending == Ending.STOP && !stops()) add("falta a parada")
        }
        return result(Rule.ENDING, problems.isEmpty(), if (slows) "ralentando $problems" else "parada $problems")
    }

    private fun stops(): Boolean {
        val hit = song.lengthTicks - cell
        val silence = hit - cell / 4 until hit
        return song.tracks.filter { it.role.pitched || it.role == Role.DRUMS }.filter { it.role != Role.MELODY }
            .all { t -> t.notes.none { it.start < silence.last && it.end > silence.first } }
    }

    // --- Som --------------------------------------------------------------------------------------------------------

    fun range(): RuleResult {
        val out = song.tracks.filter { it.role != Role.DRUMS }.mapNotNull { t ->
            val info = Timbres[t.timbre] ?: return@mapNotNull "${t.timbre} não existe"
            val band = bassBand(t)
            val low = maxOf(info.low, band?.first ?: 0)
            val high = minOf(info.high, band?.last ?: 127)
            t.notes.count { it.pitch !in low..high }.takeIf { it > 0 }?.let { "${t.timbre}: $it notas fora de $low..$high" }
        }
        return result(Rule.RANGE, out.isEmpty(), out.joinToString())
    }

    /** Estilos que vivem do grave prometem uma faixa; ela só vale nos tons em que a promessa cabe. */
    private fun bassBand(track: Track): IntRange? {
        if (track.role != Role.BASS && track.role != Role.SUB || style == null || song.key.pitchClass !in style.tonics) return null
        return style.layers.firstOrNull { it.role == track.role }?.part?.let { it as? Part.Bass }?.let { it.low..it.high }
    }

    fun lowClarity(): RuleResult {
        val low = song.tracks.filter { it.role.pitched }.flatMap { it.notes }.sortedBy { it.start }
        var muddy = 0
        val sounding = mutableListOf<Note>()
        low.forEach { n ->
            sounding.removeAll { it.end <= n.start }
            muddy += sounding.count { o ->
                val under = minOf(o.pitch, n.pitch)
                val gap = abs(o.pitch - n.pitch)
                under < Voicing.MUD_LINE && gap in 1 until Voicing.MUD_GAP && minOf(o.end, n.end) - n.start > OVERLAP
            }
            sounding += n
        }
        return result(Rule.LOW_CLARITY, muddy == 0, "$muddy choques abaixo do Dó3")
    }

    fun voiceLeading(): RuleResult {
        val worst = song.tracks.filter { it.role in CHORDAL }.map { t ->
            val shapes = song.chords.mapIndexedNotNull { i, mark ->
                val end = song.chords.getOrNull(i + 1)?.tick ?: song.lengthTicks
                val sounding = t.notes.filter { it.start < end && it.end > mark.tick }.map { it.pitch }.distinct().sorted()
                if (sounding.isEmpty()) null else i to sounding
            }
            val moves = shapes.zipWithNext().filter { (a, b) -> b.first == a.first + 1 && a.second.size == b.second.size }
                .map { (a, b) -> a.second.zip(b.second).sumOf { (x, y) -> abs(x - y) } / a.second.size.toDouble() }
            val tops = shapes.zipWithNext().filter { (a, b) -> b.first == a.first + 1 && a.second.size == b.second.size }
                .maxOfOrNull { (a, b) -> abs(a.second.last() - b.second.last()) } ?: 0
            Triple(t.role, if (moves.isEmpty()) 0.0 else moves.average(), tops)
        }
        val passed = worst.all { it.second <= 3.0 && it.third <= 7 }
        return result(
            Rule.VOICE_LEADING, passed, worst.joinToString { "${it.first} %.1f semitons por voz, ponta ${it.third}".format(it.second) },
        )
    }

    /** A voz ligada atravessa a troca de acorde. A que não serve ao novo raspa nele, a menos que cante com a melodia. */
    fun heldChords(): RuleResult {
        val wrong = song.tracks.filter { it.role in CHORDAL }.flatMap { t ->
            t.notes.flatMap { n ->
                val changes = song.chords.map { it.tick }.filter { it > n.start && it < n.end }
                (listOf(n.start) + changes + n.end).zipWithNext().filter { (from, to) ->
                    to - from >= Song.PPQ && n.pitch !in chords.at(from) && melody.none { m ->
                        (m.pitch - n.pitch) % 12 == 0 && minOf(m.end, to) - maxOf(m.start, from) >= Song.PPQ / 2
                    }
                }.map { (from) -> "${t.role} ${n.pitch} no compasso ${from / bar + 1}" }
            }
        }
        return result(Rule.HELD_CHORDS, wrong.isEmpty(), "${wrong.size} notas estranhas ao acorde: ${wrong.joinToString()}")
    }

    fun dynamics(): RuleResult {
        val levels = melody.map { it.velocity }
        val mean = levels.average()
        val spread = sqrt(levels.sumOf { (it - mean) * (it - mean) } / levels.size)
        val onBeat = melody.filter { it.start % bar == 0 }.map { it.velocity }.average()
        val offBeat = melody.filter { (it.start % bar) % 480 != 0 }.map { it.velocity }.let { if (it.isEmpty()) 0.0 else it.average() }
        val grid = song.track(Role.DRUMS)?.notes.orEmpty().all { it.start % 20 == 0 }
        val passed = spread >= 3 && onBeat > offBeat && grid && levels.all { it in 1..127 }
        return result(Rule.DYNAMICS, passed, "variação %.1f, tempo forte %.0f, fraco %.0f".format(spread, onBeat, offBeat))
    }

    // --- Mapa --------------------------------------------------------------------------------------------------------

    fun structure(): RuleResult {
        val problems = buildList {
            if (song.lengthTicks % bar != 0) add("compasso final incompleto")
            if (song.sections.firstOrNull()?.tick != 0 || song.chords.firstOrNull()?.tick != 0) add("mapa não começa do zero")
            if (song.keys.first().tick != 0 || song.tempos.first().tick != 0) add("tom ou andamento não começa do zero")
            if (song.sections.any { it.tick % bar != 0 }) add("trecho fora do compasso")
            if (song.sections.zipWithNext().any { (a, b) -> b.tick <= a.tick }) add("trechos fora de ordem")
            if (song.chords.zipWithNext().any { (a, b) -> b.tick <= a.tick || a.chord == b.chord }) add("acordes fora de ordem")
            if (song.chords.any { it.tick >= song.lengthTicks }) add("acorde depois do fim")
            if (style == null) add("estilo desconhecido: ${song.style}")
            song.tracks.forEach { t ->
                if (t.notes.isEmpty()) add("${t.role} vazia")
                if (t.notes.any { it.length <= 0 || it.start < 0 || it.end > song.lengthTicks }) add("${t.role} com nota fora da música")
            }
            if (song.tracks.size > if (club) MAX_CLUB_TRACKS else MAX_TRACKS) add("${song.tracks.size} faixas")
            if (melody.zipWithNext().any { (a, b) -> b.start < a.end }) add("melodia com notas sobrepostas")
        }
        return result(Rule.STRUCTURE, problems.isEmpty(), problems.joinToString())
    }

    fun length(seconds: Int): RuleResult {
        val real = TempoMap(song).seconds(song.lengthTicks)
        val wanted = seconds.coerceIn(Forms.SECONDS)
        return result(Rule.LENGTH, real / wanted in 0.85..1.15, "%.1f s para $seconds s".format(real))
    }

    private companion object {
        val SUNG = setOf(SectionKind.A, SectionKind.B, SectionKind.C, SectionKind.DROP)
        val CHORDAL = setOf(Role.HARMONY, Role.PAD, Role.ARPEGGIO)
        const val OVERLAP = 60
        const val MAX_TRACKS = 8

        /** Limite do motor. O compositor fica em 8, que é o que o editor abre; as faixas do catálogo usam mais. */
        const val MAX_CLUB_TRACKS = 16
    }
}
