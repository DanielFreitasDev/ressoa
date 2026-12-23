package app.ressoa.data

import android.database.SQLException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.cash.turbine.test
import app.ressoa.theory.compose.Mood
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.system.measureTimeMillis
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SongLibraryTest {
    private val clock = FakeClock()
    private var session = Session(clock)
    private val songs get() = session.data.songs

    private suspend fun restart() {
        session.close()
        session = Session(clock)
    }

    private suspend fun list() = songs.observeSongs().first()

    private fun run(block: suspend () -> Unit) = runBlocking {
        try {
            block()
        } finally {
            session.close()
        }
    }

    @Test
    fun savedSongComesBackIdenticalAfterTheAppIsClosed() = run {
        val song = fullSong()
        songs.save(song, SongOrigin.RECORDED, sourceId = "origem")
        restart()

        assertEquals(song, songs.load(song.id))
        val info = list().single()
        assertEquals(song.title, info.title)
        assertEquals("baiao", info.style)
        assertEquals(SongOrigin.RECORDED, info.origin)
        assertEquals("origem", info.sourceId)
        // 30 compassos de 4 tempos: 4 tempos a 96 BPM e o resto a 101,3 BPM.
        assertEquals(71, info.durationSeconds)
    }

    @Test
    fun savingAgainKeepsMarksOriginAndCreationDate() = run {
        songs.save(fullSong(), SongOrigin.VARIATION)
        val created = list().single().createdAt
        songs.setFavorite("song-1", true)
        songs.setLiked("song-1", true)
        songs.save(fullSong(title = "Outro nome"))

        val info = list().single()
        assertEquals("Outro nome", info.title)
        assertEquals(SongOrigin.VARIATION, info.origin)
        assertEquals(created, info.createdAt)
        assertTrue(info.favorite && info.liked)
        assertTrue(info.updatedAt > created)
    }

    @Test
    fun burstOfEditsEndsWithTheLastVersionWithoutAskingForFlush() = run {
        repeat(300) { songs.autosave(fullSong(title = "versão $it")) }
        withTimeout(10_000) { songs.observeDrafts().first { it.singleOrNull()?.title == "versão 299" } }
        restart()
        assertEquals(fullSong(title = "versão 299"), songs.load("song-1"))
    }

    @Test
    fun editsThatNeverStopAreStillWritten() = run {
        var edit = 0
        // Uma espera que recomeçasse a cada edição nunca gravaria neste laço.
        withTimeout(10_000) {
            while (session.data.songs.observeDrafts().first().isEmpty()) {
                songs.autosave(fullSong(title = "versão ${edit++}"))
                delay(5)
            }
        }
    }

    @Test
    fun closingRightAfterAnEditKeepsIt() = run {
        session.close()
        session = Session(clock, autosaveDelayMs = 60_000)
        songs.autosave(fullSong(title = "na fila"))
        restart()
        assertEquals("na fila", songs.load("song-1")?.title)
    }

    @Test
    fun pendingEditNeverOverwritesANewerChange() = run {
        session.close()
        session = Session(clock, autosaveDelayMs = 60_000)
        songs.autosave(fullSong(title = "antiga"))
        songs.save(fullSong(title = "salva"))
        assertEquals("salva", songs.load("song-1")?.title)

        songs.autosave(fullSong(title = "editando").copy(seed = 7))
        songs.rename("song-1", "  renomeada  ")
        restart()
        val loaded = assertNotNull(songs.load("song-1"))
        assertEquals("renomeada", loaded.title)
        assertEquals(7L, loaded.seed)
    }

    @Test
    fun editMadeAfterSaveWinsAndStaysInTheList() = run {
        session.close()
        session = Session(clock, autosaveDelayMs = 60_000)
        // Com o banco ocupado por outra gravação, o save espera e a edição seguinte chega antes de ele gravar.
        coroutineScope {
            val busy = launch(start = CoroutineStart.UNDISPATCHED) { songs.save(fullSong("outra")) }
            val saving = launch(start = CoroutineStart.UNDISPATCHED) { songs.save(fullSong(title = "salva")) }
            songs.autosave(fullSong(title = "editada depois"))
            joinAll(busy, saving)
        }
        songs.flush()
        assertEquals("editada depois", list().single { it.id == "song-1" }.title)
    }

    @Test
    fun aSongThatCannotBeWrittenDoesNotBlockTheOthers() = run {
        val broken = fullSong("quebrada").copy(swing = Float.NaN)
        assertFailsWith<IllegalArgumentException> { songs.save(broken) }
        songs.autosave(broken)
        songs.save(fullSong())
        assertEquals(fullSong(), songs.load("song-1"))
    }

    @Test
    fun aSongWithNothingToPlayCountsAsUnreadable() = run {
        songs.save(fullSong("sem faixa").copy(tracks = emptyList()))
        songs.save(fullSong("sem compasso").copy(meters = emptyList()))
        songs.save(fullSong("vazia").copy(tracks = fullSong().tracks.map { it.copy(notes = emptyList()) }))
        assertNull(songs.load("sem faixa"))
        assertNull(songs.load("sem compasso"))
        assertTrue(songs.load("vazia") != null, "apagar todas as notas é um jeito normal de recomeçar")
    }

    @Test
    fun autosaveDoesNotPutADraftInTheListUntilItIsSaved() = run {
        songs.autosave(fullSong())
        songs.flush()
        assertTrue(list().isEmpty())
        assertEquals("song-1", songs.observeDrafts().first().single().id)

        songs.save(fullSong())
        songs.autosave(fullSong(title = "mexi depois"))
        songs.flush()
        assertEquals("mexi depois", list().single().title)
        assertTrue(songs.observeDrafts().first().isEmpty())
    }

    @Test
    fun deleteCanBeUndoneUntilPurged() = run {
        songs.save(fullSong())
        songs.delete("song-1")
        assertTrue(list().isEmpty())
        assertNull(songs.load("song-1"))
        restart()
        songs.restore("song-1")
        assertEquals(fullSong(), songs.load("song-1"))

        // Música que não foi apagada não é removida.
        songs.purge("song-1")
        assertEquals(1, list().size)
        songs.delete("song-1")
        songs.purge("song-1")
        songs.restore("song-1")
        assertTrue(list().isEmpty())
    }

    @Test
    fun deletedSongsAreRemovedOnlyAfterTheDeadline() = run {
        songs.save(fullSong())
        songs.delete("song-1")
        restart()
        songs.purgeExpired()
        songs.restore("song-1")
        assertEquals(1, list().size)

        songs.delete("song-1")
        clock.now += SongLibrary.RETENTION_MS + 1
        restart()
        songs.purgeExpired()
        assertTrue(!songs.exists("song-1"))
    }

    @Test
    fun duplicateIsAnIndependentCopy() = run {
        songs.save(fullSong(), SongOrigin.RECORDED)
        songs.setFavorite("song-1", true)
        val id = assertNotNull(songs.duplicate("song-1", "Baião da caixinha (cópia)"))
        assertNotEquals("song-1", id)
        assertEquals(fullSong().copy(id = id, title = "Baião da caixinha (cópia)"), songs.load(id))
        val info = list().first { it.id == id }
        assertEquals("song-1", info.sourceId)
        assertEquals(SongOrigin.RECORDED, info.origin)
        assertTrue(!info.favorite)

        songs.rename(id, "Só a cópia")
        assertEquals(fullSong(), songs.load("song-1"))
        assertNull(songs.duplicate("não existe", "x"))
    }

    @Test
    fun blankRenameIsIgnored() = run {
        songs.save(fullSong())
        songs.rename("song-1", "   ")
        assertEquals(fullSong().title, list().single().title)
    }

    @Test
    fun listShowsTheMostRecentlyChangedFirstAndFollowsChanges() = run {
        songs.observeSongs().test {
            assertEquals(emptyList(), awaitItem())
            songs.save(fullSong("a", "A"))
            assertEquals(listOf("a"), awaitItem().map { it.id })
            songs.save(fullSong("b", "B"))
            assertEquals(listOf("b", "a"), awaitItem().map { it.id })
            songs.setFavorite("a", true)
            assertEquals(listOf("b", "a"), awaitItem().map { it.id })
            songs.rename("a", "A2")
            assertEquals(listOf("a", "b"), awaitItem().map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun fiveHundredSongsListQuickly() = run {
        repeat(500) { songs.save(fullSong("song-$it", "Música $it")) }
        restart()
        // A primeira leitura inclui abrir o banco, como na abertura do app.
        var size = 0
        val cold = measureTimeMillis { size = list().size }
        val warm = measureTimeMillis { list() }
        println("lista de $size músicas: $cold ms abrindo o banco, $warm ms depois")
        assertEquals(500, size)
        assertTrue(cold < 2_000, "lista lenta: $cold ms")
        assertTrue(warm < 500, "lista lenta: $warm ms")
    }

    /** Um disco que recusa músicas novas, como o de um celular sem espaço, mas ainda deixa ler. */
    private fun fullDisk(full: Boolean) = BundledSQLiteDriver().open(context.getDatabasePath(RessoaDatabase.NAME).path).use {
        val refuse = "CREATE TRIGGER cheio BEFORE INSERT ON songs BEGIN SELECT RAISE(ABORT, 'database or disk is full'); END"
        it.execSQL(if (full) refuse else "DROP TRIGGER cheio")
    }

    @Test
    fun aFullDiskStillOpensTheOtherSongsAndTheRefusedOneIsSavedLater() = run {
        songs.save(fullSong("aberta"), SongOrigin.COMPOSED)
        fullDisk(true)
        assertFailsWith<SQLException> { songs.save(fullSong("recusada"), SongOrigin.COMPOSED) }
        assertEquals(fullSong("aberta"), songs.load("aberta"))
        fullDisk(false)
        songs.flush()
        assertEquals(fullSong("recusada"), songs.load("recusada"))
    }

    @Test
    fun theRecipeFollowsTheSongAndItsCopies() = run {
        val recipe = Recipe("samba", Mood.HAPPY, 90, seed = Long.MAX_VALUE, notes = listOf(60, 64, 67, 72))
        songs.autosave(fullSong(), SongOrigin.COMPOSED, recipe)
        // Uma edição não sabe da receita e não pode apagá-la.
        songs.autosave(fullSong(title = "Mexida"))
        restart()
        assertEquals(recipe, songs.recipe("song-1"))
        assertEquals("Mexida", songs.load("song-1")?.title)
        assertEquals(recipe, songs.recipe(songs.duplicate("song-1", "Cópia")!!))
        assertNull(songs.recipe("não existe"))
    }

    @Test
    fun aDraftThePersonChangedBecomesTheirsAndKeepsItsOrigin() = run {
        val recipe = Recipe("samba", Mood.HAPPY, 90, seed = 5, notes = emptyList())
        songs.autosave(fullSong(), SongOrigin.COMPOSED, recipe)
        songs.flush()
        assertTrue(list().isEmpty())
        songs.autosave(fullSong(title = "Mexida"), mine = true)
        // Uma gravação do app logo depois não a devolve aos rascunhos.
        songs.autosave(fullSong(title = "Mexida de novo"))
        songs.discardDraft("song-1")
        restart()
        val info = list().single()
        assertEquals("Mexida de novo" to SongOrigin.COMPOSED, info.title to info.origin)
        assertEquals(recipe, songs.recipe("song-1"))
    }

    @Test
    fun discardingADraftNeverTouchesASavedSong() = run {
        songs.autosave(fullSong("rascunho"))
        songs.save(fullSong("salva"))
        songs.discardDraft("rascunho")
        songs.discardDraft("salva")
        assertNull(songs.load("rascunho"))
        assertNotNull(songs.load("salva"))
    }

    @Test
    fun usingCountsMySongsThatPlayATimbre() = run {
        fun song(id: String, timbre: String) = fullSong(id).let { it.copy(tracks = it.tracks + it.tracks[0].copy(timbre = timbre)) }
        songs.save(song("a", "user:sino"), SongOrigin.COMPOSED)
        songs.save(song("b", "user:sino"), SongOrigin.EDITED)
        songs.save(song("c", "user:sino-2"), SongOrigin.COMPOSED)
        songs.autosave(song("rascunho", "user:sino"))
        assertEquals(2, songs.using("user:sino"))
        songs.delete("a")
        assertEquals(1, songs.using("user:sino"))
        assertEquals(0, songs.using("user:sin"))
    }
}
