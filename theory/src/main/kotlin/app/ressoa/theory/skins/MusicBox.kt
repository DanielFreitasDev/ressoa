package app.ressoa.theory.skins

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.suggest.Pulse
import app.ressoa.theory.suggest.Voicing
import app.ressoa.theory.suggest.topLine

/** Tudo no registro das lâminas: melodia em cima, acordes gotejando embaixo, e a corda acabando no fim. */
internal class MusicBox(private val layers: Layers) {
    private val range = 60..100

    fun dress(): Song {
        // Subir uma oitava a mais deixa lugar para o acompanhamento, mas só quando a melodia inteira cabe lá em cima.
        val high = fitLine(layers.melody, 72..100)
        val shifts = high.zip(layers.melody) { a, b -> a.pitch - b.pitch }.distinct()
        val melody = if (shifts.size == 1) high else fitLine(layers.melody, range)
        val same = if (shifts.size == 1) shifts[0] else null
        val under = if (same == null) emptyList()
        else layers.underMelody.map { it.copy(pitch = it.pitch + same) }.filter { it.pitch in range }
        val counter = layers.counters.firstOrNull()?.let { fitLine(topLine(it.notes), 60..91) }.orEmpty()
        val struck = (melody + under).map { it.start to it.pitch }.toSet()
        val tracks = listOf(
            Track(Role.MELODY, "music-box", (melody + under).sortedBy { it.start }, "Melodia", TrackSound(reverb = 0.32f)),
            Track(Role.COUNTER, "celesta", counter, "Contracanto", TrackSound(gainDb = -7f, pan = -0.25f, reverb = 0.35f)),
            Track(
                // A lâmina é uma só: se a melodia já a tocou, o acompanhamento não toca junto.
                Role.ARPEGGIO, "music-box", drip().filter { (it.start to it.pitch) !in struck }, "Acompanhamento",
                TrackSound(gainDb = -6f, pan = 0.2f, reverb = 0.38f), listOf(layers.breathe(AutomationTarget.GAIN_DB, -7.5f, -5f)),
            ),
        ).filter { it.notes.isNotEmpty() }
        return layers.song.copy(tracks = tracks, tempos = unwinding())
    }

    private fun drip(): List<Note> {
        var voices = emptyList<Int>()
        val spans = layers.chordSpans()
        val entrance = layers.song.tracks.flatMap { it.notes }.minOf { it.start }
        return spans.flatMap { span ->
            voices = Voicing.upper(span.chord, voices, 60..79)
            if (span.end <= entrance) return@flatMap emptyList()
            if (span.end == layers.song.lengthTicks) return@flatMap voices.mapIndexed { i, p -> roll(span, i, p) }
            val step = step(span.start)
            // Desce até o meio e sobe de volta: a nota grave marca o tempo e as outras respondem.
            val order = voices.indices.toList() + (voices.size - 2 downTo 1)
            (span.start until span.end step step).mapIndexed { i, tick ->
                val velocity = if (i == 0) 58 else if (i % order.size == 0) 52 else 44
                Note(tick, minOf(step * 2, span.end - tick), voices[order[i % order.size]], velocity)
            }
        }
    }

    /** O último acorde abre como um leque, nota após nota. */
    private fun roll(span: Layers.Span, i: Int, pitch: Int): Note {
        val delay = minOf(i * Song.PPQ / 8, (span.end - span.start) / 2)
        return Note(span.start + delay, span.end - span.start - delay, pitch, 52)
    }

    /** Colcheias, a não ser que fiquem corridas ou paradas demais neste andamento. */
    private fun step(tick: Int): Int {
        val pulse = layers.tempo.meter(tick).let(Pulse::of)
        val options = if (pulse.ternary || pulse.ticks < Song.PPQ) listOf(240, 480, 120) else listOf(240, 480, 120, 960)
        return options.firstOrNull { layers.tempo.seconds(tick + it) - layers.tempo.seconds(tick) in 0.17..0.42 } ?: 240
    }

    /** Nos dois últimos compassos a caixinha perde corda. */
    private fun unwinding(): List<TempoMark> {
        val song = layers.song
        val last = layers.bars.takeLast(2).takeIf { layers.bars.size > 4 } ?: return song.tempos
        val from = last.first().start
        val steps = 4
        val slow = (0 until steps).map { i ->
            val tick = from + (song.lengthTicks - from) * i / steps
            TempoMark(tick, layers.tempo.bpm(tick) * (1 - 0.1 * (i + 0.5)))
        }
        return song.tempos.filter { it.tick < from } + slow
    }
}
