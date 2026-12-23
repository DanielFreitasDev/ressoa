package app.ressoa.theory.compose

import app.ressoa.theory.Note
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import kotlin.math.abs
import kotlin.math.sign

/** Uma célula escrita: ritmo e, quando já existe uma referência, a altura de cada nota no tom original da música. */
data class DraftNote(val start: Int, val length: Int, val ref: Int? = null, val weight: Double = 0.0, val fixed: Boolean = false)

typealias Draft = List<DraftNote>

/** Nenhuma linha cumpre as regras com este ritmo e estes acordes; quem compõe tenta outro rascunho. */
class NoMelody(where: String) : Exception("nenhuma melodia possível: $where")

/** Características que [Composer.similar] pede para manter. */
class Likeness(val motif: Motif, val density: Double, val center: Double)

/**
 * Escreve a melodia inteira: inventa o motivo, desenha as frases com ele e resolve as alturas trecho por trecho.
 * Cada material (A, B, C) é composto uma vez, escolhendo entre dezenas de tentativas; quando volta, volta variado.
 */
class MelodyWriter(
    private val style: Style,
    private val mood: Mood,
    private val tonic: Int,
    private val kind: ScaleKind,
    private val chords: ChordLine,
    private val low: Int,
    private val high: Int,
    private val rng: Rng,
    private val seedNotes: List<Int>? = null,
    private val likeness: Likeness? = null,
) {
    private val cell = style.cellTicks
    private val strong = (0 until style.cellBars).flatMap { bar -> style.strongBeats.map { it + bar * style.barTicks } }
    private val scale = Scale(tonic, kind)

    /** Centro da melodia de A: confortável para cantar e longe das pontas do instrumento. */
    private val center: Int = when {
        seedNotes != null -> (seedNotes.average() + 1).toInt()
        likeness != null -> likeness.center.toInt()
        else -> 70 + mood.register
    }.coerceIn(low + 7, maxOf(low + 7, high - 11))

    private class Theme(val cells: List<Draft>, val peak: Int, val center: Int)

    private val themes = mutableMapOf<Char, Theme>()
    lateinit var motif: Motif
        private set

    fun write(sections: List<SectionPlan>): List<Note> {
        val notes = mutableListOf<Note>()
        sections.forEach { section ->
            val material = section.material
            notes += when {
                section.label == "Final" -> writeOutro(section)
                material == null -> emptyList()
                else -> themes[material]?.let { revisit(section, it) } ?: invent(section, material)
            }
        }
        return notes
    }

    // --- Motivo ---------------------------------------------------------------------------------------------------

    private fun motifCandidates(): List<Motif> {
        likeness?.let { like ->
            // Mesma ideia rítmica e mesmo desenho geral, com um ou dois graus trocados.
            return List(8) { i ->
                val r = rng.fork("parecido$i")
                like.motif.copy(notes = like.motif.notes.mapIndexed { k, n ->
                    if (k > 0 && r.chance(0.35)) n.copy(degree = n.degree + (if (r.chance(0.5)) 1 else -1)) else n
                })
            }
        }
        val r = rng.fork("motivo")
        val pool = weightByDensity(style.rhythms.motifs, mood.density)
        return List(80) {
            val hits = Grid.parse(r.weighted(pool) { p -> p.second }.first, cell)
            contour(hits, r)
        }.distinct().map { it to it.appeal() + r.nextDouble() * 0.8 }.sortedByDescending { it.second }.take(5).map { it.first }
    }

    private fun contour(hits: List<Hit>, r: Rng): Motif {
        var degree = 0
        val drift = if (r.chance(0.6)) 1 else -1
        return Motif(cell, hits.mapIndexed { i, hit ->
            if (i > 0) {
                val size = r.weighted(listOf(0, 1, 2, 3, 4, 5)) { s ->
                    when (s) { 0 -> 0.8; 1 -> 5.0; 2 -> 2.2; 3 -> 0.5 + mood.leap; 4 -> 0.3 + mood.leap; else -> 0.15 * mood.leap }
                }
                // O desenho sobe até a metade e volta, ou o contrário.
                val up = if (i <= hits.size / 2) drift else -drift
                degree += if (r.chance(0.75)) up * size else -up * size
            }
            MotifNote(hit.start, hit.length, degree)
        })
    }

    /** [start] é onde o trecho começa: a música de pista pode abrir numa subida, com outra harmonia. */
    private fun seedMotifs(seeds: List<Int>, start: Int): List<Pair<Motif, Draft>> {
        val r = rng.fork("semente")
        // As quatro notas precisam caber antes do próximo tempo forte quando não pertencem ao acorde.
        val texts = (style.rhythms.motifs + SEED_RHYTHMS.getValue(if (style.beats % 3 == 0) 3 else 4))
        return texts.mapNotNull { text ->
            val hits = Grid.parse(text, cell)
            if (hits.size < seeds.size) return@mapNotNull null
            val fits = seeds.withIndex().all { (i, pitch) ->
                val beats = strong.filter { it in hits[i].start until hits[i].start + hits[i].length }
                val next = seeds.getOrNull(i + 1)
                beats.all { pitch in chords.at(start + it) } ||
                    next != null && abs(next - pitch) in 1..2 && next in chords.at(start + hits[i + 1].start)
            }
            if (!fits) return@mapNotNull null
            // Notas de fora da escala podem cair no mesmo grau; o motivo guarda a direção de cada movimento.
            val degrees = seeds.drop(1).foldIndexed(listOf(nearestDegree(seeds.first()))) { i, line, pitch ->
                val move = (pitch - seeds[i]).sign
                val degree = nearestDegree(pitch)
                line + if ((degree - line.last()).sign == move) degree else line.last() + move
            }
            val base = degrees.first()
            val notes =
                hits.mapIndexed { i, h -> MotifNote(
                    h.start, h.length, degrees.getOrElse(i) { degrees.last() + base - degrees[it % 4] } - base,
                ) }
            val draft = hits.mapIndexed { i, h ->
                if (i < seeds.size) DraftNote(h.start, h.length, seeds[i], 0.0, fixed = true) else DraftNote(h.start, h.length)
            }
            (Motif(cell, notes) to draft) to notes.size + r.nextDouble()
        }.sortedBy { it.second }.take(6).map { it.first }
    }

    private fun nearestDegree(pitch: Int): Int = scale.degree(scale.snap(pitch))!!

    // --- Material novo --------------------------------------------------------------------------------------------

    private fun invent(section: SectionPlan, material: Char): List<Note> {
        val r = rng.fork("material-$material")
        val seeds = seedNotes.takeIf { material == 'A' }
        val seedPlans = seeds?.let { seedMotifs(it, section.start) }.orEmpty()
        val bases: List<Pair<Motif, Draft?>> = when {
            material != 'A' && ::motif.isInitialized -> transforms(motif, material, r).map { it to null }
            seedPlans.isNotEmpty() -> seedPlans
            else -> motifCandidates().map { it to null }
        }
        val shift = when (material) {
            'A' -> 0
            'B' -> r.pick(listOf(3, 4, 5))
            else -> r.pick(listOf(-3, 2))
        }
        val home = (center + shift).coerceIn(low + 7, maxOf(low + 7, high - 9))
        var best: Attempt? = null
        for ((base, opening) in bases) repeat(TRIES) {
            val attempt = attempt(section, base, opening, home, material, r)
            if (attempt != null && (best == null || attempt.cost < best!!.cost)) best = attempt
        }
        val chosen = best ?: throw NoMelody("${style.id}, trecho ${section.label}")
        if (material == 'A') motif = chosen.motif
        themes[material] = Theme(splitCells(chosen.notes, section), chosen.peak, home)
        return chosen.notes
    }

    private class Attempt(val motif: Motif, val notes: List<Note>, val peak: Int, val cost: Double)

    /** B e C nascem do mesmo motivo, virado do avesso ou esticado, para a música soar de uma peça só. */
    private fun transforms(motif: Motif, material: Char, r: Rng): List<Motif> {
        val busy = motif.notes.size >= 5
        val ending = Grid.parse(r.pick(style.rhythms.links), cell).mapIndexed { i, h -> MotifNote(h.start, h.length, 2 - i) }
        val options = buildList {
            if (motif.headSize >= 2 && (busy || material == 'C')) add(motif.augmentHead())
            if (motif.headSize >= 2 && !busy) add(motif.fragment(r.pick(listOf(-1, 1, 2))))
            add(motif.invert())
            if (motif.headSize >= 2) add(motif.withEnding(ending).takeIf { it.notes.size >= 3 } ?: motif.invert())
        }
        return options.filter { it.notes.size >= 2 }.take(3)
    }

    private fun attempt(section: SectionPlan, base: Motif, opening: Draft?, home: Int, material: Char, r: Rng): Attempt? {
        val phrases = section.cadences.size
        val template = r.weighted(TEMPLATES) { it.second }.first
        val density = if (material == 'A') mood.density else (if (base.notes.size >= 5) 0.6 else -0.4) + 0.5 * mood.density
        val link = Grid.parse(r.weighted(weightByDensity(style.rhythms.links, density)) { it.second }.first, cell)
        val half = r.pick(style.rhythms.half)
        val full = r.pick(style.rhythms.full)
        val anchor = anchorDegree(section.start, home - 3)
        val pickup = if (r.chance(PICKUP_CHANCE + 0.3 * mood.density)) r.pick(listOf(1, 2)) else 0
        val drafts = mutableListOf<Draft>()
        for (phrase in 0 until phrases) {
            val closing = section.cadences[phrase]
            // O período de 4 frases repete o de 2, e só o fim é que cresce.
            val source = if (phrase >= 2) drafts.subList((phrase - 2) * 4, (phrase - 2) * 4 + 4).toList() else null
            template.forEachIndexed { i, letter ->
                val index = phrase * 4 + i
                val at = section.start + index * cell
                drafts += when {
                    i == 3 -> cadenceDraft(if (closing == Cadence.HALF) half else full, closing, at)
                    source != null -> source[i]
                    letter == 'a' && index == 0 && opening != null -> opening
                    letter == 'a' -> motifDraft(base, anchor + transposition(base, anchor, at, i, r))
                    else -> link.map { DraftNote(it.start, it.length) }
                }
            }
        }
        if (pickup > 0) for (i in 3 until drafts.lastIndex step 4) drafts[i] = withPickup(drafts[i], drafts[i + 1], pickup)
        return realize(section, drafts, home, r)?.let { (notes, peak, cost) ->
            Attempt(base, notes, peak, cost + judge(notes, section))
        }
    }

    /** Anacruse: uma ou duas notas no fim da cadência que empurram para a frase seguinte. */
    private fun withPickup(cadence: Draft, next: Draft, count: Int): Draft {
        val free = cell - cell / 4
        val goal = cadence.maxBy { it.length }
        if (next.first().start != 0 || goal.start + cell / 4 > free) return cadence
        val kept = cadence.filter { it.start < free }.map { it.copy(length = minOf(it.length, free - it.start)) }
        return kept + List(count) { DraftNote(cell - (count - it) * cell / 8, cell / 8) }
    }

    private fun motifDraft(base: Motif, degree: Int): Draft =
        base.notes.map { DraftNote(it.start, it.length, scale.pitch(degree + it.degree), MOTIF_WEIGHT) }

    /** Grau de partida: a nota do acorde inicial mais perto de [around]. */
    private fun anchorDegree(tick: Int, around: Int): Int {
        val chord = chords.at(tick)
        val pitch =
            (0..6).firstNotNullOf { d -> listOf(
                around - d, around + d,
            ).firstOrNull { it in chord && it in scale } ?: if (d == 6) around else null }
        return nearestDegree(pitch)
    }

    /** Escolhe a transposição do motivo que melhor encaixa no acorde da vez, sem ir longe demais. */
    private fun transposition(base: Motif, anchor: Int, at: Int, position: Int, r: Rng): Int {
        val options = if (position == 0) listOf(0, 0, 1, -1, 2) else listOf(1, -1, 2, -2, 0, 3)
        return options.minBy { t ->
            val clashes = base.notes.count { n ->
                strong.any { it in n.start until n.start + n.length && scale.pitch(anchor + t + n.degree) !in chords.at(at + it) }
            }
            clashes * 1.0 + abs(t) * 0.15 + r.nextDouble() * 0.9 + if (t == 0 && position != 0) 0.4 else 0.0
        }
    }

    private fun cadenceDraft(text: String, cadence: Cadence, at: Int): Draft {
        val hits = Grid.parse(text, cell)
        val goal = goalIndex(hits)
        val wanted = if (cadence == Cadence.HALF) HarmonicFunction.DOMINANT else HarmonicFunction.TONIC
        val ready = HarmonicFunction.of(chords.at(at + hits[goal].start), tonicAt(at)) == wanted
        if (ready) return hits.map { DraftNote(it.start, it.length) }
        // O acorde de chegada ainda não veio: espera por ele.
        val arrival = chords.nextChange(at + hits[goal].start, at) - at
        if (arrival !in 1 until cell) return hits.map { DraftNote(it.start, it.length) }
        return hits.filter { it.start + it.length <= arrival }.map { DraftNote(it.start, it.length) } +
            DraftNote(arrival, (cell - arrival) * 3 / 4)
    }

    private var shiftNow = 0
    private fun tonicAt(tick: Int): Int = (tonic + shiftNow).mod(12).also { check(tick >= 0) }

    // --- Volta do material ---------------------------------------------------------------------------------------

    private fun revisit(section: SectionPlan, theme: Theme): List<Note> {
        val r = rng.fork("volta-${section.label}-${section.start}")
        shiftNow = section.transpose
        // Na pista os trechos têm tamanhos diferentes: o tema se repete para encher e para onde o trecho acaba.
        val drafts = List(section.cells) { i ->
            val draft = theme.cells[i % theme.cells.size]
            val phrase = i / 4
            val at = section.start + i * cell
            val closing = section.cadences[minOf(phrase, section.cadences.lastIndex)]
            when {
                i % 4 == 3 && !lands(draft, at, closing) ->
                    cadenceDraft(r.pick(if (closing == Cadence.HALF) style.rhythms.half else style.rhythms.full), closing, at)
                i % 4 == 0 || i % 4 == 3 -> draft
                // A primeira volta muda pouco; as seguintes, mais.
                r.chance(0.3 + 0.2 * section.visit + 0.25 * mood.density) -> ornament(draft, r)
                else -> draft
            }
        }
        val written = drafts.map { draft -> draft.map { n -> n.copy(ref = n.ref?.plus(section.transpose), fixed = false) } }
        val home = theme.center + section.transpose
        // O ápice fica na mesma nota de antes; se o acorde de agora não deixar, procura outro lugar.
        val result = realize(section, written, home, r, theme.peak + section.transpose)
            ?: (0 until 8).firstNotNullOfOrNull { realize(section, written, home, r) }
            ?: written.map { draft -> draft.map { it.copy(ref = null) } }.let { free ->
                (0 until 8).firstNotNullOfOrNull { realize(section, free, home, r) }
            }
        shiftNow = 0
        return result?.first ?: throw NoMelody("${style.id}, volta em ${section.label}")
    }

    private fun lands(draft: Draft, at: Int, cadence: Cadence): Boolean {
        val goal = draft.maxBy { it.length }
        val wanted = if (cadence == Cadence.HALF) HarmonicFunction.DOMINANT else HarmonicFunction.TONIC
        val fits = HarmonicFunction.of(chords.at(at + goal.start), tonicAt(at)) == wanted
        return fits && (cadence == Cadence.HALF || goal.ref != null && (goal.ref + shiftNow - tonicAt(at)).mod(12) in setOf(0, 3, 4))
    }

    /** Divide uma nota longa e deixa a nova nota livre para virar passagem ou bordadura. */
    private fun ornament(draft: Draft, r: Rng): Draft {
        val shortest = if (style.unit == 4) 240 else 160
        val long = draft.indices.filter { draft[it].length >= shortest * 2 }
        if (long.isEmpty()) return draft
        val i = r.pick(long)
        val n = draft[i]
        val first = if (n.length % 3 == 0 && n.length / 3 * 2 >= shortest) n.length / 3 * 2 else n.length / 2
        return draft.take(i) + n.copy(length = first) + DraftNote(n.start + first, n.length - first) + draft.drop(i + 1)
    }

    private fun splitCells(notes: List<Note>, section: SectionPlan): List<Draft> = List(section.cells) { i ->
        val from = section.start + i * cell
        notes.filter { it.start in from until from + cell }
            .map { DraftNote(it.start - from, it.length, it.pitch - section.transpose, RETURN_WEIGHT) }
    }

    // --- Final ---------------------------------------------------------------------------------------------------

    private fun writeOutro(section: SectionPlan): List<Note> {
        val r = rng.fork("final")
        shiftNow = section.transpose
        val home = themes['A']?.center ?: center
        val anchor = anchorDegree(section.start, home - 2)
        val options = List(6) {
            val link = Grid.parse(r.pick(style.rhythms.links), cell).map { DraftNote(it.start, it.length) }
            val drafts = buildList {
                repeat(section.cells - 4) { add(emptyList()) }
                if (section.cells >= 4) {
                    add(motifDraft(motif, anchor))
                    add(motifDraft(motif, anchor + transposition(motif, anchor, section.start + cell, 1, r)))
                }
                add(link)
                add(listOf(DraftNote(0, cell)))
            }
            realize(section, drafts, home + section.transpose, r, null, closing = true)
        }
        shiftNow = 0
        return options.filterNotNull().minByOrNull { it.third }?.first ?: throw NoMelody("${style.id}, final")
    }

    // --- Do rascunho às notas ------------------------------------------------------------------------------------

    private fun realize(
        section: SectionPlan, drafts: List<Draft>, home: Int, r: Rng, wantedPeak: Int? = null, closing: Boolean = false,
    ): Triple<List<Note>, Int, Double>? {
        val key = (tonic + section.transpose).mod(12)
        val total = section.cells * cell
        val floor = maxOf(low, home - 9)
        val ceiling = minOf(high, home + 10)
        val slots = mutableListOf<Slot>()
        drafts.forEachIndexed { index, draft ->
            val at = section.start + index * cell
            val lastOfPhrase = index % 4 == 3 && !closing || closing && index == drafts.lastIndex
            val goal = if (lastOfPhrase) goalIndex(draft.map { Hit(it.start, it.length, 'x') }) else -1
            draft.forEachIndexed { i, n ->
                val start = at + n.start
                val chord = chords.at(start)
                val beats = strong.map { at + it }.filter { it in start until start + n.length }
                val previous = slots.lastOrNull()
                slots += Slot(
                    start, n.length, chord, beats.map { chords.at(it) }, LocalScale.of(key, kind, chord), n.ref, n.weight, n.fixed,
                    goal = if (i == goal) (if (closing) Cadence.FULL else section.cadences[index / 4]) else null,
                    curve = home + arch((start - section.start) / total.toDouble(), closing),
                    afterBreath = previous == null || start - previous.end >= BREATH || index % 4 == 0 && i == 0,
                )
            }
        }
        val solver = LineSolver(key, kind.minorish, mood.leap, finalOnTonic = closing || section.material == 'A')
        if (closing) return solver.solve(slots, floor, ceiling, null, 200, r)?.let { Triple(toNotes(slots, it), 0, it.cost) }

        val peakSlot = choosePeak(slots, section, total, wantedPeak, r) ?: return null
        val fixedTop = slots.filter { it.fixed }.maxOfOrNull { it.ref!! } ?: 0
        val under = slots[peakSlot].strongChords.ifEmpty { listOf(slots[peakSlot].chord) }
        val peaks = if (wantedPeak != null) listOf(wantedPeak) else
            (maxOf(home + 4, fixedTop + 1)..minOf(
                high, maxOf(home + 10, fixedTop + 5),
            )).filter { p -> under.all { p in it } }.sortedBy { abs(it - home - 7) }.take(
                3,
            )
        return peaks.mapNotNull { peak ->
            solver.solve(slots, floor, ceiling, peakSlot, peak, r)?.let { line ->
                Triple(toNotes(slots, line), peak, line.cost + 0.04 * abs(peak - home - 7))
            }
        }.minByOrNull { it.third }
    }

    private fun toNotes(slots: List<Slot>, line: Line): List<Note> =
        slots.mapIndexed { i, s -> Note(s.start, s.length, line.pitches[i], 80) }

    /** O ponto alto fica na última frase do trecho, entre 50% e 82% do caminho, numa nota que dê tempo de ouvir. */
    private fun choosePeak(slots: List<Slot>, section: SectionPlan, total: Int, wanted: Int?, r: Rng): Int? =
        slots.indices.filter { i ->
            val place = (slots[i].start - section.start) / total.toDouble()
            place in PEAK_FROM..PEAK_TO && slots[i].goal == null && !slots[i].fixed &&
                slots[i].chord.pitchClasses.any { pc -> slots[i].strongChords.all { pc in it } }
        }.maxByOrNull { i ->
            val s = slots[i]
            (if (wanted != null && s.ref == wanted) 9.0 else 0.0) + minOf(
                s.length, 960,
            ) / 480.0 + (if (s.strongChords.isNotEmpty()) 0.6 else 0.0) + r.nextDouble() * 0.7
        }

    /** Curva da frase: parte de baixo, cresce até o ápice e desce para a cadência. */
    private fun arch(place: Double, closing: Boolean): Double = when {
        closing -> -1.0 - 3 * place
        place < 0.7 -> -3.0 + 7.0 * place / 0.7
        else -> 4.0 - 7.0 * (place - 0.7) / 0.3
    }

    /** Nota geral de uma melodia pronta: o que só se vê olhando para o conjunto. Menor é melhor. */
    private fun judge(notes: List<Note>, section: SectionPlan): Double {
        val moves = notes.zipWithNext { a, b -> b.pitch - a.pitch }
        val steps = moves.count { abs(it) in 1..2 } / moves.size.toDouble()
        val repeats = moves.count { it == 0 } / moves.size.toDouble()
        val turns = moves.filter { it != 0 }.zipWithNext().count { (a, b) -> a.sign != b.sign } / moves.size.toDouble()
        val span = notes.maxOf { it.pitch } - notes.minOf { it.pitch }
        val variety = notes.map { it.pitch }.distinct().size
        var cost = 0.0
        cost += 1.6 * maxOf(0.0, 0.5 - steps) + 1.2 * maxOf(0.0, steps - 0.85)
        cost += 1.5 * maxOf(0.0, repeats - 0.2)
        cost += 1.5 * maxOf(0.0, turns - 0.5)
        cost += 0.12 * maxOf(0, 9 - span) + 0.1 * maxOf(0, span - 17)
        cost += 0.15 * maxOf(0, 5 - variety)
        likeness?.let { like ->
            val density = notes.size / (section.cells * cell / 480.0)
            cost += 1.2 * abs(density - like.density) / like.density
        }
        if (section.material == 'B') cost += sameness(notes, section)
        return cost
    }

    /** B precisa se distinguir de A pela altura ou pela quantidade de notas, e não só pelos acordes. */
    private fun sameness(notes: List<Note>, section: SectionPlan): Double {
        val a = themes['A']?.cells ?: return 0.0
        val pitches = a.flatten().mapNotNull { it.ref }
        val register = abs(notes.map { it.pitch }.average() - pitches.average())
        val before = pitches.size / a.size.toDouble()
        val now = notes.size / section.cells.toDouble()
        val density = maxOf(before, now) / minOf(before, now)
        return 1.2 * (maxOf(0.0, 1 - register / 2.5) + maxOf(0.0, 1 - (density - 1) / 0.25))
    }

    private fun weightByDensity(pool: List<String>, density: Double): List<Pair<String, Double>> {
        val sizes = pool.map { text -> text.count { it != '.' && it != '-' } }
        val min = sizes.min()
        val range = maxOf(1, sizes.max() - min)
        return pool.mapIndexed { i, text ->
            val place = 2.0 * (sizes[i] - min) / range - 1
            text to 1.0 / (0.15 + (place - density) * (place - density))
        }
    }

    companion object {
        private const val TRIES = 9
        private const val MOTIF_WEIGHT = 0.55
        private const val RETURN_WEIGHT = 1.8
        private const val BREATH = 240
        private const val PICKUP_CHANCE = 0.4
        const val PEAK_FROM = 0.5
        const val PEAK_TO = 0.82

        /** Desenho da frase em células: `a` motivo, `b` continuação, `c` cadência. */
        private val TEMPLATES = listOf("aabc" to 3.0, "abac" to 2.0, "aaac" to 0.8)

        private val SEED_RHYTHMS = mapOf(
            4 to listOf("x-x-x-x-........", "x-x-x-x-x-------", "xxxx............", "xxxxx---x---...."),
            3 to listOf("xx-xx-......", "x-x-xx--....", "xxxx--......", "xxxx--x-----"),
        )

        fun goalIndex(hits: List<Hit>): Int = hits.indices.maxWith(compareBy<Int> { hits[it].length }.thenBy { it })
    }
}
