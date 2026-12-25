package app.ressoa

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * O Android devolve a cópia de segurança com o processo aberto sem o [RessoaApp]. Se algo cair nessa hora, a pessoa perde as músicas:
 * os dados de antes já foram apagados, e os da cópia param no meio.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "pt-rBR")
class RestoringTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `o widget chamado na volta da copia nao faz nada`() {
        val widgets = AppWidgetManager.getInstance(app)
        shadowOf(widgets).bindAppWidgetId(7, ComponentName(app, FavoriteWidget::class.java))
        FavoriteWidget().onReceive(
            app,
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(7)),
        )
    }

    @Test
    fun `o botao rapido e o da caixinha nao acordam o servico`() {
        val tile = Robolectric.buildService(FavoriteTile::class.java).create().get()
        tile.onStartListening()
        tile.onClick()
        tile.onStopListening()
        val press = Intent(Intent.ACTION_MEDIA_BUTTON)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
        BoxButtonReceiver().onReceive(app, press)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun `o servico chamado pelo toque no widget nao cai`() {
        val service = Robolectric.buildService(SoundService::class.java).create()
        service.get().onStartCommand(Intent(app, SoundService::class.java).setAction(SoundService.ACTION_FAVORITE), 0, 1)
        // Chamado em primeiro plano, ele precisa mostrar a notificação até para sair: sem ela, o Android derruba o processo.
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    @Test
    fun `a tela aberta na volta da copia se fecha`() {
        assertTrue(Robolectric.buildActivity(MainActivity::class.java).create().get().isFinishing)
    }
}
