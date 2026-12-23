package app.ressoa.theory.midi

import app.ressoa.theory.Drum
import app.ressoa.theory.Key
import app.ressoa.theory.KeyMark
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Timbres
import app.ressoa.theory.ToolSongs
import app.ressoa.theory.Track
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MidiTest {
    private fun List<Note>.ordered() = sortedWith(compareBy({ it.start }, { it.pitch }))

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    private fun file(format: Int, division: Int, vararg tracks: ByteArray): ByteArray {
        var out = "MThd".toByteArray() + bytes(0, 0, 0, 6, 0, format, 0, tracks.size, division shr 8, division)
        tracks.forEach { t -> out += "MTrk".toByteArray() + bytes(t.size shr 24, t.size shr 16, t.size shr 8, t.size) + t }
        return out
    }

    @Test
    fun `ida e volta preserva notas, andamento, compasso, tom, seções e duração`() {
        ToolSongs.all.forEach { song ->
            val back = MidiReader.read(MidiWriter.write(song))
            assertEquals(song.tracks.map { it.notes.ordered() }, back.tracks.map { it.notes.ordered() }, song.title)
            assertEquals(song.tracks.map { it.timbre }, back.tracks.map { it.timbre }, song.title)
            assertEquals(song.tempos, back.tempos)
            assertEquals(song.meters, back.meters)
            assertEquals(song.keys, back.keys)
            assertEquals(song.sections, back.sections)
            assertEquals(song.lengthTicks, back.lengthTicks)
            assertEquals(song.title, back.title)
        }
    }

    @Test
    fun `os 24 tons e andamentos quebrados sobrevivem à volta`() {
        val base = ToolSongs.march()
        for (tonic in 0..11) for (minor in listOf(false, true)) {
            val song = base.copy(keys = listOf(KeyMark(0, Key(tonic, minor))), tempos = listOf(TempoMark(0, 60.0 + tonic * 13.7)))
            val back = MidiReader.read(MidiWriter.write(song))
            assertEquals(song.keys, back.keys)
            assertEquals(song.tempos.single().bpm, back.tempos.single().bpm, 1e-9)
        }
    }

    @Test
    fun `suingue atrasa o contratempo no arquivo e não mexe no começo dos tempos`() {
        val notes = (0 until 8).map { Note(it * 240, 240, 60 + it, 90) }
        val song = Song("s", "s", listOf(Track(Role.MELODY, "piano", notes)), 1920, swing = 1f, swingGrid = 240)
        val back = MidiReader.read(MidiWriter.write(song)).tracks.single().notes
        assertEquals(listOf(0, 320, 480, 800, 960, 1280, 1440, 1760), back.map { it.start })
        assertEquals(listOf(320, 160, 320, 160, 320, 160, 320, 160), back.map { it.length })
    }

    @Test
    fun `bateria vai para o canal 10 e os outros canais não o ocupam`() {
        val pitched = (0 until 12).map { Track(Role.HARMONY, "piano", listOf(Note(0, 480, 40 + it, 80))) }
        val song = Song("s", "s", pitched + Track(Role.DRUMS, "kit-808", listOf(Note(0, 60, Drum.KICK.midi, 100))), 1920)
        val back = MidiReader.read(MidiWriter.write(song))
        assertEquals(1, back.tracks.count { it.role == Role.DRUMS })
        assertEquals("kit-808", back.tracks.single { it.role == Role.DRUMS }.timbre)
        assertEquals((40..51).toList(), back.tracks.filter { it.role != Role.DRUMS }.map { it.notes.single().pitch })
    }

    @Test
    fun `nota repetida sem intervalo e nota sobreposta não ficam presas nem somem`() {
        val notes = listOf(Note(0, 480, 60, 90), Note(480, 480, 60, 91), Note(960, 960, 62, 92), Note(1200, 240, 62, 93))
        val back = MidiReader.read(MidiWriter.write(Song("s", "s", listOf(Track(Role.MELODY, "piano", notes)), 1920)))
        val expected = listOf(notes[0], notes[1], Note(960, 240, 62, 92), notes[3])
        assertEquals(expected, back.tracks.single().notes)
    }

    @Test
    fun `lê formato 0 com running status e note-on de força zero, e separa os canais`() {
        val track = bytes(
            0, 0x90, 60, 100, 0x60, 60, 0, 0, 64, 90, 0x60, 64, 0,
            0, 0x99, 36, 110, 0x10, 36, 0, 0, 0xFF, 0x2F, 0,
        )
        val song = MidiReader.read(file(0, 96, track))
        assertEquals(listOf(Note(0, 480, 60, 100), Note(480, 480, 64, 90)), song.tracks.single { it.role == Role.MELODY }.notes)
        assertEquals(listOf(Note(960, 80, 36, 110)), song.tracks.single { it.role == Role.DRUMS }.notes)
        assertEquals(1920, song.lengthTicks)
    }

    @Test
    fun `pedal segura a nota até ser solto`() {
        val track = bytes(0, 0xB0, 64, 127, 0, 0x90, 60, 90, 0x30, 0x80, 60, 0, 0x60, 0xB0, 64, 0, 0, 0xFF, 0x2F, 0)
        assertEquals(720, MidiReader.read(file(0, 96, track)).tracks.single().notes.single().length)
    }

    @Test
    fun `divisão que não é múltipla da nossa não acumula erro`() {
        val beat = bytes(0, 0x90, 60, 90, 100, 60, 0)
        val song = MidiReader.read(file(0, 100, ByteArray(0) + (1..200).flatMap { beat.toList() } + bytes(0, 0xFF, 0x2F, 0)))
        assertEquals((0 until 200).map { it * 480 }, song.tracks.single().notes.map { it.start })
    }

    @Test
    fun `recusa com motivo claro o que não dá para ler`() {
        val note = bytes(0, 0x90, 60, 90, 96, 60, 0, 0, 0xFF, 0x2F, 0)
        fun reason(data: ByteArray) = assertFailsWith<MidiException> { MidiReader.read(data) }.reason
        assertEquals(MidiException.Reason.SMPTE, reason(file(1, 0xE728, note)))
        assertEquals(MidiException.Reason.UNSUPPORTED_FORMAT, reason(file(2, 96, note)))
        assertEquals(MidiException.Reason.NOT_MIDI, reason("isto não é MIDI, é texto".toByteArray()))
        assertEquals(MidiException.Reason.NOT_MIDI, reason(ByteArray(0)))
        assertEquals(MidiException.Reason.EMPTY, reason(file(1, 96, bytes(0, 0xFF, 0x2F, 0))))
        assertEquals(MidiException.Reason.TOO_LARGE, reason(ByteArray(MidiReader.MAX_BYTES + 1)))
        val far = bytes(0xFF, 0xFF, 0xFF, 0x7F, 0x90, 60, 90)
        assertEquals(MidiException.Reason.TOO_LONG, reason(file(0, 1, far)))
    }

    @Test
    fun `faixa cortada no meio devolve o que já tinha sido lido`() {
        val whole = MidiWriter.write(ToolSongs.march())
        val song = MidiReader.read(whole.copyOf(whole.size / 2))
        assertTrue(song.noteCount in 1 until ToolSongs.march().noteCount)
    }

    @Test
    fun `arquivo estragado nunca derruba o leitor`() {
        val whole = MidiWriter.write(ToolSongs.waltz())
        val random = Random(7)
        repeat(5_000) {
            val data = whole.copyOf(1 + random.nextInt(whole.size))
            repeat(1 + random.nextInt(20)) { data[random.nextInt(data.size)] = random.nextInt(256).toByte() }
            try {
                val song = MidiReader.read(data)
                val notes = song.tracks.flatMap { it.notes }
                assertTrue(notes.all { it.start >= 0 && it.length > 0 && it.pitch in 0..127 && it.velocity in 1..127 })
                assertTrue(song.tracks.size <= MidiReader.MAX_TRACKS && song.lengthTicks > 0)
            } catch (_: MidiException) {
                // Recusar também é resposta certa; qualquer outro erro reprova o teste.
            }
        }
    }

    @Test
    fun `arquivo com faixas demais cabe em 16 sem perder nota`() {
        val tracks = (0 until 40).map { bytes(0, 0xC0, it, 0, 0x90, 40 + it, 90, 96, 40 + it, 0, 0, 0xFF, 0x2F, 0) }
        val song = MidiReader.read(file(1, 96, *tracks.toTypedArray()))
        assertEquals(16, song.tracks.size)
        assertEquals((40..79).toList(), song.tracks.flatMap { it.notes }.map { it.pitch }.sorted())
    }

    @Test
    fun `todo timbre tem um programa que volta para um timbre existente`() {
        Timbres.all.forEach { assertTrue(Timbres[GeneralMidi.timbre(GeneralMidi.program(it.id))] != null, it.id) }
        Timbres.sampled.forEach { assertEquals(it.id, GeneralMidi.timbre(GeneralMidi.program(it.id))) }
    }

    @Test
    fun `compasso composto e mudança de compasso são lidos nos tiques certos`() {
        val song = ToolSongs.march().copy(meters = listOf(MeterMark(0, 4, 4), MeterMark(1920, 6, 8), MeterMark(1920 + 1440, 12, 8)))
        assertEquals(song.meters, MidiReader.read(MidiWriter.write(song)).meters)
    }
}
