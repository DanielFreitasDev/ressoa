package app.ressoa

import android.database.sqlite.SQLiteFullException
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** O celular sem espaço, com o app aberto. */
@RunWith(RobolectricTestRunner::class)
@Config(application = RessoaApp::class, qualifiers = "pt-rBR")
class StorageTest {
    private val app = ApplicationProvider.getApplicationContext<RessoaApp>()

    @Test
    fun `sem espaco o app avisa uma vez e segue`() {
        app.scope.launch { throw SQLiteFullException("database or disk is full") }
        app.scope.launch { throw IOException("No space left on device") }
        ShadowLooper.idleMainLooper()
        assertEquals("Não deu para salvar. Veja se ainda há espaço no celular.", ShadowToast.getTextOfLatestToast())
        assertEquals(1, ShadowToast.shownToastCount())
        var alive = false
        app.scope.launch { alive = true }
        assertTrue(alive)
    }

    @Test
    fun `qualquer outro erro continua a aparecer`() {
        val thread = Thread.currentThread()
        val before = thread.uncaughtExceptionHandler
        var seen: Throwable? = null
        thread.setUncaughtExceptionHandler { _, e -> seen = e }
        try {
            app.scope.launch { error("defeito") }
        } finally {
            thread.uncaughtExceptionHandler = before
        }
        assertEquals("defeito", seen?.message)
    }
}
