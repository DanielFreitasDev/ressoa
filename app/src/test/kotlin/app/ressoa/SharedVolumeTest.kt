package app.ressoa

import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.SongRenderer
import app.ressoa.engine.SoundBank
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.playback.Changes
import app.ressoa.playback.Heard
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Uma música com um timbre da pessoa, compartilhada sem ter tocado nesta sessão. */
@RunWith(RobolectricTestRunner::class)
@Config(application = RessoaApp::class, qualifiers = "pt-rBR", shadows = [SilentOutput::class])
class SharedVolumeTest {
    private val app = ApplicationProvider.getApplicationContext<RessoaApp>()

    @After
    fun fecha() {
        app.scope.cancel()
        app.container.hub.engine.close()
    }

    private fun <T : Any> read(block: suspend () -> T): T {
        var out: T? = null
        app.scope.launch { out = block() }
        val limit = System.nanoTime() + 60_000_000_000
        while (out == null) {
            assertTrue(System.nanoTime() < limit, "não terminou")
            Thread.sleep(2)
            ShadowLooper.idleMainLooper()
        }
        return assertNotNull(out)
    }

    @Test
    fun `sai tao forte quanto as outras`() {
        // Entra devagar: contado como um som comum, sairia bem mais fraco.
        val design = TimbreDesign().with(Knob.ATTACK, 0.6f).toJson()
        val timbre = read { app.data.timbres.save("Névoa", SavedTimbre.DESIGN, design) }
        val notes = List(16) { Note(it * Song.PPQ, Song.PPQ, 60 + it % 5, 90) }
        val song = Song("minha", "Minha", listOf(Track(Role.MELODY, timbre, notes)), lengthTicks = Song.PPQ * 16)
        val shared = read { app.container.leveled(Heard(song, Changes())) }.song
        val bank = SoundBank({ error("sem gravações") }).apply { put(timbre, SavedTimbre.DESIGN, design) }
        assertEquals(-16f, SongRenderer(bank).measure(shared).integrated, 1.5f)
    }
}
