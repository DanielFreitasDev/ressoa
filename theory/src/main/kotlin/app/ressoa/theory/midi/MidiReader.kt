package app.ressoa.theory.midi

import app.ressoa.theory.Key
import app.ressoa.theory.KeyMark
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.TempoMark
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.IdentityHashMap
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round

/** Único erro que [MidiReader] lança. [reason] permite à tela mostrar o texto no idioma certo. */
class MidiException(val reason: Reason, message: String) : IllegalArgumentException(message) {
    enum class Reason { NOT_MIDI, UNSUPPORTED_FORMAT, SMPTE, TOO_LARGE, TOO_LONG, EMPTY }
}

/**
 * Lê arquivos MIDI padrão, formatos 0 e 1. O arquivo vem de fora, então nada nele é confiável: tamanho, faixas, notas e
 * duração têm teto, e um trecho estragado encerra só a faixa em que está, aproveitando o que veio antes.
 */
object MidiReader {
    const val MAX_BYTES = 4 * 1024 * 1024
    const val MAX_NOTES = 200_000
    const val MAX_TRACKS = 16
    private const val MAX_CHUNKS = 128
    private const val MAX_TICKS = Song.PPQ * 4 * 5_000

    fun read(bytes: ByteArray): Song {
        if (bytes.size > MAX_BYTES) fail(MidiException.Reason.TOO_LARGE, "arquivo MIDI grande demais: ${bytes.size} bytes")
        val input = Cursor(bytes, 0, bytes.size)
        if (bytes.size < 14 || input.ascii(4) != "MThd") fail(MidiException.Reason.NOT_MIDI, "o arquivo não é MIDI")
        val headerSize = input.uint32()
        val format = input.uint16()
        input.uint16()
        val division = input.uint16()
        if (headerSize < 6) fail(MidiException.Reason.NOT_MIDI, "cabeçalho MIDI incompleto")
        if (division and 0x8000 != 0) {
            fail(MidiException.Reason.SMPTE, "este MIDI conta o tempo em quadros de vídeo (SMPTE), e não em compassos")
        }
        if (format > 1) fail(MidiException.Reason.UNSUPPORTED_FORMAT, "formato MIDI $format não é aceito, só 0 e 1")
        if (division == 0) fail(MidiException.Reason.NOT_MIDI, "cabeçalho MIDI sem a divisão do tempo")

        val file = FileContent(division)
        input.position = (8 + headerSize).coerceAtMost(bytes.size.toLong()).toInt()
        var chunk = 0
        while (input.left >= 8 && chunk < MAX_CHUNKS) {
            val type = input.ascii(4)
            val end = (input.position + 4L + input.uint32()).coerceAtMost(bytes.size.toLong()).toInt()
            if (type == "MTrk") readTrack(Cursor(bytes, input.position, end), chunk++, file)
            input.position = end
        }
        return file.toSong()
    }

    private fun readTrack(input: Cursor, chunk: Int, file: FileContent) {
        val time = Clock(file)
        try {
            var status = 0
            while (input.left > 0) {
                time.advance(input.varLength())
                val first = input.byte()
                if (first == 0xFF) {
                    val type = input.byte()
                    val data = input.block(input.varLength())
                    if (type == META_END) break
                    file.meta(chunk, time.tick, type, data)
                } else if (first == 0xF0 || first == 0xF7) {
                    input.block(input.varLength())
                } else {
                    // Sem byte de comando, vale o último (running status).
                    val running = first < 0x80
                    if (!running) status = first
                    if (status !in 0x80..0xEF) throw Broken()
                    val a = if (running) first else input.data()
                    val b = if (status and 0xF0 == 0xC0 || status and 0xF0 == 0xD0) 0 else input.data()
                    file.part(chunk, status and 0x0F).event(time.tick, status and 0xF0, a, b)
                }
            }
        } catch (_: Broken) {
            // Trecho ilegível: fica o que já foi lido desta faixa.
        }
        file.closeTrack(chunk, time.tick)
    }

    /** Dado que não segue o formato. Só circula dentro do leitor. */
    private class Broken : Exception() {
        override fun fillInStackTrace(): Throwable = this
    }

    /** Soma os intervalos na divisão do arquivo e só então converte, para o arredondamento não se acumular. */
    private class Clock(private val file: FileContent) {
        private var raw = 0L
        var tick = 0
            private set

        fun advance(delta: Int) {
            raw += delta
            val scaled = (raw * Song.PPQ + file.division / 2) / file.division
            if (scaled > MAX_TICKS) fail(MidiException.Reason.TOO_LONG, "MIDI longo demais: passa de 5 mil compassos")
            tick = scaled.toInt()
        }
    }

    private class Cursor(private val bytes: ByteArray, var position: Int, private val end: Int) {
        val left: Int get() = end - position

        fun byte(): Int {
            if (position >= end) throw Broken()
            return bytes[position++].toInt() and 0xFF
        }

        fun data(): Int = byte().also { if (it > 0x7F) throw Broken() }

        fun varLength(): Int {
            var value = 0
            repeat(4) {
                val b = byte()
                value = (value shl 7) or (b and 0x7F)
                if (b and 0x80 == 0) return value
            }
            throw Broken()
        }

        fun block(size: Int): ByteArray {
            if (size > left) throw Broken()
            position += size
            return bytes.copyOfRange(position - size, position)
        }

        fun uint16(): Int = (byte() shl 8) or byte()
        fun uint32(): Long = (uint16().toLong() shl 16) or uint16().toLong()
        fun ascii(size: Int): String = String(block(size), Charsets.ISO_8859_1)
    }

    /** O que um canal toca dentro de um bloco do arquivo. Vira uma faixa. */
    private class Part(val chunk: Int, val channel: Int, private val file: FileContent) {
        private class Held(val start: Int, val velocity: Int)

        val notes = mutableListOf<Note>()
        var program = 0
        var volume = 100
        var pan = 64
        private var pedal = false
        private val pressed = HashMap<Int, ArrayDeque<Held>>()
        private val ringing = HashMap<Int, Held>()

        val drums get() = channel == GeneralMidi.DRUM_CHANNEL

        fun event(tick: Int, kind: Int, a: Int, b: Int) {
            when (kind) {
                0x90 -> if (b == 0) release(tick, a) else press(tick, a, b)
                0x80 -> release(tick, a)
                0xC0 -> if (notes.isEmpty()) program = a
                0xB0 -> control(tick, a, b)
            }
        }

        private fun press(tick: Int, pitch: Int, velocity: Int) {
            ringing.remove(pitch)?.let { finish(it, pitch, tick) }
            pressed.getOrPut(pitch) { ArrayDeque() }.addLast(Held(tick, velocity))
        }

        private fun release(tick: Int, pitch: Int) {
            val held = pressed[pitch]?.removeFirstOrNull() ?: return
            if (pedal && !drums) {
                ringing.put(pitch, held)?.let { finish(it, pitch, tick) }
            } else {
                finish(held, pitch, tick)
            }
        }

        private fun control(tick: Int, number: Int, value: Int) {
            when (number) {
                CC_VOLUME -> if (notes.isEmpty()) volume = value
                CC_PAN -> if (notes.isEmpty()) pan = value
                CC_SUSTAIN -> {
                    pedal = value >= 64
                    if (!pedal) liftPedal(tick)
                }
            }
        }

        private fun liftPedal(tick: Int) {
            ringing.forEach { (pitch, held) -> finish(held, pitch, tick) }
            ringing.clear()
        }

        fun close(tick: Int) {
            liftPedal(tick)
            pressed.forEach { (pitch, list) -> list.forEach { finish(it, pitch, tick) } }
            pressed.clear()
        }

        private fun finish(held: Held, pitch: Int, end: Int) {
            val sound = if (drums) GeneralMidi.drum(pitch)?.midi ?: return else pitch
            file.countNote()
            notes += Note(held.start, (end - held.start).coerceAtLeast(1), sound, held.velocity)
        }
    }

    private class FileContent(val division: Int) {
        private val parts = LinkedHashMap<Int, Part>()
        private val names = mutableMapOf<Int, String>()
        private val tempos = sortedMapOf<Int, TempoMark>()
        private val meters = sortedMapOf<Int, MeterMark>()
        private val keys = sortedMapOf<Int, KeyMark>()
        private val sections = mutableListOf<SectionMark>()
        private var noteCount = 0
        private var endTick = 0

        fun part(chunk: Int, channel: Int): Part = parts.getOrPut(chunk * 16 + channel) { Part(chunk, channel, this) }

        fun countNote() {
            if (++noteCount > MAX_NOTES) fail(MidiException.Reason.TOO_LARGE, "MIDI com notas demais: passa de $MAX_NOTES")
        }

        fun closeTrack(chunk: Int, tick: Int) {
            endTick = maxOf(endTick, tick)
            parts.values.filter { it.chunk == chunk }.forEach { it.close(tick) }
        }

        fun meta(chunk: Int, tick: Int, type: Int, data: ByteArray) {
            fun u(i: Int) = data[i].toInt() and 0xFF
            when (type) {
                META_NAME -> names.putIfAbsent(chunk, text(data))
                META_MARKER -> SectionText.read(tick, text(data))?.let { sections += it }
                META_TEMPO -> if (data.size >= 3) {
                    val micros = (u(0) shl 16) or (u(1) shl 8) or u(2)
                    if (micros > 0) bpm(micros).takeIf { it <= 1000 }?.let { tempos[tick] = TempoMark(tick, it) }
                }
                META_METER -> if (data.size >= 2 && u(0) in 1..64 && u(1) <= 6) meters[tick] = MeterMark(tick, u(0), 1 shl u(1))
                META_KEY -> if (data.size >= 2 && data[0] in -7..7) {
                    val minor = data[1].toInt() == 1
                    keys[tick] = KeyMark(tick, Key((data[0] * 7 - if (minor) 3 else 0).mod(12), minor))
                }
            }
        }

        fun toSong(): Song {
            val played = parts.values.filter { it.notes.isNotEmpty() }
            if (played.isEmpty()) fail(MidiException.Reason.EMPTY, "o arquivo MIDI não tem nenhuma nota")
            if (0 !in tempos) tempos[0] = TempoMark(0, 120.0)
            if (0 !in meters) meters[0] = MeterMark(0, 4, 4)
            if (0 !in keys) keys[0] = KeyMark(0, Key.detect(played.filter { !it.drums }.flatMap { it.notes }))
            val title = names[0]?.takeIf { it.isNotBlank() } ?: "MIDI"
            val song = Song(
                id = "midi", title = title, tracks = mergeExtra(Roles.assign(played.map { toTrack(it) })), lengthTicks = 0,
                tempos = tempos.values.toList(), meters = meters.values.toList(), keys = keys.values.toList(),
                sections = sections.sortedBy { it.tick },
            )
            // A faixa pode terminar no mesmo tique da última nota; o fim da música nunca corta uma nota.
            val end = maxOf(endTick, played.maxOf { p -> p.notes.maxOf { it.end } })
            val at = TempoMap(song).bar(end)
            val rest = if (at.tickInBar == 0) 0 else at.meter.barTicks - at.tickInBar
            return song.copy(lengthTicks = end + rest)
        }

        private fun toTrack(part: Part): Track {
            val siblings = parts.values.count { it.chunk == part.chunk && it.notes.isNotEmpty() }
            val name = names[part.chunk].orEmpty()
            return Track(
                role = if (part.drums) Role.DRUMS else Role.HARMONY,
                timbre = if (part.drums) GeneralMidi.kit(part.program).id else GeneralMidi.timbre(part.program),
                notes = part.notes.sortedWith(compareBy({ it.start }, { it.pitch })),
                name = if (siblings > 1) "$name ${part.channel + 1}".trim() else name,
                sound = TrackSound(
                    gainDb = if (part.volume == 0) -60f else (40 * log10(part.volume / 100f)).coerceIn(-60f, 5f),
                    pan = ((part.pan - 64) / 63f).coerceIn(-1f, 1f),
                ),
            )
        }

        /** O motor toca até 16 faixas. As que sobram se juntam às do mesmo timbre ou, na falta, às menores. */
        private fun mergeExtra(tracks: List<Track>): List<Track> {
            val list = tracks.toMutableList()
            while (list.size > MAX_TRACKS) {
                val (drums, pitched) = list.filter { it.role != Role.MELODY }.partition { it.role == Role.DRUMS }
                val group = if (drums.size > 1) drums else pitched
                val extra = group.minBy { it.notes.size }
                val others = group.filter { it !== extra }
                val host = others.filter { it.timbre == extra.timbre }.ifEmpty { others }.minBy { it.notes.size }
                list.removeAll { it === extra }
                list[list.indexOfFirst { it === host }] = host.copy(notes = (host.notes + extra.notes).sortedBy { it.start })
            }
            return list
        }

        // Muito arquivo antigo usa Latin-1; o texto só é UTF-8 quando decodifica sem erro.
        private fun text(data: ByteArray): String = try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString()
        } catch (_: CharacterCodingException) {
            String(data, Charsets.ISO_8859_1)
        }.filter { !it.isISOControl() }.trim().take(120)

        /** O arquivo guarda microssegundos inteiros. Devolve o número mais redondo que gera os mesmos, e 138 volta como 138. */
        private fun bpm(micros: Int): Double {
            val exact = 60_000_000.0 / micros
            return (0..3).map { round(exact * 10.0.pow(it)) / 10.0.pow(it) }
                .firstOrNull { it > 0 && MidiWriter.microsPerQuarter(it) == micros } ?: exact
        }
    }

    private fun fail(reason: MidiException.Reason, message: String): Nothing = throw MidiException(reason, message)
}

/** O MIDI não diz quem é melodia e quem é baixo; o registro, o timbre e quantas notas soam juntas dizem. */
private object Roles {
    fun assign(tracks: List<Track>): List<Track> {
        val pitched = tracks.filter { it.role != Role.DRUMS }
        val roles = IdentityHashMap<Track, Role>()
        val melody = pitched.maxByOrNull { melodic(it) }
        melody?.let { roles[it] = Role.MELODY }
        val rest = pitched.filter { it !== melody }
        // O tímpano é o mais grave da orquestra, mas não é ele quem faz o baixo.
        val low = rest.filter { Timbres[it.timbre]?.family != TimbreFamily.PERCUSSION }
        (low.filter { Timbres[it.timbre]?.family == TimbreFamily.BASS }.ifEmpty { low }).minByOrNull { mean(it) }
            ?.takeIf { mean(it) < 52 || (low.size > 1 && mean(it) < 58 && polyphony(it) < 1.3) }?.let { roles[it] = Role.BASS }
        return tracks.map { t ->
            val family = Timbres[t.timbre]?.family
            val role = roles[t] ?: when {
                t.role == Role.DRUMS -> Role.DRUMS
                family == TimbreFamily.EFFECTS -> Role.EFFECTS
                family == TimbreFamily.PADS -> Role.PAD
                polyphony(t) < 1.3 && mean(t) >= 55 -> Role.COUNTER
                else -> Role.HARMONY
            }
            t.copy(role = role)
        }
    }

    private fun mean(t: Track) = t.notes.map { it.pitch }.average()

    /** Quantas notas começam juntas, em média. */
    private fun polyphony(t: Track) = t.notes.size.toDouble() / t.notes.distinctBy { it.start }.size

    // Voz aguda, uma nota por vez e que toca bastante. O teto evita que um sininho raro no alto ganhe da melodia.
    private fun melodic(t: Track): Double =
        mean(t).coerceAtMost(84.0) - 6 * (polyphony(t) - 1) + 6 * log10(t.notes.distinctBy { it.start }.size.toDouble())
}
