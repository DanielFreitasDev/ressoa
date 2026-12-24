package app.ressoa.share

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Mantém o app vivo enquanto um arquivo é preparado, mesmo com a tela apagada. Não faz o trabalho: quem faz é o [ShareState], e este
 * serviço acaba junto com o último pedido.
 */
class ExportService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val share get() = (application as ShareOwner).share
    private var watching: Job? = null
    private var lastStart = 0
    private var inSight = false
    private val awake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ressoa:exportar") }

    private val current: ShareJob? get() = share.jobs.run { firstOrNull { it.phase == Phase.Working } ?: firstOrNull { it.active } }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        if (intent?.action == ACTION_CANCEL) share.jobs.filter { it.active }.forEach(share::cancel)
        val channel = NotificationChannel(CHANNEL, getString(R.string.channel_export), NotificationManager.IMPORTANCE_LOW)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
        try {
            // O ServiceCompat apaga os tipos mais novos que a lista dele, e sem tipo o Android recusa o serviço.
            startForeground(NOTIFICATION, notification(current), TYPE)
            inSight = true
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // A pessoa saiu do app no mesmo instante: o arquivo segue, só que sem garantia de o Android esperar por ele.
            Log.w("Ressoa", "o Android não deixou o serviço ficar à vista", e)
        }
        if (!awake.isHeld) awake.acquire(LONGEST_MILLIS)
        watching = watching ?: scope.launch {
            snapshotFlow { current?.let { it to (it.progress * 100).toInt() } }.collect { now ->
                // Fora da vista o andamento seria um aviso comum: ninguém o tiraria da lista se o app acabasse no meio.
                if (now == null) stop() else if (inSight) manager.notify(NOTIFICATION, notification(now.first))
            }
        }
        if (current == null) stop()
        return START_NOT_STICKY
    }

    private fun stop() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Se outro pedido chegou neste meio-tempo, o Android ignora a parada.
        stopSelf(lastStart)
    }

    /** O Android limita este tipo de serviço a seis horas por dia e derruba o app que não obedece. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    private fun notification(job: ShareJob?): Notification {
        val stop = Intent(this, ExportService::class.java).setAction(ACTION_CANCEL)
        val cancel = PendingIntent.getService(this, 0, stop, PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_export)
            .setContentTitle(job?.song?.title ?: getString(R.string.channel_export))
            .setContentText(getString(R.string.working))
            .setProgress(100, ((job?.progress ?: 0f) * 100).toInt(), job?.phase != Phase.Working)
            .setContentIntent(share.alerts.screen(job))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, getString(R.string.export_cancel), cancel)
            .build()
    }

    companion object {
        private const val CHANNEL = "exportar"
        private const val NOTIFICATION = 41
        private const val ACTION_CANCEL = "app.ressoa.share.CANCEL"
        private const val LONGEST_MILLIS = 60 * 60 * 1000L

        private val TYPE = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }

        internal fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, ExportService::class.java))
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Log.w("Ressoa", "o arquivo vai ser feito sem o serviço", e)
            }
        }
    }
}
