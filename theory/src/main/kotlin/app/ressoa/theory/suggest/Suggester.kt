package app.ressoa.theory.suggest

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Key
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.Song
import kotlin.math.abs
import kotlin.random.Random

/** Nota que combina com o que foi tocado. [rest]: é do acorde, dá para parar nela; senão é de passagem e pede a próxima. */
data class NextNote(val pitch: Int, val weight: Float, val rest: Boolean)

enum class ChordMood { SAFE, SMOOTH, PREPARING, SURPRISING }

/** [voicing] já vem na altura de tocar, do grave para o agudo, encadeado com o acorde que estava soando. */
data class ChordSuggestion(val mood: ChordMood, val chord: Chord, val voicing: List<Int>)

/** Continuação da melodia. As notas têm o tique absoluto, a partir de [start]. */
data class Completion(val start: Int, val end: Int, val notes: List<Note>, val chords: List<ChordMark>, val key: Key)

/**
 * Escuta o que foi tocado e sugere o que vem depois. A mesma entrada com a mesma [seed] dá sempre a mesma resposta.
 *
 * [key] e [scale] vêm da tela quando a pessoa já escolheu um tom ou uma escala; sem eles, o tom é detectado.
 */
class Suggester(private val key: Key? = null, private val scale: Scale? = null, private val seed: Long = 0) {

    fun keyOf(played: List<Note>): Key {
        key?.let { return it }
        if (scale != null) return Key(scale.tonic, ScaleChords.chosen(scale, played).kind.minorish)
        return KeyFinder.find(played)
    }

    /** Os acordes da escala escolhida ou, sem ela, os do modo que as notas tocadas pedem. Nulo quando o tom comum serve. */
    private fun palette(played: List<Note>, key: Key): ScaleChords? =
        (scale?.let { ScaleChords.chosen(it, played) } ?: ScaleChords.mode(played, key))?.let(::ScaleChords)

    /** As próximas notas, da que mais combina para a que menos combina. O maior peso é sempre 1. */
    fun nextNotes(played: List<Note>, range: IntRange = 36..96, limit: Int = 8): List<NextNote> {
        val key = keyOf(played)
        val palette = palette(played, key)
        val home = scale ?: palette?.scale ?: key.scale
        val line = topLine(played).takeLast(12)
        if (line.isEmpty()) {
            val tonic = palette?.home ?: Degrees.chord(key, 0)
            return range.filter { it in tonic && it in 60..76 && it in home }
                .map { NextNote(it, if (it.mod(12) == key.tonic) 1f else 0.7f, rest = true) }.sortedByDescending { it.weight }.take(limit)
        }
        val chord = now(played, key, palette)
        val motion = Motion(line.map { it.pitch }, key)
        val scored = (motion.last - 12..motion.last + 12).filter { it in range && (it in home || usesLeadingTone(it, key, chord)) }
            .map { p -> NextNote(p, motion.weight(p, inChord = p in chord), rest = p in chord || p.mod(12) == key.tonic) }
        val top = scored.maxOfOrNull { it.weight } ?: return emptyList()
        return scored.map { it.copy(weight = it.weight / top) }.filter { it.weight >= 0.12f }
            .sortedWith(compareByDescending<NextNote> { it.weight }.thenBy { it.pitch }).take(limit)
    }

    private fun usesLeadingTone(pitch: Int, key: Key, chord: Chord) =
        scale == null && key.minor && pitch.mod(12) == (key.tonic + 11).mod(12) && pitch in chord

    /** Peso de cada passo a partir da frase: distância, sentido, para onde a nota atual puxa e a região em que se está tocando. */
    private class Motion(private val pitches: List<Int>, private val key: Key) {
        val last = pitches.last()
        private val step = if (pitches.size > 1) last - pitches[pitches.size - 2] else 0
        private val center = pitches.average()
        private val repeated = pitches.reversed().takeWhile { it == last }.size
        private val sameWay = pitches.zipWithNext { a, b -> (b - a).compareTo(0) }.reversed()
            .takeWhile { it != 0 && it == step.compareTo(0) }.size

        fun weight(pitch: Int, inChord: Boolean): Float {
            val d = pitch - last
            var w = distance[abs(d)]
            if (!inChord) w *= if (abs(d) <= 2) 0.72f else 0.35f
            if (d == 0 && repeated > 1) w *= 0.4f
            if (step != 0 && d != 0) w *= direction(d)
            w *= pull(d)
            if (abs(pitch - center) > 9) w *= 0.6f
            return w
        }

        private fun direction(d: Int): Float {
            val onward = (d > 0) == (step > 0)
            return when {
                // Depois de um salto, a melodia natural volta em passo pequeno pelo caminho contrário.
                abs(step) >= 5 -> if (onward) 0.45f else if (abs(d) <= 4) 1.2f else 0.8f
                sameWay >= 4 -> if (onward) 0.7f else 1.15f
                else -> if (onward) 1.1f else 0.9f
            }
        }

        private fun pull(d: Int): Float = when ((last - key.tonic).mod(12)) {
            11 -> if (d == 1) 1.6f else 0.6f
            5 -> if (!key.minor && d == -1) 1.2f else 1f
            8 -> if (key.minor && d == -1) 1.3f else 1f
            else -> 1f
        }

        private companion object {
            // Índice em semitons. O trítono e as sétimas são difíceis de cantar, e a oitava é um salto comum.
            val distance = floatArrayOf(0.45f, 0.95f, 1f, 0.85f, 0.8f, 0.6f, 0.15f, 0.55f, 0.3f, 0.35f, 0.12f, 0.08f, 0.4f)
        }
    }

    private fun now(played: List<Note>, key: Key, palette: ScaleChords?): Chord =
        Harmony.implied(played, key, palette?.all ?: Harmony.candidates) ?: palette?.home ?: Degrees.chord(key, 0)

    /**
     * Quatro caminhos diferentes a partir do acorde atual: um de cada [ChordMood], com fundamentais que não se repetem. Com uma escala
     * escolhida, todos saem das notas dela.
     */
    fun chords(played: List<Note>, current: Chord? = null): List<ChordSuggestion> {
        val key = keyOf(played)
        val palette = palette(played, key)
        val now = current ?: now(played, key, palette)
        val melody = topLine(played).lastOrNull()?.pitch
        val before = Voicing.lead(now)
        val random = Random(seed)
        val taken = mutableSetOf(now.root)
        if (palette != null) return fromScale(palette, now, melody, before, random)
        return ChordMood.entries.map { mood ->
            val options = when (mood) {
                ChordMood.SAFE -> safe(key, now).map { it to 0.5f * fit(it, melody) }
                ChordMood.SMOOTH -> (0..5).filter { it != 4 }.map { Degrees.chord(key, it, seventh = true) }
                    .map { it to common(it, now) + 0.5f * fit(it, melody) }
                ChordMood.PREPARING -> preparing(key).mapIndexed { i, c -> c to 0.4f * fit(c, melody) - 0.35f * i }
                ChordMood.SURPRISING -> surprising(key).map { it to common(it, now) + fit(it, melody) }
            }
            val free = options.filter { it.first.root !in taken }.ifEmpty { options }
            val chord = free.maxBy { it.second + random.nextFloat() * 0.3f }.first
            taken += chord.root
            ChordSuggestion(mood, chord, Voicing.lead(chord, before))
        }
    }

    private fun fromScale(palette: ScaleChords, now: Chord, melody: Int?, before: List<Int>, random: Random): List<ChordSuggestion> {
        val chosen = mutableListOf(now)
        // Há escala com menos de cinco fundamentais que formem acorde: aí os mesmos acordes voltam com outra nota no baixo.
        val turned = palette.all.flatMap { chord -> chord.pitchClasses.filter { it != chord.root }.map { chord.copy(bass = it) } }
        return ChordMood.entries.map { mood ->
            fun worth(c: Chord): Float = when (mood) {
                ChordMood.SAFE -> motion((c.root - now.root).mod(12)) + (if (c.root == palette.home.root) 0.3f else 0f) -
                    c.quality.tension - (if (c.pitchClasses.size > 3) 0.2f else 0f)
                ChordMood.SMOOTH -> common(c, now) - 0.5f * c.quality.tension
                ChordMood.PREPARING -> palette.pull(c)
                ChordMood.SURPRISING -> 0.1f * c.pitchClasses.size - common(c, now)
            }
            // As três inversões de um acorde aumentado têm nomes diferentes e o mesmo som.
            val fresh = palette.all.filter { c -> chosen.none { it.root == c.root || it.pitchClasses.toSet() == c.pitchClasses.toSet() } }
            val free = fresh.ifEmpty { turned - chosen.toSet() }
            val chord = free.maxBy { worth(it) - strange(it) + 0.5f * fit(it, melody) + random.nextFloat() * 0.3f }
            chosen += chord
            ChordSuggestion(mood, chord, Voicing.lead(chord, before))
        }
    }

    /** O aumentado não aponta para lugar nenhum: só entra quando a escala não tem outro. */
    private fun strange(chord: Chord): Float = if (chord.quality == ChordQuality.AUGMENTED) 0.7f else 0f

    /** O costume das fundamentais: descer uma quinta é o caminho mais batido, e depois vêm a quarta, a terça e o passo. */
    private fun motion(step: Int): Float = when (step) {
        5 -> 1f
        7 -> 0.8f
        8, 9 -> 0.6f
        2, 10 -> 0.5f
        else -> 0.2f
    }

    /** Para onde a harmonia costuma ir depois de cada grau. */
    private fun safe(key: Key, now: Chord): List<Chord> {
        val next = when (Degrees.degree(key, now)) {
            0 -> listOf(3, 4, 5)
            1 -> listOf(4)
            2 -> listOf(5, 3)
            3 -> listOf(4, 0)
            4 -> listOf(0)
            5 -> listOf(3, 1)
            6 -> if (key.minor) listOf(2) else listOf(0)
            // Acorde de fora do tom quase sempre desce uma quinta; se esse não for do tom, volta para casa.
            else -> listOf((0..5).firstOrNull { Degrees.chord(key, it).root == (now.root + 5).mod(12) } ?: 0)
        }
        return next.map { Degrees.chord(key, it) }
    }

    /** Dominantes, da casa e dos vizinhos: cada uma cria vontade de ouvir o acorde uma quinta abaixo. */
    private fun preparing(key: Key): List<Chord> =
        (if (key.minor) listOf(7, 0, 10, 2) else listOf(7, 4, 2, 9, 0)).map { Chord((key.tonic + it).mod(12), ChordQuality.DOMINANT7) }

    /** Acordes emprestados do modo vizinho: têm nota de fora do tom, mas chegam por notas em comum. */
    private fun surprising(key: Key): List<Chord> {
        val t = key.tonic
        val list = if (key.minor) {
            listOf(5 to ChordQuality.DOMINANT7, 1 to ChordQuality.MAJOR7, 0 to ChordQuality.MAJOR, 9 to ChordQuality.HALF_DIMINISHED)
        } else {
            listOf(
                8 to ChordQuality.MAJOR7, 5 to ChordQuality.MINOR6, 10 to ChordQuality.DOMINANT9, 3 to ChordQuality.MAJOR7,
                1 to ChordQuality.MAJOR7,
            )
        }
        return list.map { (step, quality) -> Chord((t + step).mod(12), quality) }
    }

    private fun common(a: Chord, b: Chord): Float = a.pitchClasses.count { it in b.pitchClasses } * 0.5f

    /** De 0 a 1: quanto a última nota da melodia assenta sobre o acorde. Meio tom acima de uma nota dele é o choque a evitar. */
    private fun fit(chord: Chord, melody: Int?): Float = when {
        melody == null || melody in chord -> 1f
        chord.pitchClasses.any { (melody - it).mod(12) == 1 } -> 0f
        else -> 0.5f
    }

    /**
     * Continua a melodia por mais [bars] compassos: a ideia da pessoa volta sobre outros acordes, e o fim repousa na tônica.
     * [meter] vale desde o tique zero das notas.
     */
    fun complete(played: List<Note>, meter: MeterMark = MeterMark(0, 4, 4), bars: Int = 4): Completion {
        val key = keyOf(played)
        val palette = palette(played, key)
        val completer = MelodyCompleter(key, palette, meter, Random(seed))
        return completer.complete(topLine(played), now(played, key, palette), bars.coerceIn(2, 16))
    }
}

/** A voz de cima, uma nota por vez. Notas quase juntas são um acorde: vale a mais aguda. */
internal fun topLine(notes: List<Note>, together: Int = Song.PPQ / 16): List<Note> {
    val out = mutableListOf<Note>()
    notes.sortedWith(compareBy({ it.start }, { -it.pitch })).forEach { n ->
        val last = out.lastOrNull()
        when {
            last == null || n.start - last.start > together -> {
                // Nota mais grave que começa sob uma ainda presa é acompanhamento, e não melodia.
                if (last != null && last.end - n.start > together && n.pitch < last.pitch - 4) return@forEach
                if (last != null && last.end > n.start) out[out.lastIndex] = last.copy(length = n.start - last.start)
                out += n
            }
            n.pitch > last.pitch -> out[out.lastIndex] = n
        }
    }
    return out
}

/** Escala que serve de caminho sobre o acorde: no menor, a dominante levanta o sétimo grau. */
internal fun Key.scaleOver(chord: Chord): Scale {
    val leading = (tonic + 11).mod(12)
    return if (minor && leading in chord.pitchClasses) Scale(tonic, ScaleKind.HARMONIC_MINOR) else scale
}

/** A nota do acorde mais próxima; no empate, a de baixo. */
internal fun Chord.nearest(pitch: Int): Int = (0..11).firstNotNullOf { d -> listOf(pitch - d, pitch + d).firstOrNull { it in this } }
