package app.ressoa.songs.tones

import app.ressoa.songs.CatalogTone
import app.ressoa.songs.ToneKind
import app.ressoa.songs.Words
import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Key
import app.ressoa.theory.KeyMark
import app.ressoa.theory.Kit
import app.ressoa.theory.MasterSound
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Scale
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.compose.Tune
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Um toque escrito à mão. O volume ainda é o da partitura: quem o iguala aos outros é [ToneStudio]. */
class Tone(val id: String, val pt: String, val en: String, val kind: ToneKind, val says: String, val song: Song) {
    fun entry() = CatalogTone(id, Words(pt, en), kind, (song.seconds * 1000).roundToInt() / 1000.0, outline())

    /** A melodia do começo, que é por onde se reconhece. Uma nota que escorrega vira vários traços, na altura que se ouve. */
    private fun outline(): List<Int> {
        val track = song.track(Role.MELODY)!!
        val bend = track.automation.firstOrNull { it.target == AutomationTarget.PITCH_SEMITONES }?.takeIf { it.widest() >= 1f }
        val hundredths = song.seconds * 100 / song.lengthTicks
        return track.notes.filter { it.start * hundredths < SHOWN }.sortedBy { it.start }.flatMap { note ->
            val pieces = if (bend == null) 1 else BENT_PIECES
            (0 until pieces).flatMap { i ->
                val from = note.start + note.length * i / pieces
                val to = note.start + note.length * (i + 1) / pieces
                val shift = bend?.at((from + to) / 2) ?: 0f
                val start = (from * hundredths).roundToInt()
                listOf(start, ((to * hundredths).roundToInt() - start).coerceAtLeast(1), (note.pitch + shift).roundToInt())
            }
        }
    }

    private fun AutomationLane.widest() = points.maxOf { kotlin.math.abs(it.value) }

    private companion object {
        const val SHOWN = 800
        const val BENT_PIECES = 4
    }
}

internal fun AutomationLane.at(tick: Int): Float {
    val next = points.indexOfFirst { it.tick > tick }
    if (next == 0) return points.first().value
    if (next < 0) return points.last().value
    val a = points[next - 1]
    val b = points[next]
    return a.value + (b.value - a.value) * (tick - a.tick) / (b.tick - a.tick)
}

/** Chamada ou alarme: [bars] compassos que se repetem. */
fun loop(
    id: String, pt: String, en: String, kind: ToneKind, says: String, bpm: Double, bars: Int, key: Key, meter: Pair<Int, Int> = 4 to 4,
    swing: Float = 0f, master: MasterSound = MasterSound(reverbSize = 0.4f), write: LoopScore.() -> Unit,
): Tone {
    val mark = MeterMark(0, meter.first, meter.second)
    val score = LoopScore(mark.barTicks, bars).apply(write)
    return Tone(
        id, pt, en, kind, says,
        Song(
            id = id, title = pt, tracks = score.tracks, lengthTicks = bars * mark.barTicks, tempos = listOf(TempoMark(0, bpm)),
            meters = listOf(mark), keys = listOf(KeyMark(0, key)), composer = "Ressoa", year = "2026", swing = swing,
            master = master.copy(glue = 0f),
        ),
    )
}

/** Partitura de um toque que se repete. Os compassos contam de 1, como em uma partitura. */
class LoopScore(private val bar: Int, private val bars: Int) {
    val tracks = mutableListOf<Track>()

    /**
     * Uma voz. O [text], na escrita de [Tune], se repete até encher [on]. A força anda de [force].first a [force].last ao longo do
     * laço inteiro, e não da voz: é assim que um alarme cresce por igual em todas elas.
     */
    fun voice(
        role: Role, timbre: String, text: String, force: IntRange = 88..88, on: IntRange = 1..bars, gain: Float = 0f, pan: Float = 0f,
        reverb: Float = 0.12f, delay: Float = 0f, duck: Float = 0f, hold: Float = 1f,
        shift: (Int) -> Int = { it }, bend: Bend? = null, lanes: List<AutomationLane> = emptyList(),
    ) {
        val tune = Tune.parse(text, bar, velocity = 0)
        val written = (0 until on.count()).filter { it % tune.bars == 0 }.flatMap { turn ->
            tune.notes.map { it.copy(start = it.start + (on.first - 1 + turn) * bar) }
        }.filter { it.start < on.last * bar }
        val notes = written.map { n ->
            val beat = if (n.start % bar == 0) 6 else if (n.start % Song.PPQ == 0) 2 else -4
            n.copy(
                length = (n.length * hold).roundToInt(), pitch = shift(n.pitch),
                velocity = (force.at(n.start) + beat + n.velocity).coerceIn(1, 127),
            )
        }
        val sound = TrackSound(gain, pan, reverb, delay, sidechain = duck)
        val curves = lanes + listOfNotNull(bend?.lane(notes))
        tracks += Track(role, timbre, notes, sound = sound, automation = curves)
    }

    /** Bateria: um sinal por semicolcheia. `X` acentua, `o` mal toca, `.` cala. */
    fun beat(
        kit: Kit, vararg lines: Pair<Drum, String>, force: IntRange = 84..84, on: IntRange = 1..bars, gain: Float = 0f, pan: Float = 0f,
        reverb: Float = 0.06f,
    ) {
        val notes = lines.flatMap { (drum, text) ->
            val signs = text.filter { it in "Xxo." }
            require(signs.length * STEP % bar == 0) { "$drum com ${signs.length} passos" }
            (0 until on.count() * bar / STEP).mapNotNull { i ->
                val accent = when (signs[i % signs.length]) { 'X' -> 16; 'x' -> 0; 'o' -> -28; else -> return@mapNotNull null }
                val at = (on.first - 1) * bar + i * STEP
                Note(at, STEP, drum.midi, (force.at(at) + accent).coerceIn(1, 127))
            }
        }
        tracks += Track(Role.DRUMS, kit.id, notes.sortedBy { it.start }, sound = TrackSound(gain, pan, reverb))
    }

    /** Curva por compasso: `1 to 700f` é o valor no começo do primeiro. */
    fun lane(target: AutomationTarget, vararg points: Pair<Number, Float>) =
        AutomationLane(target, points.map { (at, value) -> AutomationPoint(((at.toDouble() - 1) * bar).roundToInt(), value) })

    private fun IntRange.at(tick: Int) = first + (last - first) * tick / (bars * bar)

    companion object {
        const val STEP = Song.PPQ / 4
    }
}

/** Como a altura se mexe dentro de cada nota. */
class Bend(private val from: Float, private val to: Float = 0f, private val ticks: Int = Int.MAX_VALUE, private val vibrato: Float = 0f) {
    fun lane(notes: List<Note>): AutomationLane {
        val points = mutableListOf<AutomationPoint>()
        val inOrder = notes.sortedBy { it.start }
        inOrder.forEachIndexed { i, note ->
            val next = inOrder.getOrNull(i + 1)?.start ?: Int.MAX_VALUE
            val arrive = note.start + minOf(ticks, note.length - 1)
            points += AutomationPoint(note.start, from)
            points += AutomationPoint(arrive, to)
            // O vibrato só vem quando a nota já se firmou, como em quem assobia.
            val calm = arrive + Song.PPQ / 3
            if (vibrato > 0 && calm < note.end) {
                points += AutomationPoint(calm, to)
                for (at in calm + WAVE..note.end step WAVE) {
                    points += AutomationPoint(at, to + vibrato * sin(2 * PI * (at - calm) / TURN).toFloat())
                }
            }
            // A soltura ainda soa: a altura fica parada até a véspera da próxima nota.
            if (next != Int.MAX_VALUE && next - 1 > points.last().tick) points += AutomationPoint(next - 1, points.last().value)
        }
        return AutomationLane(AutomationTarget.PITCH_SEMITONES, points)
    }

    private companion object {
        const val WAVE = 16
        const val TURN = WAVE * 10.0
    }
}

/** Sobe [degrees] graus dentro da escala: segunda voz que acompanha o tom. */
fun Scale.above(degrees: Int): (Int) -> Int = { midi -> pitch(requireNotNull(degree(midi)) { "$midi fora da escala" } + degrees) }

/**
 * Aviso: soa uma vez e acaba. A 125 batidas por minuto um tique dura exatamente um milésimo de segundo, e a partitura inteira conta em
 * milésimos.
 */
fun alert(
    id: String, pt: String, en: String, says: String, millis: Int, master: MasterSound = MasterSound(reverbSize = 0.15f, reverbDamp = 0.7f),
    write: AlertScore.() -> Unit,
) = Tone(
    id, pt, en, ToneKind.ALERT, says,
    Song(
        id = id, title = pt, tracks = AlertScore(millis).apply(write).tracks, lengthTicks = millis, tempos = listOf(TempoMark(0, 125.0)),
        composer = "Ressoa", year = "2026", master = master.copy(glue = 0f),
    ),
)

class AlertScore(private val millis: Int) {
    val tracks = mutableListOf<Track>()

    /** Cada item é `início duração nota força`. Em [bend], `início valor` em semitons. A voz some nos últimos [fade] milésimos. */
    fun voice(
        role: Role, timbre: String, notes: String, bend: String? = null, gain: Float = 0f, pan: Float = 0f, reverb: Float = 0f,
        fade: Int = 0,
    ) {
        val lanes = buildList {
            if (bend != null) {
                val points = bend.items(2).map { (at, value) -> AutomationPoint(at.toInt(), value.toFloat()) }
                add(AutomationLane(AutomationTarget.PITCH_SEMITONES, points))
            }
            if (fade > 0) {
                val end = millis - 12
                // Queda em linha reta em decibéis: é como um som de verdade some.
                val points = listOf(0 to gain, end - fade to gain, end to gain - 70f).map { (at, db) -> AutomationPoint(at, db) }
                add(AutomationLane(AutomationTarget.GAIN_DB, points))
            }
        }
        val written = notes.items(4).map { (at, length, name, force) ->
            Note(at.toInt(), length.toInt(), Drum.entries.firstOrNull { it.name == name }?.midi ?: pitch(name), force.toInt())
        }
        tracks += Track(role, timbre, written, sound = TrackSound(gain, pan, reverb), automation = lanes)
    }

    private fun String.items(size: Int) = split(',').map { item ->
        item.trim().split(Regex("\\s+")).also { require(it.size == size) { "item inválido: $item" } }
    }

    private fun pitch(name: String) = Tune.parse("$name:16").notes.single().pitch
}
