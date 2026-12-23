package app.ressoa.share

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.InstrumentBank
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SongRenderer
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

/** Um pedaço da música, em tiques, com o fim de fora. */
data class Excerpt(val from: Int, val to: Int) {
    companion object {
        const val MAX_SECONDS = 30.0

        /** Um aviso soa a cada mensagem: mais que isto cansa. */
        const val SHORT_SECONDS = 8.0

        /** O refrão da eletrônica é o drop; nas outras, o tema que todo mundo reconhece é o A. */
        private val BEST = listOf(SectionKind.DROP, SectionKind.A, SectionKind.C, SectionKind.B)

        /**
         * O trecho de até [max] segundos que melhor representa a música, com um número inteiro de compassos. Uma música curta vai toda.
         * Entre trechos do mesmo tipo, vale o de mais notas e, no empate, o primeiro. Se a frase começa antes do compasso, como o
         * "Pa-ra" de Parabéns, o trecho começa com ela e acaba o mesmo tanto antes, para a volta emendar.
         */
        fun best(song: Song, max: Double = MAX_SECONDS): Excerpt {
            val whole = Excerpt(0, song.lengthTicks)
            if (song.seconds <= max) return whole
            val tempo = TempoMap(song)
            val bars = tempo.barStarts(song.lengthTicks) + song.lengthTicks
            fun windows(marks: List<SectionMark>) =
                marks.mapNotNull { mark -> bars.lastOrNull { it <= mark.tick } }.distinct().mapNotNull { window(it, bars, tempo, max) }
            val places = FAMOUS[song.id]?.let { name -> windows(song.sections.filter { it.label == name }.take(1)) }?.ifEmpty { null }
                ?: BEST.firstNotNullOfOrNull { kind -> windows(song.sections.filter { it.kind == kind }).ifEmpty { null } }
                ?: bars.filterIndexed { i, _ -> i % 4 == 0 }.mapNotNull { window(it, bars, tempo, max) }
            val best = places.maxByOrNull { song.density(it) } ?: return Excerpt(0, tempo.tick(max).toInt())
            val early = song.upbeat(best.from, tempo)
            return Excerpt(best.from - early, best.to - early)
        }

        /**
         * Quantos tiques antes do compasso em [bar] começa a frase que entra nele. Ela se separa da anterior por uma respiração, maior
         * que qualquer uma dentro dela, ou por uma nota final bem mais longa que as suas. Sem essa separação, a melodia só está passando.
         */
        private fun Song.upbeat(bar: Int, tempo: TempoMap): Int {
            if (bar == 0) return 0
            val length = tempo.meter(bar - 1).barTicks
            // Quando a melodia descansa, quem entra no compasso é a segunda voz.
            val voice = listOf(Role.MELODY, Role.COUNTER).flatMap { role -> tracks.filter { it.role == role } }
                .firstOrNull { track -> track.notes.any { it.start in bar until bar + length } } ?: return 0
            val before = voice.notes.filter { it.start < bar }.groupBy({ it.start }, { it.end }).toSortedMap()
            val starts = before.keys.toList() + bar
            val ends = before.values.map { it.max() }
            fun rest(i: Int) = (starts[i + 1] - ends[i]).coerceAtLeast(0)
            fun step(i: Int) = starts[i + 1] - starts[i]
            var breath = 0
            var longest = 0
            for (i in ends.indices.reversed()) {
                val early = bar - starts[i]
                if (early > length * MOST_UPBEAT) return 0
                breath = maxOf(breath, rest(i))
                longest = maxOf(longest, step(i))
                if (i == 0 || rest(i - 1) >= BREATH && rest(i - 1) > breath) return early
                if (step(i - 1) >= maxOf(Song.PPQ.toDouble(), longest * 1.5)) return early
            }
            return 0
        }

        /** Mais que isto antes do compasso já é outra frase, e não a entrada desta. */
        private const val MOST_UPBEAT = 0.8

        /** Meia semicolcheia de silêncio: menos que isso é só o jeito de tocar. */
        private const val BREATH = Song.PPQ / 8

        /** De [from] até onde couber em [max] segundos, de preferência em grupos de quatro compassos, que é como as frases andam. */
        private fun window(from: Int, bars: List<Int>, tempo: TempoMap, max: Double): Excerpt? {
            val start = bars.indexOf(from)
            val limit = tempo.seconds(from) + max
            val room = (start + 1..bars.lastIndex).lastOrNull { tempo.seconds(bars[it]) <= limit }?.minus(start) ?: return null
            val count = if (room >= 4) room - room % 4 else room
            return Excerpt(from, bars[start + count]).takeIf { tempo.seconds(it.to) - tempo.seconds(it.from) >= max / 4 }
        }

        private fun Song.density(at: Excerpt): Double {
            val notes = tracks.filter { it.role != Role.EFFECTS }.sumOf { t -> t.notes.count { it.start in at.from until at.to } }
            return notes.toDouble() / (at.to - at.from)
        }
    }
}

/**
 * O som de [excerpt] pronto para se repetir sem emenda, em estéreo intercalado.
 *
 * O motor toca o trecho em laço e a primeira volta se perde: só da segunda em diante o começo traz o que ainda ressoava do fim. O
 * corte fica [LEAD] quadros antes do primeiro tempo, onde só há cauda, e nesse trecho uma volta se dissolve na seguinte. Assim o último
 * quadro continua no primeiro mesmo com timbres que nunca soam duas vezes iguais.
 */
internal fun loopOf(song: Song, excerpt: Excerpt, bank: InstrumentBank, progress: (Float) -> Unit = {}): FloatArray {
    val length = excerpt.frames(song)
    val sound = record(song, bank, length - LEAD, length + LEAD, progress) { engine ->
        engine.song.setLoop(excerpt.from, excerpt.to)
        engine.song.seek(excerpt.from.toDouble())
    }
    for (i in 0 until LEAD * 2) {
        val mix = (i / 2) / LEAD.toFloat()
        sound[i] = sound[length * 2 + i] * (1 - mix) + sound[i] * mix
    }
    return sound.copyOf(length * 2)
}

/**
 * O som de um toque, já no volume certo. Um aviso de um terço de segundo, repetido sem pausa em uma chamada, vira uma metralhadora: ele
 * toca com a cauda e espera em silêncio até completar [SHORTEST].
 */
internal fun ringtoneOf(song: Song, kind: RingtoneKind, bank: InstrumentBank, progress: (Float) -> Unit = {}): FloatArray {
    val excerpt = Excerpt.best(song, if (kind.loops) Excerpt.MAX_SECONDS else Excerpt.SHORT_SECONDS)
    val brief = excerpt.frames(song) < SHORTEST
    val loops = kind.loops && !brief
    val sound = if (loops) loopOf(song, excerpt, bank, progress) else onceOf(song, excerpt, bank, progress)
    raise(sound, loops)
    if (!brief || sound.size >= SHORTEST * 2 && !kind.loops) return sound
    // Na chamada, a volta tem o tamanho certo mesmo que a cauda seja mais longa.
    return sound.copyOf(SHORTEST * 2).also { if (sound.size > it.size) fadeOut(it, FADE) }
}

/** O som de [excerpt] para tocar uma vez só. A música inteira acaba sozinha, com a cauda; um pedaço some aos poucos no fim. */
internal fun onceOf(song: Song, excerpt: Excerpt, bank: InstrumentBank, progress: (Float) -> Unit = {}): FloatArray {
    val whole = excerpt == Excerpt(0, song.lengthTicks)
    val length = excerpt.frames(song)
    val room = if (whole) length + TAIL else length
    val sound = record(song, bank, 0, room, progress) { it.song.seek(excerpt.from.toDouble()) }
    if (!whole) fadeOut(sound, FADE)
    return sound
}

private fun fadeOut(sound: FloatArray, frames: Int) {
    val fade = minOf(frames, sound.size / 2)
    for (i in 0 until fade) {
        val gain = ramp(i.toDouble() / fade)
        val at = sound.size - 2 - i * 2
        sound[at] *= gain
        sound[at + 1] *= gain
    }
}

/** De 0 a 1 sem quina nas pontas. */
internal fun ramp(at: Double): Float = if (at >= 1) 1f else (0.5 - 0.5 * cos(PI * at.coerceAtLeast(0.0))).toFloat()

/**
 * Sobe [sound] até o volume dos toques que vêm no app, ou até onde o pico deixar: um trecho calmo de música, no bolso, não se ouviria.
 * O que toca uma vez só é medido no momento mais forte, porque o volume médio precisa de um som mais longo.
 */
internal fun raise(sound: FloatArray, loops: Boolean) = LoudnessMeter().use { meter ->
    val lufs = if (loops) {
        // Duas voltas: é assim que se ouve, e a emenda também conta.
        repeat(2) { meter.add(sound) }
        meter.read().integrated
    } else {
        val hop = AudioEngine.SAMPLE_RATE / 10
        // O silêncio no fim completa a última janela, que tem quatro passos.
        val padded = sound.copyOf(sound.size + hop * 2 * 4)
        (0 until padded.size / 2 / hop).maxOf { at ->
            meter.add(padded, at * hop, hop)
            if (at < 3) SILENCE else meter.read().momentary
        }
    }
    val gain = minOf((if (loops) RING_LUFS else ALERT_LUFS) - lufs, TOP_DB - meter.read().truePeakDb)
    if (lufs <= SILENCE || gain <= 0) return@use
    val factor = 10f.pow(gain / 20)
    for (i in sound.indices) sound[i] *= factor
}

private const val RING_LUFS = -14f
private const val ALERT_LUFS = -15f
private const val TOP_DB = -1f
private const val SILENCE = -70f

internal fun Excerpt.seconds(song: Song): Double = TempoMap(song).let { it.seconds(to) - it.seconds(from) }

internal fun Excerpt.frames(song: Song): Int = (seconds(song) * AudioEngine.SAMPLE_RATE).roundToInt()

/** Guarda até [count] quadros da música, depois de deixar passar [skip]. Devolve menos se ela acabar antes. */
private fun record(
    song: Song, bank: InstrumentBank, skip: Int, count: Int, progress: (Float) -> Unit, prepare: (AudioEngine) -> Unit,
): FloatArray {
    val out = FloatArray(count * 2)
    var at = -skip
    try {
        SongRenderer(bank, prepare).render(song) { sound, offset, frames ->
            val from = maxOf(0, -at)
            val until = minOf(frames, count - at)
            if (from < until) sound.copyInto(out, (at + from) * 2, (offset + from) * 2, (offset + until) * 2)
            at += frames
            progress(((at + skip).toFloat() / (skip + count)).coerceAtMost(1f))
            if (at >= count) throw Enough()
        }
    } catch (_: Enough) {
    }
    return if (at < count) out.copyOf(maxOf(at, 0) * 2) else out
}

/** Encerra o motor quando já há som bastante: em laço, a música nunca acabaria sozinha. */
internal class Enough : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

/** 20 ms: o bastante para a dissolvência não se ouvir, e pouco para o primeiro tempo não chegar atrasado. */
private const val LEAD = 960
private const val FADE = AudioEngine.SAMPLE_RATE * 4 / 10
private const val TAIL = AudioEngine.SAMPLE_RATE * 4

/** A volta mais curta de um toque, em quadros. */
internal const val SHORTEST = AudioEngine.SAMPLE_RATE * 3 / 2
