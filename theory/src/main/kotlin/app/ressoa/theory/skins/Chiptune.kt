package app.ressoa.theory.skins

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.suggest.topLine
import kotlin.math.abs

/**
 * Como num videogame dos anos 80, só quatro vozes: solo, segunda voz, baixo e ruído. Não sobra canal para acordes, então a
 * segunda voz corre pelas notas do acorde tão rápido que o ouvido junta tudo, e se cala quando há contracanto.
 */
internal class Chiptune(private val layers: Layers) {
    fun dress(): Song {
        val lead = fitLine(layers.melody, 60..96, limit = 48..100)
        val counter = layers.counters.firstOrNull()?.let { fitLine(topLine(it.notes), 55..91, limit = 48..100) }.orEmpty()
        val chords = layers.harmony.flatMap { it.notes } + layers.underMelody
        val arpeggio = silentUnder(counter, arpeggiate(chords))
        val bass = fitLine(layers.bass, 33..57, limit = 28..64)
        val tracks = listOf(
            Track(
                Role.MELODY, "chip-lead", lead, "Solo", TrackSound(gainDb = 0f, pan = -0.1f, reverb = 0.04f, delay = 0.16f),
                listOf(layers.breathe(AutomationTarget.MODULATION, 0.15f, 0.45f, barsEach = 2)),
            ),
            Track(Role.COUNTER, "chip-lead", counter, "Contracanto", TrackSound(gainDb = -6f, pan = 0.3f, reverb = 0.04f)),
            Track(
                Role.ARPEGGIO, "chip-arp", arpeggio, "Arpejo", TrackSound(gainDb = -9f, pan = 0.25f, reverb = 0.04f),
                listOf(layers.breathe(AutomationTarget.GAIN_DB, -10.5f, -8f)),
            ),
            Track(Role.BASS, "chip-bass", bass, "Baixo", TrackSound(gainDb = -2f, reverb = 0f, mono = true)),
            Track(Role.DRUMS, Kit.CHIP.id, noise(), "Bateria", TrackSound(gainDb = -5f, reverb = 0.02f)),
        ).filter { it.notes.isNotEmpty() }
        return layers.song.copy(tracks = tracks)
    }

    /** Para cada trecho em que as mesmas notas soam, uma por vez, em volta de 16 por segundo. */
    private fun arpeggiate(notes: List<Note>): List<Note> {
        if (notes.isEmpty()) return emptyList()
        val sorted = notes.sortedBy { it.start }
        val cuts = (sorted.map { it.start } + sorted.map { it.end }).distinct().sorted()
        val out = mutableListOf<Note>()
        val sounding = mutableListOf<Note>()
        var next = 0
        cuts.zipWithNext { a, b ->
            sounding.removeAll { it.end <= a }
            while (next < sorted.size && sorted[next].start <= a) sounding += sorted[next++]
            if (sounding.isEmpty()) return@zipWithNext
            // Notas dobradas em oitava não acrescentam cor, só deixariam o giro mais lento.
            val chord = sounding.map { it.fold(ARPEGGIO_RANGE) }.distinctBy { it.pitch.mod(12) }.sortedBy { it.pitch }
            val step = STEPS.minBy { abs(it - layers.ticksOf(0.06, a)) }
            val velocity = chord.maxOf { it.velocity }
            if (chord.size == 1) {
                out += Note(a, b - a, chord[0].pitch, velocity)
            } else {
                (a until b step step).forEachIndexed { i, tick ->
                    out += Note(tick, minOf(step, b - tick), chord[i % chord.size].pitch, velocity)
                }
            }
        }
        return joinHeld(out, sorted.map { it.start }.toSet())
    }

    /** Voz que só continua soando por cima de um corte não ataca de novo. */
    private fun joinHeld(notes: List<Note>, attacks: Set<Int>): List<Note> {
        val out = mutableListOf<Note>()
        notes.forEach { n ->
            val last = out.lastOrNull()
            val held = last != null && last.pitch == n.pitch && last.end == n.start && n.start !in attacks
            if (held) out[out.lastIndex] = last.copy(length = n.end - last.start) else out += n
        }
        return out
    }

    private fun silentUnder(voice: List<Note>, notes: List<Note>): List<Note> {
        var v = 0
        return notes.mapNotNull { n ->
            while (v < voice.size && voice[v].end <= n.start) v++
            val blocker = voice.getOrNull(v)
            when {
                blocker == null || blocker.start >= n.end -> n
                blocker.start > n.start -> n.copy(length = blocker.start - n.start)
                else -> null
            }
        }
    }

    /** O canal de ruído faz um som por vez: bumbo ganha da caixa, que ganha do prato. */
    private fun noise(): List<Note> {
        val source = layers.drums.flatMap { it.notes }.ifEmpty { simpleBeat() }
        val hits = source.mapNotNull { n -> Drum.byMidi(n.pitch)?.let { n.copy(pitch = chip(it).midi) } }
            .groupBy { it.start }.toSortedMap().values.map { group -> group.minBy { PRIORITY.indexOf(it.pitch) } }
        return hits.mapIndexed { i, n ->
            val room = (hits.getOrNull(i + 1)?.start ?: layers.song.lengthTicks) - n.start
            n.copy(length = minOf(n.length, room, Song.PPQ / 4).coerceAtLeast(1))
        }
    }

    /** Música calma sem bateria continua sem; numa animada, uma batida discreta dá o jeito de jogo. */
    private fun simpleBeat(): List<Note> = layers.bars.filter { it.whole }.flatMap { bar ->
        val p = bar.pulse
        if (layers.tempo.bpm(bar.start) * Song.PPQ / p.ticks < 96) return@flatMap emptyList()
        (0 until p.count).map { beat ->
            val drum = if (beat == 0 || p.strength(beat) > 0) Drum.KICK else if (p.count % 2 == 0) Drum.SNARE else Drum.HAT_CLOSED
            Note(bar.start + beat * p.ticks, 60, drum.midi, if (drum == Drum.HAT_CLOSED) 54 else 72)
        }
    }

    private fun chip(drum: Drum): Drum = when (drum) {
        Drum.KICK, Drum.KICK_SOFT, Drum.SURDO, Drum.SURDO_MUTE, Drum.TOM_LOW, Drum.CONGA_LOW -> Drum.KICK
        Drum.SNARE, Drum.SNARE_ALT, Drum.CLAP, Drum.TOM_MID, Drum.TOM_HIGH, Drum.CONGA_OPEN, Drum.CONGA_MUTE -> Drum.SNARE
        Drum.HAT_OPEN, Drum.CRASH, Drum.RIDE, Drum.TRIANGLE_OPEN -> Drum.HAT_OPEN
        else -> Drum.HAT_CLOSED
    }

    private companion object {
        val ARPEGGIO_RANGE = 55..78
        val STEPS = listOf(20, 30, 40, 60, 80, 120, 160)
        val PRIORITY = listOf(Drum.KICK, Drum.SNARE, Drum.HAT_OPEN, Drum.HAT_CLOSED).map { it.midi }
    }
}
