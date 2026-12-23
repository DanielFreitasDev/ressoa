package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.mix.Places
import app.ressoa.theory.mix.withGain
import kotlin.math.roundToInt

/** Quanto um trecho toca abaixo do volume da faixa, em dB, no começo e no fim dele. */
class Level(val from: Float, val to: Float = from)

/**
 * O acabamento das originais: o baixo que se arrasta, o volume de cada trecho e a mistura medida, como nas versões. O arranjador já
 * recolhe a pausa e segura o que vem antes do segundo drop; aqui a parte A e a subida recuam mais, para o primeiro drop também crescer.
 */
object Finish {
    val LEVELS = mapOf(
        SectionKind.INTRO to Level(-2f), SectionKind.A to Level(-4f), SectionKind.B to Level(-3.5f), SectionKind.C to Level(-3.5f),
        SectionKind.BUILD to Level(-5f, -4.5f), SectionKind.OUTRO to Level(-2f),
    )

    /** Onde o grave é a atração: ele anda ao lado do tema, e não atrás. */
    val DEEP = Places(
        mapOf(
            Role.COUNTER to 4.0, Role.HARMONY to 6.0, Role.PAD to 8.0, Role.ARPEGGIO to 7.0, Role.BASS to 0.5, Role.SUB to 3.0,
            Role.DRUMS to 0.5, Role.EFFECTS to 8.0,
        ),
        least = 0.0, most = 4.0,
    )

    private const val BAR = 1920

    /** O respiro que o escritor do baixo deixa no fim da nota segurada. */
    private const val LIFT = 60

    fun apply(score: Score, plain: Song): Song {
        val dragged = if (score.drag) drag(plain) else plain
        val levels = LEVELS + score.levels
        val shaped = dragged.copy(tracks = dragged.tracks.map { level(it, dragged, levels) })
        val mixed = AutoMix.mix(shaped, score.places)
        return mixed.copy(
            tracks = mixed.tracks.map { it.withGain(((it.sound.gainDb + Lifts.of(score.number, it)) * 10).roundToInt() / 10f) },
            master = plain.master,
        )
    }

    private fun level(track: Track, song: Song, levels: Map<SectionKind, Level>): Track {
        val ends = song.sections.drop(1).map { it.tick } + song.lengthTicks
        return track.copy(
            automation = track.automation.map { lane ->
                if (lane.target != AutomationTarget.GAIN_DB) return@map lane
                val edges = song.sections.zip(ends).flatMap { (s, end) -> listOf(s.tick, end - 1) }
                val points = (lane.points.map { it.tick } + edges).distinct().sorted().map { tick ->
                    val i = song.sections.indexOfLast { it.tick <= tick }
                    val start = song.sections[i].tick
                    val here = levels[song.sections[i].kind] ?: Level(0f)
                    val extra = here.from + (here.to - here.from) * (tick - start) / (ends[i] - start)
                    AutomationPoint(tick, ((lane.at(tick) + extra) * 10).roundToInt() / 10f)
                }
                lane.copy(points = points)
            },
        )
    }

    private fun AutomationLane.at(tick: Int): Float {
        val after = points.firstOrNull { it.tick >= tick } ?: return points.last().value
        val before = points.lastOrNull { it.tick < tick } ?: return after.value
        return before.value + (after.value - before.value) * (tick - before.tick) / (after.tick - before.tick)
    }

    /**
     * O baixo se arrasta por um tempo inteiro, no fim do compasso, até a nota que abre o seguinte. O sub faz o mesmo caminho: parado, ele
     * bateria no baixo que passa. Só desliza quem está segurando a nota; o desenho do baixo decide onde.
     */
    private fun drag(song: Song): Song = song.copy(
        tracks = song.tracks.map { track ->
            if (track.role != Role.BASS && track.role != Role.SUB) return@map track
            val points = mutableListOf(AutomationPoint(0, 0f))
            for (bar in BAR until song.lengthTicks step BAR) {
                val from = bar - Song.PPQ
                val held = track.notes.firstOrNull { it.start <= from && it.end >= bar - LIFT } ?: continue
                val next = track.notes.firstOrNull { it.start == bar } ?: continue
                if (next.pitch == held.pitch) continue
                val way = (next.pitch - held.pitch).toFloat()
                points += AutomationPoint(from, 0f)
                points += AutomationPoint(held.end, way)
                points += AutomationPoint(bar - 1, way)
                points += AutomationPoint(bar, 0f)
            }
            track.copy(automation = track.automation + AutomationLane(AutomationTarget.PITCH_SEMITONES, points))
        },
    )
}

/**
 * Quanto somar a cada voz depois da mistura, em dB. A mistura parte de um volume estimado, que erra em alguns timbres; aqui mora a
 * diferença medida com `estudio faixas` em cada faixa tocada sozinha: sem ela, a camada que entra no segundo drop quase não se ouve.
 */
private object Lifts {
    private val TABLE = mapOf(
        1 to "COUNTER piano 2.0, BASS bass-pluck 3.0, SUB sub 2.0, DRUMS kit-808 2.5",
        2 to "COUNTER synth-flute 3.5",
        3 to "BASS bass-acid 2.5",
        4 to "COUNTER synth-strings 2.0, COUNTER lead-soft 1.0, COUNTER synth-brass 5.5, BASS bass-pluck 4.5, SUB sub 3.0",
        5 to "PAD pad-dark 3.0, ARPEGGIO square 4.0, BASS bass-reese 1.5",
        6 to "COUNTER lead-sharp 1.0, PAD pad-dark 2.0, ARPEGGIO pluck 1.0, BASS bass-reese 4.5",
        7 to "COUNTER pluck 1.5, COUNTER glass 1.0, DRUMS kit-acoustic 2.0",
        8 to "COUNTER bell 6.0, ARPEGGIO pluck 1.0",
        9 to "COUNTER theremin 6.0, COUNTER bass-acid 3.5, ARPEGGIO square 3.5, DRUMS kit-brazil 1.5",
        10 to "COUNTER bell 6.0, COUNTER supersaw 1.5, COUNTER synth-brass 3.0, HARMONY supersaw 1.0, PAD synth-strings 2.5, " +
            "ARPEGGIO pluck 2.5, BASS bass-synthwave 2.5, DRUMS kit-brazil 6.0",
        11 to "COUNTER chip-arp 4.0, HARMONY square 1.5",
        13 to "COUNTER fm-keys 2.5, COUNTER supersaw 2.0, DRUMS kit-acoustic 3.0",
        14 to "COUNTER supersaw 2.0, BASS bass-pluck 1.5, SUB sub 1.0",
        16 to "COUNTER supersaw 1.5, COUNTER chip-lead 1.0",
        17 to "COUNTER fm-keys 3.5, COUNTER supersaw 1.0, COUNTER synth-choir 1.5, PAD pad-air 2.0, ARPEGGIO pluck 2.5, " +
            "BASS bass-reese 2.5",
        18 to "COUNTER synth-strings 2.0, COUNTER bell 6.0",
        19 to "COUNTER synth-brass 3.5, COUNTER chip-lead 2.5, BASS bass-acid 2.0, SUB sub 1.0",
        20 to "COUNTER synth-choir 4.0, COUNTER bell 6.0, BASS bass-round 6.0, SUB sub 1.5",
        21 to "ARPEGGIO glass 1.5, BASS bass-wobble 1.5, DRUMS kit-909 2.5",
        22 to "COUNTER bass-pluck 6.0, COUNTER supersaw 1.0, COUNTER lead-sharp 1.5, ARPEGGIO string-pluck 1.0",
        23 to "COUNTER synth-choir 6.0, COUNTER bell 6.0, COUNTER supersaw 1.0, ARPEGGIO glass 2.0, BASS bass-reese 3.0",
        24 to "COUNTER synth-brass 2.5, ARPEGGIO chip-arp 1.5",
        25 to "COUNTER chip-lead 2.5, ARPEGGIO square 3.0, BASS bass-synthwave 1.0",
        26 to "COUNTER fm-keys 4.0, COUNTER supersaw 1.5, BASS bass-synthwave 3.0, DRUMS kit-synthwave 1.0",
        27 to "COUNTER synth-choir 5.5, PAD pad-dark 2.0, ARPEGGIO mallet 2.0, DRUMS kit-brazil 1.5",
        28 to "COUNTER mallet 1.5, COUNTER synth-flute 3.0, BASS bass-slap-house 3.0",
        29 to "COUNTER synth-flute 3.0, COUNTER log-drum 3.0",
        30 to "COUNTER synth-strings 2.5, COUNTER synth-flute 3.0, ARPEGGIO glass 3.0, DRUMS kit-brazil 6.0",
    )

    fun of(number: Int, track: Track): Float = TABLE[number].orEmpty().split(", ").map { it.split(" ") }
        .firstOrNull { it.size == 3 && it[0] == track.role.name && it[1] == track.timbre }?.get(2)?.toFloat() ?: 0f
}
