package app.ressoa.theory.tracks

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.Drum
import app.ressoa.theory.KeyMark
import app.ressoa.theory.Kit
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.compose.Arranger
import app.ressoa.theory.compose.Blocks
import app.ressoa.theory.compose.Blueprint
import app.ressoa.theory.compose.Cadence
import app.ressoa.theory.compose.Feel
import app.ressoa.theory.compose.FormPlan
import app.ressoa.theory.compose.Forms
import app.ressoa.theory.compose.Groove
import app.ressoa.theory.compose.Layer
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Motion
import app.ressoa.theory.compose.Part
import app.ressoa.theory.compose.Rng
import app.ressoa.theory.compose.Roman
import app.ressoa.theory.compose.SectionPlan
import app.ressoa.theory.compose.Style
import app.ressoa.theory.compose.Tune
import app.ressoa.theory.mix.Places

/**
 * Partitura de uma faixa do catálogo. Tema, harmonia, forma e mapa das camadas são escritos à mão; o mesmo [Arranger] do Compor
 * transforma os desenhos em notas. Não há sorteio que mude o tema: a mesma partitura dá sempre a mesma música.
 */
class Score(
    val number: Int,
    val id: String,
    val pt: String,
    val en: String,
    val style: Style,
    val bpm: Int,
    val tonic: Int,
    val kind: ScaleKind,
    /** Harmonias por letra, em numerais romanos, um compasso entre barras. */
    val chords: Map<Char, String>,
    /** Melodias por nome, na escrita de [Tune]; `_` cala por 4 compassos. */
    val tunes: Map<String, String>,
    /** Um trecho por item: `D/A 16 a: tema tema2` é um drop de 16 compassos, rótulo A, harmonia `a` e as duas melodias. */
    val form: String,
    val layers: List<Layer>,
    val factPt: String,
    val factEn: String,
    /** Desenhos de baixo que os algarismos dos mapas escolhem. */
    val bass: List<String> = style.feels.first().bass,
    val groove: Groove = style.feels.first().groove!!,
    val mood: Mood = Mood.HEROIC,
    val swing: Float = style.swing,
    val master: MasterSound = style.master,
    /** Melodias que já chegam em notas; o nome vale no [form] como o de [tunes]. Podem começar antes do zero, na anacruse. */
    val themes: Map<String, Tune.Parsed> = emptyMap(),
    /** Faixas que o arranjador não sabe escrever. */
    val extras: List<Extra> = emptyList(),
    /** Volumes que esta faixa quer diferentes de [Finish.LEVELS], por função de trecho. */
    val levels: Map<SectionKind, Level> = emptyMap(),
    val places: Places = Places.CLUB,
    /** O baixo se arrasta de um compasso ao outro. */
    val drag: Boolean = false,
) {
    /** A faixa como vai para o catálogo. As versões têm acabamento próprio e partem de [song]. */
    fun finished(): Song = Finish.apply(this, song())

    fun song(): Song {
        val own = Style(
            style.id, style.pt, style.en, bpm.toDouble()..bpm.toDouble(), 4, 4, cellBars = 1, swing = swing, tonics = listOf(tonic),
            modes = style.modes, rhythms = style.rhythms, feels = listOf(Feel(groove, bass)), layers = layers, ending = style.ending,
            master = master, club = style.club,
        )
        val parts = form.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { Item(it) }
        val sections = plan(parts)
        val bars = sections.sumOf { it.cells }
        layers.forEach { layer ->
            val marks = (layer.cue as? Blocks)?.marks ?: return@forEach
            require(marks.length == bars / 4) { "$id: mapa de ${layer.role} com ${marks.length} sinais para ${bars / 4} blocos: $marks" }
        }
        val harmony = harmony(parts, sections)
        val plan = Blueprint(own, mood, tonic, kind, FormPlan(sections, bpm.toDouble(), bars * BAR), harmony)
        val tracks = Arranger(plan, Rng(number.toLong())).arrange(melody(parts, sections, bars * BAR), emptyList()) +
            extras.map { it.track(plan) }.filter { it.notes.isNotEmpty() }
        return Song(
            id = id, title = pt, tracks = tracks.sortedBy { it.role.ordinal }, lengthTicks = bars * BAR,
            tempos = listOf(TempoMark(0, bpm.toDouble())), keys = listOf(KeyMark(0, plan.key)),
            sections = sections.map { SectionMark(it.start, it.kind, it.label) }, chords = harmony.map { ChordMark(it.first, it.second) },
            composer = "Ressoa", year = "2026", style = style.id, swing = swing, swingGrid = style.swingGrid, master = master,
        )
    }

    private class Item(text: String) {
        private val head = text.substringBefore(':').trim().split(Regex("\\s+"))
        val letter = head[0][0]
        val material = head[0].substringAfter('/', "").firstOrNull() ?: letter.takeIf { it in "ABC" }
        val bars = head[1].toInt()
        val harmony = head[2]
        val tunes = text.substringAfter(':', "").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }

    private fun plan(parts: List<Item>): List<SectionPlan> {
        val visits = mutableMapOf<Char, Int>()
        var at = 0
        val letters = parts.map { it.letter.toString() }
        return parts.mapIndexed { i, p ->
            val visit = p.material?.let { m -> (visits[m] ?: 0).also { visits[m] = it + 1 } } ?: 0
            val label = p.material?.let { "$it" + "'".repeat(visit) } ?: LABELS.getValue(p.letter)
            val cadences = List(p.bars / 4) { if (it % 2 == 0) Cadence.HALF else Cadence.FULL }
            require(p.bars % 4 == 0) { "$id: trecho de ${p.bars} compassos" }
            SectionPlan(KINDS.getValue(p.letter), label, p.material, at, p.bars, Forms.energyOf(p.letter, visit, i, letters), cadences,
                visit, 0)
                .also { at += p.bars * BAR }
        }
    }

    private fun harmony(parts: List<Item>, sections: List<SectionPlan>): List<Pair<Int, Chord>> {
        val out = mutableListOf<Pair<Int, Chord>>()
        parts.zip(sections).forEach { (part, section) ->
            // Mais de uma letra encadeia harmonias; a última se repete até encher o trecho.
            val written = part.harmony.map { letter ->
                chords.getValue(letter).split('|').map { bar -> bar.trim().split(Regex("\\s+")).map { Roman.chord(it, tonic) } }
            }
            val bars = written.flatten().toMutableList()
            while (bars.size < section.cells) bars += written.last()
            // No final, o que importa é como termina.
            (if (section.kind == SectionKind.OUTRO) bars.takeLast(section.cells) else bars.take(section.cells)).forEachIndexed { i, bar ->
                bar.forEachIndexed { k, chord ->
                    if (out.lastOrNull()?.second != chord) out += (section.start + i * BAR + k * BAR / bar.size) to chord
                }
            }
        }
        return Blueprint.grounded(out)
    }

    private fun melody(parts: List<Item>, sections: List<SectionPlan>, end: Int): List<Note> {
        val notes = parts.zip(sections).flatMap { (part, section) ->
            var at = section.start
            part.tunes.flatMap { name ->
                // `_` são 4 compassos de silêncio.
                val tune = themes[name] ?: Tune.parse(if (name == "_") "r:16 | r | r | r" else tunes.getValue(name))
                tune.notes.map { it.copy(start = it.start + at) }.also { at += tune.bars * BAR }
            }.also { require(at <= section.start + section.cells * BAR) { "$id: melodia maior que o trecho ${section.label}" } }
        }
        return settle(notes).onEach { require(it.end <= end) { "$id: melodia passa do fim" } }
    }

    /** A anacruse de um tema entra antes de a nota longa do trecho anterior acabar: a longa cede. */
    private fun settle(notes: List<Note>): List<Note> = notes.sortedBy { it.start }.let { line ->
        line.mapIndexed { i, n ->
            val next = line.getOrNull(i + 1)?.start ?: return@mapIndexed n
            require(next > n.start) { "$id: duas notas da melodia no tique $next" }
            if (n.end > next) n.copy(length = next - n.start) else n
        }
    }

    /** Uma faixa escrita fora do arranjador, com a música já planejada. */
    fun interface Extra {
        fun track(plan: Blueprint): Track
    }

    companion object {
        private const val BAR = 1920
        private val KINDS = mapOf(
            'I' to SectionKind.INTRO, 'A' to SectionKind.A, 'B' to SectionKind.B, 'C' to SectionKind.C, 'U' to SectionKind.BUILD,
            'D' to SectionKind.DROP, 'K' to SectionKind.BREAK, 'O' to SectionKind.OUTRO,
        )
        private val LABELS = mapOf('I' to "Intro", 'U' to "Subida", 'K' to "Pausa", 'O' to "Final")
    }
}

/** Troca compassos de uma melodia: é como um tema volta igual, mas não idêntico. */
fun String.vary(vararg bars: Pair<Int, String>): String =
    trim().trim('|').split('|').toMutableList().also { list -> bars.forEach { (n, text) -> list[n - 1] = text } }.joinToString("|")

/** Camada do estilo com o mapa e os detalhes desta faixa. */
fun Style.use(
    role: Role, timbre: String, map: String? = null, vararg patterns: String, sound: (TrackSound) -> TrackSound = { it },
    motions: List<Motion>? = null, velocity: Int? = null, groove: Groove? = null, part: Part? = null, asRole: Role = role,
): Layer {
    val base = layers.first { it.role == role }
    val drawn = base.part.let { if (patterns.isNotEmpty() && it is Part.Comp) Part.Comp(patterns.toList(), it.voices, it.low,
        it.high) else it }
    return Layer(
        asRole, listOf(timbre), part ?: drawn, velocity = velocity ?: base.velocity, sound = sound(base.sound),
            cue = map?.let { Blocks(it) },
        motions = motions ?: base.motions, groove = groove,
    )
}

/** Riff ou resposta escrita à mão, repetida enquanto o mapa deixar. */
fun riff(
    timbre: String, map: String, vararg texts: String, velocity: Int = 74, gain: Float = -3f, pan: Float = 0.2f, reverb: Float = 0.22f,
    delay: Float = 0.2f, duck: Float = 0.35f, lowCut: Float = 200f, drive: Float = 0f, motions: List<Motion> = opening(700f, 11000f),
) = Layer(
    Role.COUNTER, listOf(timbre), Part.Phrase(texts.toList()), velocity = velocity,
    sound = TrackSound(gainDb = gain, pan = pan, reverb = reverb, delay = delay, lowCutHz = lowCut, drive = drive, sidechain = duck),
    cue = Blocks(map), motions = motions,
)

/** Percussão que se soma à bateria principal. */
fun perc(kit: Kit, map: String, vararg lines: Pair<Drum, String>, gain: Float = -5f, pan: Float = 0f, velocity: Int = 78) = Layer(
    Role.DRUMS, listOf(kit.id), Part.Drums, velocity = velocity, sound = TrackSound(gainDb = gain, pan = pan, reverb = 0.12f,
        lowCutHz = 180f),
    cue = Blocks(map), groove = Groove(lines.toList()),
)

/** Filtro que acompanha a forma, para as camadas que o estilo não tem. */
fun opening(low: Float, high: Float, bars: Int = 8) = listOf(Motion(AutomationTarget.LOW_PASS_HZ, Motion.Shape.OPEN, low, high, bars))

fun swinging(target: AutomationTarget, low: Float, high: Float, bars: Int = 8) = Motion(target, Motion.Shape.WAVE, low, high, bars)

/** Tema dobrado em outra oitava ou timbre. */
fun double(timbre: String, map: String, semitones: Int = 12, gain: Float = -8f, velocity: Int = 78) = Layer(
    Role.COUNTER, listOf(timbre), Part.Double(semitones), velocity = velocity,
    sound = TrackSound(gainDb = gain, reverb = 0.32f, delay = 0.15f, chorus = 0.2f, lowCutHz = 300f, sidechain = 0.35f), cue = Blocks(map),
)

fun fx(vararg timbres: String, gain: Float = -7f): List<Layer> = timbres.map { id ->
    Layer(Role.EFFECTS, listOf(id), Part.Transition, velocity = 74, sound = TrackSound(gainDb = gain, reverb = 0.4f))
}
