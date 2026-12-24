package app.ressoa.theory.compose

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Chord
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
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
        return style.layers.filter { it.role !in keepRoles }.map { layer ->
            val timbre = timbre(layer)
            val part = layer.part
            val written = when (part) {
                Part.Melody -> performer.melody(melody, plan.sections, layer.velocity)
                Part.Counter -> performer.melody(counter(layer, timbre, melody), plan.sections, layer.velocity)
                is Part.Bass -> performer.backing(clear(bass(layer, timbre, part, feels), kept), plan.sections, 4.0)
                Part.Sub -> emptyList()
                is Part.Double -> performer.melody(double(layer, timbre, part, melody), plan.sections, layer.velocity)
                is Part.Phrase -> performer.backing(phrase(layer, part), plan.sections, 4.0)
                Part.Drums -> performer.backing(drums(layer, feels), plan.sections, 3.0)
                Part.Transition -> if (style.club != null) effects(layer, timbre) else transition(layer, timbre)
                is Part.Comp -> performer.backing(comp(layer, timbre, part), plan.sections, 4.0)
                is Part.Sustain -> performer.backing(sustain(layer, timbre, part), plan.sections, 1.0)
            }
            layer to Track(layer.role, timbre, written, name(layer, timbre), layer.sound, lanes(layer, timbre))
        }.let { drafts ->
            val low = (drafts.map { it.second } + kept).firstOrNull { it.role == Role.BASS }?.notes.orEmpty()
            drafts.map { (layer, track) -> if (layer.part == Part.Sub) track.copy(notes = sub(layer, low)) else track }
        }.map { if (style.club == null) it else it.copy(notes = breathe(it.copy(notes = soften(it, melody)))) }
            .filter { it.notes.isNotEmpty() }
    }

    // --- Pista ----------------------------------------------------------------------------------------------------

    private val stages = ClubStage.letters(plan.sections)
    private val turns = ClubTurns(plan.sections, style.layers)
    private val motion = ClubMotion(plan.sections, cell, end)

    private fun cued(layer: Layer, cue: Cue): List<Spot> = plan.sections.flatMapIndexed { i, section ->
        (0 until section.cells).mapNotNull { index ->
            val start = section.start + index * cell
            val mark = when (cue) {
                is Blocks -> cue.marks.getOrElse(start / cell / BLOCK) { '.' }
                is Stages -> turns.mark(layer, i, index)
            }
            if (mark == '.') null else Spot(section, index, start, stages[i], mark)
        }
    }

    private fun lanes(layer: Layer, timbre: String): List<AutomationLane> {
        val drawn = layer.motions.map { motion.lane(it) }
        if (style.club == null) return drawn
        val kick = if (layer.role == Role.DRUMS) Kit.byId(timbre)?.kickNote?.let { tunedKick(it) } else null
        val level = if (drawn.none { it.target == AutomationTarget.GAIN_DB }) motion.level(layer.role, layer.sound.gainDb) else null
        return drawn + listOfNotNull(kick, level)
    }

    /** O bumbo de cauda longa é uma nota: ela acompanha o baixo do acorde, na mesma oitava do sub. */
    private fun tunedKick(note: Int): AutomationLane {
        var last: Float? = null
        val points = plan.chords.flatMap { (tick, chord) ->
            val shift = (SUB_WIDE.first { it.mod(12) == chord.bass.mod(12) } - note).toFloat()
            // A troca vem antes do tempo, quando a cauda do golpe anterior já morreu.
            val at = maxOf(0, tick - KICK_AHEAD)
            listOfNotNull(last?.takeIf { it != shift && at > 0 }?.let { AutomationPoint(at - 1, it) },
                AutomationPoint(at, shift).takeIf { last != shift }).also { last = shift }
        }
        return AutomationLane(AutomationTarget.PITCH_SEMITONES, points)
    }

    /**
     * A sétima maior e a nona raspam na melodia que segura a nota vizinha. Onde o choque dura, a voz do acorde cede e canta a nota da
     * melodia. Uma voz ligada atravessa a troca de acorde, e a nota que ela canta em um pode não servir ao outro: cada um é visto à parte.
     */
    private fun soften(track: Track, melody: List<Note>): List<Note> {
        if (track.role != Role.HARMONY && track.role != Role.PAD && track.role != Role.ARPEGGIO) return track.notes
        val held = melody.filter { it.length >= Song.PPQ }
        fun yielded(n: Note): Note {
            val chord = plan.line.at(n.start)
            val top = held.firstOrNull { m ->
                minOf(m.end, n.end) - maxOf(m.start, n.start) >= Song.PPQ / 2 && (m.pitch - n.pitch).mod(12) in RUB && m.pitch in chord
            }
            return if (top == null) n else n.copy(pitch = n.pitch + if ((top.pitch - n.pitch).mod(12) == 1) 1 else -1)
        }
        return track.notes.flatMap { n ->
            val changes = plan.chords.map { it.first }.filter { it > n.start && it < n.end }
            (listOf(n.start) + changes + n.end).zipWithNext { from, to -> yielded(n.copy(start = from, length = to - from)) }
                // Se a altura não mudou, continua uma nota só, sem novo ataque.
                .fold(emptyList<Note>()) { done, part ->
                    val last = done.lastOrNull()
                    if (last?.pitch == part.pitch) done.dropLast(1) + last.copy(length = part.end - last.start) else done + part
                }
        }.distinctBy { it.start to it.pitch }
    }

    /** Silêncio antes de cada drop. A melodia pode atravessá-lo, e os efeitos vivem dele. */
    private fun breathe(track: Track): List<Note> {
        val gap = (style.club ?: return track.notes).gap * Song.PPQ
        if (gap == 0 || track.role == Role.EFFECTS || track.role == Role.MELODY) return track.notes
        val drops = plan.sections.zipWithNext().filter { (a, b) -> a.kind == SectionKind.BUILD && b.kind == SectionKind.DROP }
            .map { it.second.start }
        return track.notes.mapNotNull { n ->
            val drop = drops.firstOrNull { n.start < it && n.end > it - gap } ?: return@mapNotNull n
            if (n.start >= drop - gap) null else n.copy(length = drop - gap - n.start)
        }
    }

    private fun sub(layer: Layer, bass: List<Note>): List<Note> {
        val open = cells(layer).map { it.start / cell }.toSet()
        val roots = if (plan.key.pitchClass in Blueprint.OUT_OF_REACH) SUB_WIDE else SUB
        return bass.filter { it.start / cell in open }.mapNotNull { n ->
            fun low(pitch: Int) = roots.firstOrNull { it.mod(12) == pitch.mod(12) }
            // Nota de passagem que não existe no grave vira a fundamental, ou se cala quando as duas embolariam.
            val pitch = low(n.pitch)
                ?: low(plan.line.at(n.start).bass)?.takeIf { n.pitch - it >= Voicing.MUD_GAP }
                ?: return@mapNotNull null
            n.copy(pitch = pitch, velocity = (n.velocity + layer.velocity) / 2)
        }.distinctBy { it.start }
    }

    /** Com o sub travado, o baixo novo não pode bater nele: a nota que embolaria copia a do sub, uma oitava acima. */
    private fun clear(bass: List<Note>, kept: List<Track>): List<Note> {
        val sub = kept.firstOrNull { it.role == Role.SUB }?.notes ?: return bass
        return bass.map { n ->
            val under = sub.firstOrNull { it.start < n.end && it.end > n.start && abs(it.pitch - n.pitch) in 1 until Voicing.MUD_GAP }
            if (under == null) n else n.copy(pitch = under.pitch + if (under.pitch + 12 <= 48) 12 else 0)
        }
    }

    private fun double(layer: Layer, timbre: String, part: Part.Double, melody: List<Note>): List<Note> {
        val open = cells(layer).map { it.start }.toSet()
        val info = Timbres[timbre]!!
        return melody.filter { it.start / cell * cell in open }.map { n ->
            var pitch = n.pitch + part.semitones
            while (pitch > info.high) pitch -= 12
            while (pitch < info.low) pitch += 12
            n.copy(pitch = pitch)
        }.let { cut(it) }
    }

    private fun phrase(layer: Layer, part: Part.Phrase): List<Note> {
        val tunes = part.texts.map { Tune.parse(it, cell, layer.velocity) }
        return cut(cells(layer).filter { it.start != finalCell }.flatMap { spot ->
            val tune = tunes[if (spot.mark.isDigit()) spot.mark - '1' else 0]
            val from = spot.index % tune.bars * cell
            tune.notes.filter { it.start in from until from + cell }
                .map { it.copy(start = spot.start + it.start - from, length = minOf(it.length, end - spot.start - it.start + from)) }
        })
    }

    private fun effects(layer: Layer, timbre: String): List<Note> {
        val pitch = Timbres[timbre]!!.run { (low + high) / 2 }
        val open = cells(layer).map { it.start }.toSet()
        fun note(start: Int, cells: Int) = Note(start, cells * cell, pitch, layer.velocity)
        return plan.sections.indices.flatMap { i ->
            val s = plan.sections[i]
            val stop = s.start + s.cells * cell
            val lands = s.kind == SectionKind.DROP && plan.sections.getOrNull(i - 1)?.kind != SectionKind.DROP
            when {
                "riser" in timbre || "siren" in timbre ->
                    if (s.kind == SectionKind.BUILD) minOf(s.cells, 8).let { listOf(note(stop - it * cell, it)) } else emptyList()
                "impact" in timbre -> if (lands || s.kind == SectionKind.BREAK) listOf(note(s.start, 1)) else emptyList()
                "downlifter" in timbre ->
                    if (s.kind == SectionKind.BREAK || s.kind == SectionKind.OUTRO) listOf(note(s.start, minOf(s.cells,
                        4))) else emptyList()
                // O vento sopra no fim de cada grupo de 8 compassos e anuncia o seguinte.
                else -> (7 until s.cells step 8).map { note(s.start + (it - 1) * cell, 2) }.filter { it.start in open }
            }
        }
    }

    private fun name(layer: Layer, timbre: String): String =
        Timbres[timbre]?.pt ?: Kit.byId(timbre)?.pt ?: layer.role.name

    // --- Forma ---------------------------------------------------------------------------------------------------

    /** Células em que a camada toca, com o trecho a que pertencem. */
    private fun cells(layer: Layer): List<Spot> = layer.cue?.let { cued(layer, it) } ?: plan.sections.flatMap { section ->
        val margin = section.energy - layer.from
        if (section.energy !in layer.from..layer.to) return@flatMap emptyList()
        // Quem mal alcança a energia do trecho entra só na segunda metade: o arranjo cresce por dentro. No primeiro
        // trecho, só a base abre a música.
        val late = margin < LATE_ENTRY || section.start == 0 && layer.from > OPENING
        val roomy = section.cells >= 4 || section.kind == SectionKind.INTRO
        val first = if (late && roomy && section.kind != SectionKind.OUTRO && layer.from > 0) section.cells / 2 else 0
        (first until section.cells).map { Spot(section, it, section.start + it * cell) }
    }

    private class Spot(
        val section: SectionPlan, val index: Int, val start: Int,
        /** Letra de [Stages] do trecho e sinal de [Blocks] da camada; só a música de pista usa. */
        val stage: Char = 'A', val mark: Char = '#',
    ) {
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
        val fits = plan.chords.all { (_, chord) -> (low..part.top).any { it.mod(12) == chord.bass.mod(12) } }
        val high = minOf(info.high, if (fits) part.high else maxOf(part.high, low + 11))
        val writer = BassWriter(plan.line, low, high, plan.kind, minOf(high, if (fits) part.top else maxOf(part.top, low + 11)))
        val r = rng.fork("baixo-${layer.role}")
        val choice = "ABC".associateWith { r.pick(feels.getValue(it).bass) }
        return cut(cells(layer).flatMap { spot ->
            val tonic = plan.tonic + spot.section.transpose
            val material = spot.section.material ?: 'A'
            val text = if (spot.mark.isDigit()) feels.getValue(material).bass[spot.mark - '1'] else choice.getValue(material)
            val pattern = if (spot.start == finalCell) "R" else Grid.cell(text, spot.index)
            writer.write(pattern, spot.start, cell, tonic, layer.velocity)
        }).let { if (layer.sound.legato && !info.sustains) reattacked(it) else it }
    }

    /**
     * O 808 só perde força depois do golpe: ligado de ponta a ponta, ele some no meio da frase. Só escorrega o enfeite curto (oitava,
     * quinta ou aproximação) que chega com o som ainda cheio; as outras notas soltam a tecla antes e batem de novo.
     */
    private fun reattacked(notes: List<Note>): List<Note> {
        var struck = Int.MIN_VALUE / 2
        val slides = notes.mapIndexed { i, n ->
            val before = notes.getOrNull(i - 1)
            val slides = before != null && before.end == n.start && n.pitch != before.pitch && n.length <= Song.PPQ &&
                n.start - struck <= SLIDE_WITHIN &&
                (n.pitch.mod(12) != plan.line.at(n.start).bass.mod(12) || n.pitch == before.pitch + 12)
            if (!slides) struck = n.start
            slides
        }
        return notes.mapIndexed { i, n ->
            val next = notes.getOrNull(i + 1)
            if (next == null || next.start != n.end || slides[i + 1]) n else n.copy(length = maxOf(n.length - LIFT, n.length / 2))
        }
    }

    private fun drums(layer: Layer, feels: Map<Char, Feel>): List<Note> {
        val out = mutableListOf<Note>()
        val beat = style.club?.let { ClubBeat(style, finalCell) }
        cells(layer).forEach { spot ->
            val groove = layer.groove ?: feels.getValue(spot.section.material ?: 'A').groove ?: return@forEach
            if (beat != null) {
                out += beat.cell(groove, spot.section, spot.stage, spot.index, spot.start, spot.mark, layer.velocity)
                return@forEach
            }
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
            val text = when {
                spot.mark.isDigit() -> part.patterns[spot.mark - '1']
                spot.section.material == 'B' -> second
                else -> first
            }
            val pattern = if (spot.start == finalCell) "x" else Grid.cell(text, spot.index)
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

        /** Compassos de cada sinal de [Blocks]. */
        const val BLOCK = 4
        val SUB = 28..36

        /** Uma fusa: o bumbo troca de nota antes do tempo, e o 808 solta a tecla antes do golpe seguinte. */
        const val KICK_AHEAD = 60
        const val LIFT = 60

        /** Um tempo e meio depois do golpe o 808 já perdeu força. */
        const val SLIDE_WITHIN = 720

        /** Distâncias de um semitom, para cima ou para baixo, em qualquer oitava. */
        val RUB = setOf(1, 11)

        /** Aqui cabem as doze notas, uma vez cada. */
        val SUB_WIDE = 28..39
    }
}
