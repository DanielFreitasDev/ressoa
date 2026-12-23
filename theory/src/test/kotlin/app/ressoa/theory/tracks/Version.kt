package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.compose.Blocks
import app.ressoa.theory.compose.Blueprint
import app.ressoa.theory.compose.ClubMotion
import app.ressoa.theory.compose.Groove
import app.ressoa.theory.compose.Layer
import app.ressoa.theory.compose.LocalScale
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Motion
import app.ressoa.theory.compose.Performer
import app.ressoa.theory.compose.Style
import app.ressoa.theory.compose.Tune
import app.ressoa.theory.compose.pitchClass
import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.mix.Places
import kotlin.math.abs

/**
 * Versão eletrônica de uma música do catálogo. O tema é copiado da partitura conferida (veja [Cut]); harmonia, forma e arranjo são
 * escritos à mão, como em [Score], e o que não é tema nasce dele: [Quote] cita, [Motif] desdobra.
 */
class Version(
    val number: Int,
    val id: String,
    val pt: String,
    val en: String,
    /** Id da música de origem. */
    val from: String,
    /** Estilo de pista cuja mesa e regras a versão usa. */
    val base: Style,
    val bpm: Int,
    val tonic: Int,
    val kind: ScaleKind,
    /** Semitons entre o original e a versão. */
    val shift: Int,
    val chords: Map<Char, String>,
    /** Os temas, por nome. Todos entram na melodia pelo [form]. */
    val themes: Map<String, List<Cut>>,
    val form: String,
    private val layers: List<Layer>,
    voices: List<Voice> = emptyList(),
    val factPt: String,
    val factEn: String,
    bass: List<String> = base.feels.first().bass,
    groove: Groove = base.feels.first().groove!!,
    mood: Mood = Mood.HEROIC,
    private val swing: Float = 0f,
    private val swingGrid: Int = Song.PPQ / 4,
    master: MasterSound = base.master,
    /** Volume de cada função de trecho, em dB. O que falta vem de [LEVELS]. */
    private val levels: Map<Char, Float> = emptyMap(),
    /** Andamento no fim, quando a música acelera. */
    private val lastBpm: Int = bpm,
    /** Nome do estilo na tela, quando ele não está entre os do Compor. */
    val genre: String = base.id,
) {
    val source = Source(from)
    private val tunes: Map<String, Tune.Parsed> by lazy { themes.mapValues { (_, cuts) -> source.theme(cuts, shift) } }

    private val score: Score by lazy {
        Score(
            number, id, pt, en, base, bpm, tonic, kind, chords, emptyMap(), form, layers, factPt, factEn, bass, groove, mood, swing,
            master, tunes, voices.map { voice -> Score.Extra { plan -> voice.track(plan, this) } },
        )
    }

    fun tune(name: String): Tune.Parsed = tunes.getValue(name)

    fun song(): Song {
        val plain = score.song()
        layers.mapNotNull { it.cue as? Blocks }.forEach {
            val blocks = plain.lengthTicks / Source.BAR / 4
            require(it.marks.length == blocks) { "$id: mapa '${it.marks}' para $blocks blocos" }
        }
        val shaped = plain.copy(
            tracks = plain.tracks.map { shape(it, plain) }.sortedBy { it.role.ordinal }, tempos = tempos(plain), swingGrid = swingGrid,
            composer = source.song.composer, year = source.song.year,
        )
        // A mistura sai da medida, como nas músicas do catálogo; o volume total mora em `volumes.json`.
        return AutoMix.mix(shaped, Places.CLUB, filters = false).copy(master = shaped.master)
    }

    /** Pausa recolhida, primeiro drop um pouco contido, segundo com tudo: sem isso a mesa entrega os três no mesmo volume. */
    private fun shape(track: Track, song: Song): Track {
        if (track.role == Role.EFFECTS || track.automation.any { it.target == AutomationTarget.GAIN_DB }) return track
        val points = mutableListOf<AutomationPoint>()
        var drops = 0
        song.sections.forEachIndexed { i, mark ->
            val end = song.sections.getOrNull(i + 1)?.tick ?: song.lengthTicks
            if (mark.kind == SectionKind.DROP && song.sections.getOrNull(i - 1)?.kind != SectionKind.DROP) drops++
            fun level(kind: SectionKind) = LETTERS.getValue(kind).let { if (it == 'D' && drops > 1) 'E' else it }
                .let { levels[it] ?: LEVELS.getValue(it) }
            val from = level(mark.kind)
            // A subida cresce até o volume do drop que ela anuncia.
            val to = if (mark.kind == SectionKind.BUILD) from + 2f else from
            points += AutomationPoint(mark.tick, track.sound.gainDb + from)
            points += AutomationPoint(end - 1, track.sound.gainDb + to)
        }
        return track.copy(automation = track.automation + AutomationLane(AutomationTarget.GAIN_DB, points))
    }

    private fun tempos(song: Song): List<TempoMark> {
        if (lastBpm == bpm) return song.tempos
        // Um degrau a cada 4 compassos: pequeno demais para se ouvir sozinho.
        val steps = song.lengthTicks / (4 * Source.BAR)
        return List(steps) { TempoMark(it * 4 * Source.BAR, bpm + (lastBpm - bpm) * it / (steps - 1.0)) }
    }

    private companion object {
        val LETTERS = mapOf(
            SectionKind.INTRO to 'I', SectionKind.A to 'A', SectionKind.B to 'B', SectionKind.C to 'C', SectionKind.BRIDGE to 'C',
            SectionKind.BUILD to 'U', SectionKind.DROP to 'D', SectionKind.BREAK to 'K', SectionKind.OUTRO to 'O',
        )
        val LEVELS = mapOf('I' to -3f, 'A' to -2.5f, 'B' to -2f, 'C' to -2.5f, 'U' to -3f, 'D' to -1f, 'E' to 0f, 'K' to -6f, 'O' to -2f)
    }
}

/** Uma faixa que nasce do tema. */
abstract class Voice(
    private val role: Role, private val timbre: String, protected val velocity: Int, private val sound: TrackSound,
        private val motions: List<Motion>,
) {
    protected abstract fun notes(plan: Blueprint, version: Version): List<Note>

    fun track(plan: Blueprint, version: Version): Track {
        val style = plan.style
        val motion = ClubMotion(plan.sections, style.cellTicks, plan.form.lengthTicks)
        val info = requireNotNull(Timbres[timbre]) { "timbre $timbre" }
        val written = Performer(style, plan.mood).backing(quiet(notes(plan, version), plan), plan.sections, 4.0)
        written.firstOrNull { it.pitch !in info.low..info.high }?.let { error("${version.id}: $timbre com a nota ${it.pitch}") }
        return Track(role, timbre, written, info.pt, sound, motions.map { motion.lane(it) })
    }

    /** O silêncio antes de cada drop e a parada antes do último acorde valem para todos. */
    private fun quiet(notes: List<Note>, plan: Blueprint): List<Note> {
        val gap = (plan.style.club?.gap ?: 0) * Song.PPQ
        val last = plan.form.lengthTicks - plan.style.cellTicks
        val rests = plan.sections.zipWithNext().filter { (a, b) -> a.kind == SectionKind.BUILD && b.kind == SectionKind.DROP }
            .map { (_, b) -> b.start - gap until b.start } + listOf(last - Song.PPQ until last)
        return notes.filter { n -> rests.none { n.start in it } && n.start >= 0 }.map { n ->
            val rest = rests.firstOrNull { n.start < it.first && n.end > it.first }
            val stop = minOf(rest?.first ?: n.end, plan.form.lengthTicks)
            if (n.end > stop) n.copy(length = stop - n.start) else n
        }
    }
}

/**
 * Cita o original em outra voz. [places] tem um item por trecho da forma, separados por `|`: nomes de temas em sequência, `_` para
 * 4 compassos de silêncio e `.` para o trecho inteiro calado.
 */
class Quote(
    role: Role, timbre: String, private val places: String, velocity: Int, sound: TrackSound, motions: List<Motion>,
    private val octave: Int,
    /** Atraso em semicolcheias: a segunda voz de um cânone. */
    private val late: Int,
    /** Temas que não estão na melodia, tirados da faixa [track] do original. */
    private val own: Map<String, List<Cut>>, private val track: Int?,
) : Voice(role, timbre, velocity, sound, motions) {
    override fun notes(plan: Blueprint, version: Version): List<Note> {
        val items = places.split('|').map { it.trim() }
        require(items.size == plan.sections.size) { "${version.id}: ${items.size} lugares para ${plan.sections.size} trechos" }
        return plan.sections.zip(items).flatMap { (section, names) ->
            var at = section.start
            val stop = section.start + section.cells * Source.BAR
            names.split(' ').filter { it.isNotEmpty() && it != "." }.flatMap { name ->
                if (name == "_") return@flatMap emptyList<Note>().also { at += 4 * Source.BAR }
                val tune = own[name]?.let { version.source.theme(it, version.shift, track) } ?: version.tune(name)
                tune.notes.map { it.copy(start = it.start + at + late * Source.STEP, pitch = it.pitch + 12 * octave, velocity = velocity) }
                    .also { at += tune.bars * Source.BAR }
            }.filter { it.start < stop }.map { it.copy(length = minOf(it.length, stop - it.start)) }
        }
    }
}

/** Um pedaço curto do tema, em semicolcheias da versão. */
class Cell(val theme: String, val from: Int, val length: Int)

/**
 * Riff tirado do tema: o ritmo e o desenho do pedaço se repetem compasso a compasso, e as alturas se ajustam ao acorde do momento.
 * [map] tem um sinal para cada 4 compassos; o algarismo escolhe o pedaço.
 */
class Motif(
    role: Role, timbre: String, private val map: String, private val cells: List<Cell>, velocity: Int, sound: TrackSound,
    motions: List<Motion>,
    /** Altura em torno da qual o riff gira. */
    private val center: Int,
    /** Nota mais longa que o riff segura, em semicolcheias. */
    private val gate: Double,
) : Voice(role, timbre, velocity, sound, motions) {
    override fun notes(plan: Blueprint, version: Version): List<Note> {
        val marks = map.filterNot { it.isWhitespace() }
        val total = plan.form.lengthTicks / Source.BAR
        require(marks.length == total / 4) { "${version.id}: mapa de riff com ${marks.length} sinais para ${total / 4} blocos" }
        return marks.flatMapIndexed { block, mark ->
            if (mark == '.') return@flatMapIndexed emptyList()
            val cell = cells[mark - '1']
            val size = cell.length * Source.STEP
            val shape = version.tune(cell.theme).notes.filter { it.start in cell.from * Source.STEP until cell.from * Source.STEP + size }
                .map { it.copy(start = it.start - cell.from * Source.STEP) }
            require(shape.isNotEmpty()) { "${version.id}: pedaço vazio de ${cell.theme}" }
            val from = block * 4 * Source.BAR
            (from until from + 4 * Source.BAR step size).flatMap { at -> fit(shape, at, plan) }.filter { it.start < from + 4 * Source.BAR }
        }
    }

    private fun fit(shape: List<Note>, at: Int, plan: Blueprint): List<Note> {
        val first = shape.first()
        val anchor = nearest(center, plan.line.at(at + first.start).pitchClasses.toSet())
        return shape.mapIndexed { i, n ->
            val start = at + n.start
            val chord = plan.line.at(start)
            val wanted = anchor + n.pitch - first.pitch
            val strong = n.start % Song.PPQ == 0
            val pitch = nearest(wanted, if (strong) chord.pitchClasses.toSet() else LocalScale.of(plan.key.pitchClass, plan.kind, chord))
            val room = (shape.getOrNull(i + 1)?.start ?: Int.MAX_VALUE) - n.start
            Note(start, minOf(n.length, room, (gate * Source.STEP).toInt()), pitch, velocity)
        }
    }

    private fun nearest(pitch: Int, classes: Set<Int>): Int = (0..6).firstNotNullOf { d -> listOf(pitch + d,
        pitch - d).firstOrNull { it.mod(12) in classes } }
}

/** [Quote] com a mesa de uma segunda voz. */
fun quote(
    timbre: String, places: String, role: Role = Role.COUNTER, octave: Int = 0, late: Int = 0, velocity: Int = 74, gain: Float = -4f,
    pan: Float = 0f, reverb: Float = 0.3f, delay: Float = 0.2f, duck: Float = 0.3f, lowCut: Float = 200f, chorus: Float = 0f,
    motions: List<Motion> = opening(900f, 11000f), own: Map<String, List<Cut>> = emptyMap(), track: Int? = null,
): Voice = Quote(
    role, timbre, places, velocity,
    TrackSound(gainDb = gain, pan = pan, reverb = reverb, delay = delay, chorus = chorus, lowCutHz = lowCut, sidechain = duck), motions,
    octave, late, own, track,
)

/** [Motif] com a mesa de um riff. */
fun motif(
    timbre: String, map: String, vararg cells: Cell, center: Int = 64, role: Role = Role.COUNTER, velocity: Int = 78, gain: Float = -4f,
    pan: Float = 0.2f, reverb: Float = 0.18f, delay: Float = 0.2f, duck: Float = 0.4f, lowCut: Float = 200f, drive: Float = 0f,
    gate: Double = 2.0, motions: List<Motion> = opening(700f, 11000f),
): Voice = Motif(
    role, timbre, map, cells.toList(), velocity,
    TrackSound(gainDb = gain, pan = pan, reverb = reverb, delay = delay, lowCutHz = lowCut, drive = drive, sidechain = duck), motions,
        center, gate,
)
