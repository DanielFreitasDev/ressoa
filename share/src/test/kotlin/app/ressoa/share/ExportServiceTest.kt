package app.ressoa.share

import android.app.Application
import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import app.ressoa.data.RessoaData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ExportingApp : Application(), ShareOwner {
    val gate = CountDownLatch(1)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    override val share by lazy {
        ShareState(this, scope, RessoaData(this, scope).exchange, synthBank(), { null }, { VideoLook() }, SlowCodecs(gate))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = ExportingApp::class, qualifiers = "pt-rBR")
class ExportServiceTest {
    private val app get() = context as ExportingApp

    @Test
    fun `fica a vista com o nome da musica, cancela pela notificacao e sai sozinho`() {
        forgetFolders()
        val job = app.share.start(tune(3), ShareFormat.AUDIO, Goal.Send)
        waitFor("começar") { job.phase == Phase.Working }
        val start = Intent(app, ExportService::class.java)
        val controller = Robolectric.buildService(ExportService::class.java, start).create().startCommand(0, 1)
        val service = shadowOf(controller.get())
        val shown = assertNotNull(service.lastForegroundNotification)
        assertEquals("Baião da caixinha", shown.extras.getString("android.title"))
        assertEquals("Cancelar", shown.actions.single().title)
        val declared = app.packageManager.getServiceInfo(ComponentName(app, ExportService::class.java), 0).foregroundServiceType
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, declared,
            "sem o tipo no manifesto, o Android derruba o app ao abrir o serviço",
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING, controller.get().foregroundServiceType, "o tipo se perdeu")
        assertEquals("Arquivos em preparo", app.getSystemService(NotificationManager::class.java).notificationChannels.single().name)
        assertFalse(service.isStoppedBySelf)

        controller.withIntent(shadowOf(shown.actions.single().actionIntent).savedIntent).startCommand(0, 2)
        app.gate.countDown()
        waitFor("o serviço sair") { service.isStoppedBySelf }
        assertTrue(app.share.jobs.isEmpty())
        assertTrue(service.isForegroundStopped)
        controller.destroy()
    }

    @Test
    fun `sem licenca para ficar a vista, o arquivo sai e nenhum andamento fica preso na lista`() {
        forgetFolders()
        val job = app.share.start(tune(3), ShareFormat.AUDIO, Goal.Send)
        waitFor("começar") { job.phase == Phase.Working }
        val controller = Robolectric.buildService(ExportService::class.java, Intent(app, ExportService::class.java)).create()
        val service = shadowOf(controller.get())
        service.setThrowInStartForeground(ForegroundServiceStartNotAllowedException("a pessoa já tinha saído"))
        controller.startCommand(0, 1)
        app.gate.countDown()
        waitFor("o serviço sair") { service.isStoppedBySelf }
        assertTrue(job.phase is Phase.Ready)
        assertTrue(app.getSystemService(NotificationManager::class.java).activeNotifications.isEmpty())
        controller.destroy()
    }
}
