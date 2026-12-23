package app.ressoa.share

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.InstrumentBank
import app.ressoa.engine.SongRenderer
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/** Um pedaço da música, em tiques, com o fim de fora. */
data class Excerpt(val from: Int, val to: Int) {
    companion object {
        const val MAX_SECONDS = 30.0
        private const val MIN_SECONDS = 8.0

        /** O refrão da eletrônica é o drop; nas outras, o tema que todo mundo reconhece é o A. */
        private val BEST = listOf(SectionKind.DROP, SectionKind.A, SectionKind.C, SectionKind.B)

        /**
         * O trecho que melhor representa a música, em compassos inteiros. Uma música curta vai toda. Entre trechos do mesmo tipo,
         * vale o de mais notas e, no empate, o primeiro.
         */
        fun best(song: Song): Excerpt {
            val whole = Excerpt(0, song.lengthTicks)
            if (song.seconds <= MAX_SECONDS) return whole
            val tempo = TempoMap(song)
            val bars = tempo.barStarts(song.lengthTicks) + song.lengthTicks
            val places = BEST.firstNotNullOfOrNull { kind ->
                song.sections.filter { it.kind == kind }.map { mark -> bars.last { it <= mark.tick } }.distinct()
                    .mapNotNull { window(it, bars, tempo) }.ifEmpty { null }
            } ?: bars.filterIndexed { i, _ -> i % 4 == 0 }.mapNotNull { window(it, bars, tempo) }
            return places.maxByOrNull { song.density(it) } ?: Excerpt(0, tempo.tick(MAX_SECONDS).toInt())
        }

        /** De [from] até onde couber em 30 segundos, de preferência em grupos de quatro compassos, que é como as frases andam. */
        private fun window(from: Int, bars: List<Int>, tempo: TempoMap): Excerpt? {
            val start = bars.indexOf(from)
            val limit = tempo.seconds(from) + MAX_SECONDS
            val room = (start + 1..bars.lastIndex).lastOrNull { tempo.seconds(bars[it]) <= limit }?.minus(start) ?: return null
            val count = if (room >= 4) room - room % 4 else room
            return Excerpt(from, bars[start + count]).takeIf { tempo.seconds(it.to) - tempo.seconds(it.from) >= MIN_SECONDS }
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
 * O motor toca o trecho em laço e só a segunda volta é guardada: nela o começo já traz o que ainda ressoava do fim. O corte fica um
 * instante antes do primeiro tempo, onde o som está mais baixo, e a subida e a descida suaves somem atrás da nota que vem.
 */
internal fun loopOf(song: Song, excerpt: Excerpt, bank: InstrumentBank, progress: (Float) -> Unit = {}): FloatArray {
    val tempo = TempoMap(song)
    val length = ((tempo.seconds(excerpt.to) - tempo.seconds(excerpt.from)) * AudioEngine.SAMPLE_RATE).roundToInt()
    val out = FloatArray(length * 2)
    val lead = (LEAD_SECONDS * AudioEngine.SAMPLE_RATE).toInt().coerceAtMost(length)
    var at = -length
    val renderer = SongRenderer(bank) { engine ->
        engine.song.setLoop(excerpt.from, excerpt.to)
        engine.song.seek(excerpt.from.toDouble())
    }
    try {
        renderer.render(song) { sound, offset, frames ->
            for (i in maxOf(0, -at) until minOf(frames, length - at)) {
                val to = (at + i + lead) % length
                out[to * 2] = sound[(offset + i) * 2]
                out[to * 2 + 1] = sound[(offset + i) * 2 + 1]
            }
            at += frames
            progress((at + length).toFloat() / (2 * length))
            if (at >= length) throw Enough()
        }
    } catch (_: Enough) {
    }
    val fade = (FADE_SECONDS * AudioEngine.SAMPLE_RATE).toInt().coerceAtMost(length / 2)
    for (i in 0 until fade) {
        val gain = (0.5 - 0.5 * cos(PI * i / fade)).toFloat()
        for (at in intArrayOf(i, length - 1 - i)) {
            out[at * 2] *= gain
            out[at * 2 + 1] *= gain
        }
    }
    return out
}

/** Encerra o motor quando a segunda volta termina: em laço, a música nunca acabaria sozinha. */
private class Enough : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private const val LEAD_SECONDS = 0.045
private const val FADE_SECONDS = 0.03
