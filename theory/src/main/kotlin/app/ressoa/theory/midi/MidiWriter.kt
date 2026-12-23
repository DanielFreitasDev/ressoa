package app.ressoa.theory.midi

import app.ressoa.theory.Key
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import java.io.ByteArrayOutputStream
import kotlin.math.pow
import kotlin.math.roundToInt

/** Escreve a música como arquivo MIDI padrão, formato 1: uma faixa só com andamento, tom e seções, e depois as faixas de notas. */
object MidiWriter {
    fun write(song: Song): ByteArray {
        val swing = Swing(song)
        val channels = channels(song.tracks)
        val chunks = listOf(conductor(song, swing)) + song.tracks.mapIndexed { i, t -> notes(song, t, channels[i], swing) }
        val out = ByteArrayOutputStream()
        out.ascii("MThd")
        out.int32(6)
        out.int16(1)
        out.int16(chunks.size)
        out.int16(Song.PPQ)
        chunks.forEach { chunk ->
            out.ascii("MTrk")
            out.int32(chunk.size)
            out.write(chunk)
        }
        return out.toByteArray()
    }

    /** O canal 10 é da bateria. Se faltar canal, faixas com o mesmo programa dividem um. */
    private fun channels(tracks: List<Track>): List<Int> {
        val free = ArrayDeque((0..15).filter { it != GeneralMidi.DRUM_CHANNEL })
        val byProgram = mutableMapOf<Int, Int>()
        var reuse = 0
        return tracks.map { track ->
            if (track.role == Role.DRUMS) return@map GeneralMidi.DRUM_CHANNEL
            val program = GeneralMidi.program(track.timbre)
            val channel = free.removeFirstOrNull() ?: byProgram[program] ?: (reuse++ % GeneralMidi.DRUM_CHANNEL)
            byProgram.putIfAbsent(program, channel)
            channel
        }
    }

    private fun conductor(song: Song, swing: Swing): ByteArray {
        val events = EventList()
        events.text(0, META_NAME, song.title)
        if (song.composer.isNotBlank()) events.text(0, META_TEXT, song.composer)
        song.tempos.forEach { mark ->
            val micros = microsPerQuarter(mark.bpm)
            events.meta(mark.tick, META_TEMPO, byteArrayOf((micros shr 16).toByte(), (micros shr 8).toByte(), micros.toByte()))
        }
        song.meters.forEach { mark ->
            val power = Integer.numberOfTrailingZeros(mark.unit)
            // Clique do metrônomo: semínima pontuada nos compassos compostos, a própria unidade nos outros.
            val clocks = if (mark.unit == 8 && mark.beats % 3 == 0) 36 else 96 / mark.unit
            events.meta(mark.tick, META_METER, byteArrayOf(mark.beats.toByte(), power.toByte(), clocks.coerceAtLeast(1).toByte(), 8))
        }
        song.keys.forEach { events.meta(it.tick, META_KEY, byteArrayOf(sharps(it.key).toByte(), if (it.key.minor) 1 else 0)) }
        song.sections.forEach { events.text(swing.apply(it.tick), META_MARKER, SectionText.write(it)) }
        return events.encode(song.lengthTicks)
    }

    private fun notes(song: Song, track: Track, channel: Int, swing: Swing): ByteArray {
        val events = EventList()
        val drums = track.role == Role.DRUMS
        events.text(0, META_NAME, track.name.ifBlank { track.timbre })
        events.channel(0, 0xC0 or channel, if (drums) GeneralMidi.drumProgram(track.timbre) else GeneralMidi.program(track.timbre))
        events.channel(0, 0xB0 or channel, CC_VOLUME, volume(track.sound.gainDb))
        events.channel(0, 0xB0 or channel, CC_PAN, (64 + track.sound.pan.coerceIn(-1f, 1f) * 63).roundToInt())
        events.channel(0, 0xB0 or channel, CC_REVERB, (track.sound.reverb.coerceIn(0f, 1f) * 127).roundToInt())
        events.channel(0, 0xB0 or channel, CC_CHORUS, (track.sound.chorus.coerceIn(0f, 1f) * 127).roundToInt())
        var end = song.lengthTicks
        withoutOverlap(track.notes.filter { it.pitch in 0..127 && it.start >= 0 }).forEach { note ->
            val on = swing.apply(note.start)
            val off = swing.apply(note.end).coerceAtLeast(on + 1)
            events.channel(on, 0x90 or channel, note.pitch, note.velocity.coerceIn(1, 127))
            events.channel(off, 0x80 or channel, note.pitch, 64)
            end = maxOf(end, off)
        }
        return events.encode(end)
    }

    /** No MIDI a mesma tecla não soa duas vezes no mesmo canal: a nota de antes termina quando a tecla é tocada de novo. */
    private fun withoutOverlap(notes: List<Note>): List<Note> = notes.groupBy { it.pitch }.values.flatMap { same ->
        val sorted = same.sortedWith(compareBy({ it.start }, { -it.length })).distinctBy { it.start }
        sorted.mapIndexed { i, n ->
            val next = sorted.getOrNull(i + 1)?.start ?: Int.MAX_VALUE
            if (n.end > next) n.copy(length = next - n.start) else n
        }
    }

    internal fun microsPerQuarter(bpm: Double): Int = (60_000_000.0 / bpm).roundToInt().coerceIn(1, 0xFFFFFF)

    /** Sustenidos (positivo) ou bemóis (negativo) da armadura. */
    internal fun sharps(key: Key): Int {
        val fifths = ((if (key.minor) key.tonic + 3 else key.tonic) * 7).mod(12)
        return if (fifths > 6) fifths - 12 else fifths
    }

    // O General MIDI define o volume como 40·log10(valor/127) decibéis. Deixamos 100 como o zero da nossa mesa.
    private fun volume(gainDb: Float): Int = (100 * 10.0.pow(gainDb / 40.0)).roundToInt().coerceIn(0, 127)
}

internal const val META_TEXT = 0x01
internal const val META_NAME = 0x03
internal const val META_MARKER = 0x06
internal const val META_END = 0x2F
internal const val META_TEMPO = 0x51
internal const val META_SMPTE_OFFSET = 0x54
internal const val META_METER = 0x58
internal const val META_KEY = 0x59
internal const val CC_VOLUME = 7
internal const val CC_PAN = 10
internal const val CC_SUSTAIN = 64
internal const val CC_REVERB = 91
internal const val CC_CHORUS = 93

private class EventList {
    private class Event(val tick: Int, val order: Int, val bytes: ByteArray)

    private val events = mutableListOf<Event>()

    fun meta(tick: Int, type: Int, data: ByteArray) {
        val out = ByteArrayOutputStream()
        out.write(0xFF)
        out.write(type)
        out.varLength(data.size)
        out.write(data)
        events += Event(tick.coerceAtLeast(0), 0, out.toByteArray())
    }

    fun text(tick: Int, type: Int, text: String) = meta(tick, type, text.toByteArray(Charsets.UTF_8))

    fun channel(tick: Int, status: Int, vararg data: Int) {
        // No mesmo tique, soltar vem antes de tocar; senão a nota repetida seria calada assim que nasce.
        val order = when (status and 0xF0) {
            0x80 -> 1
            0x90 -> 3
            else -> 2
        }
        events += Event(tick, order, byteArrayOf(status.toByte()) + data.map { it.toByte() })
    }

    fun encode(endTick: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var last = 0
        events.sortedWith(compareBy({ it.tick }, { it.order })).forEach { e ->
            out.varLength(e.tick - last)
            out.write(e.bytes)
            last = e.tick
        }
        out.varLength((endTick - last).coerceAtLeast(0))
        out.write(byteArrayOf(0xFF.toByte(), META_END.toByte(), 0))
        return out.toByteArray()
    }
}

private fun ByteArrayOutputStream.ascii(text: String) = write(text.toByteArray(Charsets.US_ASCII))

private fun ByteArrayOutputStream.int16(v: Int) {
    write(v shr 8)
    write(v)
}

private fun ByteArrayOutputStream.int32(v: Int) {
    int16(v ushr 16)
    int16(v and 0xFFFF)
}

private fun ByteArrayOutputStream.varLength(v: Int) {
    for (shift in intArrayOf(21, 14, 7)) if (v ushr shift != 0) write((v ushr shift and 0x7F) or 0x80)
    write(v and 0x7F)
}
