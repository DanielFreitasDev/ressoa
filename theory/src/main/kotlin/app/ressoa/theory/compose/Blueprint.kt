package app.ressoa.theory.compose

import app.ressoa.theory.Chord
import app.ressoa.theory.Key
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import kotlin.math.abs

/** Esqueleto da música: tudo o que as camadas precisam saber antes de tocar a primeira nota. */
class Blueprint(
    val style: Style,
    val mood: Mood,
    val tonic: Int,
    val kind: ScaleKind,
    val form: FormPlan,
    /** Tique e acorde, um item por mudança. */
    val chords: List<Pair<Int, Chord>>,
) {
    val key: Key get() = Key(tonic, kind.minorish)
    val line = ChordLine(chords)
    val sections: List<SectionPlan> get() = form.sections

    companion object {
        fun plan(request: ComposeRequest, rng: Rng): Blueprint {
            val style = request.style
            val seeds = request.seedNotes?.takeIf { it.isNotEmpty() }
            val (tonic, mode) = when {
                seeds != null && request.key == null -> KeyFinder.find(seeds, style, request.mood)
                else -> {
                    val mode = chooseMode(style, request.mood, request.key?.minor, rng.fork("modo"))
                    (request.key?.pitchClass ?: rng.fork("tom").pick(style.tonics)) to mode
                }
            }
            val form = Forms.plan(style, request.mood, request.seconds, rng.fork("forma"))
            val chords = harmonize(style, form.sections, tonic, mode.harmony, seeds?.first(), rng.fork("harmonia"))
            return Blueprint(style, request.mood, tonic, mode.kind, form, chords)
        }

        /** Refaz o esqueleto de uma música pronta, para trocar camadas sem mexer na harmonia nem na forma. */
        fun of(song: Song, style: Style, mood: Mood): Blueprint {
            val visits = mutableMapOf<Char, Int>()
            val sections = song.sections.mapIndexed { i, mark ->
                val end = song.sections.getOrNull(i + 1)?.tick ?: song.lengthTicks
                val cells = (end - mark.tick) / style.cellTicks
                val material = mark.label.firstOrNull()?.takeIf { mark.kind in MELODIC }
                val visit = material?.let { m -> (visits[m] ?: 0).also { visits[m] = it + 1 } } ?: 0
                val shift = (song.keys.last { it.tick <= mark.tick }.key.tonic - song.key.tonic).mod(12)
                SectionPlan(mark.kind, mark.label, material, mark.tick, cells, 0.0, cadences(song, style, mark.tick, cells), visit, shift)
            }.let { withEnergy(it) }
            val pitches = song.tracks.filter { it.role.pitched }.flatMap { it.notes }.map { it.pitch.mod(12) }
            val mode = style.modes.filter { it.kind.minorish == song.key.minor }.ifEmpty { style.modes }
                .maxBy { m -> pitches.count { (it - song.key.tonic).mod(12) in m.kind.steps } }
            val form = FormPlan(sections, song.tempos.first().bpm, song.lengthTicks)
            return Blueprint(style, mood, song.key.pitchClass, mode.kind, form, song.chords.map { it.tick to it.chord })
        }

        private fun cadences(song: Song, style: Style, start: Int, cells: Int): List<Cadence> {
            val line = ChordLine(song.chords.map { it.tick to it.chord })
            val tonic = song.keys.last { it.tick <= start }.key.pitchClass
            return List(cells / Style.PHRASE_CELLS) { i ->
                val last = line.at(start + (i + 1) * style.phraseTicks - 1)
                if (HarmonicFunction.of(last, tonic) == HarmonicFunction.TONIC) Cadence.FULL else Cadence.HALF
            }
        }

        private fun withEnergy(sections: List<SectionPlan>): List<SectionPlan> {
            val form = sections.map { if (it.kind == SectionKind.DROP) (if (it.material == 'B') "E" else "D") else letter(it.kind) }
            return sections.mapIndexed { i, s -> s.copy(energy = Forms.energyOf(form[i][0], s.visit, i, form)) }
        }

        private fun letter(kind: SectionKind) = when (kind) {
            SectionKind.INTRO -> "I"
            SectionKind.B -> "B"
            SectionKind.C, SectionKind.BRIDGE -> "C"
            SectionKind.BREAK -> "K"
            SectionKind.BUILD -> "U"
            SectionKind.OUTRO -> "O"
            else -> "A"
        }

        private fun chooseMode(style: Style, mood: Mood, minor: Boolean?, rng: Rng): ModeChoice {
            val options = style.modes.filter { minor == null || it.kind.minorish == minor }.ifEmpty { style.modes }
            return rng.weighted(options) { m ->
                val distance = abs(brightness(m.kind) - mood.brightness)
                m.weight / (0.02 + distance * distance * distance)
            }
        }

        fun brightness(kind: ScaleKind): Double = when (kind) {
            ScaleKind.LYDIAN -> 1.0
            ScaleKind.MAJOR -> 0.75
            ScaleKind.MIXOLYDIAN -> 0.4
            ScaleKind.NORTHEASTERN -> 0.3
            ScaleKind.DORIAN -> -0.2
            ScaleKind.NATURAL_MINOR -> -0.55
            ScaleKind.HARMONIC_MINOR -> -0.75
            else -> -1.0
        }

        private fun harmonize(
            style: Style, sections: List<SectionPlan>, tonic: Int, book: HarmonyBook, firstNote: Int?, rng: Rng,
        ): List<Pair<Int, Chord>> {
            // Com notas escolhidas pela pessoa, o primeiro acorde precisa acolher a primeira delas.
            val openings =
                book.a.filter { firstNote == null || firstNote in Roman.phrase(it.question, tonic).first().first() }.ifEmpty { book.a }
            val a = rng.pick(openings)
            val b = rng.pick(book.b)
            val c = rng.pick(book.b.filter { it !== b }.ifEmpty { book.b })
            val outro = rng.pick(book.outro)
            val out = mutableListOf<Pair<Int, Chord>>()
            sections.forEach { s ->
                val key = tonic + s.transpose
                val cells: List<List<Chord>> = when (s.kind) {
                    SectionKind.INTRO -> Roman.phrase(a.question, key).let { p ->
                        if (s.cells < 4) listOf(p.first(), p.last()) else List(s.cells / 4) { p }.flatten()
                    }
                    SectionKind.OUTRO -> (Roman.phrase(a.answer, key).takeIf { s.cells > 4 }.orEmpty() + Roman.phrase(outro,
                        key)).takeLast(s.cells)
                    SectionKind.BREAK, SectionKind.BUILD ->
                        List(
                            (s.cells + 3) / 4,
                        ) { i -> Roman.phrase((if (s.kind == SectionKind.BUILD || i % 2 == 1) b else a).question, key) }.flatten()
                            .takeLast(s.cells)
                    else -> {
                        val period = when (s.material) { 'A' -> a; 'B' -> b; else -> c }
                        s.cadences.flatMap { Roman.phrase(if (it == Cadence.HALF) period.question else period.answer, key) }
                    }
                }
                cells.forEachIndexed { i, cell ->
                    val span = style.cellTicks / cell.size
                    cell.forEachIndexed { k, chord ->
                        if (out.lastOrNull()?.second != chord) out += (s.start + i * style.cellTicks + k * span) to chord
                    }
                }
            }
            return if (style.club == null || tonic in OUT_OF_REACH) out else grounded(out)
        }

        /** Classes de altura sem nenhuma nota entre 41 e 65 Hz: Dó♯, Ré e Ré♯. */
        val OUT_OF_REACH = setOf(1, 2, 3)

        /** Na pista, o acorde cuja fundamental fugiria da faixa do grave passa a terça para o baixo. */
        fun grounded(chords: List<Pair<Int, Chord>>): List<Pair<Int, Chord>> = chords.map { (tick, chord) ->
            val options = listOf(chord.bass, chord.root) + chord.quality.intervals.drop(1).map { (chord.root + it).mod(12) }
            tick to chord.copy(bass = options.first { it !in OUT_OF_REACH })
        }

        private val MELODIC = setOf(SectionKind.A, SectionKind.B, SectionKind.C, SectionKind.DROP)
    }
}

/** Descobre o tom de umas poucas notas soltas. */
object KeyFinder {
    fun find(seeds: List<Int>, style: Style, mood: Mood): Pair<Int, ModeChoice> {
        val options = style.modes.flatMap { mode -> (0..11).map { it to mode } }
        return options.maxBy { (tonic, mode) ->
            val inside = seeds.count { (it - tonic).mod(12) in mode.kind.steps }
            val third = if (mode.kind.minorish) 3 else 4
            val home = setOf(0, third, 7)
            val degrees = seeds.map { (it - tonic).mod(12) }
            // A primeira nota cai no tempo forte, então precisa caber no primeiro acorde. Depois disso, vale quem tem
            // mais notas na escala.
            10.0 * inside + (if (degrees.first() in home) 50.0 else 0.0) + 1.2 * degrees.distinct().count { it in home } +
                (if (degrees.first() == 0) 1.5 else 0.0) + (if (degrees.last() == 0) 1.0 else 0.0) +
                0.8 * (1 - abs(Blueprint.brightness(mode.kind) - mood.brightness))
        }
    }
}
