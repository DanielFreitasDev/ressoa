package app.ressoa.theory.compose

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import kotlin.math.abs

val Role.pitched: Boolean get() = this != Role.DRUMS && this != Role.EFFECTS

/** Distribui a música entre as camadas do estilo, trecho a trecho. */
class Arranger(private val plan: Blueprint, private val rng: Rng, private val sounds: Map<Role, String> = emptyMap()) {
    private val style = plan.style
    private val cell = style.cellTicks
    private val performer = Performer(style, plan.mood)
    private val end = plan.form.lengthTicks
    private val finalCell = end - cell

    fun timbre(layer: Layer): String {
        sounds[layer.role]?.takeIf { it in layer.timbres }?.let { return it }
        // As listas vão do som mais claro ao mais escuro.
        val wanted = (1 - plan.mood.brightness) / 2 * (layer.timbres.size - 1)
        return rng.fork("timbre-${layer.role}-${layer.timbres.first()}")
            .weighted(layer.timbres.withIndex().toList()) { 1 / (0.35 + abs(it.index - wanted)) }.value
    }

    /** Monta as faixas que não estão em [kept]. A melodia chega pronta em [melody]. */
    fun arrange(melody: List<Note>, kept: List<Track>): List<Track> {
        val keepRoles = kept.map { it.role }.toSet()
        val feels = chooseFeels(kept)
        return style.layers.filter { it.role !in keepRoles }.mapNotNull { layer ->
            val timbre = timbre(layer)
            val notes = when (val part = layer.part) {
                Part.Melody -> performer.melody(melody, plan.sections, layer.velocity)
                Part.Counter -> performer.melody(counter(layer, timbre, melody), plan.sections, layer.velocity)
                is Part.Bass -> performer.backing(bass(layer, timbre, part, feels), plan.sections, 4.0)
                Part.Drums -> performer.backing(drums(layer, feels), plan.sections, 3.0)
                Part.Transition -> transition(layer, timbre)
                is Part.Comp -> performer.backing(comp(layer, timbre, part), plan.sections, 4.0)
                is Part.Sustain -> performer.backing(sustain(layer, timbre, part), plan.sections, 1.0)
            }
            if (notes.isEmpty()) null else Track(layer.role, timbre, notes, name = name(layer, timbre), sound = layer.sound)
        }
    }

    private fun name(layer: Layer, timbre: String): String =
        Timbres[timbre]?.pt ?: app.ressoa.theory.Kit.byId(timbre)?.pt ?: layer.role.name

    // --- Forma ---------------------------------------------------------------------------------------------------

    /** Células em que a camada toca, com o trecho a que pertencem. */
    private fun cells(layer: Layer): List<Spot> = plan.sections.flatMap { section ->
        val margin = section.energy - layer.from
        if (section.energy !in layer.from..layer.to) return@flatMap emptyList()
        // Quem mal alcança a energia do trecho entra só na segunda metade: o arranjo cresce por dentro. No primeiro
        // trecho, só a base abre a música.
        val late = margin < LATE_ENTRY || section.start == 0 && layer.from > OPENING
        val roomy = section.cells >= 4 || section.kind == SectionKind.INTRO
        val first = if (late && roomy && section.kind != SectionKind.OUTRO && layer.from > 0) section.cells / 2 else 0
        (first until section.cells).map { Spot(section, it, section.start + it * cell) }
    }

    private class Spot(val section: SectionPlan, val index: Int, val start: Int) {
        val closesPhrase: Boolean get() = index % Style.PHRASE_CELLS == Style.PHRASE_CELLS - 1
    }

    /** Fim das camadas de acompanhamento: na parada, um tempo de silêncio antes do último acorde. */
    private fun cut(notes: List<Note>): List<Note> {
        if (style.ending != Ending.STOP) return notes
        val silence = finalCell - cell / 4
        return notes.filter { it.start !in silence until finalCell }.map { n ->
            if (n.start < silence && n.end > silence) n.copy(length = silence - n.start) else n
        }
    }

    // --- Baixo e bateria -------------------------------------------------------------------------------------------

    private fun chooseFeels(kept: List<Track>): Map<Char, Feel> {
        val r = rng.fork("levada")
        val first = matching(kept) ?: r.pick(style.feels)
        val second = matching(kept) ?: if (r.chance(0.6)) r.pick(style.feels) else first
        return mapOf('A' to first, 'B' to second, 'C' to first)
    }

    /** Com a bateria ou o baixo travados, usa a levada cujo desenho mais se parece com o que ficou. */
    private fun matching(kept: List<Track>): Feel? {
        val kicks = kept.firstOrNull { it.role == Role.DRUMS }?.notes?.filter { it.pitch in DrumWriter.KICKS }
        val bass = kept.firstOrNull { it.role == Role.BASS }?.notes
        val steps = (kicks?.takeIf { it.isNotEmpty() } ?: bass ?: return null).groupingBy { it.start % cell }.eachCount()
        return style.feels.maxByOrNull { feel ->
            val patterns = if (kicks != null) {
                feel.bass
            } else {
                feel.groove?.lines.orEmpty().filter { it.first.midi in DrumWriter.KICKS }.map { it.second }
            }
            patterns.flatMap { Grid.parse(it, cell) }.map { it.start }.toSet().sumOf { steps[it] ?: -1 }
        }
    }

    private fun bass(layer: Layer, timbre: String, part: Part.Bass, feels: Map<Char, Feel>): List<Note> {
        val info = Timbres[timbre]!!
        val low = maxOf(part.low, info.low)
        // Tom pedido pela pessoa pode não caber numa faixa estreita: aí ela abre até completar a oitava.
        val fits = plan.chords.all { (_, chord) -> (low..part.high).any { it.mod(12) == chord.bass.mod(12) } }
        val writer = BassWriter(plan.line, low, minOf(info.high, if (fits) part.high else maxOf(part.high, low + 11)), plan.kind)
        val r = rng.fork("baixo-${layer.role}")
        val choice = "ABC".associateWith { r.pick(feels.getValue(it).bass) }
        return cut(cells(layer).flatMap { spot ->
            val tonic = plan.tonic + spot.section.transpose
            val pattern = if (spot.start == finalCell) "R" else choice.getValue(spot.section.material ?: 'A')
            writer.write(pattern, spot.start, cell, tonic, layer.velocity)
        })
    }

    private fun drums(layer: Layer, feels: Map<Char, Feel>): List<Note> {
        val out = mutableListOf<Note>()
        cells(layer).forEach { spot ->
            val groove = feels.getValue(spot.section.material ?: 'A').groove ?: return@forEach
            val light = spot.section.energy < LIGHT_BELOW && groove.light.isNotEmpty()
            val v = layer.velocity
            when {
                spot.start == finalCell -> out += DrumWriter.write(lastHit(groove), spot.start, cell, v)
                spot.section.kind == SectionKind.BUILD && spot.index >= spot.section.cells - 2 ->
                    out += DrumWriter.roll(rollPiece(groove), spot.start, cell, v)
                spot.closesPhrase && !light -> out += DrumWriter.write(groove.fill, spot.start, cell, v)
                else -> out += DrumWriter.write(if (light) groove.light else groove.lines, spot.start, cell, v)
            }
            if (groove.crash && spot.index == 0 && spot.section.energy >= 0.68) out += Note(spot.start, 120, Drum.CRASH.midi, v - 4)
        }
        return cut(out)
    }

    private fun lastHit(groove: Groove): List<Pair<Drum, String>> {
        val low = groove.lines.map { it.first }.firstOrNull { it.midi in DrumWriter.KICKS && it != Drum.SURDO_MUTE }
        return listOfNotNull(low?.let { it to "X" }, if (groove.crash) Drum.CRASH to "x" else null)
    }

    private fun rollPiece(groove: Groove): Drum {
        val pieces = groove.lines.map { it.first }
        return pieces.firstOrNull { it == Drum.SNARE || it == Drum.CLAP || it == Drum.SNARE_ALT } ?: pieces.first()
    }

    // --- Harmonia ------------------------------------------------------------------------------------------------

    private fun voicing(timbre: String, voices: Int, low: Int, high: Int, power: Boolean = false): List<IntArray> {
        val info = Timbres[timbre]!!
        return Voicing(voices, maxOf(low, info.low), minOf(high, info.high)).lead(
            plan.chords.map { (_, chord) -> if (power) Chord(chord.root, ChordQuality.POWER) else chord },
        )
    }

    private fun chordIndex(tick: Int): Int = plan.chords.indexOfLast { it.first <= tick }

    private fun comp(layer: Layer, timbre: String, part: Part.Comp): List<Note> {
        val shapes = voicing(timbre, part.voices, part.low, part.high, part.power)
        val r = rng.fork("acompanhamento-${layer.role}")
        val first = r.pick(part.patterns)
        val second = if (r.chance(0.5)) r.pick(part.patterns) else first
        return cut(cells(layer).flatMap { spot ->
            val pattern = if (spot.start == finalCell) "x" else if (spot.section.material == 'B') second else first
            Grid.parse(pattern, cell).flatMap { hit ->
                val at = spot.start + hit.start
                val index = chordIndex(at)
                val shape = shapes[index]
                val stop = minOf(at + hit.length, plan.chords.getOrNull(index + 1)?.first ?: end)
                val voices = if (hit.symbol.isDigit()) listOf(shape[(hit.symbol - '0') % shape.size]) else shape.toList()
                val force = when (hit.symbol) { 'X' -> 8; 'o' -> -14; else -> 0 }
                voices.map { Note(at, stop - at, it, layer.velocity + force) }
            }
        })
    }

    private fun sustain(layer: Layer, timbre: String, part: Part.Sustain): List<Note> {
        val shapes = voicing(timbre, part.voices, part.low, part.high)
        return cut(cells(layer).flatMap { spot ->
            val stop = spot.start + cell
            var at = spot.start
            buildList {
                while (at < stop) {
                    val index = chordIndex(at)
                    val until = minOf(stop, plan.chords.getOrNull(index + 1)?.first ?: end)
                    shapes[index].forEach { add(Note(at, until - at, it, layer.velocity)) }
                    at = until
                }
            }
        }).let { joinHeld(it) }
    }

    /** Emenda notas que continuam iguais de uma célula para a outra: a camada não deve reatacar à toa. */
    private fun joinHeld(notes: List<Note>): List<Note> {
        val open = LinkedHashMap<Int, Note>()
        val out = mutableListOf<Note>()
        notes.sortedBy { it.start }.forEach { n ->
            val held = open[n.pitch]
            if (held != null && held.end == n.start && held.length < cell * 2 && n.start != finalCell) open[n.pitch] = held.copy(
                length = held.length + n.length,
            )
            else {
                held?.let { out += it }
                open[n.pitch] = n
            }
        }
        return (out + open.values).sortedWith(compareBy<Note> { it.start }.thenBy { it.pitch })
    }

    // --- Segunda voz e efeitos --------------------------------------------------------------------------------------

    /** Notas longas abaixo da melodia; quando ela para na cadência, a segunda voz responde. */
    private fun counter(layer: Layer, timbre: String, melody: List<Note>): List<Note> {
        val info = Timbres[timbre]!!
        val out = mutableListOf<Note>()
        var last = -1
        cells(layer).forEach { spot ->
            val above = melody.filter { it.start < spot.start + cell && it.end > spot.start }
            val roof = minOf((above.minOfOrNull { it.pitch } ?: 74) - 3, info.high)
            val tonic = plan.tonic + spot.section.transpose
            var at = spot.start
            while (at < spot.start + cell) {
                val index = chordIndex(at)
                val until = minOf(spot.start + cell, plan.chords.getOrNull(index + 1)?.first ?: end)
                val chord = plan.chords[index].second
                val pitch = pick(chord.pitchClasses.drop(1) + chord.pitchClasses.first(), roof, info.low, last)
                if (pitch != null) {
                    val answers = spot.closesPhrase && spot.start != finalCell && until == spot.start + cell && until - at >= cell / 2
                    if (answers) out += answer(at, until, pitch, tonic, roof, info.low) else out += Note(at, until - at, pitch, 80)
                    last = out.last().pitch
                }
                at = until
            }
        }
        return cut(out)
    }

    private fun pick(classes: List<Int>, roof: Int, floor: Int, last: Int): Int? {
        val around = if (last > 0) last else roof - 5
        return (maxOf(floor, MIN_COUNTER)..roof).filter { it.mod(12) in classes }.minByOrNull { p ->
            abs(p - around) + classes.indexOf(p.mod(12)) * 0.6 + if (p == last) 0.8 else 0.0
        }
    }

    private fun answer(at: Int, until: Int, pitch: Int, tonic: Int, roof: Int, floor: Int): List<Note> {
        val scale = LocalScale.of(tonic, plan.kind, plan.line.at(at))
        val step = cell / 8
        val hold = until - at - 3 * step
        val path = (pitch - 7..pitch + 7).filter { it.mod(12) in scale && it in floor..roof }
        val i = path.indexOf(pitch)
        val run = listOf(i + 1, i + 2, i + 1).map { path.getOrElse(it) { _ -> path[maxOf(0, i - 1)] } }
        return listOf(Note(at, hold, pitch, 80)) + run.mapIndexed { k, p -> Note(at + hold + k * step, step, p, 80) }
    }

    private fun transition(layer: Layer, timbre: String): List<Note> {
        val pitch = Timbres[timbre]!!.run { (low + high) / 2 }
        return plan.sections.zipWithNext().filter { (a, b) -> b.kind == SectionKind.DROP || b.energy - a.energy > 0.45 }.map { (a, b) ->
            if ("impact" in timbre) Note(b.start, cell, pitch, layer.velocity)
            else minOf(a.cells, 2).let { Note(b.start - it * cell, it * cell, pitch, layer.velocity) }
        }
    }

    private companion object {
        const val LATE_ENTRY = 0.07
        const val OPENING = 0.1
        const val LIGHT_BELOW = 0.55
        const val MIN_COUNTER = 54
    }
}
