package app.ressoa.share

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.InstrumentBank
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SongRenderer
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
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
         * O trecho de até [max] segundos que melhor representa a música, em compassos inteiros. Uma música curta vai toda. Entre
         * trechos do mesmo tipo, vale o de mais notas e, no empate, o primeiro.
         */
        fun best(song: Song, max: Double = MAX_SECONDS): Excerpt {
            val whole = Excerpt(0, song.lengthTicks)
            if (song.seconds <= max) return whole
            val tempo = TempoMap(song)
            val bars = tempo.barStarts(song.lengthTicks) + song.lengthTicks
            val places = BEST.firstNotNullOfOrNull { kind ->
                song.sections.filter { it.kind == kind }.map { mark -> bars.last { it <= mark.tick } }.distinct()
                    .mapNotNull { window(it, bars, tempo, max) }.ifEmpty { null }
            } ?: bars.filterIndexed { i, _ -> i % 4 == 0 }.mapNotNull { window(it, bars, tempo, max) }
            return places.maxByOrNull { song.density(it) } ?: Excerpt(0, tempo.tick(max).toInt())
        }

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

/** O som de [excerpt] para tocar uma vez só. A música inteira acaba sozinha, com a cauda; um pedaço some aos poucos no fim. */
internal fun onceOf(song: Song, excerpt: Excerpt, bank: InstrumentBank, progress: (Float) -> Unit = {}): FloatArray {
    val whole = excerpt == Excerpt(0, song.lengthTicks)
    val length = excerpt.frames(song)
    val room = if (whole) length + TAIL else length
    val sound = record(song, bank, 0, room, progress) { it.song.seek(excerpt.from.toDouble()) }
    if (whole) return sound
    val frames = sound.size / 2
    val fade = minOf(FADE, frames)
    for (i in 0 until fade) {
        val gain = (0.5 - 0.5 * cos(PI * i / fade)).toFloat()
        val at = (frames - 1 - i) * 2
        sound[at] *= gain
        sound[at + 1] *= gain
    }
    return sound
}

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

private fun Excerpt.frames(song: Song): Int =
    TempoMap(song).let { ((it.seconds(to) - it.seconds(from)) * AudioEngine.SAMPLE_RATE).roundToInt() }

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
private class Enough : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

/** 20 ms: o bastante para a dissolvência não se ouvir, e pouco para o primeiro tempo não chegar atrasado. */
private const val LEAD = 960
private const val FADE = AudioEngine.SAMPLE_RATE * 4 / 10
private const val TAIL = AudioEngine.SAMPLE_RATE * 4
