package app.ressoa

import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.SongStand
import app.ressoa.shots.stopAll
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A saída de som do celular, que não existe no computador: aceita tudo e não toca nada. */
@Implements(className = "app.ressoa.engine.android.NativeOutput", isInAndroidSdk = false)
class SilentOutput {
    private var open = false

    @Implementation
    fun create(engine: Long): Long = engine

    @Implementation
    fun destroy(handle: Long) = Unit

    @Implementation
    fun start(handle: Long, live: Boolean): Boolean {
        open = true
        quick = live
        return true
    }

    @Implementation
    fun stop(handle: Long) {
        open = false
    }

    @Implementation
    fun running(handle: Long): Boolean = open

    @Implementation
    fun audibleFrame(handle: Long, nanos: Long): Long = Long.MAX_VALUE

    @Implementation
    fun latencyMillis(handle: Long): Double = 0.0

    @Implementation
    fun xruns(handle: Long): Int = 0

    companion object {
        /** A última saída aberta foi a de resposta rápida, que gasta mais. Nulo antes da primeira. */
        var quick: Boolean? = null
    }
}

/** O Android encerrou o app, e a pessoa aperta o botão de tocar da caixinha. */
@RunWith(RobolectricTestRunner::class)
@Config(application = RessoaApp::class, qualifiers = "pt-rBR", shadows = [SilentOutput::class])
class BoxButtonTest {
    private val app = ApplicationProvider.getApplicationContext<RessoaApp>()
    private var service: ServiceController<SoundService>? = null

    @Before
    fun abre() {
        SilentOutput.quick = null
    }

    @After
    fun fecha() {
        service?.destroy()
        app.scope.stopAll()
        if (app.running) app.container.hub.engine.close()
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 60_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            if (app.running) app.container.hub.engine.render(2_400)
            Thread.sleep(2)
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
        }
    }

    /** O Android entrega o toque ao [BoxButtonReceiver], e ele pede o serviço. Nulo se não pediu. */
    private fun press(): SoundService? {
        val key = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY)
        BoxButtonReceiver().onReceive(app, Intent(Intent.ACTION_MEDIA_BUTTON).putExtra(Intent.EXTRA_KEY_EVENT, key))
        val asked = shadowOf(app).nextStartedService ?: return null
        return Robolectric.buildService(SoundService::class.java, asked).also { service = it }.create().startCommand(0, 1).get()
    }

    @Test
    fun `o toque continua a musica da ultima vez, de onde ela parou`() {
        var saved = false
        app.scope.launch {
            app.data.preferences.update { it.copy(songStand = SongStand("ELECTRONIC", "ea05-subsolo", place = 30_720.0)) }
            saved = true
        }
        waitFor("guardar") { saved }
        assertFalse(app.running, "o app ainda não foi montado")

        val service = assertNotNull(press())
        assertNotNull(shadowOf(service).lastForegroundNotification, "o Android dá poucos segundos para a notificação")
        val hub = app.container.hub
        waitFor("a música") { hub.current.value?.playing?.value == true && hub.engine.song.position.value.tick > 30_720 }
        assertEquals("Subsolo", hub.current.value?.now?.value?.title)
        assertTrue(hub.engine.song.position.value.tick < 40_000, "ela segue do ponto, e não do começo nem do fim")
        waitFor("o tempo de o serviço sair, se fosse sair") { hub.engine.song.position.value.tick > 36_000 }
        assertFalse(shadowOf(service).isStoppedBySelf)
        // Sem tela nenhuma desde que nasceu: nada avisa que ela saiu de cena, e o som gastaria como se alguém a visse.
        assertTrue(hub.eco)
        assertEquals(false, SilentOutput.quick, "a saída é a que gasta menos")
        assertFalse(hub.awake.value, "o celular não vibra com o app fechado")
        // Encerrado no meio da música, o Android só o recria, e o widget só se apaga, se o serviço pedir isto a cada chamado.
        assertEquals(Service.START_STICKY, service.onStartCommand(Intent(app, SoundService::class.java), 0, 2))
    }

    /** Ele voltava sem música, e a sessão vazia dele tomava o botão. O widget seguia aceso, como se ainda houvesse som. */
    @Test
    fun `recriado pelo Android, o servico redesenha o widget e sai`() {
        // Posto como o Android põe. `createWidget` chamaria o widget sem um aviso, e encerrar o aviso que não houve estoura no teste seguinte.
        val widget = 7
        shadowOf(AppWidgetManager.getInstance(app)).bindAppWidgetId(widget, ComponentName(app, FavoriteWidget::class.java))
        val recreated = Robolectric.buildService(SoundService::class.java).also { service = it }.create().get()
        recreated.onStartCommand(null, 0, 1)
        assertTrue(shadowOf(recreated).isStoppedBySelf)
        val redraw = assertNotNull(shadowOf(app).broadcastIntents.firstOrNull { it.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE })
        assertContentEquals(intArrayOf(widget), redraw.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS))
    }

    @Test
    fun `sem musica guardada, o servico sai em silencio`() {
        val service = assertNotNull(press())
        waitFor("o serviço sair") { shadowOf(service).isStoppedBySelf }
        assertNull(app.container.hub.current.value)
    }
}
