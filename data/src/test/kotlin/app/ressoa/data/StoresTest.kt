package app.ressoa.data

import android.database.sqlite.SQLiteDatabase
import app.ressoa.theory.Role
import app.ressoa.theory.record.PlayedNote
import app.ressoa.theory.record.Take
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class StoresTest {
    @Test
    fun drawingsAndTimbresSurviveARestart() = runBlocking {
        var session = Session()
        val wave = session.data.drawings.save("Minha onda", listOf(0f, 0.5f, -1f, 1f))
        val timbre = session.data.timbres.save("Meu sino", "harmonics", """{"partials":[1,0.5]}""")
        session.close()

        session = Session(FakeClock(2_000_000))
        val drawing = session.data.drawings.observe().first().single()
        assertEquals(listOf(0f, 0.5f, -1f, 1f), drawing.points)
        assertEquals("""{"partials":[1,0.5]}""", session.data.timbres.get(timbre)?.json)

        session.data.drawings.save("Outro nome", listOf(1f, -1f), id = wave)
        assertEquals(drawing.createdAt, session.data.drawings.get(wave)?.createdAt)
        assertEquals("Outro nome", session.data.drawings.observe().first().single().name)

        session.data.drawings.delete(wave)
        session.data.timbres.delete(timbre)
        assertTrue(session.data.drawings.observe().first().isEmpty())
        assertTrue(session.data.timbres.observe().first().isEmpty())
        session.close()
    }

    @Test
    fun theTapeKeepsEveryTimeAndADamagedOneIsLeftAside() = runBlocking {
        val take = Take(listOf(PlayedNote(60, 90, 0.123456789, 0.5), PlayedNote(64, 1, 0.75, 12.0)))
        val tape = Tape("fita", listOf(Tape.Part(Role.MELODY, "piano", take)), take.groove().halved().shifted(1), 0.25f)
        var session = Session()
        assertNull(session.data.tape.load())
        session.data.tape.save(tape)
        session.close()

        session = Session()
        assertEquals(tape, session.data.tape.load())
        context.filesDir.resolve("tape.json").writeText("""{"song":"fita","parts":[""")
        assertNull(session.data.tape.load())
        session.data.tape.save(tape)
        assertEquals(tape, session.data.tape.load())
        session.data.tape.save(null)
        assertNull(session.data.tape.load())
        session.close()
    }

    @Test
    fun invalidDrawingAndTimbreAreRefused() = runBlocking {
        val session = Session()
        assertFailsWith<IllegalArgumentException> { session.data.drawings.save("x", listOf(0f, 2f)) }
        assertFailsWith<IllegalArgumentException> { session.data.drawings.save("x", listOf(0f, Float.NaN)) }
        assertFailsWith<IllegalArgumentException> { session.data.timbres.save("x", "tone", "{quebrado") }
        assertFailsWith<IllegalArgumentException> { session.data.timbres.save("x", "tone", "{}", id = "piano") }
        session.close()
    }

    @Test
    fun anUnreadableRowDoesNotTakeTheOthersAway() = runBlocking {
        var session = Session()
        session.data.drawings.save("Boa", listOf(0f, 1f))
        val bad = session.data.drawings.save("Estragada", listOf(0f, 1f))
        session.data.speakers.save(Speaker("caixa", "Caixinha", bassLimitHz = 80f, curve = listOf(CurvePoint(50f, 0.2f))))
        session.close()
        SQLiteDatabase.openDatabase(context.getDatabasePath(RessoaDatabase.NAME).path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("UPDATE drawings SET points = '[0,' WHERE id = ?", arrayOf(bad))
            it.execSQL("UPDATE speakers SET curve = 'x'")
        }

        session = Session()
        assertEquals(listOf("Boa"), session.data.drawings.observe().first().map { it.name })
        val speaker = session.data.speakers.observe().first().single()
        assertEquals(80f, speaker.bassLimitHz)
        assertTrue(speaker.curve.isEmpty())
        session.close()
    }

    @Test
    fun catalogSongKeepsFavoriteAndPlayCount() = runBlocking {
        var session = Session()
        session.data.catalog.setFavorite("ode-a-alegria", true)
        session.data.catalog.recordPlay("ode-a-alegria")
        session.data.catalog.recordPlay("ode-a-alegria")
        session.data.catalog.recordPlay("can-can")
        session.close()

        session = Session()
        val marks = session.data.catalog.observe().first()
        val ode = marks.getValue("ode-a-alegria")
        assertTrue(ode.favorite)
        assertEquals(2, ode.timesPlayed)
        assertTrue(ode.lastPlayedAt != null)
        assertTrue(!marks.getValue("can-can").favorite)

        session.data.catalog.setFavorite("ode-a-alegria", false)
        assertEquals(2, session.data.catalog.observe().first().getValue("ode-a-alegria").timesPlayed)
        session.close()
    }

    @Test
    fun phoneFilesAreListedOnceAndCanBeRemoved() = runBlocking {
        val session = Session()
        val files = session.data.phoneFiles
        files.add("content://a", "Primeira", "Alguém", 61_000)
        files.add("content://b", "Segunda", "", 1_000)
        files.add("content://a", "Primeira", "Alguém", 61_000)
        assertEquals(listOf("content://b", "content://a"), files.observe().first().map { it.uri })
        files.remove("content://b")
        assertEquals(61_000L, files.observe().first().single().durationMs)
        session.close()
    }

    @Test
    fun eachSpeakerHasItsOwnMeasurements() = runBlocking {
        var session = Session()
        val flip = Speaker("aa:bb", "Flip 7", 60f, 72.5f, listOf(CurvePoint(30f, 0.1f), CurvePoint(72.5f, 0.9f)), -40)
        session.data.speakers.save(flip)
        session.data.speakers.save(Speaker("cc:dd", "Go 4"))
        session.close()

        session = Session()
        assertEquals(flip, session.data.speakers.get("aa:bb"))
        assertNull(session.data.speakers.get("cc:dd")?.shakeHz)
        assertNull(session.data.speakers.observe("ee:ff").first())
        session.data.speakers.save(flip.copy(syncOffsetMs = 15))
        assertEquals(15, session.data.speakers.observe("aa:bb").first()?.syncOffsetMs)
        assertEquals(2, session.data.speakers.observe().first().size)

        session.data.speakers.delete("aa:bb")
        assertEquals(listOf("cc:dd"), session.data.speakers.observe().first().map { it.deviceKey })
        session.close()
    }
}
