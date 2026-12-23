package app.ressoa.data

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Key
import app.ressoa.theory.KeyMark
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class RessoaFileTest {
    private val file = RessoaFile(
        song = fullSong(),
        timbres = listOf(FileTimbre("user:1", "Sino", "tone", Json.parseToJsonElement("""{"wave":"wave:1"}"""))),
        drawings = listOf(FileDrawing("wave:1", "Serrote", listOf(-1f, 0f, 1f))),
    )
    private val text get() = file.toBytes().decodeToString()

    private fun assertRefused(error: RessoaFileError, content: String) =
        assertEquals(error, assertFailsWith<RessoaFileException> { RessoaFile.read(content.encodeToByteArray()) }.error)

    private fun assertOutOfLimits(song: Song) =
        assertRefused(RessoaFileError.OUT_OF_LIMITS, RessoaFile(song).toBytes().decodeToString())

    private fun withNotes(vararg notes: Note) = fullSong().copy(tracks = listOf(Track(fullSong().tracks[0].role, "piano", notes.toList())))

    @Test
    fun comesBackIdentical() {
        assertEquals(file, RessoaFile.read(file.toBytes()))
        assertEquals(file, RessoaFile.read(ByteArrayInputStream(file.toBytes())))
        assertEquals(true, text.startsWith("""{"format":"ressoa","version":1,"song":{"""))
    }

    @Test
    fun newerVersionHasItsOwnWarning() {
        assertRefused(RessoaFileError.NEWER_VERSION, text.replaceFirst("\"version\":1", "\"version\":2"))
        assertRefused(RessoaFileError.NEWER_VERSION, """{"format":"ressoa","version":7,"musica":[]}""")
        assertRefused(RessoaFileError.NEWER_VERSION, RessoaFile(fullSong().copy(version = 2)).toBytes().decodeToString())
    }

    @Test
    fun brokenOrForeignContentIsRefused() {
        assertRefused(RessoaFileError.DAMAGED, text.dropLast(40))
        assertRefused(RessoaFileError.DAMAGED, text + "lixo")
        assertRefused(RessoaFileError.DAMAGED, text.replace("\"lengthTicks\":", "\"lengthTicks\":\"x\",\"y\":"))
        // Lista de notas com um número a menos.
        assertRefused(RessoaFileError.DAMAGED, text.replace("0,960,36,90", "0,960,36"))
        assertRefused(RessoaFileError.DAMAGED, """{"format":"ressoa","song":{}}""")
        assertRefused(RessoaFileError.NOT_RESSOA, "isto não é uma música")
        assertRefused(RessoaFileError.NOT_RESSOA, "")
        assertRefused(RessoaFileError.NOT_RESSOA, "[1,2,3]")
        assertRefused(RessoaFileError.NOT_RESSOA, """{"format":"outro","version":1}""")
        assertRefused(RessoaFileError.OUT_OF_LIMITS, "[".repeat(1_000_000))
    }

    @Test
    fun tooBigIsRefusedBeforeBeingRead() {
        val huge = ByteArray(RessoaFile.MAX_BYTES + 1) { ' '.code.toByte() }
        assertEquals(RessoaFileError.TOO_LARGE, assertFailsWith<RessoaFileException> { RessoaFile.read(huge) }.error)
        val endless = object : java.io.InputStream() {
            override fun read(): Int = ' '.code
            override fun read(b: ByteArray, off: Int, len: Int): Int = len.also { b.fill(' '.code.toByte(), off, off + len) }
        }
        assertEquals(RessoaFileError.TOO_LARGE, assertFailsWith<RessoaFileException> { RessoaFile.read(endless) }.error)
    }

    @Test
    fun valuesOutOfRangeAreRefused() {
        assertOutOfLimits(withNotes(Note(0, 480, 128, 100)))
        assertOutOfLimits(withNotes(Note(0, 480, -1, 100)))
        assertOutOfLimits(withNotes(Note(0, 480, 60, 0)))
        assertOutOfLimits(withNotes(Note(0, 0, 60, 100)))
        assertOutOfLimits(withNotes(Note(-1, 480, 60, 100)))
        assertOutOfLimits(withNotes(Note(RessoaFile.MAX_TICKS, Int.MAX_VALUE, 60, 100)))
        assertOutOfLimits(fullSong().copy(tracks = List(RessoaFile.MAX_TRACKS + 1) { fullSong().tracks[1] }))
        assertOutOfLimits(withNotes(*Array(RessoaFile.MAX_NOTES + 1) { Note(it, 1, 60, 100) }))
        assertOutOfLimits(fullSong().copy(meters = listOf(MeterMark(0, 4, 0))))
        assertOutOfLimits(fullSong().copy(tempos = listOf(TempoMark(0, 0.0))))
        assertOutOfLimits(fullSong().copy(keys = emptyList()))
        assertRefused(RessoaFileError.OUT_OF_LIMITS, text.replace("\"id\":\"user:1\"", "\"id\":\"piano\""))
        assertRefused(RessoaFileError.OUT_OF_LIMITS, text.replace("[-1.0,0.0,1.0]", "[-1.0,0.0,5.0]"))
    }

    @Test
    fun largestAllowedSongFits() {
        // Dezesseis vozes de uma vez, durante quase trinta minutos.
        val song = withNotes(*Array(RessoaFile.MAX_NOTES) { Note(it / 16 * 200, 200, 48 + it % 16, 100) })
        assertEquals(song, RessoaFile.read(RessoaFile(song).toBytes()).song)
    }

    @Test
    fun songWithNothingToPlayIsRefused() {
        assertOutOfLimits(fullSong().copy(tracks = emptyList()))
        assertOutOfLimits(fullSong().copy(lengthTicks = 0))
        assertOutOfLimits(fullSong().copy(meters = emptyList()))
        assertOutOfLimits(fullSong().copy(meters = listOf(MeterMark(fullSong().lengthTicks + 1, 4, 4))))
        assertOutOfLimits(fullSong().copy(tempos = emptyList()))
    }

    @Test
    fun songThatWouldFreezeTheScreenIsRefused() {
        val hour = Song.PPQ * 96 * 60
        assertOutOfLimits(fullSong().copy(lengthTicks = hour))
        // O fim declarado é curto, mas o editor esticaria a música até a última nota.
        assertOutOfLimits(withNotes(Note(hour, 480, 60, 100)))
        assertOutOfLimits(fullSong().copy(tempos = listOf(TempoMark(0, 1000.0)), lengthTicks = RessoaFile.MAX_TICKS))
        assertOutOfLimits(fullSong().copy(meters = listOf(MeterMark(0, 1, 32)), lengthTicks = Song.PPQ * 1_000))
        assertOutOfLimits(fullSong().copy(tempos = List(5_000) { TempoMark(it, 100.0) }))
        assertOutOfLimits(fullSong().copy(meters = List(5_000) { MeterMark(it, 4, 4) }))
        assertOutOfLimits(fullSong().copy(keys = List(5_000) { KeyMark(it, Key(0, false)) }))
        assertOutOfLimits(fullSong().copy(chords = List(5_000) { ChordMark(it, Chord(2, ChordQuality.entries.first())) }))
        assertOutOfLimits(fullSong().copy(sections = List(600) { SectionMark(it, SectionKind.A) }))
    }

    @Test
    fun timbreThatDoesNotSoundIsRefused() {
        fun refused(kind: String, data: String) = assertRefused(
            RessoaFileError.OUT_OF_LIMITS,
            RessoaFile(fullSong(), listOf(FileTimbre("user:1", "x", kind, Json.parseToJsonElement(data)))).toBytes().decodeToString(),
        )
        refused("tone", """{"voices":[]}""")
        refused("tone", """{"voices":[{},{},{},{},{}]}""")
        refused("tone", """{"voices":[{"hz":0}]}""")
        refused("tone", """{"voices":[{"hz":"NaN"}]}""")
        refused("tone", """{"voices":[{"gain":9}]}""")
        refused("tone", """{"voices":[{"wave":"DRAWN"}]}""")
        refused("tone", """{"voices":[{"wave":"DRAWN","drawing":[0,7]}]}""")
        refused("tone", """{"motion":{"vibrato":{"rate":"Infinity","semitones":1}}}""")
        refused("tone", "[]")
        refused("design", "7")
        refused("toy", """{"toy":"não existe","hz":440}""")
        refused("toy", """{"toy":"laser","hz":"NaN"}""")
        refused("tipo que não existe", "{}")
        val good = listOf(
            FileTimbre("user:1", "Serra", "tone", Json.parseToJsonElement("""{"voices":[{"wave":"SAW_UP","hz":220}]}""")),
            FileTimbre("user:2", "Barras", "design", Json.parseToJsonElement("""{"bars":[1,0.5]}""")),
            FileTimbre("user:3", "Laser", "toy", Json.parseToJsonElement("""{"toy":"laser","hz":700}""")),
        )
        assertEquals(good, RessoaFile.read(RessoaFile(fullSong(), good).toBytes()).timbres)
    }

    /** Se a árvore fosse montada antes da conta, o erro seria o do texto cortado, e a memória já teria ido embora. */
    @Test
    fun tooManyValuesAreRefusedBeforeBeingRead() {
        val start = """{"format":"ressoa","version":1,"x":"""
        assertRefused(RessoaFileError.OUT_OF_LIMITS, start + "[" + "0,".repeat(RessoaFile.MAX_VALUES))
        assertRefused(RessoaFileError.OUT_OF_LIMITS, start + "[" + "{},".repeat(RessoaFile.MAX_VALUES / 2 + 1))
        // Vírgulas dentro de um texto não são valores.
        assertRefused(RessoaFileError.DAMAGED, start + "\"" + ",".repeat(RessoaFile.MAX_VALUES + 1) + "\"")
    }

    @Test
    fun exportTakesWhatTheSongUsesAndImportRecreatesItOnAnotherPhone() = runBlocking {
        val phone = Session()
        val wave = phone.data.drawings.save("Serrote", listOf(-1f, 1f))
        val direct = phone.data.drawings.save("Direta", listOf(0f, 1f))
        val timbre = phone.data.timbres.save("Meu sino", "tone", """{"wave":"$wave"}""")
        phone.data.timbres.save("Não usado", "tone", "{}")
        phone.data.drawings.save("Não usado", listOf(0f, 0f))
        val song = fullSong().let { it.copy(tracks = listOf(it.tracks[0].copy(timbre = timbre), it.tracks[1].copy(timbre = direct))) }
        phone.data.songs.save(song)

        val exported = assertNotNull(phone.data.exchange.export(song.id))
        assertEquals(listOf(timbre), exported.timbres.map { it.id })
        assertEquals(setOf(wave, direct), exported.drawings.map { it.id }.toSet())
        assertNull(phone.data.exchange.export("não existe"))
        val bytes = exported.toBytes()

        // Importar de volta no mesmo celular não duplica timbres nem escreve por cima da música.
        val copy = phone.data.exchange.import(RessoaFile.read(bytes))
        assertNotEquals(song.id, copy)
        assertEquals(song.copy(id = copy), phone.data.songs.load(copy))
        assertEquals(2, phone.data.timbres.observe().first().size)
        assertEquals(3, phone.data.drawings.observe().first().size)

        // Com o mesmo id e outro conteúdo, o que já existia fica como estava.
        phone.data.drawings.save("Mudei", listOf(0f, 0.5f), id = wave)
        val third = phone.data.exchange.import(RessoaFile.read(bytes))
        assertEquals("Mudei", phone.data.drawings.get(wave)?.name)
        val newTimbreId = assertNotNull(phone.data.songs.load(third)).tracks[0].timbre
        assertNotEquals(timbre, newTimbreId)
        val newTimbre = assertNotNull(phone.data.timbres.get(newTimbreId))
        val newWave = phone.data.drawings.observe().first().single { it.name == "Serrote" }.id
        assertEquals("""{"wave":"$newWave"}""", newTimbre.json)
        phone.close()

        context.deleteDatabase(RessoaDatabase.NAME)
        val other = Session()
        val id = other.data.exchange.import(RessoaFile.read(bytes))
        assertEquals(song, other.data.songs.load(id))
        assertEquals(SongOrigin.IMPORTED, other.data.songs.observeSongs().first().single().origin)
        assertEquals(listOf(timbre), other.data.timbres.observe().first().map { it.id })
        assertEquals(setOf(wave, direct), other.data.drawings.observe().first().map { it.id }.toSet())
        other.close()
    }
}
